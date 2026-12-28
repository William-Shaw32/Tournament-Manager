package update;

import static org.junit.Assert.*;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

/** Checks finding and downloading a new version, and that nothing but the published installer is ever used. */
public class UpdaterTest
{
    private static final Version CURRENT = Version.parse("1.0.0");
    /** Long enough to notice something that should not have happened. */
    private static final long QUIET_MILLIS = 500;

    @Rule public final TemporaryFolder folder = new TemporaryFolder();

    /** Collects what happens to a download. */
    private static final class Outcome implements Updater.Listener
    {
        final List<Double> progress = new CopyOnWriteArrayList<>();
        final BlockingQueue<Object> end = new ArrayBlockingQueue<>(4);

        @Override public void progressed(double portion) { progress.add(portion); }
        @Override public void finished(Path installer) { end.add(installer); }
        @Override public void failed() { end.add("failed"); }

        Object await() throws InterruptedException { return end.poll(20, TimeUnit.SECONDS); }
    }

    private static Updater updater(URI site) { return new Updater(site, CURRENT, installer -> {}); }

    /** The release offered to version 1.0.0. */
    private static Release check(URI site) throws InterruptedException { return check(site, 20_000); }

    private static void assertNothingOffered(String reason, URI site) throws InterruptedException
    {
        assertNull(reason, check(site, QUIET_MILLIS));
    }

    private static Release check(URI site, long millis) throws InterruptedException
    {
        BlockingQueue<Release> found = new ArrayBlockingQueue<>(1);
        updater(site).check(found::add);
        return found.poll(millis, TimeUnit.MILLISECONDS);
    }

    @Test public void versionsAreOrderedByNumberRatherThanByText()
    {
        assertTrue(Version.parse("1.10.0").isNewerThan(Version.parse("1.9.9")));
        assertTrue(Version.parse("2.0.0").isNewerThan(Version.parse("1.99.99")));
        assertTrue(Version.parse("1.0.1").isNewerThan(CURRENT));
        assertFalse(CURRENT.isNewerThan(CURRENT));
        assertFalse(Version.parse("0.9.9").isNewerThan(CURRENT));
        assertEquals("1.10.0", Version.parse(" 1.10.0 ").toString());
        for(String wrong : new String[] {null, "", "1", "1.0", "v1.0.0", "1.0.0.0", "1.0.x", "1.0.0-beta", "-1.0.0"})
            assertThrows(String.valueOf(wrong), IllegalArgumentException.class, () -> Version.parse(wrong));
    }

    @Test public void onlyANewerVersionIsOffered() throws Exception
    {
        try(TestSite site = new TestSite("1.0.1"))
        {
            assertEquals(Version.parse("1.0.1"), check(site.address()).version());
            assertEquals(List.of("/releases/latest/download/update.properties"), site.requests);
        }
        for(String version : new String[] {"1.0.0", "0.9.0"})
            try(TestSite site = new TestSite(version)) { assertNothingOffered(version, site.address()); }
    }

    @Test public void nothingIsOfferedWithoutAUsableAnswer() throws Exception
    {
        URI closed;
        try(TestSite site = new TestSite("1.0.1"))
        {
            closed = site.address();
            String complete = site.description;
            List<String> faulty = new ArrayList<>(List.of("", "<html>Sign in to this network</html>", "version=1.0.1",
                complete.replace("size=", "size=-"), complete.replace("size=400000", "size=99999999999"),
                complete.replace("sha256=", "sha256=zz"), complete.replace("version=1.0.1", "version=newest")));
            faulty.add(null);
            for(String description : faulty)
            {
                site.description = description;
                assertNothingOffered(description, site.address());
            }
        }
        assertNothingOffered("The site cannot be reached", closed);
        assertNothingOffered("This copy does not update", null);
    }

    /** What the log says, without the time and version that start each line. */
    private static List<String> read(Path log) throws IOException
    {
        List<String> events = new ArrayList<>();
        if(!Files.exists(log)) return events;
        for(String line : Files.readAllLines(log))
        {
            assertTrue(line, line.matches("\\d{4}-\\d\\d-\\d\\d \\d\\d:\\d\\d:\\d\\d  1\\.0\\.0  \\S.*"));
            events.add(line.substring(28));
        }
        return events;
    }

