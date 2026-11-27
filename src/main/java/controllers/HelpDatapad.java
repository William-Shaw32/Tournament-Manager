package controllers;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.regex.Matcher;
import javafx.animation.Animation;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.beans.binding.Bindings;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.geometry.Rectangle2D;
import javafx.scene.CacheHint;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tooltip;
import javafx.scene.image.ImageView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.stage.WindowEvent;
import javafx.util.Duration;
import utilities.ButtonSounds;

/** A help viewer with a topic index and a physical Home button beside the screen. */
final class HelpDatapad extends StackPane
{
    /**
     * A subheading and the text beneath it on a topic's page. A blank line starts a new paragraph,
     * and text between double asterisks is bold.
     */
    private record Section(String heading, String text) { }

    // Placeholder sections for the pages still being written
    private static final List<Section> DRAFT_SECTIONS = List.of(
        new Section("Praesent vitae metus",
            "Praesent vitae metus sed arcu lacinia placerat. Sed a risus at libero condimentum ultricies. "
            + "Maecenas nec velit eu urna volutpat pretium sit amet vitae est."),
        new Section("Lorem nec pulvinar",
            "Nam suscipit, lorem nec pulvinar porta, turpis ante tempus turpis, et vehicula lorem est "
            + "at magna. Suspendisse potenti. Aenean ut lacus id nunc dignissim faucibus."),
        new Section("Nulla facilisi",
            "Fusce vitae consectetur enim, at commodo libero. Nulla facilisi. In vel odio mauris. "
            + "Vivamus nec massa sit amet libero laoreet ultricies."));

