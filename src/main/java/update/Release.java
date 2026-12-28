package update;

import java.util.Properties;

/**
 * A published version of the app, as described by the small file that is published with it
 * @param size The size of its installer in bytes
 * @param sha256 The fingerprint of its installer, which changes if even one byte is different
 */
public record Release(Version version, long size, String sha256)
{
    /** Far more than the installer needs, so a mistake in the file cannot fill the disk. */
    private static final long LARGEST = 1_000_000_000L;

    public Release
    {
        if(size <= 0 || size > LARGEST) throw new IllegalArgumentException("Not an installer's size: " + size);
        if(sha256 == null || !sha256.matches("[0-9a-f]{64}"))
            throw new IllegalArgumentException("Not a fingerprint: " + sha256);
    }

    /**
     * Reads the description of a release
     * @throws IllegalArgumentException When anything is missing or makes no sense
     */
    static Release read(Properties description)
    {
        String fingerprint = description.getProperty("sha256", "").strip().toLowerCase();
        return new Release(Version.parse(description.getProperty("version")),
            Long.parseLong(description.getProperty("size", "").strip()), fingerprint);
    }
}
