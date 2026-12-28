package update;

import app.AppVersion;
import java.io.IOException;
import java.net.URI;
import java.nio.file.DirectoryIteratorException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.concurrent.CancellationException;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;

/**
 * Finds, downloads and installs newer versions of the app. The waiting happens in the background, and so do
 * the calls that report back.
 */
public final class Updater
{
    /** Starts an installer that has been downloaded. */
    @FunctionalInterface
    public interface Launcher
    {
        void launch(Path installer) throws IOException;
    }

    /** What happens to a download. A cancelled one reports nothing more. */
    public interface Listener
    {
        /** @param portion How much has arrived, from 0 to 1 */
        void progressed(double portion);

        void finished(Path installer);

        void failed();
    }

    /** A download that is under way. */
    public static final class Download
    {
        private volatile boolean cancelled;

        private Download() {}

        public void cancel() { cancelled = true; }
    }

    private static final String RELEASES = "https://github.com/William-Shaw32/Tournament-Manager/releases";
    /** Setting this to an address on this computer lets an update be tried without publishing one. */
    private static final String TRIAL_SITE = "tournament.updateSite";
    private static final String FOLDER_PREFIX = "tournament-master-update-";
    /** Old enough that no open copy of the app can still be about to use it. */
    private static final Duration LEFTOVER_AGE = Duration.ofHours(1);

    /** How long to wait before looking again after a failure: once soon, in case it was a hiccup, then now and then. */
    private static final Duration FIRST_WAIT = Duration.ofSeconds(30);
    private static final Duration LATER_WAITS = Duration.ofMinutes(5);

    private final UpdateSite site;
    private final Version current;
    private final Launcher launcher;
    private final UpdateLog log;
    private final Duration firstWait;
    private final Duration laterWaits;

    /**
     * Creates an updater that keeps no log
     * @param releases The address of the releases page, or null to never look for updates
     * @param current The version that is running
     */
    public Updater(URI releases, Version current, Launcher launcher)
    {
        this(releases, current, launcher, new UpdateLog(null, current), FIRST_WAIT, LATER_WAITS);
    }

    Updater(URI releases, Version current, Launcher launcher, UpdateLog log, Duration firstWait, Duration laterWaits)
    {
        site = releases == null ? null : new UpdateSite(releases);
        this.current = current;
        this.launcher = launcher;
        this.log = log;
        this.firstWait = firstWait;
        this.laterWaits = laterWaits;
    }

    /** The updater for the running app. Only an installed copy has one that does anything, since the installer would not replace any other. */
    public static Updater forThisCopy()
    {
        Version current = Version.parse(AppVersion.current());
        if(!isInstalled()) return new Updater(null, current, Updater::runInstaller);
        String ownFiles = System.getenv("LOCALAPPDATA");
        UpdateLog log = new UpdateLog(ownFiles == null ? null : Path.of(ownFiles, UpdateLog.PLACE), current);
        URI releases = releasesPage(System.getProperty(TRIAL_SITE));
        log.add("Opened on " + System.getProperty("os.name") + " " + System.getProperty("os.version")
            + ", looking for updates at " + releases);
        Runtime.getRuntime().addShutdownHook(Thread.ofPlatform().unstarted(() -> log.add("Closed")));
        return new Updater(releases, current, Updater::runInstaller, log, FIRST_WAIT, LATER_WAITS);
    }

    /** Whether this copy was put here by the installer, which leaves its uninstaller beside the app. */
    private static boolean isInstalled()
    {
        String app = System.getProperty("jpackage.app-path");
        return app != null && Files.exists(Path.of(app).resolveSibling("unins000.exe"));
    }

    /** Uses a trial address only when it is on this computer, so no setting can send the app elsewhere for updates. */
    static URI releasesPage(String trial)
    {
        return URI.create(trial != null && trial.matches("http://127\\.0\\.0\\.1:\\d{1,5}(/[\\w-]+)*") ? trial : RELEASES);
    }

    /** Installs without asking anything, showing only its progress. The installer then opens the app again. */
    private static void runInstaller(Path installer) throws IOException
    {
        new ProcessBuilder(installer.toString(), "/SILENT", "/NOCANCEL", "/NORESTART")
            .directory(installer.getParent().toFile()).start();
    }

    /**
     * Writes something down in the log, for finding out later why an update was not offered
     * @param event What happened, without anything about players or tournaments
     */
    public void note(String event) { log.add(event); }