    /** Help pages and the musicians paired with their external shortcuts. */
    enum Topic
    {
        ROUND_ROBIN("Round Robin", MusicianSprite.SAX, true,
            "Round robin play pairs players into games and builds the standings as results come in. "
            + "**Every player plays the same number of games.** It can run on its own as a full tournament, "
            + "or decide who qualifies for the playoffs. Setting Games Each to 0 skips round robin play and goes "
            + "straight to the playoffs.",
            List.of(new Section("Games Each",
                "Games Each sets how many games every player plays in round robin play. The schedule only "
                + "repeats a matchup once every pair of players has met. **When Games Each is set to one fewer "
                + "than the number of players, the schedule creates a full round robin where everyone plays "
                + "everyone exactly once.** This is the default. Set it lower and some players won't meet. Set it higher and some "
                + "matchups repeat. For example, in a tournament with 5 players, setting Games Each to 4 would "
                + "create a full round robin where everyone plays everyone."),
                new Section("Round Robin Rounds",
                    "**A round is a stretch of play in which no matchup repeats.** It can be anything from a single "
                    + "game up until a full round robin where everyone plays everyone exactly once. The schedule "
                    + "spills over into a new round at the point where matchups would have to repeat for everyone "
                    + "to reach the required number of games each. With a few players, that happens after only a "
                    + "handful of games. With many players, a round can grow very large without ever spilling over."
                    + "\n\n**Round robin rounds have no fixed length. Their length depends on the number of players "
                    + "in the tournament.**"
                    + "\n\nUnplayed games can be reordered within their round by dragging them in the schedule. "
                    + "Games can't be created by hand, but regenerating the schedule before the tournament starts "
                    + "gives a different set of matchups."),
                new Section("The Parity Rule",
                    "**If the number of players in the tournament is odd, then the number of games each needs to "
                    + "be even.** In other words, the number of players and the number of games each cannot both "
                    + "be odd. This is a fundamental mathematical rule that is required for everyone to play the "
                    + "same number of games. Every game takes up two players' spots, so the total number of spots "
                    + "has to be even."
                    + "\n\nThe total number of games can be calculated from the following formula, where *p* is "
                    + "the number of players, *g* is the number of games each, and *T* is the total number of "
                    + "round robin games:"
                    + "\n\n$T = pg / 2$"
                    + "\n\nIf *p* and *g* are both odd, then *pg* is odd and *T* is not a whole number, so no "
                    + "schedule exists. For example, with 5 players and 3 games each, the total comes out to 7.5 games, "
                    + "and half a game can't be played."),
                new Section("Standings and Ratio",
                    "**Standings in round robin play are decided first by number of wins.** There are no ties, so "
                    + "every game has a winner. Players with the same number of wins are ranked by their ratio, "
                    + "which is the total points they've scored divided by the total points scored against them "
                    + "across all games."
                    + "\n\n**A higher ratio doesn't guarantee a higher standing. It only breaks ties between "
                    + "players with the same number of wins.**"))),
        PLAYOFFS("Playoffs", MusicianSprite.KEYTAR, true,
            "Playoffs mode is a single elimination bracket that decides a champion. The top players in the round "
            + "robin standings advance into it, and **a single loss knocks a player out.** Winners move on round "
            + "by round until the last two players meet in the final. Setting Playoff Spots to 0 skips playoffs "
            + "mode, so the round robin standings decide the final placings.",
            List.of(new Section("Playoff Spots",
                "Playoff Spots sets how many players advance from the round robin standings into the bracket. The "
                + "top players fill the spots, so with 4 spots, the top 4 players advance and everyone else is "
                + "eliminated. **It can be set anywhere from 2 up to the number of players in the tournament**, or "
                + "to 0 for no playoffs. A bracket needs at least two players, so it skips 1. Setting it to the "
                + "number of players sends everyone into playoffs mode."
                + "\n\nPlayoff Spots and the 3rd Place Game can still be changed during round robin play by pressing "
                + "Modify, changing the settings, then pressing Confirm. Once playoffs start, they're locked."),
                new Section("Seeding",
                    "When round robin play ends, each player in a playoff spot is given a seed from their place in the "
                    + "standings, so the top player is seed 1. **The bracket pairs high seeds against low seeds**, with "
                    + "seed 1 matched against the lowest seed, seed 2 against the second lowest, and so on. Top seeds "
                    + "are kept apart, so seeds 1 and 2 can only meet in the final."
                    + "\n\nWith Games Each set to 0, there are no standings to seed from. When the tournament starts, "
                    + "you're asked whether to shuffle the seeds randomly or keep the players in their current "
                    + "order."),
                new Section("Byes",
                    "A bracket is only complete when the number of Playoff Spots is a power of 2, such as 2, 4, 8, 16, "
                    + "etc. For any other number, the bracket is built partially for the next power of 2 up, and the "
                    + "extra spots are left empty. **Top seeds matched against an empty spot get a bye, moving straight "
                    + "into the next round without playing.** The resulting bracket looks the same as if the lowest "
                    + "seeds had forfeited their first-round games. For example, with 6 Playoff Spots, a bracket for 8 "
                    + "is built partially, so seeds 1 and 2 get byes while seeds 3 to 6 play the first round."),
                new Section("3rd Place Game",
                    "The 3rd Place Game is an extra match between the two players knocked out in the semifinals, played "
                    + "in the final round alongside the championship. **The option appears once there are at least 4 "
                    + "Playoff Spots.** Without it, no one is awarded third place in tournaments with 4 or more Playoff "
                    + "Spots."),
                new Section("Playoff Rounds",
                    "**A playoff round corresponds to one column of the playoff bracket.** Playoff rounds share some "
                    + "basic properties with round robin rounds, such as no repeated matchups within a round and the "
                    + "ability to reorder unplayed games by dragging them in the schedule. Each player still in the "
                    + "bracket plays at most once per round, and the winners move on to the next column. Unlike a "
                    + "round robin round, a playoff round's length is fixed by the bracket: each round has half as many "
                    + "games as the one before, down to the final."))),
        ROSTER_CHANGES("Roster Changes", MusicianSprite.SINGER, false,
            "Donec vitae neque posuere, porttitor lacus nec, dictum enim. Cras interdum "
            + "posuere felis quis feugiat. Aliquam erat volutpat.", DRAFT_SECTIONS);

