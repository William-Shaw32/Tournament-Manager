package ui.scoreboard;

import java.util.List;
import javafx.animation.AnimationTimer;
import javafx.event.EventHandler;
import javafx.geometry.Bounds;
import javafx.geometry.Rectangle2D;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Spinner;
import javafx.scene.effect.BlendMode;
import javafx.scene.effect.DropShadow;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.InputEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Stop;
import javafx.scene.shape.Rectangle;
import javafx.scene.transform.Transform;
import ui.motion.SpinnerMotion;
import ui.style.LightRibbons;
import ui.style.PlayerBackgrounds;

/**
 * Plays the change between games over the scoreboard: winner flare, old game out, new game in.
 * The real scoreboard updates immediately underneath, so this layer never holds tournament state.
 */
final class ScoreboardTransition
{
    static final double FLARE_MILLIS = 380;
    private static final double FLARE_MARGIN = 52;
    private static final int FLARE_SPARKS = 22;
    private static final Color SPARK_CYAN = Color.web("#61edff");
    private static final Color SPARK_PINK = Color.web("#f650d0");
    private static final double UNLOAD_MILLIS = 200;
    // Reserved beat between the games, where a standings animation can be added later.
    private static final double BETWEEN_GAMES_MILLIS = 30;
    private static final double LOAD_MILLIS = 260;
    // Lets the eye return to the scoreboard after a cutscene closes.
    private static final double AFTER_CUTSCENE_MILLIS = 120;
    private static final double SCORE_FADE_MILLIS = 120;
    private static final double SWEEP_FEATHER = 64;
    private static final double RIBBON_SCALE = 1.7;
    private static final Stop OPAQUE = new Stop(0, Color.WHITE);
    private static final Stop CLEAR = new Stop(1, Color.TRANSPARENT);

    /** How the scoreboard looked at the moment End Game was accepted. */
    record FinishedGame(Image firstCard, Image firstScore, Color firstColour,
        Image secondCard, Image secondScore, Color secondColour, boolean firstWon, boolean secondWon) {}

    private final StackPane root;
    private final Group overlay = new Group();
    private final Face first;
    private final Face second;
    private final AnimationTimer animation = new AnimationTimer()
    {
        @Override public void handle(long now) { frame(); }
    };
    private final EventHandler<InputEvent> blockControls = event -> {
        if(isUnloading()) event.consume();
    };
    private final EventHandler<InputEvent> blockScreen = event -> {
        if(isUnloading() && this.handoff != null) event.consume();
    };

    private boolean playing;
    private boolean loadsGame;
    private boolean loadOnly;
    private boolean waitOnly;
    private double holdUntil;
    private long startedAt;
    private Runnable handoff;

    ScoreboardTransition(StackPane root, Label firstCard, Spinner<Integer> firstScore,
        Label secondCard, Spinner<Integer> secondScore, Button endGame)
    {
        this.root = root;
        first = new Face(firstCard, firstScore);
        second = new Face(secondCard, secondScore);
        overlay.setManaged(false);
        overlay.setAutoSizeChildren(false);
        overlay.setMouseTransparent(true);
        overlay.setVisible(false);
        overlay.getChildren().addAll(first.layer, first.score, second.layer, second.score);
        root.getChildren().add(overlay);
        for(Node control : List.of(firstScore, secondScore, endGame))
            control.addEventFilter(InputEvent.ANY, blockControls);
        root.addEventFilter(InputEvent.ANY, blockScreen);
    }

    boolean isPlaying() { return playing; }

    private boolean isUnloading()
    {
        return playing && !loadOnly && elapsed() < (loadsGame ? unloadedAt() : endsAt());
    }

    private double elapsed() { return (System.nanoTime() - startedAt) / 1_000_000.0; }

    private static double unloadedAt() { return FLARE_MILLIS + UNLOAD_MILLIS; }

