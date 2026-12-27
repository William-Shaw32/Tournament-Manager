package ui.help;

import ui.motion.ViewerPortal;
import ui.style.CutsceneArtwork;
import ui.style.MusicianSprite;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.regex.Matcher;
import javafx.animation.Animation;
import javafx.application.Platform;
import javafx.animation.Interpolator;
import javafx.animation.PauseTransition;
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
import ui.sound.ButtonSounds;

/** A help viewer with a topic index and a physical Home button beside the screen. */
public final class HelpDatapad extends StackPane
{
    /**
     * A subheading and the text beneath it on a topic's page. A blank line starts a new paragraph,
     * and text between double asterisks is bold.
     */
    private record Section(String heading, String text) { }

    /** Help pages and the musicians paired with their external shortcuts. */
    public enum Topic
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
                    + "to reach the required number of Games Each. With a few players, that happens after only a "
                    + "handful of games. With many players, a round can grow very large without ever spilling over."
                    + "\n\n**Round robin rounds have no fixed length. Their length depends on the number of players "
                    + "in the tournament.**"
                    + "\n\nUnplayed games can be reordered within their round by dragging them in the schedule. "
                    + "Games can't be created by hand, but regenerating the schedule before the tournament starts "
                    + "gives a different set of matchups."),
                new Section("The Parity Rule",
                    "**If the number of players in the tournament is odd, then the number of Games Each needs to "
                    + "be even.** In other words, the number of players and the number of Games Each cannot both "
                    + "be odd. This is a fundamental mathematical rule that is required for everyone to play the "
                    + "same number of games. Every game takes up two players' spots, so the total number of spots "
                    + "has to be even."
                    + "\n\nThe total number of games can be calculated from the following formula, where *p* is "
                    + "the number of players, *g* is the number of Games Each, and *T* is the total number of "
                    + "round robin games:"
                    + "\n\n$T = pg / 2$"
                    + "\n\nIf *p* and *g* are both odd, then *pg* is odd and *T* is not a whole number, so no "
                    + "schedule exists. For example, with 5 players and 3 Games Each, the total comes out to 7.5 games, "
                    + "and half a game can't be played."),
                new Section("Standings and Ratio",
                    "**Standings in round robin play are decided first by number of wins.** There are no ties, so "
                    + "every game has a winner. Players with the same number of wins are ranked by their ratio, "
                    + "which is the total points they've scored divided by the total points scored against them "
                    + "across all games."
                    + "\n\n**A higher ratio doesn't guarantee a higher standing. It only breaks ties between "
                    + "players with the same number of wins.**"),
                new Section("Changing Games Each",
                    "Games Each can still be changed during round robin play by pressing schedule Modify, then the "
                    + "Games Each spinner. **When the change is confirmed, the schedule is regenerated from the current "
                    + "game onwards.** Games already played are preserved, and every game still to be played is "
                    + "regenerated to fit the new Games Each. The current game is treated as an unfinished game, which is "
                    + "subject to regeneration, so finish the game or set both scores back to 0 first."
                    + "\n\n**Once the tournament has started, Games Each can't be stepped freely with the spinner.** "
                    + "Which values are possible depends on exactly which games have been played so far, so each value "
                    + "has to be checked individually. Instead, clicking the spinner opens the "
                    + "[Fewer, Same, More](Roster Changes#Fewer, Same, More) choice."
                    + "\n\n**Choosing Same is not the same as cancelling.** Games Each stays the same, but the schedule "
                    + "is still regenerated from the current game onwards, giving a fresh set of upcoming matchups. To "
                    + "leave the schedule as it is, cancel instead."))),
        PLAYOFFS("Playoffs", MusicianSprite.KEYTAR, true,
            "Playoffs mode is a single elimination bracket that decides a champion. The top players in the round "
            + "robin standings advance into it, and **a single loss knocks a player out.** Winners move on round "
            + "by round until the last two players meet in the final. Once playoffs start, the stats in the players "
            + "table are frozen, so playoff results don't change anyone's wins or ratio. Setting Playoff Spots to 0 "
            + "skips playoffs "
            + "mode, so the round robin standings decide the final placings.",
            List.of(new Section("Playoff Spots",
                "Playoff Spots sets how many players can still win the tournament once the round robin ends. The "
                + "top players in the standings fill the spots, so with 4 spots, the top 4 players advance into the "
                + "bracket and no one else can win. With 2 spots, the top 2 go straight to the final. **It can be set anywhere from 2 up to the number of players in the tournament**, or "
                + "to 0 for no playoffs. A bracket needs at least two players, so it skips 1. Setting it to the "
                + "number of players sends everyone into playoffs mode."
                + "\n\nPlayoff Spots and the 3rd Place Game can still be changed during round robin play by pressing "
                + "Modify, changing the settings, then pressing Confirm. Once playoffs start, they're locked. If the "
                + "round robin finishes with no playoffs, they can still be added until Award Victors is pressed."),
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
                    "The 3rd Place Game is an extra match for third, played in the final round alongside the "
                    + "championship. Who plays in it depends on Playoff Spots:"
                    + "\n- **4 or more:** the two players knocked out in the semifinals. Without the game, no one is "
                    + "awarded third place."
                    + "\n- **2:** the players who finished 3rd and 4th in the round robin, or seeds 3 and 4 when Games "
                    + "Each is 0. There are no semifinals, and neither of them can win the tournament. The option needs "
                    + "at least 4 players. Without the game, whoever finished 3rd in the round robin is awarded third "
                    + "place."
                    + "\n- **3:** no game is needed, since the player knocked out in the semifinal is awarded third "
                    + "place."),
                new Section("Playoff Rounds",
                    "**A playoff round corresponds to one column of the playoff bracket.** Playoff rounds share some "
                    + "basic properties with round robin rounds, such as no repeated matchups within a round and the "
                    + "ability to reorder unplayed games by dragging them in the schedule. A round can be reordered "
                    + "once all of its players are decided. Each player still in the bracket plays at most once per "
                    + "round, and the winners move on to the next column. Unlike a round robin round, a "
                    + "playoff round's length is fixed by the bracket: each round has half as many games as the one "
                    + "before, down to the final."))),
        ROSTER_CHANGES("Roster Changes", MusicianSprite.SINGER, false,
            "Players can be added or removed during round robin play. This is because there are enough possible ways to "
            + "reconfigure the schedule to accommodate the change. **Once playoffs start, the roster is locked.** "
            + "Changing the roster would leave the bracket's shape broken. However, removing a player during the "
            + "playoffs can be as simple as having them forfeit their game.",
            List.of(new Section("Regenerating the Schedule",
                "**Whenever the roster changes, the schedule is regenerated from the current game onwards.** When a new player joins partway "
                + "through, everyone else already has enough games planned to reach Games Each. If those games were "
                + "kept, the newcomer would have no one to play. Removing a player causes the opposite problem: the "
                + "players they were due to play would fall short of Games Each, so new games have to be found for "
                + "them."),
                new Section("What's Guaranteed",
                    "**Guaranteed:**"
                    + "\n- Every player still plays an equal number of Games Each."
                    + "\n- Games already played between two players still in the roster are preserved."
                    + "\n- No matchup repeats within a round."
                    + "\n- More Games Each is always available."
                    + "\n\n**Not guaranteed:**"
                    + "\n- Scheduled games remain in the schedule."
                    + "\n- The number of Games Each stays the same."
                    + "\n- The total number of games stays the same."
                    + "\n- Wins and points scored against a removed player still count."
                    + "\n- Completed rounds remain complete."
                    + "\n- Fewer Games Each is always available."),
                new Section("Changing Games Each",
                    "There are a couple of reasons you might want or need to change Games Each when making a roster "
                    + "change. **The first is that the change can make the current Games Each impossible.** The most "
                    + "common cause is the [Parity Rule](Round Robin#The Parity Rule). Adding or removing a player can "
                    + "make the roster odd, which is an issue if Games Each is already odd."
                    + "\n\nThe second is that even when the current Games Each still works, keeping it changes the "
                    + "total number of games, since a different number of players playing the same number of Games "
                    + "Each means a different number of total games. If you're aiming for a tournament of a certain "
                    + "length, Fewer or More may get you closer to it."),
                new Section("Fewer, Same, More",
                    "Which values of Games Each are possible depends on exactly which games have been played so far, "
                    + "so each value has to be checked individually. That's why every change to Games Each during a "
                    + "tournament offers a choice of Fewer, Same and More, which does the checking for you. Fewer and "
                    + "More offer the nearest Games Each below and above the current one that still works, and Same "
                    + "keeps the current Games Each. **More is always available, but Fewer is not guaranteed to be.** "
                    + "Same is always available when only Games Each is changing, and after some roster changes, but "
                    + "a roster change can also rule it out."),
                new Section("Removing a Player",
                    "**Games a removed player has already played are kept as history, but no longer count.** They stay "
                    + "in their original rounds, faded and struck through in the schedule, and they're taken out of "
                    + "everyone's wins, points and ratio. Since those games no longer count toward Games Each either, "
                    + "the players who played them are given new games to make up the difference. If fewer players "
                    + "remain than there are Playoff Spots, the spots are reduced to fit."),
                new Section("When Changes Are Blocked",
                    "**Players can't be added or removed while the current game has a score entered.** The current game "
                    + "is treated as an unfinished game, which is subject to regeneration, so finish the game or set "
                    + "both scores back to 0 first. Changes are also paused while schedule Modify is open, until the "
                    + "changes there are confirmed. Removing a player needs at least three players in the tournament, "
                    + "since a tournament can't run with fewer than two. In a tournament with no playoffs, the roster "
                    + "stays open after the last game until Award Victors is pressed, which ends the tournament."))),
        SCORING("Scoring", MusicianSprite.DRUMS, false,
            "Each game is generally played to a fixed Score To Win. Scores are entered with the two spinners, and End "
            + "Game records the result. **Games cannot end in a tie.**",
            List.of(new Section("Ending a Game",
                "**End Game becomes available once one player is ahead of the other and at least one of them has "
                + "reached the Score To Win.** Without a Score To Win, it's available for any score that isn't a tie. "
                + "Pressing it ends the game, records the scores, updates the standings and starts the next game. "
                + "**Ending a game cannot be undone**, so check the scores before pressing it."),
                new Section("Score To Win",
                    "**The Score To Win is optional.** Leaving it empty lets players decide when a game is over. That "
                    + "suits timed games, a set number of rallies, or games played to varying scores without changing "
                    + "the Score To Win between every game. It can be changed at any point during the tournament, and the new "
                    + "value applies from the current moment onwards. Games already played keep their results, and "
                    + "every game counts toward the ratio, whatever score it was played to."),
                new Section("Win By 2 Rule",
                    "In many games it's common to require the winner to be ahead by 2, so a game tied at 10–10 carries "
                    + "on until someone leads by two, such as 12–10. The Win By 2 Rule isn't enforced, **but there's no "
                    + "need to raise the Score To Win every time the score climbs past it during a game.** No one needs "
                    + "to finish exactly on the Score To Win. The only rule is that the winner is at or above it, so a "
                    + "game played to 11 can end at 14–12 with the Score To Win still set to 11."),
                new Section("Entering Scores Quickly",
                    "Holding a spinner's up arrow, or the Up key, counts up quickly. **When counting up from below the "
                    + "Score To Win, it stops at the Score To Win**, so the winner's score can be entered with a single "
                    + "hold. Holding again continues past it for extended games. With no Score To Win set, holding "
                    + "simply keeps counting.")));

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
    /** How far a guide flies to the right as it leaves or arrives with a page. */
    private static final double GUIDE_FLIGHT = 46;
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
    public static void show(Window owner, Topic topic)
    {
        show(owner, topic, null);
    }

    /**
     * Opens a topic scrolled to one of its sections, for an info button about something a page explains further down
     * @param heading The section's heading, or null for the top of the page
     */
    public static void show(Window owner, Topic topic, String heading)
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
    private static void open(Window owner, Topic topic, String heading)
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
    private void show(Topic topic, String heading)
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
    private void showPage(Topic topic)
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
            article = articles.computeIfAbsent(topic, this::createArticle);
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
    private void follow(Topic topic, String heading)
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

    /** Builds a topic's intro and sections as one scrolling article. */
    private VBox createArticle(Topic topic)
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
        Topic topic = Arrays.stream(Topic.values()).filter(candidate -> candidate.title.equals(topicTitle))
            .findFirst().orElseThrow(() -> new IllegalArgumentException("No info topic called " + topicTitle));
        Text link = run(text, bold, variable);
        link.getStyleClass().add("datapad-link");
        link.setOnMouseClicked(event -> follow(topic, heading));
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

    private static final Pattern MARKER = Pattern.compile("\\[([^\\]]+)\\]\\(([^)#]+)#([^)]+)\\)|\\*\\*|\\*");
}
