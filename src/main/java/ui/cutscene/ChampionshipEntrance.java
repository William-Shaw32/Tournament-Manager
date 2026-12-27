package ui.cutscene;

import javafx.animation.AnimationTimer;
import javafx.geometry.Rectangle2D;
import javafx.scene.CacheHint;
import javafx.scene.Group;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Label;
import javafx.scene.effect.ColorAdjust;
import javafx.scene.effect.DropShadow;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.RadialGradient;
import javafx.scene.paint.Stop;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.Font;
import javafx.scene.text.Text;
import javafx.scene.transform.Scale;
import ui.style.CutsceneArtwork;

/** The championship walk-in and paddle ceremony, staged in the opening arena. */
public final class ChampionshipEntrance extends Pane
{
    private static final double WIDTH = 1280;
    private static final double HEIGHT = 720;
    private static final double FLOOR = 610;
    private static final double OFFSTAGE = -150;
    private static final double MARK = 504;
    // The ceremony's cues, in seconds. Each is set from the one before it, so moving one carries the rest along.
    private static final double WALK_IN = 0.37;
    private static final double ARRIVE = WALK_IN + 2.28;
    private static final double LEFT_SPOTLIGHT = ARRIVE + 0.40;
    private static final double RIGHT_SPOTLIGHT = LEFT_SPOTLIGHT + 3.18;
    private static final double BOTH_SPOTLIGHTS = RIGHT_SPOTLIGHT + 3.22;
    private static final double LEFT_WAVE = LEFT_SPOTLIGHT + 0.58;
    private static final double RIGHT_WAVE = RIGHT_SPOTLIGHT + 0.60;
    private static final double WAVE_LIFT = 0.55;
    private static final double SALUTE = BOTH_SPOTLIGHTS + 0.42;
    private static final double SALUTE_END = SALUTE + 1.38;
    private static final double BOW = SALUTE_END + 0.06;
    private static final double BOW_END = BOW + 1.28;
    private static final double TURN = BOW_END + 0.06;
    private static final double WALK_OFF = TURN + 0.46;
    private static final double EXIT = WALK_OFF + 1.95;
    private static final double READY = EXIT + 0.30;
    private static final Color CYAN = Color.web("#9fecff");
    private static final Color WARM = Color.web("#ffe0ac");
    private static final RadialGradient LEFT_POOL = glow(CYAN, 0.82, 0.22);
    private static final RadialGradient RIGHT_POOL = glow(WARM, 0.82, 0.22);
    private static final RadialGradient LEFT_SPILL = glow(CYAN, 0.24, 0.07);
    private static final RadialGradient RIGHT_SPILL = glow(WARM, 0.23, 0.07);
    private static final RadialGradient FOOT_SHADOW = glow(Color.web("#080717"), 0.81, 0.25);

    private static Artwork artwork;

    /** The images that make up the arena and its Zeppelin. */
    private static final class Artwork
    {
        final Image arena = CutsceneArtwork.load(ChampionshipEntrance.class, "opening-space-arena.png");
        final Image band = CutsceneArtwork.load(ChampionshipEntrance.class, "final-ledge-musicians.png");
        final Image ship = CutsceneArtwork.load(ChampionshipEntrance.class, "final-zeppelin.png");
    }

    /** Starts decoding the Final's artwork while the tournament is in progress. */
    public static void preloadArtwork()
    {
        if(artwork == null) artwork = new Artwork();
    }

    /** Waits for the images before the electric reveal captures the arena. */
    public static void whenArtworkReady(Runnable action)
    {
        preloadArtwork();
        CutsceneArtwork.whenReady(action, artwork.arena, artwork.band, artwork.ship);
    }

    private final Runnable onReady;
    private final Group theater = new Group();
    private final Scale theaterScale = new Scale(1, 1, 0, 0);
    private final Rectangle dimmer = new Rectangle(WIDTH, HEIGHT, Color.web("#070718"));
    private final Canvas band = ledgeBand();
    private final Canvas lighting = new Canvas(WIDTH, HEIGHT);
    private final Zeppelin zeppelin = new Zeppelin();
    private final Performer left;
    private final Performer right;
    private final ChampionshipAudio audio = new ChampionshipAudio();
    private double elapsed;
    private boolean requested;
    private boolean ready;
    private boolean stopped;

