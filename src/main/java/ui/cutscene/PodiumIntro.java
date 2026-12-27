package ui.cutscene;

import ui.style.CutsceneArtwork;
import ui.style.MusicianSprite;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import ui.cutscene.PodiumEmoteEffects.Style;
import javafx.animation.Animation;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.geometry.Point2D;
import javafx.scene.Group;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.effect.DropShadow;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.RadialGradient;
import javafx.scene.paint.Stop;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Ellipse;
import javafx.scene.shape.Polygon;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;
import javafx.scene.transform.Rotate;
import javafx.scene.transform.Scale;
import javafx.scene.transform.Shear;
import javafx.scene.transform.Translate;
import javafx.stage.Stage;
import javafx.util.Duration;

/** The award ceremony and interactive musician lineup. Coordinates are in a 16:9 stage. */
public final class PodiumIntro extends Pane implements Cutscene
{
    private static final double WIDTH = 1280;
    private static final double HEIGHT = 720;
    private static final double SPRITE_SIZE = 272;
    private static final double FLOOR_EDGE = 614;
    private static final double SUNKEN = 445;
    private static final double READY = 5.85;
    private static final double EMOTE_END = 2.18;
    private static final double NAME_WIDTH = 242;
    private static final double NAME_FONT_SIZE = 26;
    private static final Interpolator LIFT = Interpolator.SPLINE(0.31, 0, 0.22, 1);
    private static final String[] PLACES = {"1st place", "2nd place", "3rd place"};
    private static final double[] MEDAL_BEATS = {5.25, 4.55, 3.85};
    private static final String[] METALS = {"#ffd774", "#c3e7ff", "#eea675"};

    // The artwork is in three atlases with corresponding 512×512 tiles.
    private enum Musician
    {
        BASS(MusicianSprite.BASS, 230, 29, 237, 160, 478, 42, 31, 13, 17, 220, 32, Style.HOVERBOARD, 248, 468),
        GUITAR(MusicianSprite.GUITAR, 247, 26, 249, 161, 477, 3, 24, 0, 25, 234, 32, Style.GUITAR, 244, 292),
        SAX(MusicianSprite.SAX, 227, 26, 227, 157, 478, -52, 23, -29, 11, 191, 32, Style.SAX, 359, 129),
        DRUMS(MusicianSprite.DRUMS, 256, 28, 251, 162, 486, 0, 13, -3, 16, 226, 30, Style.DRUMS, 410, 229),
        SINGER(MusicianSprite.SINGER, 258, 24, 259, 155, 489, -76, 13, -59, 8, 210, 27, Style.SINGER, 402, 52),
        KEYTAR(MusicianSprite.KEYTAR, 246, 24, 249, 154, 485, 8, 21, 0, 22, 231, 28, Style.KEYTAR, 256, 276);

        final MusicianSprite sprite;
        final double headX;
        final double headY;
        final double collarX;
        final double collarY;
        final double baseY;
        final double headDx;
        final double headDy;
        final double collarDx;
        final double collarDy;
        final double midHeadX;
        final double midHeadY;
        final Style effect;
        final double accentX;
        final double accentY;

        Musician(MusicianSprite sprite, double headX, double headY, double collarX, double collarY, double baseY,
            double headDx, double headDy, double collarDx, double collarDy,
            double midHeadX, double midHeadY, Style effect, double accentX, double accentY)
        {
            this.sprite = sprite;
            this.headX = headX;
            this.headY = headY;
            this.collarX = collarX;
            this.collarY = collarY;
            this.baseY = baseY;
            this.headDx = headDx;
            this.headDy = headDy;
            this.collarDx = collarDx;
            this.collarDy = collarDy;
            this.midHeadX = midHeadX;
            this.midHeadY = midHeadY;
            this.effect = effect;
            this.accentX = accentX;
            this.accentY = accentY;
        }
    }

    private record Movement(double seconds, double x, double y, double lean) {}
    private record Pose(double seconds, double amount) {}
    private record Gesture(List<Movement> movement, List<Pose> poses, double accent) {}

