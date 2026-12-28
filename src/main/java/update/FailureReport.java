package update;

import java.io.IOException;
import java.net.ConnectException;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.NoRouteToHostException;
import java.net.Socket;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.security.GeneralSecurityException;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.List;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLException;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;

/** Puts a failed connection into words for the log, with enough detail to tell what got in the way. */
final class FailureReport
{
    private static final int HTTPS = 443;
    private static final int PATIENCE_MILLIS = 10_000;

    private FailureReport() {}

    /** What went wrong, in plain words and then in Java's. The same problem always gives the same words. */
    static String reason(Exception problem)
    {
        StringBuilder reason = new StringBuilder(plainly(problem));
        if(problem instanceof UpdateSite.SiteException site) reason.append(" at ").append(site.host);
        String separator = " [";
        for(Throwable cause = problem; cause != null; cause = cause.getCause())
        {
            reason.append(separator);
            // The app's own failure says how far it got, and what follows says why.
            if(!(cause instanceof UpdateSite.SiteException)) reason.append(cause.getClass().getSimpleName()).append(": ");
            reason.append(cause.getMessage());
            separator = ", caused by ";
        }
        return reason.append(']').toString();
    }

    private static String plainly(Exception problem)
    {
        for(Throwable cause = problem; cause != null; cause = cause.getCause())
        {
            if(cause instanceof UnknownHostException) return "no internet, or the address could not be looked up,";
            if(cause instanceof SocketTimeoutException) return "no answer in time";
            if(cause instanceof SSLException) return "no secure connection";
            if(cause instanceof ConnectException || cause instanceof NoRouteToHostException) return "could not connect";
            if(cause instanceof SocketException) return "the connection was blocked or cut off";
        }
        return "no usable answer";
    }

    /** What else is known about the computer's connection at the moment of a failure. This can take a few seconds. */
    static String surroundings(Exception problem)
    {
        String networks = "Connected networks: " + networks() + ".";
        if(!(problem instanceof UpdateSite.SiteException site) || !isAboutTrust(problem)) return networks;
        return "Certificate from: " + certificateIssuer(site.host) + ". " + networks;
    }

    private static boolean isAboutTrust(Throwable problem)
    {
        for(Throwable cause = problem; cause != null; cause = cause.getCause())
            if(cause instanceof SSLException) return true;
        return false;
    }

    /** The adapters that have an address of their own, by name only. */
    private static String networks()
    {
        List<String> names = new ArrayList<>();
        try
        {
            for(NetworkInterface network : NetworkInterface.networkInterfaces().toList())
                if(network.isUp() && !network.isLoopback()
                    && network.inetAddresses().anyMatch(address -> !address.isLinkLocalAddress()))
                    names.add(network.getDisplayName());
        }
        catch(SocketException unknown) { return "unknown"; }
        return names.isEmpty() ? "none" : String.join(", ", names);
    }

    /**
     * Finds out who vouches for a site that was not trusted. A security program that steps in between puts its own
     * name there. This only looks: it trusts nobody, so the connection always ends before anything is exchanged.
     */
    private static String certificateIssuer(String host)
    {
        String[] issuer = {"unknown"};
        X509TrustManager onlyLooking = new X509TrustManager()
        {
            @Override public void checkServerTrusted(X509Certificate[] chain, String type) throws CertificateException
            {
                issuer[0] = chain[0].getIssuerX500Principal().getName();
                throw new CertificateException("Only looking");
            }

            @Override public void checkClientTrusted(X509Certificate[] chain, String type) throws CertificateException
            {
                throw new CertificateException("Only looking");
            }

            @Override public X509Certificate[] getAcceptedIssuers() { return new X509Certificate[0]; }
        };
        try(Socket plain = new Socket())
        {
            SSLContext context = SSLContext.getInstance("TLS");
            context.init(null, new TrustManager[] {onlyLooking}, null);
            plain.connect(new InetSocketAddress(host, HTTPS), PATIENCE_MILLIS);
            plain.setSoTimeout(PATIENCE_MILLIS);
            try(SSLSocket secure = (SSLSocket)context.getSocketFactory().createSocket(plain, host, HTTPS, true))
            {
                secure.startHandshake();
            }
        }
        catch(IOException | GeneralSecurityException expected) { /* Always ends here, usually with the name. */ }
        return issuer[0];
    }
}