    private final AnimationTimer animation = new AnimationTimer()
    {
        private long previousPulse;

        @Override public void handle(long now)
        {
            double before = elapsed;
            if(previousPulse != 0)
                elapsed += Math.min(0.075, (now - previousPulse) / 1_000_000_000.0);
            previousPulse = now;
            drawFrame(elapsed);
            if(crossed(before, elapsed, LEFT_SPOTLIGHT)) audio.cheer(0);
            if(crossed(before, elapsed, RIGHT_SPOTLIGHT)) audio.cheer(1);
            if(crossed(before, elapsed, BOTH_SPOTLIGHTS)) audio.cheer(2);
            double cheerLevel = 0.30 * ease(LEFT_SPOTLIGHT, LEFT_SPOTLIGHT + 0.65, elapsed)
                + 0.46 * ease(BOTH_SPOTLIGHTS, BOTH_SPOTLIGHTS + 0.85, elapsed);
            audio.setCheerLevel(cheerLevel * (1 - ease(EXIT, EXIT + 0.60, elapsed)));
            if(!ready && elapsed >= READY)
            {
                ready = true;
                onReady.run();
            }
        }
    };

    public ChampionshipEntrance(String playerA, String playerB, Runnable onReady)
    {
        this.onReady = onReady;
        setMinSize(0, 0);
        setId("championshipEntrance");
        setAccessibleText("Final. " + playerA + " versus " + playerB + ".");
        getStyleClass().add("championship-entrance");
        theater.setManaged(false);
        theater.setMouseTransparent(true);
        theater.setClip(new Rectangle(WIDTH, HEIGHT));
        theater.getTransforms().add(theaterScale);

        left = new Performer(playerA, true);
        right = new Performer(playerB, false);
        ImageView arena = new ImageView(artwork.arena);
        arena.setFitWidth(WIDTH);
        arena.setFitHeight(HEIGHT);
        theater.getChildren().addAll(arena, dimmer, zeppelin.view, band, lighting,
            left.canvas, right.canvas, left.name, right.name);
        getChildren().add(theater);
        drawFrame(0);
    }

    /** Starts the entrance once the sweep has cleared and the crowd tracks are loaded. */
    public void play()
    {
        if(requested || stopped) return;
        requested = true;
        audio.startWhenReady(this::startMotion);
    }

    /** Begins the ceremony from the still frame that the sweep revealed. */
    private void startMotion()
    {
        if(stopped) return;
        left.prepareName();
        right.prepareName();
        audio.startCrowd();
        animation.start();
    }

    /** Keeps the closing image still and releases the mixer for the reverse cue. */
    public void pause()
    {
        animation.stop();
        audio.pause();
    }

    /** Ends the entrance for good and releases its sounds. */
    public void stop()
    {
        if(stopped) return;
        stopped = true;
        animation.stop();
        audio.close();
    }

    @Override protected void layoutChildren()
    {
        double scale = Math.min(getWidth() / WIDTH, getHeight() / HEIGHT);
        theaterScale.setX(scale);
        theaterScale.setY(scale);
        theater.setLayoutX((getWidth() - WIDTH * scale) / 2);
        theater.setLayoutY((getHeight() - HEIGHT * scale) / 2);
    }

    /** Seats two of the musicians on the ledge of the arena. */
    private static Canvas ledgeBand()
    {
        Canvas ledge = new Canvas(WIDTH, 212);
        GraphicsContext art = ledge.getGraphicsContext2D();
        // Seat anchors land on the top rim; the boots are below it on the seating poses.
        art.drawImage(artwork.band, 0, 182, 512, 724, 241, 111, 34, 48);
        art.drawImage(artwork.band, 1024, 152, 512, 754, 972, 100, 34, 50);
        return ledge;
    }

