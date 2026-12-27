package ui.cutscene;

import java.io.IOException;
import java.util.Random;
import javafx.animation.AnimationTimer;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.scene.CacheHint;
import javafx.scene.Group;
import javafx.scene.SnapshotParameters;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.RadialGradient;
import javafx.scene.paint.Stop;
import javafx.scene.shape.Rectangle;
import javafx.scene.transform.Scale;
import javafx.stage.Stage;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.UnsupportedAudioFileException;
import ui.style.CutsceneArtwork;

/** The opening matchup's paddle salute, staged in a fixed widescreen arena. */
public final class OpeningIntro extends StackPane implements Cutscene
{
    private static final double WIDTH = 1280;
    private static final double HEIGHT = 720;
    private static final double FLOOR = 598;
    private static final double OUTSIDE = -150;
    private static final double MEETING_X = 500;
    // The ceremony's cues, in seconds from its first moving frame.
    private static final double WALK_IN = 0.37;
    private static final double MEET = 2.65;
    private static final double TURN = 4.76;
    private static final double WALK_OUT = 5.08;
    private static final double EXIT = 7.03;
    private static final double END = 7.18;
    private static final RadialGradient FOOT_SHADOW = new RadialGradient(0, 0, 0.5, 0.5, 0.5, true,
        CycleMethod.NO_CYCLE, new Stop(0, Color.rgb(3, 2, 16, 0.77)), new Stop(1, Color.TRANSPARENT));
    private static final Flash[] AUDIENCE_FLASHES = createFlashes();
    private static Image arenaImage;

    private final Runnable onFinished;
    private final Canvas action = new Canvas(WIDTH, HEIGHT);
    private final Group arena;
    private final Scale arenaScale = new Scale();
    private final OpeningAthlete left = new OpeningAthlete(true);
    private final OpeningAthlete right = new OpeningAthlete(false);
    private final Label leftName;
    private final Label rightName;
    private Clip crowd;
    private double elapsed;
    private boolean playRequested;
    private boolean paintReady;
    private boolean dismissed;

    private final AnimationTimer animation = new AnimationTimer()
    {
        private long previousFrame;

        @Override
        public void handle(long now)
        {
            if(previousFrame != 0)
            {
                // A stalled frame should not erase the paddle salute or the bow.
                elapsed += Math.min(0.075, (now - previousFrame) / 1_000_000_000.0);
                if(elapsed >= END) finishMotion();
                else drawFrame(elapsed);
            }
            previousFrame = now;
        }
    };

    /** Starts decoding the arena during tournament setup. */
    public static void preloadArena()
    {
        if(arenaImage == null)
            arenaImage = CutsceneArtwork.load(OpeningIntro.class, "opening-space-arena-band.png");
    }

    /** Waits for the backdrop before composing the frame that the window reveal will capture. */
    public static void whenArenaReady(Runnable action)
    {
        preloadArena();
        CutsceneArtwork.whenReady(action, arenaImage);
    }

    public OpeningIntro(String playerA, String playerB, Runnable onFinished)
    {
        this.onFinished = onFinished;
        setId("openingIntro");
        setAccessibleText("Opening ceremony. " + playerA + " versus " + playerB + ".");
        getStyleClass().add("opening-intro");
        setMinSize(0, 0);

        Canvas background = new Canvas(WIDTH, HEIGHT);
        background.getGraphicsContext2D().drawImage(arenaImage, 0, 0, WIDTH, HEIGHT);
        leftName = nameTag(playerA, "openingPlayerA", "opening-name-left");
        rightName = nameTag(playerB, "openingPlayerB", "opening-name-right");
        arena = new Group(background, action, leftName, rightName);
        arena.setClip(new Rectangle(WIDTH, HEIGHT));
        arena.setManaged(false);
        arena.setMouseTransparent(true);
        arena.getTransforms().add(arenaScale);
        getChildren().add(arena);
        drawFrame(0);
    }

    /** Prepares the crowd audio while the arena materializes. */
    @Override public void show(Stage window)
    {
        if(playRequested || dismissed) return;
        playRequested = true;
        Thread.startVirtualThread(this::loadCrowd);
        CutsceneReveal.show(window, this::startMotion);
    }