    private double endsAt()
    {
        if(waitOnly) return holdUntil;
        return loadsGame ? unloadedAt() + BETWEEN_GAMES_MILLIS + LOAD_MILLIS : Math.max(unloadedAt(), holdUntil);
    }

    /** Copies a game that is leaving the scoreboard because it was reordered, with no winner to celebrate. */
    FinishedGame capture(Color firstColour, Color secondColour)
    {
        return capture(firstColour, secondColour, false, false);
    }

    /** Copies the finished game before the real scoreboard changes. */
    FinishedGame capture(Color firstColour, Color secondColour, boolean firstWon)
    {
        return capture(firstColour, secondColour, firstWon, !firstWon);
    }

    /** Takes pictures of both cards and scores, or returns null when the window is not showing. */
    private FinishedGame capture(Color firstColour, Color secondColour, boolean firstWon, boolean secondWon)
    {
        Scene scene = root.getScene();
        if(scene == null || scene.getWindow() == null || !scene.getWindow().isShowing()) return null;
        // A score still crossfading is captured as it finally reads.
        SpinnerMotion.settle(first.spinner);
        SpinnerMotion.settle(second.spinner);
        return new FinishedGame(snapshot(first.card), snapshot(first.spinner.getEditor()), firstColour,
            snapshot(second.card), snapshot(second.spinner.getEditor()), secondColour, firstWon, secondWon);
    }

    /**
     * Plays the change between games
     * @param finished The captured game, or null when the window is not showing
     * @param nextFirst The first player's colour in the new game, or null when no game loads
     * @param nextSecond The second player's colour in the new game, or null when no game loads
     * @param afterUnload A cutscene to open once the old game has left, or null
     */
    void play(FinishedGame finished, Color nextFirst, Color nextSecond, Runnable afterUnload)
    {
        play(finished, nextFirst, nextSecond, afterUnload, 0);
    }

    /**
     * Plays the change between games, keeping the empty scoreboard up until another animation is done
     * @param holdUntilMillis The earliest time after the start that a waiting cutscene may open
     */
    void play(FinishedGame finished, Color nextFirst, Color nextSecond, Runnable afterUnload, double holdUntilMillis)
    {
        holdUntil = holdUntilMillis;
        if(finished == null)
        {
            if(afterUnload != null) afterUnload.run();
            return;
        }
        loadOnly = false;
        loadsGame = nextFirst != null && nextSecond != null;
        handoff = afterUnload;
        first.prepare(finished.firstCard(), finished.firstScore(), finished.firstColour(), nextFirst,
            finished.firstWon(), finished.secondWon());
        second.prepare(finished.secondCard(), finished.secondScore(), finished.secondColour(), nextSecond,
            finished.secondWon(), finished.firstWon());
        overlay.setVisible(true);
        overlay.toFront();
        playing = true;
        // Without a winner there is no flare to wait for.
        double beginAt = finished.firstWon() || finished.secondWon() ? 0 : FLARE_MILLIS;
        startedAt = System.nanoTime() - (long)(beginAt * 1_000_000);
        // Cover the updated scoreboard before this pulse renders it.
        paint(beginAt);
        animation.start();
    }

    /** Sweeps a game onto empty cards after a cutscene. The score controls stay usable throughout. */
    void playLoad(Color firstColour, Color secondColour)
    {
        finish();
        Scene scene = root.getScene();
        if(scene == null || scene.getWindow() == null || !scene.getWindow().isShowing()) return;
        loadOnly = true;
        holdUntil = 0;
        loadsGame = true;
        first.prepare(null, null, null, firstColour, false, false);
        second.prepare(null, null, null, secondColour, false, false);
        overlay.setVisible(true);
        overlay.toFront();
        playing = true;
        double beginAt = unloadedAt() + BETWEEN_GAMES_MILLIS - AFTER_CUTSCENE_MILLIS;
        startedAt = System.nanoTime() - (long)(beginAt * 1_000_000);
        // Cover the loaded scoreboard before this pulse renders it.
        paint(beginAt);
        animation.start();
    }