    /**
     * Works out where the ceremony has got to and draws it. Every pose comes from the time alone, so a skipped
     * frame never leaves an athlete out of step.
     */
    private void drawFrame(double time)
    {
        double approach = travel(WALK_IN, ARRIVE, time);
        double departure = travel(WALK_OFF, EXIT, time);
        double x = OFFSTAGE + (MARK - OFFSTAGE) * (approach - departure);
        // The stride follows the distance walked, so the boots do not slide along the floor.
        double distance = (MARK - OFFSTAGE) * (time < WALK_OFF ? approach : departure);
        double phase = distance * Math.TAU / 136;
        double walk = Math.max(envelope(WALK_IN, 0.16, ARRIVE, 0.27, time),
            envelope(WALK_OFF, 0.18, EXIT, 0.15, time));
        double facing = Math.cos(Math.PI * ease(TURN, WALK_OFF, time));
        double first = envelope(LEFT_SPOTLIGHT, 0.48, RIGHT_SPOTLIGHT - 0.16, 0.43, time);
        double second = ease(RIGHT_SPOTLIGHT, RIGHT_SPOTLIGHT + 0.52, time);
        double together = ease(BOTH_SPOTLIGHTS, BOTH_SPOTLIGHTS + 0.62, time);
        double fadeOut = 1 - ease(EXIT - 0.32, EXIT + 0.23, time);
        double leftLight = Math.max(first, together) * fadeOut;
        double rightLight = second * fadeOut;
        // Each of these goes from 0 to 1 and back as its pose is taken up and let go.
        double leftWave = envelope(LEFT_WAVE, WAVE_LIFT, LEFT_WAVE + 1.96, WAVE_LIFT, time);
        double rightWave = envelope(RIGHT_WAVE, WAVE_LIFT, RIGHT_WAVE + 2.12, WAVE_LIFT, time);
        double salute = envelope(SALUTE, 0.55, SALUTE_END, 0.32, time);
        double bow = envelope(BOW, 0.52, BOW_END, 0.54, time);

        dimmer.setOpacity(0.78 - 0.10 * Math.max(leftLight, rightLight) - 0.085 * together);
        band.setOpacity(0.39 + 0.13 * together);
        zeppelin.render(time);
        // Once the athletes have left, only the Zeppelin keeps drifting.
        if(!ready)
        {
            GraphicsContext art = lighting.getGraphicsContext2D();
            art.clearRect(0, 0, WIDTH, HEIGHT);
            drawLight(art, x, leftLight, LEFT_SPILL, LEFT_POOL);
            drawLight(art, WIDTH - x, rightLight, RIGHT_SPILL, RIGHT_POOL);
            left.render(x, facing, phase, walk, salute, bow, leftWave, (time - LEFT_WAVE - WAVE_LIFT) * Math.TAU * 1.10, leftLight);
            right.render(WIDTH - x, -facing, phase + 0.55, walk, salute, bow, rightWave,
                (time - RIGHT_WAVE - WAVE_LIFT) * Math.TAU * 1.10, rightLight);
            left.showName(x, bow, Math.max(first, together));
            right.showName(WIDTH - x, bow, second);
        }
    }

    /** Lights one athlete with a glow behind them and a pool on the floor. Their shadow stays faintly in the dark. */
    private static void drawLight(GraphicsContext art, double x, double intensity, RadialGradient spill, RadialGradient pool)
    {
        if(x < -190 || x > WIDTH + 190) return;
        art.setGlobalAlpha(intensity);
        art.setFill(spill);
        art.fillOval(x - 160, FLOOR - 310, 320, 356);
        art.setFill(pool);
        art.fillOval(x - 148, FLOOR - 32, 296, 80);
        art.setGlobalAlpha(0.36 + 0.57 * intensity);
        art.setFill(FOOT_SHADOW);
        art.fillOval(x - 57, FLOOR - 10, 114, 24);
        art.setGlobalAlpha(1);
    }

    /** A light that is brightest in the middle and gone by its edge. */
    private static RadialGradient glow(Color tint, double center, double spill)
    {
        return new RadialGradient(0, 0, 0.5, 0.5, 0.5, true, CycleMethod.NO_CYCLE,
            new Stop(0, tint.deriveColor(0, 1, 1, center)),
            new Stop(0.54, tint.deriveColor(0, 1, 1, spill)), new Stop(1, Color.TRANSPARENT));
    }

    /** Whether a cue fell between two frames, so that it is acted on exactly once. */
    private static boolean crossed(double before, double after, double mark) { return before < mark && after >= mark; }

    /** Goes smoothly from 0 to 1 between two times, and holds those values outside them. */
    private static double ease(double start, double end, double time)
    {
        double t = Math.clamp((time - start) / (end - start), 0, 1);
        return t * t * (3 - 2 * t);
    }

    /** Eases only half as much as {@link #ease}, which keeps a walk at a steady pace through its middle. */
    private static double travel(double start, double end, double time)
    {
        double t = Math.clamp((time - start) / (end - start), 0, 1);
        return (t + ease(start, end, time)) * 0.5;
    }