        private final String title;
        private final MusicianSprite guide;
        private final boolean mirrorGuide;
        private final String intro;
        private final List<Section> sections;

        Topic(String title, MusicianSprite guide, boolean mirrorGuide, String intro, List<Section> sections)
        {
            this.title = title;
            this.guide = guide;
            this.mirrorGuide = mirrorGuide;
            this.intro = intro;
            this.sections = sections;
        }
    }

    private final Stage window;
    private final Label title = new Label();
    private final ScrollPane scroll = new ScrollPane();
    private final VBox page = new VBox(11);
    private final ImageView guide = new ImageView(MusicianSprite.portraits());
    private final Region beam = new Region();
    private final Timeline pageTurn;
    private final Timeline wheelScroll = new Timeline();
    private double wheelTarget;
    // Each topic's article is built once and kept, so a page turn only swaps it in.
    private final Map<Topic, VBox> articles = new EnumMap<>(Topic.class);
    private VBox article;
    private final StackPane topicIndex = createTopicIndex();
    // A page with no selected topic displays the index.
    private Topic visibleTopic;
    private Topic nextTopic;

    /** Builds the case and screen, with room for the musician beside the reading area. */
    private HelpDatapad(Window owner)
    {
        getStyleClass().add("datapad-window");
        getStylesheets().add(getClass().getResource("/css/datapad.css").toExternalForm());

        title.getStyleClass().add("datapad-title");
        Region divider = new Region();
        divider.getStyleClass().add("datapad-divider");

        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.getStyleClass().add("datapad-scroll");
        scroll.addEventFilter(ScrollEvent.SCROLL, this::scrollWheel);
        scroll.addEventFilter(MouseEvent.MOUSE_PRESSED, event -> wheelScroll.stop());
        scroll.addEventFilter(KeyEvent.KEY_PRESSED, event -> wheelScroll.stop());
        scroll.widthProperty().addListener(ignored -> wheelScroll.stop());
        scroll.heightProperty().addListener(ignored -> wheelScroll.stop());
        VBox.setVgrow(scroll, Priority.ALWAYS);

        page.getChildren().addAll(title, divider, scroll);
        beam.getStyleClass().add("datapad-page-beam");
        beam.setMouseTransparent(true);
        beam.setOpacity(0);
        // The beam only stretches, so its glow is drawn once and reused.
        beam.setCache(true);
        beam.setCacheHint(CacheHint.SCALE);
        StackPane display = new StackPane(page, beam);
        display.getStyleClass().add("datapad-screen");
        StackPane screen = new StackPane(finishLayer("datapad-glass"), display);
        HBox.setHgrow(screen, Priority.ALWAYS);
        pageTurn = createPageTurn();

        VBox grip = new VBox(5);
        grip.setAlignment(Pos.TOP_CENTER);
        grip.getStyleClass().add("datapad-grip");
        Region powerLight = new Region();
        powerLight.getStyleClass().add("datapad-power-light");
        VBox.setMargin(powerLight, new Insets(0, 0, 9, 0));
        Button home = new Button("⌂");
        home.setAccessibleText("Home, all info topics");
        home.setTooltip(new Tooltip("All info topics"));
        home.getStyleClass().add("datapad-home");
        home.setOnAction(event -> navigate(null));
        VBox.setMargin(home, new Insets(0, 0, 10, 0));
        grip.getChildren().addAll(powerLight, home);
        for(int slot = 0; slot < 3; slot++)
        {
            Region vent = new Region();
            vent.getStyleClass().add("datapad-vent");
            grip.getChildren().add(vent);
        }
        HBox interior = new HBox(9, screen, grip);
        interior.getStyleClass().add("datapad-interior");
        StackPane frame = new StackPane(finishLayer("datapad-frame"), interior);
        StackPane.setMargin(frame, new Insets(23, 51, 31, 24));

        guide.getStyleClass().add("datapad-musician");
        guide.setPreserveRatio(true);
        guide.setFitHeight(116);
        guide.setMouseTransparent(true);
        StackPane.setAlignment(guide, Pos.BOTTOM_RIGHT);
        StackPane.setMargin(guide, new Insets(0, 20, 16, 0));
        getChildren().addAll(frame, guide);

        window = new Stage();
        window.initOwner(owner);
        window.setTitle("Info");
        if(owner instanceof Stage stage) window.getIcons().addAll(stage.getIcons());
        double centreX = owner.getX() + owner.getWidth() / 2;
        double centreY = owner.getY() + owner.getHeight() / 2;
        var screens = Screen.getScreensForRectangle(centreX, centreY, 1, 1);
        Rectangle2D available = (screens.isEmpty() ? Screen.getPrimary() : screens.getFirst()).getVisualBounds();
        Scene scene = new Scene(this, Math.min(820, available.getWidth() * 0.9),
            Math.min(510, available.getHeight() * 0.9), Color.web("#0b101e"));
        scene.addEventHandler(KeyEvent.KEY_PRESSED, event -> {
            if(event.getCode() != KeyCode.ESCAPE) return;
            event.consume();
            close();
        });
        window.setScene(scene);
        window.setMinWidth(490);
        window.setMinHeight(298);
        window.addEventFilter(WindowEvent.WINDOW_CLOSE_REQUEST, event -> settlePageTurn());
        window.addEventHandler(WindowEvent.WINDOW_HIDDEN, event -> settlePageTurn());
        ViewerPortal.enableClosing(window);
    }

