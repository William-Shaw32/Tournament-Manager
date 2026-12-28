package update;

import app.AppVersion;
import java.io.IOException;
import java.net.URI;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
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

    private final UpdateSite site;
    private final Version current;
    private final Launcher launcher;

    /**
     * @param releases The address of the releases page, or null to never look for updates
     * @param current The version that is running
     */
    public Updater(URI releases, Version current, Launcher launcher)
    {
        site = releases == null ? null : new UpdateSite(releases);
        this.current = current;
        this.launcher = launcher;
    }

    /** The updater for the running app. Only an installed copy has one that does anything, since the installer would not replace any other. */
    public static Updater forThisCopy()
    {
        return new Updater(isInstalled() ? releasesPage(System.getProperty(TRIAL_SITE)) : null,
            Version.parse(AppVersion.current()), Updater::runInstaller);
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
     * Looks for a newer version, and says nothing when there is none or it cannot find out
     * @param found Given the newer version
     */
    public void check(Consumer<Release> found)
    {
        if(site == null) return;
        inBackground("update-check", () -> {
            clearOldDownloads();
            try
            {
                Release newest = site.newest();
                if(newest.version().isNewerThan(current)) found.accept(newest);
            }
            catch(IOException unreachable) { /* The app is just as usable without updates, so there is nothing to report. */ }
        });
    }

    /** Starts downloading a release. */
    public Download download(Release release, Listener listener)
    {
        Download download = new Download();
        inBackground("update-download", () -> {
            try
            {
                Path folder = Files.createTempDirectory(FOLDER_PREFIX);
                Path installer = site.download(release, folder, byPercent(portion -> {
                    if(!download.cancelled) listener.progressed(portion);
                }), () -> download.cancelled);
                if(!download.cancelled) listener.finished(installer);
            }
            catch(CancellationException unwanted) { /* The part that arrived is cleared the next time the app opens. */ }
            catch(IOException problem) { if(!download.cancelled) listener.failed(); }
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
    public void install(Path installer) throws IOException { launcher.launch(installer); }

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
        catch(IOException unreadable) { /* Leftovers do no harm. */ }
    }

    /** Runs something without keeping the app open for it. */
    private static void inBackground(String name, Runnable work) { Thread.ofPlatform().daemon().name(name).start(work); }
}
