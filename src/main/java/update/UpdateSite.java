package update;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Properties;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;
import java.util.function.DoubleConsumer;

/** The page the app's releases are published on, laid out the way GitHub does it. Everything here waits for the network. */
final class UpdateSite
{
    static final String INSTALLER = "TournamentMasterSetup.exe";
    private static final String DESCRIPTION = "update.properties";
    /** How long the network may stay silent before giving up. */
    private static final int PATIENCE_MILLIS = 20_000;
    private static final int LARGEST_DESCRIPTION = 16_384;

    /** A failure that remembers which computer it was with, since GitHub hands its visitors on to another one. */
    static final class SiteException extends IOException
    {
        final String host;

        SiteException(HttpURLConnection connection, String message, Throwable cause)
        {
            super(message, cause);
            host = connection.getURL().getHost();
        }
    }

    private final URI releases;

    /** @param releases The address of the releases page, with no slash at the end */
    UpdateSite(URI releases) { this.releases = releases; }

    /**
     * Finds the newest release
     * @throws IOException When it cannot be reached, or its description cannot be understood
     */
    Release newest() throws IOException
    {
        HttpURLConnection connection = open("/latest/download/" + DESCRIPTION);
        try(InputStream body = connection.getInputStream())
        {
            Properties description = new Properties();
            description.load(new InputStreamReader(new ByteArrayInputStream(body.readNBytes(LARGEST_DESCRIPTION)),
                StandardCharsets.UTF_8));
            return Release.read(description);
        }
        catch(IllegalArgumentException problem)
        {
            // A network that wants a sign-in answers with a page of its own, which its type gives away.
            throw new SiteException(connection, "The release has a faulty description", new IOException(
                "Not a description of a release, but " + connection.getContentType(), problem));
        }
        catch(IOException problem) { throw new SiteException(connection, "The answer was cut off", problem); }
        finally { connection.disconnect(); }
    }

    /**
     * Downloads a release's installer and makes sure that it arrived complete and undamaged
     * @param folder Where to put it
     * @param progress Told how much has arrived, from 0 to 1
     * @param cancelled Whether the download is no longer wanted
     * @return The installer
     * @throws IOException When it could not be downloaded, or is not exactly what was published
     * @throws CancellationException When it was cancelled
     */
    Path download(Release release, Path folder, DoubleConsumer progress, BooleanSupplier cancelled) throws IOException
    {
        Path installer = folder.resolve(INSTALLER);
        MessageDigest fingerprint = sha256();
        // Asking for the exact version means a newer release cannot arrive in its place.
        HttpURLConnection connection = open("/download/v" + release.version() + "/" + INSTALLER);
        try(InputStream body = connection.getInputStream(); OutputStream file = Files.newOutputStream(installer))
        {
            byte[] buffer = new byte[65_536];
            long arrived = 0;
            for(int count; (count = body.read(buffer)) >= 0;)
            {
                if(cancelled.getAsBoolean()) throw new CancellationException();
                arrived += count;
                if(arrived > release.size()) throw new IOException("The installer is larger than expected");
                file.write(buffer, 0, count);
                fingerprint.update(buffer, 0, count);
                progress.accept((double)arrived / release.size());
            }
            if(arrived < release.size()) throw new IOException("The download ended early");
        }
        catch(IOException problem) { throw new SiteException(connection, "The download did not finish", problem); }
        finally { connection.disconnect(); }
        if(!HexFormat.of().formatHex(fingerprint.digest()).equals(release.sha256()))
            throw new IOException("The installer is not the one that was published");
        return installer;
    }

    private HttpURLConnection open(String path) throws IOException
    {
        HttpURLConnection connection = (HttpURLConnection)URI.create(releases + path).toURL().openConnection();
        connection.setConnectTimeout(PATIENCE_MILLIS);
        connection.setReadTimeout(PATIENCE_MILLIS);
        connection.setUseCaches(false);
        int answer;
        try { answer = connection.getResponseCode(); }
        catch(IOException problem) { throw new SiteException(connection, "The site cannot be reached", problem); }
        if(answer == HttpURLConnection.HTTP_OK) return connection;
        connection.disconnect();
        throw new SiteException(connection, "It answered " + answer, null);
    }

    private static MessageDigest sha256()
    {
        try { return MessageDigest.getInstance("SHA-256"); }
        catch(NoSuchAlgorithmException impossible) { throw new IllegalStateException(impossible); }
    }
}
