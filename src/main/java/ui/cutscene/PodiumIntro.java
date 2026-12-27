package ui.cutscene;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.scene.Group;
import javafx.scene.control.Button;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.RadialGradient;
import javafx.scene.paint.Stop;
import javafx.scene.shape.Polygon;
import javafx.scene.shape.Rectangle;
import javafx.scene.transform.Scale;
import javafx.stage.Stage;
import javafx.util.Duration;
import ui.style.CutsceneArtwork;
import ui.style.MusicianSprite;

/** The award ceremony and interactive musician lineup. Coordinates are in a 16:9 stage. */
public final class PodiumIntro extends Pane implements Cutscene
{
    private static final double WIDTH = 1280;
    private static final double HEIGHT = 720;
    private static final double FLOOR_EDGE = 614;
    private static final double SUNKEN = 445;
    private static final double READY = 5.85;
    private static final Interpolator LIFT = Interpolator.SPLINE(0.31, 0, 0.22, 1);

    private static Artwork artwork;

    /** The backdrop and the animated poses unique to the podium. */
    static final class Artwork
    {
        final Image arena = CutsceneArtwork.load(PodiumIntro.class, "podium-arena.png");
        final Image transitionPoses = CutsceneArtwork.load(PodiumIntro.class, "podium-transition-poses.png");
        final Image emotes = CutsceneArtwork.load(PodiumIntro.class, "podium-emotes.png");
    }

    /** Starts decoding the podium images before the tournament ends. */
    public static void preloadArtwork()
    {
        if(artwork == null) artwork = new Artwork();
    }

    /** Waits for the images before the electric reveal captures the podium. */
    public static void whenArtworkReady(Runnable action)
    {
        preloadArtwork();
        CutsceneArtwork.whenReady(action, artwork.arena, artwork.transitionPoses, artwork.emotes, MusicianSprite.portraits());
    }

    private final Runnable onFinished;
    private final Group frame = new Group();
    private final Scale frameScale = new Scale(1, 1, 0, 0);
    private final Timeline entrance = new Timeline();
    private final List<PodiumPerformer> performers = new ArrayList<>(3);
    private final Button continueButton = new Button("Continue");
    private final PodiumAudio audio;
    private boolean playRequested;
    private boolean dismissed;

    public PodiumIntro(List<String> namesInPlacementOrder, Runnable onFinished)
    {
        this.onFinished = onFinished;
        setId("podiumIntro");
        setMinSize(0, 0);
        setStyle("-fx-background-color: #08091d;");
        getStylesheets().add(getClass().getResource("/css/podium-intro.css").toExternalForm());
        frame.setManaged(false);
        frame.setClip(new Rectangle(WIDTH, HEIGHT));
        frame.getTransforms().add(frameScale);
        getChildren().add(frame);

        ImageView arena = new ImageView(artwork.arena);
        arena.setFitWidth(WIDTH);
        arena.setFitHeight(HEIGHT);
        arena.setMouseTransparent(true);
        Rectangle shade = new Rectangle(WIDTH, HEIGHT, new LinearGradient(0, 0, 0, 1, true, CycleMethod.NO_CYCLE,
            new Stop(0, Color.web("#08081e", 0.36)), new Stop(0.24, Color.TRANSPARENT),
            new Stop(0.75, Color.TRANSPARENT), new Stop(1, Color.web("#0a071e", 0.74))));
        shade.setMouseTransparent(true);
        Rectangle audienceShade = new Rectangle(WIDTH, HEIGHT, new RadialGradient(0, 0, 0.5, 0.49, 0.53,
            true, CycleMethod.NO_CYCLE, new Stop(0, Color.web("#0e0b24", 0.57)),
            new Stop(0.57, Color.web("#0e0b24", 0.40)), new Stop(1, Color.TRANSPARENT)));
        audienceShade.setMouseTransparent(true);

        // The opening in the stage floor, covered by two doors until the podium rises through it.
        Polygon pit = aperture();
        pit.setFill(new LinearGradient(0, 0, 0, 1, true, CycleMethod.NO_CYCLE,
            new Stop(0, Color.web("#0f1228")), new Stop(0.72, Color.web("#070819")),
            new Stop(1, Color.web("#1d1336"))));
        pit.setStroke(Color.web("#655584"));
        pit.setStrokeWidth(2);

        Group leftDoor = PodiumStageArt.floorDoor(true);
        Group rightDoor = PodiumStageArt.floorDoor(false);
        Group doors = new Group(leftDoor, rightDoor);
        doors.setClip(aperture());

        // The podium starts below the stage. The clip hides whatever is under the front edge of the opening.
        Group lift = new Group();
        lift.setTranslateY(SUNKEN);
        Group well = new Group(lift);
        well.setClip(new Rectangle(WIDTH, FLOOR_EDGE));
        well.setPickOnBounds(false);
        buildLineup(namesInPlacementOrder, lift);

        continueButton.setId("continuePodiumIntro");
        continueButton.getStyleClass().add("podium-continue");
        continueButton.setVisible(false);
        continueButton.setOnAction(event -> close());
        continueButton.setManaged(false);
        continueButton.resizeRelocate(WIDTH - 190, HEIGHT - 69, 163, 45);
        frame.getChildren().addAll(arena, shade, audienceShade, pit, well, doors, continueButton);

        // The doors slide apart, the lift carries the podium up, and the musicians can then be clicked.
        entrance.getKeyFrames().addAll(
            new KeyFrame(Duration.seconds(0.35), new KeyValue(leftDoor.translateXProperty(), 0),
                new KeyValue(rightDoor.translateXProperty(), 0)),
            new KeyFrame(Duration.seconds(1.20), new KeyValue(leftDoor.translateXProperty(), -470, Interpolator.EASE_BOTH),
                new KeyValue(rightDoor.translateXProperty(), 470, Interpolator.EASE_BOTH)),
            new KeyFrame(Duration.seconds(1.25), new KeyValue(lift.translateYProperty(), SUNKEN)),
            new KeyFrame(Duration.seconds(3.4), new KeyValue(lift.translateYProperty(), 0, LIFT)),
            new KeyFrame(Duration.seconds(READY), event -> unlockLineup()));
        audio = new PodiumAudio();
    }

