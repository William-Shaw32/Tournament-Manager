package update;

import java.util.Comparator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A version of the app, such as 1.4.0
 * @param major Raised for a big change
 * @param minor Raised for new features
 * @param patch Raised for small fixes
 */
public record Version(int major, int minor, int patch) implements Comparable<Version>
{
    private static final Pattern FORMAT = Pattern.compile("(\\d{1,6})\\.(\\d{1,6})\\.(\\d{1,6})");
    private static final Comparator<Version> ORDER = Comparator.comparingInt(Version::major)
        .thenComparingInt(Version::minor).thenComparingInt(Version::patch);

    /**
     * Reads a version
     * @throws IllegalArgumentException When the text is not three numbers separated by dots
     */
    public static Version parse(String text)
    {
        Matcher numbers = FORMAT.matcher(text == null ? "" : text.strip());
        if(!numbers.matches()) throw new IllegalArgumentException("Not a version: " + text);
        return new Version(Integer.parseInt(numbers.group(1)), Integer.parseInt(numbers.group(2)),
            Integer.parseInt(numbers.group(3)));
    }

    /** Orders versions by age, so 1.10.0 comes after 1.9.0. */
    @Override public int compareTo(Version other) { return ORDER.compare(this, other); }

    public boolean isNewerThan(Version other) { return compareTo(other) > 0; }

    @Override public String toString() { return major + "." + minor + "." + patch; }
}