    /** Shares a datapad between the info buttons in the same owner window. */
    static void show(Window owner, Topic topic)
    {
        var datapad = (HelpDatapad)owner.getProperties().computeIfAbsent(HelpDatapad.class,
            key -> new HelpDatapad(owner));
        datapad.show(topic);
    }

    /** Closes any datapad open for this owner before help opens from another window. */
    static void close(Window owner)
    {
        if(owner.getProperties().get(HelpDatapad.class) instanceof HelpDatapad datapad) datapad.close();
    }

    /** Selects the guide at the external entry point, then opens the requested topic. */
    private void show(Topic topic)
    {
        guide.setViewport(topic.guide.viewport());
        guide.setScaleX(topic.mirrorGuide ? -1 : 1);
        if(window.isShowing()) navigate(topic);
        else showPage(topic);
        ViewerPortal.show(window);
        window.toFront();
        window.requestFocus();
    }

    /** Finishes any page movement before playing the viewer's exit. */
    private void close()
    {
        settlePageTurn();
        ViewerPortal.close(window, 1, window::hide);
    }

    /** Lays out two bubbles per row, centring a single bubble in the last row. */
    private StackPane createTopicIndex()
    {
        GridPane grid = new GridPane();
        grid.getStyleClass().add("datapad-topics");
        grid.setAlignment(Pos.CENTER);
        for(int column = 0; column < 4; column++)
        {
            ColumnConstraints size = new ColumnConstraints();
            size.setPercentWidth(25);
            grid.getColumnConstraints().add(size);
        }
        Topic[] topics = Topic.values();
        for(Topic topic : topics)
        {
            Button bubble = new Button(topic.title);
            bubble.getStyleClass().add("datapad-topic");
            bubble.setMaxWidth(Double.MAX_VALUE);
            bubble.setOnAction(event -> navigate(topic));
            int index = topic.ordinal();
            boolean lastUnpaired = index == topics.length - 1 && index % 2 == 0;
            grid.add(bubble, lastUnpaired ? 1 : 2 * (index % 2), index / 2, 2, 1);
        }
        return new StackPane(grid);
    }

