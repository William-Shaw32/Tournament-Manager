package update;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * What a copy of the app did about updates, one line at a time, for finding out why someone was not offered one.
 * It stays on their computer, and never mentions players or tournaments.
 */
final class UpdateLog
{
    /** Where installed copies keep theirs, inside the folder Windows gives programs for their own files. */
    static final String PLACE = "Tournament Master 2/updates.log";
    /** Several months of opening the app every day. The older half is dropped when it is reached. */
    static final int LARGEST = 200_000;
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final Path file;
    private final Version version;

    /**
     * @param file Where to write, or null to write nothing
     * @param version The version that is running, which starts every line
     */
    UpdateLog(Path file, Version version)
    {
        this.file = file;
        this.version = version;
    }

    /** Adds a line. A log that cannot be written is left alone, since the app works just as well without it. */
    synchronized void add(String event)
    {
        if(file == null) return;
        String line = LocalDateTime.now().format(TIME) + "  " + version + "  " + event.replaceAll("\\s*\\R\\s*", " ")
            + System.lineSeparator();
        try
        {
            Files.createDirectories(file.getParent());
            if(Files.exists(file) && Files.size(file) > LARGEST) dropOlderHalf();
            Files.writeString(file, line, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        }
        catch(IOException unwritable) { /* There is nowhere to say so. */ }
    }

    private void dropOlderHalf() throws IOException
    {
        // Read as plain bytes, so that a damaged log can still be shortened.
        String all = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
        Files.writeString(file, all.substring(all.indexOf('\n', all.length() / 2) + 1));
    }
}
