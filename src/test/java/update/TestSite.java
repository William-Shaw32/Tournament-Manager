package update;

import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;
import java.util.List;
import java.util.Random;
import java.util.concurrent.CopyOnWriteArrayList;

/** Stands in for the releases page on GitHub, on this computer only. It can also misbehave the way a network does. */
public final class TestSite implements AutoCloseable
{
    private final ServerSocket socket = new ServerSocket(0, 20, InetAddress.getByName("127.0.0.1"));
    private final byte[] installer = new byte[400_000];
    /** Every address that was asked for. */
    public final List<String> requests = new CopyOnWriteArrayList<>();
    /** The description of the newest release, or null to answer that there is none. */
    public volatile String description;
    /** How long each tenth of the installer takes to send. */
    public volatile int millisPerTenth;
    /** How many tenths of the installer are sent before the connection drops. */
    public volatile int tenthsSent = 10;
    public volatile boolean damaged;

    public TestSite(String version) throws Exception
    {
        new Random(7).nextBytes(installer);
        description = "version=" + version + "\nsize=" + installer.length + "\nsha256="
            + HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(installer)) + "\n";
        Thread.ofPlatform().daemon().start(() -> {
            while(!socket.isClosed())
            {
                try
                {
                    Socket visitor = socket.accept();
                    Thread.ofPlatform().daemon().start(() -> answer(visitor));
                }
                catch(IOException closed) { return; }
            }
        });
    }

    public URI address() { return URI.create("http://127.0.0.1:" + socket.getLocalPort() + "/releases"); }

    /** An updater for version 1.0.0 that visits this site, keeps a log, and barely waits before trying again. */
    public Updater impatientUpdater(Path log)
    {
        Version version = Version.parse("1.0.0");
        return new Updater(address(), version, installer -> {}, new UpdateLog(log, version),
            Duration.ofMillis(20), Duration.ofMillis(40));
    }

    public byte[] installer() { return installer.clone(); }

    private void answer(Socket visitor)
    {
        try(visitor)
        {
            StringBuilder request = new StringBuilder();
            while(request.indexOf("\r\n\r\n") < 0)
            {
                int next = visitor.getInputStream().read();
                if(next < 0) return;
                request.append((char)next);
            }
            String path = request.toString().split(" ")[1];
            requests.add(path);
            OutputStream out = visitor.getOutputStream();
            String offered = description;
            if(path.equals("/releases/latest/download/update.properties") && offered != null)
            {
                byte[] body = offered.getBytes(StandardCharsets.UTF_8);
                begin(out, "200 OK", body.length);
                out.write(body);
            }
            else if(path.matches("/releases/download/v[\\d.]+/TournamentMasterSetup\\.exe")) sendInstaller(out);
            else begin(out, "404 Not Found", 0);
            out.flush();
        }
        catch(IOException visitorLeft) { /* A cancelled download closes its end. */ }
    }

    private static void begin(OutputStream out, String status, int length) throws IOException
    {
        out.write(("HTTP/1.1 " + status + "\r\nContent-Length: " + length + "\r\nConnection: close\r\n\r\n")
            .getBytes(StandardCharsets.US_ASCII));
    }

    private void sendInstaller(OutputStream out) throws IOException
    {
        begin(out, "200 OK", installer.length);
        byte[] sent = installer.clone();
        if(damaged) sent[sent.length / 2]++;
        int tenth = sent.length / 10;
        for(int part = 0; part < tenthsSent; part++)
        {
            out.write(sent, part * tenth, tenth);
            out.flush();
            try { Thread.sleep(millisPerTenth); }
            catch(InterruptedException stopped) { return; }
        }
    }

    @Override public void close()
    {
        try { socket.close(); }
        catch(IOException problem) { throw new UncheckedIOException(problem); }
    }
}