    /** Rises from 0 to 1 at the start, holds, and falls back to 0 by the end. */
    private static double envelope(double start, double rise, double end, double fall, double time)
    {
        return ease(start, start + rise, time) * (1 - ease(end - fall, end, time));
    }

    /** One finalist, with the light falling on them and their nameplate. */
    private static final class Performer
    {
        private static final double SIZE = 340;
        private static final double BASELINE = 326;
        private final Canvas canvas = new Canvas(SIZE, SIZE);
        private final Label name;
        private final ColorAdjust stageLight = new ColorAdjust();
        private final OpeningAthlete athlete;

        Performer(String player, boolean left)
        {
            athlete = new OpeningAthlete(left);
            canvas.setLayoutY(FLOOR - BASELINE);
            canvas.setEffect(stageLight);
            name = new Label(player);
            name.setId(left ? "championshipPlayerA" : "championshipPlayerB");
            name.setManaged(false);
            name.setCache(true);
            name.setCacheHint(CacheHint.SPEED);
            name.getStyleClass().addAll("championship-name", left ? "championship-name-left" : "championship-name-right");
            name.setOpacity(0);
        }

        /** Sizes the nameplate, since nothing else lays it out. */
        void prepareName()
        {
            name.applyCss();
            name.resize(Math.min(257, name.prefWidth(-1)), name.prefHeight(-1));
            name.layout();
        }

        /** Draws the athlete where they stand, dark and washed out until their spotlight reaches them. */
        void render(double x, double facing, double phase, double walk, double salute, double bow, double wave,
            double wavePhase, double light)
        {
            boolean visible = x >= -135 && x <= WIDTH + 135;
            canvas.setVisible(visible);
            if(!visible) return;
            canvas.setLayoutX(x - SIZE / 2);
            stageLight.setBrightness(-0.78 + 0.83 * light);
            stageLight.setSaturation(-0.51 + 0.51 * light);
            GraphicsContext art = canvas.getGraphicsContext2D();
            art.clearRect(0, 0, SIZE, SIZE);
            athlete.draw(art, SIZE / 2, BASELINE, facing, phase, walk, salute, bow, wave, wavePhase);
        }

        void showName(double x, double bow, double light)
        {
            name.setOpacity(light);
            name.relocate(x - name.getWidth() / 2, FLOOR - 310 + 18 * bow);
        }
    }

    /** The airship drifting over the arena, with the round's name on its side and a guitarist riding on top. */
    private static final class Zeppelin
    {
        private static final double SHIP_WIDTH = 496;
        private final Group view = new Group();
        private final ImageView body = new ImageView(artwork.ship);
        private final Text sign = new Text("FINAL");

        Zeppelin()
        {
            body.setViewport(new Rectangle2D(0, 227, 1536, 565));
            body.setFitWidth(SHIP_WIDTH);
            body.setPreserveRatio(true);
            body.setEffect(new ColorAdjust(0, 0, -0.14, 0));
            sign.setFont(Font.font("Gill Sans Ultra Bold", 43));
            sign.setX(0.523 * SHIP_WIDTH - sign.getLayoutBounds().getWidth() / 2);
            sign.setY(111);
            sign.setFill(new LinearGradient(0, 0, 0, 1, true, CycleMethod.NO_CYCLE,
                new Stop(0, Color.web("#fff8ce")), new Stop(0.48, Color.web("#ffe368")),
                new Stop(1, Color.web("#e8a947"))));
            sign.setEffect(new DropShadow(19, Color.web("#ffb759")));
            sign.setCache(true);
            sign.setCacheHint(CacheHint.SPEED);

            ImageView guitarist = new ImageView(artwork.band);
            guitarist.setViewport(new Rectangle2D(512, 182, 512, 724));
            guitarist.setFitHeight(66);
            guitarist.setPreserveRatio(true);
            // The hips sit on the hull while the boots hang over the near side.
            guitarist.setX(140);
            guitarist.setY(22);
            view.getChildren().addAll(body, sign, guitarist);
        }

        /** Drifts slowly forward while swaying, slowly enough never to draw the eye from the athletes. */
        void render(double time)
        {
            view.setLayoutX(336 + 94 * ease(0, 21.5, time) + 8 * Math.sin(time * 0.23));
            view.setLayoutY(5 + 7 * Math.sin(time * 0.27));
        }
    }
}
