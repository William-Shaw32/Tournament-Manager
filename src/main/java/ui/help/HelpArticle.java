package ui.help;

import java.util.Arrays;
import java.util.function.BiConsumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javafx.beans.binding.Bindings;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;

/** A topic's page: its intro and sections as one scrolling article, set from the lightly marked-up help text. */
final class HelpArticle extends VBox
{
    private static final Pattern MARKER = Pattern.compile("\\[([^\\]]+)\\]\\(([^)#]+)#([^)]+)\\)|\\*\\*|\\*");

    /** Told which topic and section a clicked link names. */
    private final BiConsumer<HelpTopic, String> follow;

    HelpArticle(HelpTopic topic, BiConsumer<HelpTopic, String> follow)
    {
        super(34);
        this.follow = follow;
        getStyleClass().add("datapad-copy");
        getChildren().add(copy(topic.intro));
        for(HelpTopic.Section section : topic.sections)
            getChildren().add(section(section.heading(), section.text()));
    }

    /** Creates a text block that wraps inside the datapad display. */
    private static Label paragraph(String text)
    {
        Label label = new Label(text);
        label.setWrapText(true);
        return label;
    }

    /** Keeps a subheading close to its paragraphs within the scrolling article. */
    private VBox section(String heading, String text)
    {
        Label subheading = paragraph(heading);
        subheading.getStyleClass().add("datapad-subheading");
        VBox section = new VBox(5, subheading, copy(text));
        // Links find the section by its heading.
        section.setUserData(heading);
        return section;
    }

    /**
     * Builds article text. A blank line starts a paragraph, text between double asterisks is bold, text
     * between single asterisks is a maths variable, and a paragraph written as {@code $T = pg / 2$} is a
     * displayed formula with a stacked fraction. A link is written as {@code [text](Topic#Section heading)}.
     */
    private VBox copy(String text)
    {
        VBox paragraphs = new VBox(10);
        for(String paragraph : text.split("\n\n"))
        {
            if(paragraph.startsWith("$") && paragraph.endsWith("$"))
            {
                paragraphs.getChildren().add(formula(paragraph.substring(1, paragraph.length() - 1)));
                continue;
            }
            if(!paragraph.contains("\n"))
            {
                paragraphs.getChildren().add(textFlow(paragraph));
                continue;
            }
            // A paragraph of several lines holds a list, each line starting with a dash becoming a bullet.
            VBox lines = new VBox(4);
            for(String line : paragraph.split("\n"))
                lines.getChildren().add(line.startsWith("- ") ? bullet(line.substring(2)) : textFlow(line));
            paragraphs.getChildren().add(lines);
        }
        return paragraphs;
    }

    /**
     * Sets one stretch of article text, bolding text between double asterisks, italicising variables,
     * and turning links into text that turns to the section they name
     */
    private TextFlow textFlow(String text)
    {
        TextFlow flow = new TextFlow();
        flow.getStyleClass().add("datapad-paragraph");
        boolean bold = false;
        boolean variable = false;
        Matcher marker = MARKER.matcher(text);
        int start = 0;
        while(true)
        {
            boolean found = marker.find();
            int end = found ? marker.start() : text.length();
            if(end > start)
                flow.getChildren().add(run(text.substring(start, end), bold, variable));
            if(!found) break;
            if(marker.group(1) != null)
                flow.getChildren().add(link(marker.group(1), marker.group(2), marker.group(3), bold, variable));
            else if(marker.group().length() == 2) bold = !bold;
            else variable = !variable;
            start = marker.end();
        }
        return flow;
    }

    /** Text that turns the datapad to another section when clicked. */
    private Text link(String text, String topicTitle, String heading, boolean bold, boolean variable)
    {
        HelpTopic topic = Arrays.stream(HelpTopic.values()).filter(candidate -> candidate.title.equals(topicTitle))
            .findFirst().orElseThrow(() -> new IllegalArgumentException("No info topic called " + topicTitle));
        Text link = run(text, bold, variable);
        link.getStyleClass().add("datapad-link");
        link.setOnMouseClicked(event -> follow.accept(topic, heading));
        return link;
    }

    /** One item of a list, its text wrapping beside a small glowing marker. */
    private HBox bullet(String text)
    {
        Region marker = new Region();
        marker.getStyleClass().add("datapad-bullet");
        marker.setMinSize(7, 7);
        marker.setPrefSize(7, 7);
        marker.setMaxSize(7, 7);
        // Centres the marker on the first line of text.
        HBox.setMargin(marker, new Insets(10, 0, 0, 0));
        TextFlow flow = textFlow(text);
        flow.setMinWidth(0);
        HBox.setHgrow(flow, Priority.ALWAYS);
        HBox item = new HBox(11, marker, flow);
        item.getStyleClass().add("datapad-list-item");
        return item;
    }

    /** One stretch of article text in its bold or variable style. */
    private static Text run(String text, boolean bold, boolean variable)
    {
        Text run = new Text(text);
        run.getStyleClass().add("datapad-text");
        if(bold) run.getStyleClass().add("datapad-strong");
        if(variable) run.getStyleClass().add("datapad-variable");
        return run;
    }

    /**
     * Sets a formula such as {@code T = pg / 2} the way a textbook would, with italic variables and the
     * fraction stacked over a bar, centred on its own line
     */
    private static HBox formula(String source)
    {
        String[] sides = source.split("=", 2);
        String[] fraction = sides[1].split("/", 2);
        Text numerator = mathText(fraction[0].trim(), true);
        Text denominator = mathText(fraction[1].trim(), false);
        Region bar = new Region();
        bar.getStyleClass().add("datapad-fraction-bar");
        VBox stacked = new VBox(3, numerator, bar, denominator);
        stacked.setAlignment(Pos.CENTER);
        stacked.setFillWidth(false);
        // The bar reaches a little past the wider of the two parts.
        bar.prefWidthProperty().bind(Bindings.createDoubleBinding(() -> Math.max(numerator.getLayoutBounds().getWidth(),
            denominator.getLayoutBounds().getWidth()) + 8, numerator.layoutBoundsProperty(), denominator.layoutBoundsProperty()));
        bar.setMinHeight(2);
        bar.setPrefHeight(2);
        bar.setMaxHeight(2);
        HBox line = new HBox(10, mathText(sides[0].trim(), true), mathText("=", false), stacked);
        line.setAlignment(Pos.CENTER);
        line.getStyleClass().add("datapad-formula");
        return line;
    }

    /** Formula text, italic for variables and upright for numbers and signs. */
    private static Text mathText(String text, boolean variable)
    {
        Text math = new Text(text);
        math.getStyleClass().add(variable ? "datapad-math-variable" : "datapad-math");
        return math;
    }
}
