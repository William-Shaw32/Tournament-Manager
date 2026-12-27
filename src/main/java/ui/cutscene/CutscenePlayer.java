package ui.cutscene;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import javafx.geometry.Rectangle2D;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.paint.Color;
import javafx.stage.Modality;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.stage.Window;
import model.Player;
import model.Schedule;
import model.Tournament;
import ui.cursor.PaddleCursor;
import ui.style.MusicianSprite;

/**
 * Opens the tournament's cutscenes over the main screen, one at a time. The screen is locked from the
 * moment a cutscene is asked for, and stays locked until whoever asked for it unlocks it afterwards.
 */
public final class CutscenePlayer
{
    private enum Kind { OPENING, PLAYOFFS, FINAL, PODIUM }

    /** How large a cutscene window may be, as a share of the main window and in pixels. */
    private record Size(double aspectRatio, double widthLimit, double windowFraction) {}

    private static final Color OPENING_BACKDROP = Color.web("#08091d");
    private static final Color BACKDROP = Color.web("#050511");

    private final Parent root;
    private final Node controls;
    /** Waiting for the click to be seen and the artwork to load, before any window opens. */
    private boolean pending;
    private Kind showing;

    /**
     * @param root The main screen, whose window owns every cutscene
     * @param controls The part of the screen to lock
     */
    public CutscenePlayer(Parent root, Node controls)
    {
        this.root = root;
        this.controls = controls;
    }

    /** Loads the artwork needed soon after launch, so the first ceremony opens without a wait. */
    public static void preloadForLaunch()
    {
        OpeningIntro.preloadArena();
        MusicianSprite.preloadPortraits();
    }

    /** Loads the championship artwork once the playoffs are certain. */
    public static void preloadFinal() { ChampionshipEntrance.preloadArtwork(); }

    /** Loads the podium artwork while the last games are played. */
    public static void preloadPodium() { PodiumIntro.preloadArtwork(); }

    /** Whether a cutscene is on its way or showing. */
    public boolean isPlaying() { return pending || showing != null; }

    /** Whether a cutscene that leads into a game is showing. The podium comes after every game. */
    public boolean isIntroducing() { return showing != null && showing != Kind.PODIUM; }

    /** Whether a cutscene that must finish before the next game loads is showing. */
    public boolean isHoldingNextGame() { return showing == Kind.OPENING || showing == Kind.PLAYOFFS; }

    /** Whether the main window is still open to return to. */
    public boolean isScreenOpen() { return root.getScene().getWindow().isShowing(); }

    public void lockScreen() { controls.setDisable(true); }

    public void unlockScreen() { controls.setDisable(false); }

    /**
     * Introduces the players of the first game
     * @param onOpening Prepares the screen underneath just before the ceremony appears
     * @param onFinished Runs once the ceremony has closed
     */
    public void playOpening(Tournament.Matchup matchup, Runnable onOpening, Runnable onFinished)
    {
        play(OpeningIntro::whenArenaReady, owner -> open(Kind.OPENING, owner, "Opening Ceremony",
            new Size(16.0 / 9, 1080, 0.82), OPENING_BACKDROP,
            closed -> new OpeningIntro(matchup.first().getName(), matchup.second().getName(), closed),
            onOpening, onFinished));
    }

    /**
     * Reveals the playoff seeds, or recaps a round that has just finished
     * @param completedRound The finished round, or -1 to reveal the seeds
     */
    public void playPlayoffs(Schedule schedule, int completedRound, Runnable onOpening, Runnable onFinished)
    {
        play(Runnable::run, owner -> open(Kind.PLAYOFFS, owner, "Playoffs",
            new Size(1280.0 / 900, 1320, 0.91), BACKDROP,
            closed -> new PlayoffIntro(schedule, completedRound, closed), onOpening, onFinished));
    }