    private static void await(String what, BooleanSupplier reached) throws InterruptedException
    {
        for(int step = 0; step < 1000 && !reached.getAsBoolean(); step++) Thread.sleep(20);
        assertTrue(what, reached.getAsBoolean());
    }

    /** Waits for the log to reach a number of lines, and gives the last one. */
    private static String awaitLine(Path log, int count) throws Exception
    {
        for(int step = 0; step < 1000 && read(log).size() < count; step++) Thread.sleep(20);
        List<String> events = read(log);
        assertEquals(events.toString(), count, events.size());
        return events.getLast();
    }

    private static void assertSays(String line, String... parts)
    {
        for(String part : parts) assertTrue(line, line.contains(part));
    }

    @Test public void aFailedCheckIsTriedAgainUntilThereIsAnAnswer() throws Exception
    {
        Path log = folder.getRoot().toPath().resolve("new folder/updates.log");
        try(TestSite site = new TestSite("1.0.1"))
        {
            String complete = site.description;
            site.description = null;
            BlockingQueue<Release> found = new ArrayBlockingQueue<>(4);
            site.impatientUpdater(log).check(found::add);
            await("It keeps trying", () -> site.requests.size() >= 4);
            assertSays(awaitLine(log, 1), "Check failed on try 1", "at 127.0.0.1", "It answered 404", "Connected networks: ");

            // Another problem is worth a line of its own.
            site.description = "<html>Sign in to this network</html>";
            assertSays(awaitLine(log, 2), "Check failed on try ", "faulty description", "Not a description of a release");

            site.description = complete;
            assertEquals(Version.parse("1.0.1"), found.poll(20, TimeUnit.SECONDS).version());
            assertSays(awaitLine(log, 3), "Found version 1.0.1", " on try ");
            int asked = site.requests.size();
            Thread.sleep(QUIET_MILLIS);
            assertEquals("An answer ends the checking", asked, site.requests.size());
            assertTrue(found.isEmpty());
        }
    }

    @Test public void theLogTellsNoUpdateFromNoAnswer() throws Exception
    {
        Path log = folder.getRoot().toPath().resolve("updates.log");
        Updater offline;
        try(TestSite site = new TestSite("1.0.0"))
        {
            offline = site.impatientUpdater(log);
            offline.check(release -> fail("Nothing is newer"));
            assertSays(awaitLine(log, 1), "No update: the newest version is 1.0.0, answered in ");
            Thread.sleep(QUIET_MILLIS);
            assertEquals("Knowing there is no update ends the checking", 1, site.requests.size());
        }
        offline.check(release -> fail("There is no answer"));
        assertSays(awaitLine(log, 2), "Check failed on try 1", "could not connect at 127.0.0.1", "ConnectException");
    }

    @Test public void theLogFollowsADownload() throws Exception
    {
        Path log = folder.getRoot().toPath().resolve("updates.log");
        try(TestSite site = new TestSite("1.0.1"))
        {
            Updater updater = site.impatientUpdater(log);
            Release release = check(site.address());
            site.tenthsSent = 5;
            Outcome cutOff = new Outcome();
            updater.download(release, cutOff);
            assertEquals("failed", cutOff.await());
            assertSays(awaitLine(log, 2), "Download failed after ", "at 127.0.0.1", "The download did not finish");
            site.tenthsSent = 10;
            Outcome whole = new Outcome();
            updater.download(release, whole);
            updater.install((Path)whole.await());
            assertEquals("Starting the installer", awaitLine(log, 5));
            assertSays(read(log).get(3), "Downloaded in ");
            assertEquals("Downloading version 1.0.1", read(log).get(2));
        }
    }

    @Test public void theLogStaysSmallAndIsNeverInTheWay() throws Exception
    {
        Path file = folder.getRoot().toPath().resolve("updates.log");
        UpdateLog log = new UpdateLog(file, CURRENT);
        for(int i = 0; i < 4000; i++) log.add("Line " + i + " of many, long enough to fill the log\nin a while");
        assertTrue(Files.size(file) < UpdateLog.LARGEST + 1000);
        List<String> kept = read(file);
        assertTrue("Plenty is kept, not " + kept.size(), kept.size() > 1000);
        assertEquals("Line 3999 of many, long enough to fill the log in a while", kept.getLast());

        // A file stands where the folder should be, and a copy that was not installed has nowhere to write.
        new UpdateLog(file.resolve("updates.log"), CURRENT).add("Nowhere to go");
        new UpdateLog(null, CURRENT).add("Nowhere to go");
        assertEquals(kept, read(file));
    }