    /** Starts the entrance from the still frame used by the reveal. */
    private void startMotion()
    {
        if(dismissed) return;
        prepareNameTag(leftName);
        prepareNameTag(rightName);
        drawFrame(0);
        paintReady = true;
        startCrowd();
        animation.start();
    }

    /** Clears the arena before the transition returns control to the tournament. */
    private void finishMotion()
    {
        animation.stop();
        paintReady = false;
        // Closing the crowd clip can hold the mixer while the reverse cue is trying to start.
        Clip playing = crowd;
        if(playing != null) Thread.startVirtualThread(playing::stop);
        drawFrame(END);
        CutsceneReveal.close((Stage)getScene().getWindow(), this::dismiss);
    }

    @Override public void dismiss()
    {
        if(dismissed) return;
        dismissed = true;
        animation.stop();
        releaseCrowd();
        onFinished.run();
    }

    @Override
    protected void layoutChildren()
    {
        Insets frame = getInsets();
        double width = getWidth() - frame.getLeft() - frame.getRight();
        double height = getHeight() - frame.getTop() - frame.getBottom();
        double scale = Math.max(0, Math.min(width / WIDTH, height / HEIGHT));
        arenaScale.setX(scale);
        arenaScale.setY(scale);
        arena.setLayoutX(frame.getLeft() + (width - WIDTH * scale) / 2);
        arena.setLayoutY(frame.getTop() + (height - HEIGHT * scale) / 2);
        super.layoutChildren();
    }

    /**
     * Works out where the ceremony has got to and draws it. Every pose comes from the time alone, so a skipped
     * frame never leaves an athlete out of step.
     */
    private void drawFrame(double time)
    {
        GraphicsContext art = action.getGraphicsContext2D();
        art.clearRect(0, 0, WIDTH, HEIGHT);
        drawCrowd(art, time);

        double approach = travel(WALK_IN, MEET, time);
        double exit = travel(WALK_OUT, EXIT, time);
        double x = OUTSIDE + (MEETING_X - OUTSIDE) * (approach - exit);
        // The stride follows the distance walked, so the boots do not slide along the floor.
        double phaseDistance = (MEETING_X - OUTSIDE) * (time < WALK_OUT ? approach : exit);
        double phase = phaseDistance * Math.TAU / 136;
        double walkIn = ease(WALK_IN, WALK_IN + 0.16, time) * (1 - ease(MEET - 0.27, MEET, time));
        double walkOut = ease(WALK_OUT, WALK_OUT + 0.18, time) * (1 - ease(EXIT - 0.15, EXIT, time));
        double stride = Math.max(walkIn, walkOut);
        double facing = 1 - 2 * ease(TURN, WALK_OUT, time);
        // Use the same lowered-paddle walk as the Final, then raise the paddles at the mark.
        double salute = ease(MEET, MEET + 0.30, time) * (1 - ease(3.16, 3.48, time));
        double bow = ease(3.42, 3.94, time) * (1 - ease(4.16, 4.70, time));
        drawAthlete(art, left, leftName, x, facing, phase, stride, salute, bow);
        drawAthlete(art, right, rightName, WIDTH - x, -facing, phase + 0.5, stride, salute, bow);
    }

    /** Draws one athlete over their shadow, with their name following them through the bow. */
    private static void drawAthlete(GraphicsContext art, OpeningAthlete athlete, Label name, double x,
        double facing, double phase, double walk, double salute, double bow)
    {
        art.setFill(FOOT_SHADOW);
        art.fillOval(x - 62, FLOOR - 10, 124, 25);
        athlete.draw(art, x, FLOOR, facing, phase, walk, salute, bow);
        name.relocate(x - name.getWidth() / 2 + facing * bow * 12, FLOOR - 305 + bow * 20);
    }

    /** Creates a nameplate, which the ceremony places by itself. */
    private static Label nameTag(String name, String id, String side)
    {
        Label label = new Label(name);
        label.setId(id);
        label.getStyleClass().addAll("opening-name", side);
        label.setManaged(false);
        label.setCache(true);
        label.setCacheHint(CacheHint.SPEED);
        return label;
    }