    /** Keeps one transition running, using the latest destination if a request arrives mid-turn. */
    private void navigate(Topic topic)
    {
        nextTopic = topic;
        if(pageTurn.getStatus() == Animation.Status.RUNNING || visibleTopic == topic) return;
        wheelScroll.stop();
        page.setMouseTransparent(true);
        holdPageImage(true);
        // The datapad hums as the page folds into the beam and opens again.
        ButtonSounds.playDatapadPage(this);
        pageTurn.playFromStart();
    }

    /** Compresses the page into a beam and swaps the content while the page is hidden. */
    private Timeline createPageTurn()
    {
        Interpolator gather = Interpolator.EASE_IN;
        Interpolator open = Interpolator.EASE_OUT;
        Timeline turn = new Timeline(
            new KeyFrame(Duration.ZERO,
                new KeyValue(page.scaleXProperty(), 1), new KeyValue(page.scaleYProperty(), 1),
                new KeyValue(page.opacityProperty(), 1), new KeyValue(beam.opacityProperty(), 0),
                new KeyValue(beam.scaleXProperty(), 0.72)),
            new KeyFrame(Duration.millis(105),
                new KeyValue(page.opacityProperty(), 0.9), new KeyValue(beam.opacityProperty(), 0.14)),
            new KeyFrame(Duration.millis(166),
                new KeyValue(page.scaleXProperty(), 0.86, gather), new KeyValue(page.scaleYProperty(), 0.008, gather),
                new KeyValue(page.opacityProperty(), 0, gather), new KeyValue(beam.opacityProperty(), 1, gather),
                new KeyValue(beam.scaleXProperty(), 0.95, gather)),
            new KeyFrame(Duration.millis(177), event -> showPage(nextTopic)),
            new KeyFrame(Duration.millis(225),
                new KeyValue(page.scaleXProperty(), 0.86), new KeyValue(page.scaleYProperty(), 0.008),
                new KeyValue(page.opacityProperty(), 0), new KeyValue(beam.opacityProperty(), 0.88),
                new KeyValue(beam.scaleXProperty(), 1)),
            new KeyFrame(Duration.millis(295),
                new KeyValue(page.opacityProperty(), 0.95, open), new KeyValue(beam.opacityProperty(), 0, open)),
            new KeyFrame(Duration.millis(390),
                new KeyValue(page.scaleXProperty(), 1, open), new KeyValue(page.scaleYProperty(), 1, open),
                new KeyValue(page.opacityProperty(), 1)));
        turn.setOnFinished(event -> {
            page.setMouseTransparent(false);
            holdPageImage(false);
            navigate(nextTopic);
        });
        return turn;
    }

    /** Restores a complete page before the window portal captures the display for closing. */
    private void settlePageTurn()
    {
        wheelScroll.stop();
        if(pageTurn.getStatus() != Animation.Status.RUNNING) return;
        pageTurn.stop();
        showPage(nextTopic);
        page.setScaleX(1);
        page.setScaleY(1);
        page.setOpacity(1);
        page.setMouseTransparent(false);
        holdPageImage(false);
        beam.setOpacity(0);
    }

    /**
     * While the page squashes and opens, it is drawn from a held image rather than redrawing every line of
     * text at each new size, which kept the turn from running smoothly. The live page returns once it settles,
     * so the text stays crisp for reading.
     */
    private void holdPageImage(boolean hold)
    {
        page.setCache(hold);
        page.setCacheHint(hold ? CacheHint.SCALE : CacheHint.DEFAULT);
    }

    /** Displays the index or a topic's article from the top of the scrolling area. */
    private void showPage(Topic topic)
    {
        wheelScroll.stop();
        visibleTopic = topic;
        if(topic == null)
        {
            title.setText("Info Topics");
            scroll.setFitToHeight(true);
            scroll.setContent(topicIndex);
        }
        else
        {
            title.setText(topic.title);
            article = articles.computeIfAbsent(topic, HelpDatapad::createArticle);
            scroll.setFitToHeight(false);
            scroll.setContent(article);
            scroll.requestFocus();
        }
        scroll.setVvalue(0);
    }