    /** Several ways to be unreachable, each named in words that tell them apart. */
    @Test public void eachKindOfFailureIsNamed()
    {
        assertSays(FailureReport.reason(new java.net.UnknownHostException("github.com")), "no internet", "UnknownHostException: github.com");
        assertSays(FailureReport.reason(new java.net.SocketTimeoutException("Read timed out")), "no answer in time", "Read timed out");
        assertSays(FailureReport.reason(new java.net.SocketException("Permission denied: connect")), "blocked", "Permission denied");
        assertSays(FailureReport.reason(new javax.net.ssl.SSLHandshakeException("PKIX path building failed")), "no secure connection", "PKIX");
        assertSays(FailureReport.reason(new IllegalStateException("Surprise")), "no usable answer", "IllegalStateException: Surprise");
    }

    @Test public void theInstallerArrivesWholeWithSteadyProgress() throws Exception
    {
        try(TestSite site = new TestSite("1.0.1"))
        {
            Release release = check(site.address());
            Outcome outcome = new Outcome();
            updater(site.address()).download(release, outcome);
            Path installer = (Path)outcome.await();
            assertArrayEquals(site.installer(), Files.readAllBytes(installer));
            assertEquals("TournamentMasterSetup.exe", installer.getFileName().toString());
            assertTrue(site.requests.contains("/releases/download/v1.0.1/TournamentMasterSetup.exe"));
            for(int i = 1; i < outcome.progress.size(); i++)
                assertTrue(outcome.progress.get(i) > outcome.progress.get(i - 1));
            assertEquals(1, outcome.progress.getLast(), 0);

            // Checking for updates clears old installers, but not one that another open copy may be about to use.
            check(site.address());
            assertTrue(Files.exists(installer));
            Files.setLastModifiedTime(installer.getParent(), FileTime.from(Instant.now().minus(Duration.ofHours(2))));
            check(site.address());
            assertFalse(Files.exists(installer));
        }
    }

    @Test public void aBrokenOrDamagedDownloadIsNeverUsed() throws Exception
    {
        try(TestSite site = new TestSite("1.0.1"))
        {
            Release release = check(site.address());
            site.tenthsSent = 5;
            Outcome cutOff = new Outcome();
            updater(site.address()).download(release, cutOff);
            assertEquals("failed", cutOff.await());

            site.tenthsSent = 10;
            site.damaged = true;
            Outcome damaged = new Outcome();
            updater(site.address()).download(release, damaged);
            assertEquals("failed", damaged.await());

            site.damaged = false;
            Outcome tooLarge = new Outcome();
            updater(site.address()).download(new Release(release.version(), 1000, release.sha256()), tooLarge);
            assertEquals("failed", tooLarge.await());
        }
    }

    @Test public void aCancelledDownloadReportsNothingMore() throws Exception
    {
        try(TestSite site = new TestSite("1.0.1"))
        {
            Release release = check(site.address());
            site.millisPerTenth = 60;
            Outcome outcome = new Outcome();
            Updater.Download download = updater(site.address()).download(release, outcome);
            while(outcome.progress.isEmpty()) Thread.sleep(10);
            download.cancel();
            Thread.sleep(50);
            int reported = outcome.progress.size();
            assertNull(outcome.end.poll(QUIET_MILLIS, TimeUnit.MILLISECONDS));
            assertEquals(reported, outcome.progress.size());
        }
    }

    @Test public void onlyThisComputerCanStandInForGitHub()
    {
        assertEquals("http://127.0.0.1:8765/releases", Updater.releasesPage("http://127.0.0.1:8765/releases").toString());
        for(String other : new String[] {null, "", "http://example.com/releases", "https://127.0.0.1.example.com",
            "http://127.0.0.1:80@example.com/releases", "http://127.0.0.1:8765/../x", "file:///C:/update"})
            assertTrue(String.valueOf(other), Updater.releasesPage(other).toString().startsWith("https://github.com/"));
    }

    @Test public void anInstallerThatWillNotStartIsReported()
    {
        Updater refusing = new Updater(null, CURRENT, installer -> { throw new IOException("Blocked"); });
        assertThrows(IOException.class, () -> refusing.install(Path.of("TournamentMasterSetup.exe")));
    }
}
