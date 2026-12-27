package ui.style;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.Test;

/** Checks that everything the stylesheets point to exists. JavaFX only logs a warning when something is missing. */
public class StylesheetTest
{
    private static final Path STYLES = Path.of("src/main/resources/css");
    private static final Pattern IMPORT = Pattern.compile("@import \"([^\"]+)\"");
    private static final Pattern URL = Pattern.compile("url\\(\"([^\"]+)\"\\)");

    @Test public void everyImportAndImageExists() throws IOException
    {
        List<Path> sheets;
        try(Stream<Path> files = Files.list(STYLES))
        {
            sheets = files.filter(file -> file.toString().endsWith(".css")).toList();
        }
        assertFalse(sheets.isEmpty());
        for(Path sheet : sheets) check(sheet);
    }

    private static void check(Path sheet) throws IOException
    {
        String styles = Files.readString(sheet);
        checkImages(sheet, sheet, styles);
        Matcher imports = IMPORT.matcher(styles);
        while(imports.find())
        {
            Path imported = sheet.resolveSibling(imports.group(1));
            assertTrue(sheet + " imports " + imported, Files.exists(imported));
            // JavaFX finds an imported sheet's images from the sheet that imports it.
            checkImages(sheet, imported, Files.readString(imported));
        }
    }

    private static void checkImages(Path from, Path sheet, String styles)
    {
        Matcher images = URL.matcher(styles);
        while(images.find())
            assertTrue(sheet + " shows " + images.group(1), Files.exists(from.resolveSibling(images.group(1))));
    }
}