    /** Eases discrete wheel ticks while letting touch and precision input use the native scroll behaviour. */
    private void scrollWheel(ScrollEvent event)
    {
        if(article == null || scroll.getContent() != article || event.isDirect() || event.isInertia() ||
            event.getTextDeltaYUnits() == ScrollEvent.VerticalTextScrollUnits.NONE || event.getDeltaY() == 0)
        {
            wheelScroll.stop();
            return;
        }
        double excess = article.getLayoutBounds().getHeight() - scroll.getViewportBounds().getHeight();
        if(excess <= 0) return;

        double current = scroll.getVvalue();
        double delta = -event.getDeltaY() / excess;
        double start = wheelScroll.getStatus() == Animation.Status.RUNNING && (wheelTarget - current) * delta > 0
            ? wheelTarget : current;
        wheelScroll.stop();
        wheelTarget = Math.clamp(start + delta, 0, 1);
        if(wheelTarget != current)
        {
            wheelScroll.getKeyFrames().setAll(new KeyFrame(Duration.ZERO, new KeyValue(scroll.vvalueProperty(), current)),
                new KeyFrame(Duration.millis(115), new KeyValue(scroll.vvalueProperty(), wheelTarget, Interpolator.EASE_OUT)));
            wheelScroll.playFromStart();
        }
        event.consume();
    }

    /** Builds a topic's intro and sections as one scrolling article. */
    private static VBox createArticle(Topic topic)
    {
        VBox built = new VBox(34, copy(topic.intro));
        built.getStyleClass().add("datapad-copy");
        for(Section section : topic.sections)
            built.getChildren().add(section(section.heading(), section.text()));
        return built;
    }

    /** Keeps the glass and case shadows on static layers while the article scrolls. */
    private static Region finishLayer(String styleClass)
    {
        Region layer = new Region();
        layer.getStyleClass().add(styleClass);
        layer.setMouseTransparent(true);
        layer.setCache(true);
        return layer;
    }

    /** Creates a text block that wraps inside the datapad display. */
    private static Label paragraph(String text)
    {
        Label label = new Label(text);
        label.setWrapText(true);
        return label;
    }

    /** Keeps a subheading close to its paragraphs within the scrolling article. */
    private static VBox section(String heading, String text)
    {
        Label subheading = paragraph(heading);
        subheading.getStyleClass().add("datapad-subheading");
        return new VBox(5, subheading, copy(text));
    }

    /**
     * Builds article text. A blank line starts a paragraph, text between double asterisks is bold, text
     * between single asterisks is a maths variable, and a paragraph written as {@code $T = pg / 2$} is a
     * displayed formula with a stacked fraction.
     */
    private static VBox copy(String text)
    {
        VBox paragraphs = new VBox(10);
        for(String paragraph : text.split("\n\n"))
        {
            if(paragraph.startsWith("$") && paragraph.endsWith("$"))
            {
                paragraphs.getChildren().add(formula(paragraph.substring(1, paragraph.length() - 1)));
                continue;
            }
            TextFlow flow = new TextFlow();
            flow.getStyleClass().add("datapad-paragraph");
            boolean bold = false;
            boolean variable = false;
            Matcher marker = MARKER.matcher(paragraph);
            int start = 0;
            while(true)
            {
                boolean found = marker.find();
                int end = found ? marker.start() : paragraph.length();
                if(end > start)
                    flow.getChildren().add(run(paragraph.substring(start, end), bold, variable));
                if(!found) break;
                if(marker.group().length() == 2) bold = !bold;
                else variable = !variable;
                start = marker.end();
            }
            paragraphs.getChildren().add(flow);
        }
        return paragraphs;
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

    private static final Pattern MARKER = Pattern.compile("\\*\\*|\\*");
}