    /** Introduces the two finalists. */
    public void playFinal(Player first, Player second, Runnable onOpening, Runnable onFinished)
    {
        play(ChampionshipEntrance::whenArtworkReady, owner -> open(Kind.FINAL, owner, "Final",
            new Size(16.0 / 9, 960, 0.72), BACKDROP,
            closed -> new FinalIntro(first.getName(), second.getName(), closed), onOpening, onFinished));
    }

    /** Celebrates the podium, given best first. */
    public void playPodium(List<Player> podium, Runnable onFinished)
    {
        List<String> names = podium.stream().map(Player::getName).toList();
        play(PodiumIntro::whenArtworkReady, owner -> open(Kind.PODIUM, owner, "Podium Ceremony",
            new Size(16.0 / 9, 1130, 0.87), BACKDROP, closed -> new PodiumIntro(names, closed),
            () -> {}, onFinished));
    }

    /** Opens a cutscene after the click feedback has had a frame and its artwork is ready. */
    private void play(Consumer<Runnable> whenArtworkReady, Consumer<Window> show)
    {
        Scene scene = root.getScene();
        Window owner = scene.getWindow();
        if(pending || owner == null || !owner.isShowing()) return;
        pending = true;
        lockScreen();
        PaddleCursor.afterContactFrame(scene, () -> whenArtworkReady.accept(() -> {
            pending = false;
            if(owner.isShowing()) show.accept(owner);
        }));
    }

    /**
     * Opens a cutscene in a window of its own over the main one
     * @param create Builds the cutscene, given what it should call once it is over
     * @param onOpening Called just before the cutscene appears
     * @param onFinished Called once its window has closed
     */
    private <C extends Parent & Cutscene> void open(Kind kind, Window owner, String title, Size size,
        Color backdrop, Function<Runnable, C> create, Runnable onOpening, Runnable onFinished)
    {
        Stage popup = createPopup(owner, title, size);
        C cutscene = create.apply(() -> {
            showing = null;
            popup.hide();
            onFinished.run();
        });
        Scene scene = new Scene(cutscene, popup.getWidth(), popup.getHeight(), backdrop);
        // A cutscene can bring its own styles, which build on the main screen's.
        scene.getStylesheets().setAll(root.getStylesheets());
        if(kind == Kind.PLAYOFFS)
            scene.getStylesheets().add(getClass().getResource("/css/bracket-view.css").toExternalForm());
        popup.setScene(scene);
        popup.setOnHidden(event -> cutscene.dismiss());
        showing = kind;
        onOpening.run();
        cutscene.show(popup);
    }

    /** Centres a borderless window over the main one, kept on the screen it is on. */
    private static Stage createPopup(Window owner, String title, Size size)
    {
        double centerX = owner.getX() + owner.getWidth() / 2;
        double centerY = owner.getY() + owner.getHeight() / 2;
        var screens = Screen.getScreensForRectangle(centerX, centerY, 1, 1);
        Rectangle2D screen = (screens.isEmpty() ? Screen.getPrimary() : screens.getFirst()).getVisualBounds();
        double maxWidth = Math.min(owner.getWidth(), screen.getWidth()) * size.windowFraction();
        double maxHeight = Math.min(owner.getHeight(), screen.getHeight()) * size.windowFraction();
        double width = Math.min(size.widthLimit(), Math.min(maxWidth, maxHeight * size.aspectRatio()));
        double height = width / size.aspectRatio();

        Stage popup = new Stage(StageStyle.UNDECORATED);
        popup.initOwner(owner);
        popup.initModality(Modality.WINDOW_MODAL);
        popup.setTitle(title);
        popup.setResizable(false);
        popup.setWidth(width);
        popup.setHeight(height);
        popup.setX(Math.clamp(centerX - width / 2, screen.getMinX(), screen.getMaxX() - width));
        popup.setY(Math.clamp(centerY - height / 2, screen.getMinY(), screen.getMaxY() - height));
        popup.setOnCloseRequest(event -> event.consume());
        return popup;
    }
}