    /** Holds the main screen without drawing anything, then opens a cutscene. */
    void waitThen(double millis, Runnable next)
    {
        finish();
        Scene scene = root.getScene();
        if(scene == null || scene.getWindow() == null || !scene.getWindow().isShowing())
        {
            next.run();
            return;
        }
        waitOnly = true;
        loadOnly = false;
        loadsGame = false;
        holdUntil = millis;
        handoff = next;
        playing = true;
        startedAt = System.nanoTime();
        animation.start();
    }

    /** Ends the transition now and opens any cutscene that was waiting for it. */
    void finish()
    {
        if(!playing) return;
        playing = false;
        waitOnly = false;
        animation.stop();
        first.reset();
        second.reset();
        overlay.setVisible(false);
        Runnable next = handoff;
        handoff = null;
        Scene scene = root.getScene();
        if(next != null && scene != null && scene.getWindow() != null && scene.getWindow().isShowing()) next.run();
    }

    /** Paints the next frame, or finishes when the time is up or the window has closed. */
    private void frame()
    {
        Scene scene = root.getScene();
        double time = elapsed();
        if(scene == null || scene.getWindow() == null || !scene.getWindow().isShowing() || time >= endsAt())
        {
            finish();
            return;
        }
        if(!waitOnly) paint(time);
    }

    private void paint(double time)
    {
        first.paint(time);
        second.paint(time);
    }

    /** Takes a picture of a control at the screen's own resolution. */
    private static Image snapshot(Region node)
    {
        double scaleX = node.getScene().getWindow().getOutputScaleX();
        double scaleY = node.getScene().getWindow().getOutputScaleY();
        SnapshotParameters parameters = new SnapshotParameters();
        parameters.setFill(Color.TRANSPARENT);
        parameters.setTransform(Transform.scale(scaleX, scaleY));
        // A node's snapshot is positioned in its parent's coordinates.
        Bounds area = node.localToParent(node.getLayoutBounds());
        parameters.setViewport(new Rectangle2D(area.getMinX() * scaleX, area.getMinY() * scaleY,
            Math.ceil(area.getWidth() * scaleX), Math.ceil(area.getHeight() * scaleY)));
        return node.snapshot(parameters, null);
    }

    private static double ease(double progress) { return progress * progress * (3 - 2 * progress); }

    private static Color glowOf(Color colour) { return colour.interpolate(Color.WHITE, 0.22); }

    /** The animated layer for one player's card and score. */
    private final class Face
    {
        private final Label card;
        private final Spinner<Integer> spinner;
        private final Group layer = new Group();
        private final ImageView empty = new ImageView();
        private final ImageView old = new ImageView();
        private final ImageView score = new ImageView();
        private final Canvas light = new Canvas();
        private final Canvas flare = new Canvas();
        private final Rectangle emptyMask = new Rectangle();
        private final Rectangle oldMask = new Rectangle();
        private Color oldColour;
        private Color nextColour;
        private boolean won;
        private boolean lost;
        private final DropShadow cardGlow = new DropShadow();
        private final DropShadow scoreGlow = new DropShadow();

        Face(Label card, Spinner<Integer> spinner)
        {
            this.card = card;
            this.spinner = spinner;
            layer.setAutoSizeChildren(false);
            flare.setBlendMode(BlendMode.ADD);
            flare.setLayoutX(-FLARE_MARGIN);
            flare.setLayoutY(-FLARE_MARGIN);
            cardGlow.setSpread(0.34);
            scoreGlow.setSpread(0.3);
            layer.getChildren().addAll(empty, old, flare, light);
        }

