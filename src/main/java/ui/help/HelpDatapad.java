package ui.help;

import java.util.EnumMap;
import java.util.Map;
import javafx.animation.Animation;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.PauseTransition;
import javafx.animation.Timeline;
import javafx.application.Platform;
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
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.stage.WindowEvent;
import javafx.util.Duration;
import ui.motion.ViewerPortal;
import ui.sound.ButtonSounds;
import ui.style.CutsceneArtwork;
import ui.style.MusicianSprite;

/** A help viewer with a topic index and a physical Home button beside the screen. */
public final class HelpDatapad extends StackPane
{
    private final Stage window;
    private final Label title = new Label();
    private final ScrollPane scroll = new ScrollPane();
    private final VBox page = new VBox(11);
    private final ImageView guide = new ImageView(MusicianSprite.portraits());
    /** How far a guide flies to the right as it leaves or arrives with a page. */
    private static final double GUIDE_FLIGHT = 46;
    private final Region beam = new Region();
    private final Timeline pageTurn;
    private final Timeline wheelScroll = new Timeline();
    private double wheelTarget;
    // Each topic's article is built once and kept, so a page turn only swaps it in.
    private final Map<HelpTopic, VBox> articles = new EnumMap<>(HelpTopic.class);
    private VBox article;
    private final StackPane topicIndex = createTopicIndex();
    // A page with no selected topic displays the index.
    private HelpTopic visibleTopic;
    private HelpTopic nextTopic;
    // The section a followed link scrolls to once its page is showing
    private String pendingAnchor;
    // The section a linked page keeps at the top of the screen until the page has finished opening
    private String settlingAnchor;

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
        // Any scrolling of the reader's own lets go of a linked section being held in view.
        scroll.addEventFilter(ScrollEvent.SCROLL, event -> {
            settlingAnchor = null;
            scrollWheel(event);
        });
        scroll.addEventFilter(MouseEvent.MOUSE_PRESSED, event -> {
            settlingAnchor = null;
            wheelScroll.stop();
        });
        scroll.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            settlingAnchor = null;
            wheelScroll.stop();
        });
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
        // Drawn once and reused while it flies in and out with each page turn
        guide.setCache(true);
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
        scene.addPostLayoutPulseListener(this::holdAnchor);
    }

    /** Shares a datapad between the info buttons in the same owner window. */
    public static void show(Window owner, HelpTopic topic)
    {
        show(owner, topic, null);
    }

    /**
     * Opens a topic scrolled to one of its sections, for an info button about something a page explains further down
     * @param heading The section's heading, or null for the top of the page
     */
    public static void show(Window owner, HelpTopic topic, String heading)
    {
        if(owner.getProperties().get(HelpDatapad.class) instanceof HelpDatapad open && open.window.isShowing())
        {
            open.show(topic, heading);
            return;
        }
        ViewerPortal.openAfterClick(owner, () -> CutsceneArtwork.whenReady(
            () -> open(owner, topic, heading), MusicianSprite.portraits()));
    }

    /** Opens the datapad after its guide sprite has loaded for the first portal frame. */
    private static void open(Window owner, HelpTopic topic, String heading)
    {
        if(!owner.isShowing()) return;
        var datapad = (HelpDatapad)owner.getProperties().computeIfAbsent(HelpDatapad.class,
            key -> new HelpDatapad(owner));
        datapad.show(topic, heading);
    }

    /** Closes any datapad open for this owner before help opens from another window. */
    public static void close(Window owner)
    {
        if(owner.getProperties().get(HelpDatapad.class) instanceof HelpDatapad datapad) datapad.close();
    }

    /** Opens the requested topic, turning the page if the datapad is already showing. */
    private void show(HelpTopic topic, String heading)
    {
        if(window.isShowing())
        {
            if(heading == null) navigate(topic);
            else follow(topic, heading);
        }
        else
        {
            pendingAnchor = heading;
            showPage(topic);
            // The section stays in view while the window opens, then scrolling is the reader's again.
            if(heading != null)
            {
                PauseTransition release = new PauseTransition(Duration.millis(900));
                release.setOnFinished(event -> {
                    if(pageTurn.getStatus() != Animation.Status.RUNNING) settlingAnchor = null;
                });
                release.play();
            }
        }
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
        HelpTopic[] topics = HelpTopic.values();
        for(HelpTopic topic : topics)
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
    private void navigate(HelpTopic topic)
    {
        nextTopic = topic;
        // A link sets its section after asking for the page; any other way of turning starts at the top.
        pendingAnchor = null;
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
                new KeyValue(beam.scaleXProperty(), 0.72),
                new KeyValue(guide.translateXProperty(), 0), new KeyValue(guide.opacityProperty(), 1)),
            new KeyFrame(Duration.millis(105),
                new KeyValue(page.opacityProperty(), 0.9), new KeyValue(beam.opacityProperty(), 0.14)),
            new KeyFrame(Duration.millis(166),
                new KeyValue(page.scaleXProperty(), 0.86, gather), new KeyValue(page.scaleYProperty(), 0.008, gather),
                new KeyValue(page.opacityProperty(), 0, gather), new KeyValue(beam.opacityProperty(), 1, gather),
                new KeyValue(beam.scaleXProperty(), 0.95, gather),
                // The page's guide flies off to the right as the page folds away.
                new KeyValue(guide.translateXProperty(), GUIDE_FLIGHT, gather),
                new KeyValue(guide.opacityProperty(), 0, gather)),
            new KeyFrame(Duration.millis(177), event -> showPage(nextTopic)),
            new KeyFrame(Duration.millis(225),
                new KeyValue(page.scaleXProperty(), 0.86), new KeyValue(page.scaleYProperty(), 0.008),
                new KeyValue(page.opacityProperty(), 0), new KeyValue(beam.opacityProperty(), 0.88),
                new KeyValue(beam.scaleXProperty(), 1),
                new KeyValue(guide.translateXProperty(), GUIDE_FLIGHT), new KeyValue(guide.opacityProperty(), 0)),
            new KeyFrame(Duration.millis(295),
                new KeyValue(page.opacityProperty(), 0.95, open), new KeyValue(beam.opacityProperty(), 0, open)),
            new KeyFrame(Duration.millis(390),
                new KeyValue(page.scaleXProperty(), 1, open), new KeyValue(page.scaleYProperty(), 1, open),
                new KeyValue(page.opacityProperty(), 1),
                // The new page's guide fades in and glides back into place from the right.
                new KeyValue(guide.translateXProperty(), 0, open), new KeyValue(guide.opacityProperty(), 1, open)));
        turn.setOnFinished(event -> {
            page.setMouseTransparent(false);
            holdPageImage(false);
            holdAnchor();
            settlingAnchor = null;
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
        guide.setTranslateX(0);
        guide.setOpacity(1);
        settlingAnchor = null;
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
    private void showPage(HelpTopic topic)
    {
        wheelScroll.stop();
        visibleTopic = topic;
        // Each page has its own guide, and the bassist looks after the index.
        MusicianSprite musician = topic == null ? MusicianSprite.BASS : topic.guide;
        guide.setViewport(musician.viewport());
        guide.setScaleX(topic != null && topic.mirrorGuide ? -1 : 1);
        if(topic == null)
        {
            title.setText("Info Topics");
            scroll.setFitToHeight(true);
            scroll.setContent(topicIndex);
        }
        else
        {
            title.setText(topic.title);
            article = articles.computeIfAbsent(topic, shown -> new HelpArticle(shown, this::follow));
            scroll.setFitToHeight(false);
            scroll.setContent(article);
            scroll.requestFocus();
        }
        // A followed link opens its page scrolled to the section it names. The article's height is only final
        // once its text has wrapped at the screen's width, so the position is kept up to date after each layout
        // until the page has opened.
        settlingAnchor = topic == null ? null : pendingAnchor;
        pendingAnchor = null;
        scroll.setVvalue(0);
        if(settlingAnchor != null && getScene() != null) Platform.requestNextPulse();
    }

    /** Keeps a linked section at the top of the screen while the page it opened on is still settling. */
    private void holdAnchor()
    {
        if(settlingAnchor == null || scroll.getContent() != article) return;
        double target = anchorPosition(settlingAnchor);
        if(Math.abs(scroll.getVvalue() - target) > 1e-4) scroll.setVvalue(target);
    }

    /**
     * Follows a link to a section of a topic, turning the page if the topic is not showing,
     * or gliding down to the section if it is
     */
    private void follow(HelpTopic topic, String heading)
    {
        if(topic == visibleTopic && pageTurn.getStatus() != Animation.Status.RUNNING)
        {
            double target = anchorPosition(heading);
            wheelScroll.stop();
            wheelTarget = target;
            wheelScroll.getKeyFrames().setAll(new KeyFrame(Duration.ZERO, new KeyValue(scroll.vvalueProperty(), scroll.getVvalue())),
                new KeyFrame(Duration.millis(320), new KeyValue(scroll.vvalueProperty(), target, Interpolator.EASE_BOTH)));
            wheelScroll.playFromStart();
            return;
        }
        navigate(topic);
        pendingAnchor = heading;
    }

    /** Where the scroll bar sits for a section's heading to reach the top of the screen. */
    private double anchorPosition(String heading)
    {
        double excess = article.getLayoutBounds().getHeight() - scroll.getViewportBounds().getHeight();
        if(excess <= 0) return 0;
        for(var child : article.getChildren())
            if(heading.equals(child.getUserData()))
                return Math.clamp(child.getBoundsInParent().getMinY() / excess, 0, 1);
        return 0;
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

    /** Keeps the glass and case shadows on static layers while the article scrolls. */
    private static Region finishLayer(String styleClass)
    {
        Region layer = new Region();
        layer.getStyleClass().add(styleClass);
        layer.setMouseTransparent(true);
        layer.setCache(true);
        return layer;
    }
}
