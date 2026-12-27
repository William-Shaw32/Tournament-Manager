package app;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Properties;

/** Knows which version of Tournament Master is running. */
public final class AppVersion
{
    private static final String CURRENT = read();

    private AppVersion()
    {
    }

    /**
     * Gives the version of the running app
     * @return The version as three numbers, such as 1.0.0
     */
    public static String current()
    {
        return CURRENT;
    }

    /**
     * Reads the version that Maven copied from pom.xml into the app when it was built
     * @return The version as three numbers
     */
    private static String read()
    {
        try (InputStream file = AppVersion.class.getResourceAsStream("/version.properties"))
        {
            Properties properties = new Properties();
            properties.load(file);
            return properties.getProperty("version");
        }
        catch (IOException problem)
        {
            throw new UncheckedIOException("The app's version could not be read", problem);
        }
    }
}