        /** Sets up the pictures for one change and hides the real score behind them. */
        void prepare(Image cardImage, Image scoreImage, Color oldColour, Color nextColour, boolean won, boolean lost)
        {
            this.oldColour = oldColour;
            this.nextColour = nextColour;
            this.won = won;
            this.lost = lost;
            old.setImage(cardImage);
            score.setImage(scoreImage);
            empty.setImage(emptyCard());
            SpinnerMotion.settle(spinner);
            spinner.getEditor().setOpacity(0);
        }

        /** Takes a picture of an empty card, to show between the two games. */
        private Image emptyCard()
        {
            Region surface = new Region();
            surface.setBackground(PlayerBackgrounds.emptyScoreCardBackground());
            double width = card.getWidth();
            double height = card.getHeight();
            surface.resize(width, height);
            double scaleX = card.getScene().getWindow().getOutputScaleX();
            double scaleY = card.getScene().getWindow().getOutputScaleY();
            SnapshotParameters parameters = new SnapshotParameters();
            parameters.setFill(Color.TRANSPARENT);
            parameters.setTransform(Transform.scale(scaleX, scaleY));
            parameters.setViewport(new Rectangle2D(0, 0, Math.ceil(width * scaleX), Math.ceil(height * scaleY)));
            return surface.snapshot(parameters, null);
        }

        /** Clears the pictures away, leaving the real card and score. */
        void reset()
        {
            spinner.getEditor().setOpacity(1);
            settleFlare();
            old.setOpacity(1);
            old.setImage(null);
            empty.setImage(null);
            score.setImage(null);
            old.setClip(null);
            empty.setClip(null);
            light.getGraphicsContext2D().clearRect(0, 0, light.getWidth(), light.getHeight());
            flare.getGraphicsContext2D().clearRect(0, 0, flare.getWidth(), flare.getHeight());
        }

        /**
         * Draws this card at a time in the change. The winner flares, the old card is swept away from right to left
         * to show the empty one, and the new card is swept in from left to right.
         */
        void paint(double time)
        {
            Bounds bounds = root.sceneToLocal(card.localToScene(card.getLayoutBounds()));
            double width = bounds.getWidth();
            double height = bounds.getHeight();
            layer.setLayoutX(bounds.getMinX());
            layer.setLayoutY(bounds.getMinY());
            for(ImageView view : List.of(empty, old))
            {
                view.setFitWidth(width);
                view.setFitHeight(height);
            }
            if(light.getWidth() != width) light.setWidth(width);
            if(light.getHeight() != height) light.setHeight(height);
            if(flare.getWidth() != width + 2 * FLARE_MARGIN) flare.setWidth(width + 2 * FLARE_MARGIN);
            if(flare.getHeight() != height + 2 * FLARE_MARGIN) flare.setHeight(height + 2 * FLARE_MARGIN);
            GraphicsContext art = light.getGraphicsContext2D();
            art.clearRect(0, 0, width, height);
            paintFlare(time, width, height);

            double unloadStart = FLARE_MILLIS;
            double unload = loadOnly ? 1 : Math.clamp((time - unloadStart) / UNLOAD_MILLIS, 0, 1);
            double loadStart = unloadedAt() + BETWEEN_GAMES_MILLIS;
            double load = Math.clamp((time - loadStart) / LOAD_MILLIS, 0, 1);
            if(unload < 1)
            {
                double revealed = 1 - ease(unload);
                double head = -18 + (width + 36) * revealed;
                old.setVisible(true);
                empty.setVisible(true);
                empty.setClip(null);
                if(unload > 0) mask(old, oldMask, head + 22, width, height, false);
                else old.setClip(null);
                if(unload > 0) ribbons(art, width, height, head, revealed, oldColour);
            }
            else
            {
                old.setVisible(false);
                empty.setVisible(loadsGame ? load < 1 : true);
                if(loadsGame && load > 0)
                {
                    double revealed = ease(load);
                    double head = -18 + (width + 36) * revealed;
                    mask(empty, emptyMask, head - 22, width, height, true);
                    ribbons(art, width, height, head, revealed, nextColour);
                }
                else empty.setClip(null);
            }
            paintScore(time, unloadStart);
        }

