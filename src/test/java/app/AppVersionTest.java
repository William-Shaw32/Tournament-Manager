package app;

import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Checks that the app knows its own version. */
public class AppVersionTest
{
    /**
     * The version must be three plain numbers, since updates are found by comparing them.
     * This also fails if Maven left the placeholder in the file instead of the version.
     */
    @Test
    public void versionIsThreeNumbers()
    {
        String version = AppVersion.current();
        assertTrue("Unexpected version: " + version, version.matches("\\d+\\.\\d+\\.\\d+"));
    }
}