    /**
     * Looks for a newer version, and keeps trying until it finds out. Nobody is told while it cannot, since the
     * app is just as usable without updates.
     * @param found Given the newer version, if there is one
     */
    public void check(Consumer<Release> found)
    {
        if(site == null) return;
        inBackground("update-check", () -> {
            clearOldDownloads();
            Release newest = askUntilAnswered();
            if(newest != null && newest.version().isNewerThan(current)) found.accept(newest);
        });
    }

    /**
     * Asks for the newest release until there is an answer. A failure is only logged when it differs from the one
     * before, so a computer that is offline all day does not fill the log.
     * @return The newest release, or null if the waiting was interrupted
     */
    private Release askUntilAnswered()
    {
        String lastReason = null;
        for(int attempt = 1; ; attempt++)
        {
            long started = System.nanoTime();
            try
            {
                Release newest = site.newest();
                log.add((newest.version().isNewerThan(current) ? "Found version " + newest.version()
                    : "No update: the newest version is " + newest.version())
                    + ", answered in " + secondsSince(started) + (attempt == 1 ? "" : " on try " + attempt));
                return newest;
            }
            // Anything unexpected counts as well, so that no mistake can end the checking without a trace.
            catch(IOException | RuntimeException problem)
            {
                String reason = FailureReport.reason(problem);
                if(!reason.equals(lastReason))
                    log.add("Check failed on try " + attempt + " after " + secondsSince(started) + ": " + reason + ". "
                        + FailureReport.surroundings(problem) + " Trying again until it works.");
                lastReason = reason;
            }
            try { Thread.sleep(attempt == 1 ? firstWait : laterWaits); }
            catch(InterruptedException stopped) { return null; }
        }
    }

    private static String secondsSince(long started)
    {
        return String.format(Locale.ROOT, "%.1f s", (System.nanoTime() - started) / 1e9);
    }

    /** Starts downloading a release. */
    public Download download(Release release, Listener listener)
    {
        Download download = new Download();
        inBackground("update-download", () -> {
            long started = System.nanoTime();
            log.add("Downloading version " + release.version());
            try
            {
                Path folder = Files.createTempDirectory(FOLDER_PREFIX);
                Path installer = site.download(release, folder, byPercent(portion -> {
                    if(!download.cancelled) listener.progressed(portion);
                }), () -> download.cancelled);
                log.add("Downloaded in " + secondsSince(started));
                if(!download.cancelled) listener.finished(installer);
            }
            // The part that arrived is cleared the next time the app opens.
            catch(CancellationException unwanted) { log.add("Download cancelled"); }
            catch(IOException | RuntimeException problem)
            {
                if(!download.cancelled) listener.failed();
                log.add("Download failed after " + secondsSince(started) + ": " + FailureReport.reason(problem) + ". "
                    + FailureReport.surroundings(problem));
            }
        });
        return download;
    }

    /** Passes on progress only when it reaches another whole percent, rather than for every piece that arrives. */
    private static DoubleConsumer byPercent(DoubleConsumer progress)
    {
        int[] reported = {-1};
        return portion -> {
            int percent = (int)(portion * 100);
            if(percent == reported[0]) return;
            reported[0] = percent;
            progress.accept(portion);
        };
    }

    /**
     * Starts a downloaded installer. The app must close right after, so that its files can be replaced.
     * @throws IOException When Windows would not run it
     */
    public void install(Path installer) throws IOException
    {
        log.add("Starting the installer");
        try { launcher.launch(installer); }
        catch(IOException problem)
        {
            log.add("The installer did not start: " + problem.getMessage());
            throw problem;
        }
    }

    /** Deletes installers left from earlier updates. */
    private static void clearOldDownloads()
    {
        Instant cutoff = Instant.now().minus(LEFTOVER_AGE);
        Path temporary = Path.of(System.getProperty("java.io.tmpdir"));
        try(DirectoryStream<Path> folders = Files.newDirectoryStream(temporary, FOLDER_PREFIX + "*"))
        {
            for(Path folder : folders)
            {
                try
                {
                    if(Files.getLastModifiedTime(folder).toInstant().isAfter(cutoff)) continue;
                    Files.deleteIfExists(folder.resolve(UpdateSite.INSTALLER));
                    Files.deleteIfExists(folder);
                }
                catch(IOException stillInUse) { /* Tried again next time. */ }
            }
        }
        catch(IOException | DirectoryIteratorException unreadable) { /* Leftovers do no harm. */ }
    }

    /** Runs something without keeping the app open for it. */
    private static void inBackground(String name, Runnable work) { Thread.ofPlatform().daemon().name(name).start(work); }
}