        /** Lights up the winner's card, which swells and throws off sparks, while the loser's card dims. */
        private void paintFlare(double time, double width, double height)
        {
            GraphicsContext art = flare.getGraphicsContext2D();
            art.clearRect(0, 0, flare.getWidth(), flare.getHeight());
            double progress = time / FLARE_MILLIS;
            // The loser steps back so the eye goes straight to the winner.
            if(lost) old.setOpacity(1 - 0.48 * ease(Math.min(1, progress / 0.2)));
            if(!won || progress >= 1)
            {
                settleFlare();
                return;
            }
            // The light catches quickly and fades slowly. The swell peaks a little later and is over sooner.
            double ignite = progress < 0.12 ? ease(progress / 0.12) : Math.pow(1 - (progress - 0.12) / 0.88, 1.6);
            double punch = progress < 0.2 ? ease(progress / 0.2) : 1 - ease(Math.min(1, (progress - 0.2) / 0.6));
            Color bright = glowOf(oldColour).interpolate(Color.WHITE, 0.3);

            layer.setScaleX(1 + 0.045 * punch);
            layer.setScaleY(1 + 0.045 * punch);
            cardGlow.setColor(bright.deriveColor(0, 1, 1, 0.95 * ignite));
            cardGlow.setRadius(14 + 34 * ignite);
            old.setEffect(cardGlow);
            score.setScaleX(1 + 0.26 * punch);
            score.setScaleY(1 + 0.26 * punch);
            scoreGlow.setColor(bright.deriveColor(0, 1, 1, ignite));
            scoreGlow.setRadius(8 + 18 * ignite);
            score.setEffect(scoreGlow);

            art.save();
            art.translate(FLARE_MARGIN, FLARE_MARGIN);
            art.setGlobalAlpha(0.72 * ignite);
            art.setFill(new LinearGradient(0, 0, 1, 0, true, CycleMethod.NO_CYCLE,
                new Stop(0, bright), new Stop(0.55, bright.deriveColor(0, 1, 1, 0.62)),
                new Stop(1, bright.deriveColor(0, 1, 1, 0.3))));
            art.fillRoundRect(0, 0, width, height, 22, 22);

            // A bright streak crosses the card.
            double sweep = -0.3 * width + 1.6 * width * ease(Math.min(1, progress / 0.62));
            art.setGlobalAlpha(Math.min(1, 1.5 * (1 - progress)));
            art.setFill(new LinearGradient(sweep - 95, 0, sweep + 65, height * 0.55, false, CycleMethod.NO_CYCLE,
                new Stop(0, Color.TRANSPARENT), new Stop(0.5, Color.WHITE), new Stop(1, Color.TRANSPARENT)));
            art.fillRoundRect(0, 0, width, height, 22, 22);

            art.setGlobalAlpha(ignite);
            art.setStroke(Color.WHITE);
            art.setLineWidth(3);
            art.strokeRoundRect(1.5, 1.5, width - 3, height - 3, 20, 20);
            paintSparks(art, progress, width, height, bright);
            art.restore();
        }