    private static Polygon aperture()
    {
        return new Polygon(226, 548, 1054, 548, 1106, FLOOR_EDGE, 174, FLOOR_EDGE);
    }

    /**
     * Builds the podium and puts a musician on it for each place, in a random line-up. Third place is
     * left out when there is nobody to fill it.
     */
    private void buildLineup(List<String> names, Group lift)
    {
        var lineup = new ArrayList<>(List.of(PodiumPerformer.Musician.values()));
        Collections.shuffle(lineup);
        boolean bronze = names.size() == 3;
        double[] centers = bronze ? new double[]{640, 365, 915} : new double[]{780, 500};
        double[] levels = {449, 493, 516};
        for(int i = 0; i < names.size(); i++)
        {
            int rank = i + 1;
            lift.getChildren().add(PodiumStageArt.platform(centers[i], levels[i], rank));
            performers.add(new PodiumPerformer(lineup.get(i), artwork, names.get(i), rank, centers[i], levels[i] + 3));
        }
        for(PodiumPerformer performer : performers)
        {
            lift.getChildren().add(performer.position);
            performer.addRevealFrames(entrance);
        }
    }

    /** Reveals the arena before the lift and crowd audio begin. */
    @Override public void show(Stage window)
    {
        if(playRequested || dismissed) return;
        playRequested = true;
        CutsceneReveal.show(window, () -> audio.startWhenReady(this::startCeremony));
    }

    private void startCeremony()
    {
        if(dismissed) return;
        for(PodiumPerformer performer : performers) performer.idle.play();
        entrance.playFromStart();
    }

    private void unlockLineup()
    {
        for(PodiumPerformer performer : performers) performer.enableEmote();
        continueButton.setVisible(true);
        continueButton.setDefaultButton(true);
        continueButton.requestFocus();
    }

    /** Holds the podium at its current pose while the window disappears. */
    private void close()
    {
        if(dismissed || !continueButton.isVisible()) return;
        continueButton.setVisible(false);
        entrance.pause();
        for(PodiumPerformer performer : performers) performer.pause();
        audio.pause();
        CutsceneReveal.close((Stage)getScene().getWindow(), this::dismiss);
    }

    /** Releases the ceremony after the closing sweep or when its owner closes. */
    @Override public void dismiss()
    {
        if(dismissed) return;
        dismissed = true;
        entrance.stop();
        for(PodiumPerformer performer : performers) performer.stop();
        audio.close();
        onFinished.run();
    }

    @Override protected void layoutChildren()
    {
        double scale = Math.min(getWidth() / WIDTH, getHeight() / HEIGHT);
        frameScale.setX(scale);
        frameScale.setY(scale);
        frame.setLayoutX((getWidth() - WIDTH * scale) / 2);
        frame.setLayoutY((getHeight() - HEIGHT * scale) / 2);
    }
}