    private static Gesture choreography(Musician musician)
    {
        return switch(musician)
        {
            // Dip the board, ride one wide arc, and level out just above the platform.
            case BASS -> new Gesture(
                List.of(new Movement(0.38, -18, 7, -11), new Movement(1.03, 29, -62, 14),
                    new Movement(1.59, 15, -20, 5)),
                List.of(new Pose(0.34, 0), new Pose(0.67, 1), new Pose(1.31, 1), new Pose(1.72, 0)), 0.72);
            // Raise the strumming arm and follow through on one big, planted windmill.
            case GUITAR -> new Gesture(
                List.of(new Movement(0.72, 5, -10, -12), new Movement(1.18, -6, -10, 14),
                    new Movement(1.53, -2, -3, 7)),
                List.of(new Pose(0.18, 0), new Pose(0.64, 1), new Pose(0.87, 1), new Pose(1.14, 0)), 1.10);
            // Lift the bell into a sustained lean, then lower it back in the same arc.
            case SAX -> new Gesture(
                List.of(new Movement(0.32, -4, 0, 3), new Movement(1.00, 16, -8, -16),
                    new Movement(1.38, 15, -7, -15)),
                List.of(new Pose(0.36, 0), new Pose(0.88, 1), new Pose(1.35, 1), new Pose(1.88, 0)), 0.99);
            // Play a restrained pickup followed by a full cymbal strike. The kit stays planted.
            case DRUMS -> new Gesture(List.of(),
                List.of(new Pose(0.31, 0), new Pose(0.59, 0.50), new Pose(0.80, 0),
                    new Pose(1.13, 1), new Pose(1.35, 1), new Pose(1.99, 0)), 1.13);
            // Draw the stand in and point to the rafters in one long disco sweep.
            case SINGER -> new Gesture(
                List.of(new Movement(0.33, 4, 0, 5), new Movement(1.03, -12, -7, -12),
                    new Movement(1.42, -11, -6, -10)),
                List.of(new Pose(0.38, 0), new Pose(0.92, 1), new Pose(1.42, 1), new Pose(1.92, 0)), 1.02);
            // Slide into a low riff, hold the bend, and stand back up with the downbeat.
            case KEYTAR -> new Gesture(
                List.of(new Movement(0.32, -10, -2, -5), new Movement(0.98, 30, -3, 8),
                    new Movement(1.37, 23, -3, 6)),
                List.of(new Pose(0.35, 0), new Pose(0.89, 1), new Pose(1.32, 1), new Pose(1.91, 0)), 0.96);
        };
    }

    private static Artwork artwork;

    /** The backdrop and the animated poses unique to the podium. */
    private static final class Artwork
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
    private final List<Performer> performers = new ArrayList<>(3);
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

    private void buildLineup(List<String> names, Group lift)
    {
        var lineup = new ArrayList<>(List.of(Musician.values()));
        Collections.shuffle(lineup);
        boolean bronze = names.size() == 3;
        double[] centers = bronze ? new double[]{640, 365, 915} : new double[]{780, 500};
        double[] levels = {449, 493, 516};
        for(int i = 0; i < names.size(); i++)
        {
            int rank = i + 1;
            lift.getChildren().add(PodiumStageArt.platform(centers[i], levels[i], rank));
            performers.add(new Performer(lineup.get(i), names.get(i), rank, centers[i], levels[i] + 3));
        }
        for(Performer performer : performers)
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
        for(Performer performer : performers) performer.idle.play();
        entrance.playFromStart();
    }

    private void unlockLineup()
    {
        for(Performer performer : performers) performer.enableEmote();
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
        for(Performer performer : performers) performer.pause();
        audio.pause();
        CutsceneReveal.close((Stage)getScene().getWindow(), this::dismiss);
    }

