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
import org.junit.Test;

/** Checks finding and downloading a new version, and that nothing but the published installer is ever used. */
public class UpdaterTest
{
    private static final Version CURRENT = Version.parse("1.0.0");
    /** Long enough to notice something that should not have happened. */
    private static final long QUIET_MILLIS = 500;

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