        /**
         * Throws small stars outward from the edge of the card. Each one's path comes from its number, so the burst
         * looks random but is the same every time.
         */
        private void paintSparks(GraphicsContext art, double progress, double width, double height, Color bright)
        {
            double perimeter = 2 * (width + height);
            for(int i = 0; i < FLARE_SPARKS; i++)
            {
                double life = (progress - (i % 4) * 0.025) / (0.62 + (i % 5) * 0.07);
                if(life <= 0 || life >= 1) continue;
                // Steps of the golden ratio spread the sparks evenly around the edge without a visible pattern.
                double along = (i * 0.618034 % 1) * perimeter;
                double x;
                double y;
                double outX = 0;
                double outY = 0;
                if(along < width) { x = along; y = 0; outY = -1; }
                else if(along < width + height) { x = width; y = along - width; outX = 1; }
                else if(along < 2 * width + height) { x = along - width - height; y = height; outY = 1; }
                else { x = 0; y = along - 2 * width - height; outX = -1; }
                double travel = (16 + (i * 13) % 32) * (1 - (1 - life) * (1 - life));
                double drift = ((i * 7) % 11 - 5) * 2.2 * life;
                double sparkX = x + outX * travel + (outY != 0 ? drift : 0);
                double sparkY = y + outY * travel + (outX != 0 ? drift : 0);
                double size = (4.5 + i % 4 * 1.6) * (1 - life * 0.65);
                Color colour = i % 5 == 0 ? SPARK_PINK : i % 3 == 0 ? SPARK_CYAN : i % 2 == 0 ? Color.WHITE : bright;
                art.setGlobalAlpha(1 - life);
                art.setFill(colour);
                double arm = size * 0.2;
                art.fillPolygon(
                    new double[] {sparkX, sparkX + arm, sparkX + size, sparkX + arm, sparkX, sparkX - arm, sparkX - size, sparkX - arm},
                    new double[] {sparkY - size, sparkY - arm, sparkY, sparkY + arm, sparkY + size, sparkY + arm, sparkY, sparkY - arm}, 8);
            }
        }

        /** Takes away everything the flare added. */
        private void settleFlare()
        {
            layer.setScaleX(1);
            layer.setScaleY(1);
            old.setEffect(null);
            score.setScaleX(1);
            score.setScaleY(1);
            score.setEffect(null);
        }

        /** Draws the light at the moving edge of a sweep, kept inside the card. */
        private void ribbons(GraphicsContext art, double width, double height, double head, double revealed, Color colour)
        {
            Color glow = glowOf(colour);
            art.save();
            art.beginPath();
            art.rect(0, 0, width, height);
            art.clip();
            LightRibbons.draw(art, width, height, head, revealed, glow, glow.interpolate(Color.WHITE, 0.65), RIBBON_SCALE);
            art.restore();
        }

        /** Softly hides one side of a card layer at the moving edge of the light. */
        private void mask(ImageView view, Rectangle clip, double edge, double width, double height, boolean showRight)
        {
            clip.setWidth(width);
            clip.setHeight(height);
            double from = edge - SWEEP_FEATHER / 2;
            double to = edge + SWEEP_FEATHER / 2;
            clip.setFill(showRight
                ? new LinearGradient(from, 0, to, 0, false, CycleMethod.NO_CYCLE, new Stop(0, Color.TRANSPARENT), new Stop(1, Color.WHITE))
                : new LinearGradient(from, 0, to, 0, false, CycleMethod.NO_CYCLE, OPAQUE, CLEAR));
            if(view.getClip() != clip) view.setClip(clip);
        }

        /** Fades out the finished score, then fades in the field for the next game. */
        private void paintScore(double time, double unloadStart)
        {
            Bounds field = root.sceneToLocal(spinner.getEditor().localToScene(spinner.getEditor().getLayoutBounds()));
            score.setLayoutX(field.getMinX());
            score.setLayoutY(field.getMinY());
            score.setFitWidth(field.getWidth());
            score.setFitHeight(field.getHeight());
            double unloadEnd = unloadStart + UNLOAD_MILLIS;
            double scoreDim = lost ? 1 - 0.48 * ease(Math.clamp(time / (FLARE_MILLIS * 0.2), 0, 1)) : 1;
            score.setOpacity(scoreDim * (1 - ease(Math.clamp((time - unloadEnd + SCORE_FADE_MILLIS) / SCORE_FADE_MILLIS, 0, 1))));
            // With no game loading, the field stays hidden until the scoreboard has been cleared.
            spinner.getEditor().setOpacity(loadsGame ? ease(Math.clamp((time - unloadedAt()) / SCORE_FADE_MILLIS, 0, 1)) : 0);
        }
    }
}