    /** Releases the ceremony after the closing sweep or when its owner closes. */
    @Override public void dismiss()
    {
        if(dismissed) return;
        dismissed = true;
        entrance.stop();
        for(Performer performer : performers) performer.stop();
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

    private static final class Performer
    {
        final Group position = new Group();
        final Group motion = new Group();
        final Group actor = new Group();
        final Group accents = new Group();
        final List<Animation> activeAccents = new ArrayList<>();
        final Translate travel = new Translate();
        final Timeline idle;
        final Musician musician;
        final int rank;
        final Label name;
        final Group medal;
        final Circle medalFlash;
        final Button hit = new Button();
        final Rotate tilt = new Rotate(0, 0, -20);
        final SpriteLayer normal;
        final SpriteLayer middle;
        final SpriteLayer pose;
        final DoubleProperty poseAmount = new SimpleDoubleProperty();
        Timeline emote;

        Performer(Musician musician, String player, int rank, double x, double y)
        {
            this.musician = musician;
            this.rank = rank;
            Color metal = Color.web(METALS[rank - 1]);
            position.setLayoutX(x);
            position.setLayoutY(y);
            position.setPickOnBounds(false);
            double floatHeight = musician == Musician.BASS ? 18 : 0;
            actor.setTranslateY(-floatHeight);
            actor.setMouseTransparent(true);
            actor.getTransforms().add(tilt);
            motion.getTransforms().add(travel);
            normal = sprite(MusicianSprite.portraits(), musician);
            middle = sprite(artwork.transitionPoses, musician);
            pose = sprite(artwork.emotes, musician);
            middle.view().setOpacity(0);
            pose.view().setOpacity(0);
            actor.getChildren().addAll(normal.view(), middle.view(), pose.view());

            name = new Label(player);
            name.getStyleClass().add("podium-name");
            Text measure = new Text(player);
            measure.setFont(Font.font("Segoe UI", FontWeight.BOLD, NAME_FONT_SIZE));
            double fit = Math.clamp(NAME_FONT_SIZE * ((NAME_WIDTH - 28) / Math.max(1, measure.getLayoutBounds().getWidth())),
                15, NAME_FONT_SIZE);
            name.setStyle("-podium-metal: " + METALS[rank - 1] + "; -fx-font-size: " + fit + "px;");
            name.setMouseTransparent(true);
            name.setManaged(false);
            name.resizeRelocate(atX(musician.headX) - NAME_WIDTH / 2, atY(musician.headY) - 54 - floatHeight, NAME_WIDTH, 42);
            name.setOpacity(0);

            medal = medal(metal);
            medal.setLayoutX(atX(musician.collarX));
            medal.setLayoutY(atY(musician.collarY));
            medal.setOpacity(0);
            medal.setTranslateY(-84);
            medalFlash = new Circle(medal.getLayoutX(), medal.getLayoutY() + 18 - floatHeight, 28,
                new RadialGradient(0, 0, 0.5, 0.5, 0.5, true, CycleMethod.NO_CYCLE,
                    new Stop(0, metal), new Stop(1, Color.TRANSPARENT)));
            medalFlash.setOpacity(0);
            medalFlash.setMouseTransparent(true);

            hit.setId("podiumPerformer" + rank);
            hit.getStyleClass().add("podium-performer");
            hit.setAccessibleText(player + ", " + PLACES[rank - 1] + ", " + musician.name().toLowerCase(java.util.Locale.ROOT));
            hit.setVisible(false);
            hit.setDisable(true);
            hit.setManaged(false);
            hit.resizeRelocate(-132, name.getLayoutY() - 3, 264, 8 - name.getLayoutY());
            hit.setOnAction(event -> emote());
            hit.hoverProperty().addListener((obs, previous, over) -> {
                if(over || hit.isFocused()) name.setEffect(new DropShadow(10, metal));
                else name.setEffect(null);
            });
            hit.focusedProperty().addListener((obs, previous, focused) -> {
                if(focused || hit.isHover()) name.setEffect(new DropShadow(10, metal));
                else name.setEffect(null);
            });

            Ellipse shadow = new Ellipse(0, 0, 90, 9);
            shadow.setFill(Color.web("#0d081b", 0.56));
            shadow.setMouseTransparent(true);
            actor.getChildren().add(medal);
            motion.getChildren().addAll(actor, medalFlash, name);
            accents.setMouseTransparent(true);
            position.getChildren().addAll(shadow, accents, motion, hit);
            poseAmount.addListener((obs, oldAmount, amount) -> blendPose(amount.doubleValue()));
            actor.localToParentTransformProperty().addListener(obs -> followHelmet());
            travel.xProperty().addListener(obs -> followHelmet());
            double sway = switch(musician)
            {
                case BASS -> 8;
                case DRUMS -> 0;
                default -> 1.8;
            };
            idle = new Timeline(new KeyFrame(Duration.ZERO, new KeyValue(motion.translateYProperty(), 0)),
                new KeyFrame(Duration.seconds(0.68 + rank * 0.075),
                    new KeyValue(motion.translateYProperty(), -sway, Interpolator.EASE_BOTH)));
            idle.setCycleCount(Animation.INDEFINITE);
            idle.setAutoReverse(true);
        }

        private double atX(double atlasX) { return (atlasX / 512 - 0.5) * SPRITE_SIZE; }
        private double atY(double atlasY) { return (atlasY - musician.baseY) * SPRITE_SIZE / 512; }

        private void followHelmet()
        {
            double mix = poseAmount.get();
            Point2D head = actor.localToParent(atX(musician.headX + musician.headDx * mix),
                atY(musician.headY + musician.headDy * mix));
            // Keep adjacent nameplates clear of one another during a lean.
            double centerInSlot = Math.clamp(head.getX() + travel.getX(), -16, 16);
            name.setLayoutX(centerInSlot - travel.getX() - NAME_WIDTH / 2);
            name.setLayoutY(head.getY() - 54);
        }

        private void blendPose(double mix)
        {
            double x = atX(musician.headX);
            double y = atY(musician.headY);
            double poseX = atX(musician.headX + musician.headDx);
            double poseY = atY(musician.headY + musician.headDy);
            double sharedX = x + (poseX - x) * mix;
            double sharedY = y + (poseY - y) * mix;
            normal.alignHead(x, y, sharedX, sharedY);
            middle.alignHead(atX(musician.midHeadX), atY(musician.midHeadY), sharedX, sharedY);
            pose.alignHead(poseX, poseY, sharedX, sharedY);
            normal.view().setOpacity(Math.max(0, 1 - 2 * mix));
            middle.view().setOpacity(1 - Math.abs(1 - 2 * mix));
            pose.view().setOpacity(Math.max(0, 2 * mix - 1));
            medal.setLayoutX(atX(musician.collarX + musician.collarDx * mix));
            medal.setLayoutY(atY(musician.collarY + musician.collarDy * mix));
            followHelmet();
        }

        private record SpriteLayer(ImageView view, Shear bend, Scale height)
        {
            // Bring the two helmet positions together during the blend while leaving the feet in place.
            void alignHead(double x, double y, double targetX, double targetY)
            {
                height.setY(targetY / y);
                bend.setX((targetX - x) / targetY);
            }
        }

        private SpriteLayer sprite(Image image, Musician musician)
        {
            ImageView view = new ImageView(image);
            view.setViewport(musician.sprite.viewport());
            view.setFitWidth(SPRITE_SIZE);
            view.setFitHeight(SPRITE_SIZE);
            view.setX(-SPRITE_SIZE / 2);
            view.setY(atY(0));
            Shear bend = new Shear(0, 0);
            Scale height = new Scale(1, 1, 0, 0);
            view.getTransforms().addAll(bend, height);
            return new SpriteLayer(view, bend, height);
        }

        void addRevealFrames(Timeline reveal)
        {
            double impact = MEDAL_BEATS[rank - 1];
            reveal.getKeyFrames().addAll(
                new KeyFrame(Duration.seconds(impact - 0.48), new KeyValue(name.opacityProperty(), 0),
                    new KeyValue(medal.opacityProperty(), 0), new KeyValue(medal.translateYProperty(), -84)),
                new KeyFrame(Duration.seconds(impact - 0.27), new KeyValue(name.opacityProperty(), 1, Interpolator.EASE_OUT),
                    new KeyValue(medal.opacityProperty(), 1, Interpolator.EASE_OUT)),
                new KeyFrame(Duration.seconds(impact), new KeyValue(medal.translateYProperty(), 0, Interpolator.EASE_IN),
                    new KeyValue(medalFlash.opacityProperty(), 0.8, Interpolator.DISCRETE)),
                new KeyFrame(Duration.seconds(impact + 0.07), new KeyValue(medal.translateYProperty(), -5, Interpolator.EASE_OUT)),
                new KeyFrame(Duration.seconds(impact + 0.19), new KeyValue(medal.translateYProperty(), 0, Interpolator.EASE_IN),
                    new KeyValue(medalFlash.opacityProperty(), 0, Interpolator.EASE_OUT)));
        }

        void enableEmote()
        {
            hit.setVisible(true);
            hit.setDisable(false);
        }

        void emote()
        {
            if(emote != null) return;
            Gesture gesture = choreography(musician);
            emote = new Timeline();
            for(Movement movement : gesture.movement()) emote.getKeyFrames().add(movementFrame(movement));
            for(Pose blend : gesture.poses())
            {
                emote.getKeyFrames().add(new KeyFrame(Duration.seconds(blend.seconds()),
                    new KeyValue(poseAmount, blend.amount(), Interpolator.EASE_BOTH)));
            }
            emote.getKeyFrames().addAll(movementFrame(new Movement(EMOTE_END, 0, 0, 0)),
                new KeyFrame(Duration.seconds(gesture.accent()), event -> showAccent()));
            emote.setOnFinished(event -> emote = null);
            emote.playFromStart();
        }

        private KeyFrame movementFrame(Movement movement)
        {
            return new KeyFrame(Duration.seconds(movement.seconds()),
                new KeyValue(travel.xProperty(), movement.x(), Interpolator.EASE_BOTH),
                new KeyValue(travel.yProperty(), movement.y(), Interpolator.EASE_BOTH),
                new KeyValue(tilt.angleProperty(), movement.lean(), Interpolator.EASE_BOTH));
        }

        private void showAccent()
        {
            Point2D prop = motion.localToParent(actor.localToParent(atX(musician.accentX), atY(musician.accentY)));
            activeAccents.removeIf(accent -> accent.getStatus() == Animation.Status.STOPPED);
            Animation accent = PodiumEmoteEffects.flash(accents, musician.effect, prop.getX(), prop.getY());
            activeAccents.add(accent);
            accent.play();
        }

        /** Keeps the current pose and effects in the closing frame. */
        void pause()
        {
            hit.setDisable(true);
            idle.pause();
            if(emote != null) emote.pause();
            for(Animation accent : activeAccents) accent.pause();
        }

        void stop()
        {
            idle.stop();
            if(emote != null) emote.stop();
            for(Animation accent : activeAccents) accent.stop();
            activeAccents.clear();
            accents.getChildren().clear();
        }
    }

    private static Group medal(Color metal)
    {
        Polygon ribbon = new Polygon(-13, -4, -6, -5, 0, 9, 6, -5, 13, -4, 5, 17, -5, 17);
        ribbon.setFill(new LinearGradient(0, 0, 1, 0, true, CycleMethod.NO_CYCLE,
            new Stop(0, Color.web("#511845")), new Stop(0.48, Color.web("#c050ad")),
            new Stop(1, Color.web("#3d2867"))));
        ribbon.setStroke(Color.web("#e2afd9"));
        ribbon.setStrokeWidth(0.7);
        Circle coin = new Circle(0, 17, 10.5, new LinearGradient(0, 0, 1, 1, true, CycleMethod.NO_CYCLE,
            new Stop(0, metal.interpolate(Color.WHITE, 0.66)), new Stop(0.42, metal),
            new Stop(1, metal.deriveColor(0, 1.16, 0.52, 1))));
        coin.setStroke(metal.interpolate(Color.WHITE, 0.62));
        coin.setStrokeWidth(1.2);
        Polygon star = new Polygon(0, 11, 2, 15, 6, 15.5, 3, 18, 3.6, 22, 0, 20.1,
            -3.6, 22, -3, 18, -6, 15.5, -2, 15);
        star.setFill(metal.deriveColor(0, 1.25, 0.47, 1));
        Group badge = new Group(ribbon, coin, star);
        badge.setMouseTransparent(true);
        return badge;
    }
}
