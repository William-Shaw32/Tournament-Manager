package controllers;

import javafx.animation.Animation;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.geometry.Rectangle2D;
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
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.stage.WindowEvent;
import javafx.util.Duration;

/** A help viewer with a topic index and a physical Home button beside the screen. */
final class HelpDatapad extends StackPane
{
    /** Help pages and the musicians paired with their external shortcuts. */
    enum Topic
    {
        ROUND_ROBIN("Round Robin", MusicianSprite.SAX, true,
            "Lorem ipsum dolor sit amet, consectetur adipiscing elit. Integer tincidunt felis a risus "
            + "rhoncus, at commodo erat fermentum. Curabitur blandit sem non augue malesuada."),
        PLAYOFFS("Playoffs", MusicianSprite.KEYTAR, true,
            "Vestibulum ante ipsum primis in faucibus orci luctus et ultrices posuere cubilia "
            + "curae. Quisque suscipit nibh sed elit hendrerit, ac cursus lacus fermentum."),
        ROSTER_CHANGES("Roster Changes", MusicianSprite.SINGER, false,
            "Donec vitae neque posuere, porttitor lacus nec, dictum enim. Cras interdum "
            + "posuere felis quis feugiat. Aliquam erat volutpat.");

        private final String title;
        private final MusicianSprite guide;
        private final boolean mirrorGuide;
        private final String draftIntro;

        Topic(String title, MusicianSprite guide, boolean mirrorGuide, String draftIntro)
        {
            this.title = title;
            this.guide = guide;
            this.mirrorGuide = mirrorGuide;
            this.draftIntro = draftIntro;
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
    private final Label intro = paragraph("");
    private final VBox standingsSection = section("Standings and Ratio",
        "Morbi elementum augue vitae purus ullamcorper, ac mattis nisi congue. Pellentesque "
        + "lacinia nibh non nulla egestas, vitae blandit magna ornare.");
    private final VBox article = new VBox(20, intro,
        section("Praesent vitae metus",
            "Praesent vitae metus sed arcu lacinia placerat. Sed a risus at libero condimentum ultricies. "
            + "Maecenas nec velit eu urna volutpat pretium sit amet vitae est."),
        section("Lorem nec pulvinar",
            "Nam suscipit, lorem nec pulvinar porta, turpis ante tempus turpis, et vehicula lorem est "
            + "at magna. Suspendisse potenti. Aenean ut lacus id nunc dignissim faucibus."),
        section("Nulla facilisi",
            "Fusce vitae consectetur enim, at commodo libero. Nulla facilisi. In vel odio mauris. "
            + "Vivamus nec massa sit amet libero laoreet ultricies."),
        standingsSection);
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

        article.getStyleClass().add("datapad-copy");
        standingsSection.managedProperty().bind(standingsSection.visibleProperty());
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
        beam.setOpacity(0);
    }

    /** Displays the index or a draft article from the top of the scrolling area. */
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
            intro.setText(topic.draftIntro);
            standingsSection.setVisible(topic == Topic.ROUND_ROBIN);
            scroll.setFitToHeight(false);
            scroll.setContent(article);
            scroll.requestFocus();
        }
        scroll.setVvalue(0);
    }

    /** Eases discrete wheel ticks while letting touch and precision input use the native scroll behaviour. */
    private void scrollWheel(ScrollEvent event)
    {
        if(scroll.getContent() != article || event.isDirect() || event.isInertia() ||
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

    /** Keeps a subheading close to its paragraph within the scrolling article. */
    private static VBox section(String heading, String text)
    {
        Label subheading = paragraph(heading);
        subheading.getStyleClass().add("datapad-subheading");
        return new VBox(5, subheading, paragraph(text));
    }
}