    /** Sizes a nameplate and draws it ahead of time, so that the walk begins without a stutter. */
    private static void prepareNameTag(Label label)
    {
        label.applyCss();
        label.resize(Math.min(258, label.prefWidth(-1)), label.prefHeight(-1));
        label.layout();
        // Rasterize the two names while they are still clipped outside the arena.
        SnapshotParameters parameters = new SnapshotParameters();
        parameters.setFill(Color.TRANSPARENT);
        label.snapshot(parameters, null);
    }

    /** Goes smoothly from 0 to 1 between two times, and holds those values outside them. */
    private static double ease(double start, double end, double time)
    {
        double position = Math.clamp((time - start) / (end - start), 0, 1);
        return position * position * (3 - 2 * position);
    }

    /** Eases only half as much as {@link #ease}, which keeps a walk at a steady pace through its middle. */
    private static double travel(double start, double end, double time)
    {
        double position = Math.clamp((time - start) / (end - start), 0, 1);
        return 0.5 * (position + position * position * (3 - 2 * position));
    }

    /** Blinks camera flashes in the stands, fading them in and out with the ceremony. */
    private static void drawCrowd(GraphicsContext art, double time)
    {
        for(Flash flash : AUDIENCE_FLASHES)
        {
            double age = (time + flash.offset()) % flash.period();
            if(age > 0.25) continue;
            double alpha = (1 - age / 0.25) * ease(0.15, 0.6, time) * (1 - ease(6.7, END, time));
            art.setGlobalAlpha(alpha);
            art.setFill(flash.colour());
            art.fillOval(flash.x() - 2, flash.y() - 2, 4, 4);
            art.setGlobalAlpha(alpha * 0.36);
            art.fillOval(flash.x() - 5, flash.y() - 5, 10, 10);
        }
        art.setGlobalAlpha(1);
    }

    /** Scatters the flashes over three rows of the stands. The fixed seed puts them in the same places every time. */
    private static Flash[] createFlashes()
    {
        Random random = new Random(438711);
        Color[] colours = {Color.web("#baf5ff"), Color.web("#ff9aeb"), Color.web("#ffd67e")};
        Flash[] flashes = new Flash[32];
        for(int i = 0; i < flashes.length; i++)
        {
            double x = 18 + random.nextDouble() * (WIDTH - 36);
            double edge = Math.abs(x - WIDTH / 2) / (WIDTH / 2);
            // The rows of seats curve upward toward the sides of the arena.
            double y = 238 + (i % 3) * 105 - 72 * edge * edge + random.nextDouble() * 27;
            flashes[i] = new Flash(x, y, 1.6 + random.nextDouble() * 3.2, random.nextDouble() * 4.8,
                colours[i % colours.length]);
        }
        return flashes;
    }

    /** Loads the crowd away from the JavaFX thread, and starts it if the ceremony has already begun. */
    private void loadCrowd()
    {
        Clip clip = null;
        var source = OpeningIntro.class.getResource("/audio/opening-arena.wav");
        if(source == null) return;
        try(var audio = AudioSystem.getAudioInputStream(source))
        {
            clip = AudioSystem.getClip();
            clip.open(audio);
            Clip loaded = clip;
            Platform.runLater(() -> {
                if(dismissed) Thread.startVirtualThread(loaded::close);
                else
                {
                    crowd = loaded;
                    if(paintReady) startCrowd();
                }
            });
        }
        catch(IOException | UnsupportedAudioFileException | LineUnavailableException | IllegalArgumentException exception)
        {
            if(clip != null) clip.close();
        }
    }

    /** Starts the crowd from the moment the ceremony has reached, in case it finished loading late. */
    private void startCrowd()
    {
        if(crowd == null) return;
        long offset = Math.round(elapsed * 1_000_000);
        if(offset >= crowd.getMicrosecondLength()) return;
        crowd.setMicrosecondPosition(offset);
        crowd.start();
    }

    private void releaseCrowd()
    {
        Clip playing = crowd;
        if(playing == null) return;
        crowd = null;
        Thread.startVirtualThread(playing::close);
    }

    private record Flash(double x, double y, double period, double offset, Color colour) {}
}
