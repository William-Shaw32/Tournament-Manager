package controllers;

import java.util.concurrent.CompletableFuture;
import javafx.animation.AnimationTimer;
import javafx.application.ConditionalFeature;
import javafx.application.Platform;
import javafx.event.EventHandler;
import javafx.scene.Scene;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.image.Image;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Stop;
import javafx.scene.shape.StrokeLineCap;
import javafx.stage.Popup;
import javafx.stage.Stage;
import javafx.stage.WindowEvent;
import utilities.ButtonSounds;

/** Reveals or withdraws a still cutscene through a travelling violet discharge. */
final class CutsceneReveal
{
    private static final double DURATION = 0.76;
    private static final long AUDIO_START_TIMEOUT_NANOS = 1_500_000_000L;
    private static final int MARGIN = 32;
    private static final int SEGMENTS = 36;
    private static final Color VIOLET = Color.web("#8e35ff");
    private static final Color LAVENDER = Color.web("#ce79ff");
    private static final Color WHITE = Color.web("#f9eaff");

    private CutsceneReveal() {}

    /** Waits for JavaFX to lay out and render the arena before starting the reveal or the cutscene. */
    static void show(Stage window, Runnable onRevealed)
    {
        boolean animate = Platform.isSupported(ConditionalFeature.TRANSPARENT_WINDOW);
        if(animate) window.setOpacity(0);
        window.show();
        capture(window, false, animate, onRevealed);
    }

    /** Retracts the last frame before the caller dismisses the cutscene. */
    static void close(Stage window, Runnable onClosed)
    {
        if(Platform.isSupported(ConditionalFeature.TRANSPARENT_WINDOW))
            capture(window, true, true, onClosed);
        else onClosed.run();
    }

    /** Uses the composited scene as a still image for the window transition. */
    private static void capture(Stage window, boolean closing, boolean animate, Runnable onFinished)
    {
        Scene scene = window.getScene();
        scene.snapshot(frame -> {
            if(!window.isShowing()) return null;
            if(animate) play(window, scene, frame.getImage(), closing, onFinished);
            else Platform.runLater(onFinished);
            return null;
        }, null);
    }

    /** Draws in a transparent layer aligned over the native cutscene window. */
    private static void play(Stage window, Scene scene, Image preview, boolean closing, Runnable onFinished)
    {
        Canvas canvas = new Canvas(scene.getWidth() + 2 * MARGIN, scene.getHeight() + 2 * MARGIN);
        canvas.setMouseTransparent(true);
        Sweep sweep = new Sweep(canvas, preview, scene.getWidth(), scene.getHeight());
        Popup layer = new Popup();
        layer.setAutoFix(false);
        layer.setHideOnEscape(false);
        layer.getContent().add(canvas);
        layer.show(window, window.getX() + scene.getX() - MARGIN, window.getY() + scene.getY() - MARGIN);

        var timer = new AnimationTimer()
        {
            private final EventHandler<WindowEvent> hidden = event -> clear();
            private CompletableFuture<Void> closeSound;
            private long audioRequestedAt;
            private long previousFrame;
            private double elapsed;

            void begin()
            {
                window.addEventHandler(WindowEvent.WINDOW_HIDDEN, hidden);
                sweep.draw(closing ? 1 : 0);
                start();
            }

            private void clear()
            {
                stop();
                if(closeSound != null) closeSound.cancel(false);
                layer.hide();
                window.removeEventHandler(WindowEvent.WINDOW_HIDDEN, hidden);
            }

            @Override
            public void handle(long now)
            {
                if(!window.isShowing())
                {
                    clear();
                    return;
                }
                if(previousFrame == 0)
                {
                    if(closing)
                    {
                        if(closeSound == null)
                        {
                            closeSound = ButtonSounds.playCutsceneClose(scene);
                            audioRequestedAt = now;
                        }
                        if(!closeSound.isDone())
                        {
                            if(now - audioRequestedAt < AUDIO_START_TIMEOUT_NANOS) return;
                            closeSound.cancel(false);
                        }
                        window.setOpacity(0);
                    }
                    else ButtonSounds.playCutsceneReveal(scene.getRoot());
                }
                else
                {
                    double frameTime = (now - previousFrame) / 1_000_000_000.0;
                    // Keep the closing sweep aligned with playback even when a visual frame drops.
                    elapsed += closing ? frameTime : Math.min(0.048, frameTime);
                }
                previousFrame = now;
                if(elapsed >= DURATION)
                {
                    if(!closing) window.setOpacity(1);
                    clear();
                    Platform.runLater(onFinished);
                }
                else
                {
                    double progress = elapsed / DURATION;
                    sweep.draw(closing ? 1 - progress : progress);
                }
            }
        };
        timer.begin();
    }

    /** Paints the finished image behind the seam and displaced fragments just ahead of it. */
    private static final class Sweep
    {
        private final GraphicsContext art;
        private final Image preview;
        private final double width;
        private final double height;
        private final double[] seam = new double[SEGMENTS + 1];

        Sweep(Canvas canvas, Image preview, double width, double height)
        {
            art = canvas.getGraphicsContext2D();
            art.setLineCap(StrokeLineCap.ROUND);
            this.preview = preview;
            this.width = width;
            this.height = height;
        }

        /** Draws the stable arena, echo bands, and the discharge in that order. */
        void draw(double progress)
        {
            art.clearRect(0, 0, art.getCanvas().getWidth(), art.getCanvas().getHeight());
            art.save();
            art.translate(MARGIN, MARGIN);
            double travel = Math.clamp((progress - 0.04) / 0.88, 0, 1);
            double head = -19 + (width + 38) * (0.7 * travel + 0.3 * smooth(travel));
            double energy = smooth(progress / 0.10) * smooth((1 - progress) / 0.14);
            for(int i = 0; i <= SEGMENTS; i++)
            {
                seam[i] = head + 9 * Math.sin(i * 0.49 - progress * 12)
                    + 4 * Math.sin(i * 2.4 + progress * 41) + 2 * Math.cos(i * 1.41 - progress * 67);
            }

            art.save();
            art.beginPath();
            art.moveTo(-MARGIN, 0);
            trace(0, 0, SEGMENTS);
            art.lineTo(-MARGIN, height);
            art.closePath();
            art.clip();
            art.drawImage(preview, 0, 0, width, height);
            art.setFill(new LinearGradient(head - 89, 0, head + 12, 0, false, CycleMethod.NO_CYCLE,
                new Stop(0, Color.TRANSPARENT), new Stop(0.69, VIOLET.deriveColor(0, 1, 1, 0.13)),
                new Stop(1, LAVENDER.deriveColor(0, 1, 1, 0.40))));
            art.setGlobalAlpha(energy);
            art.fillRect(Math.max(0, head - 89), 0, 112, height);
            art.restore();

            drawEcho(4, 15, -12, energy * 0.26);
            drawEcho(21, 27, 19, energy * 0.13);
            drawSeam(energy);
            drawArcs(progress, energy);
            art.restore();
        }

        /** Draws a translucent offset band from the arena on the far side of the seam. */
        private void drawEcho(double near, double far, double offset, double alpha)
        {
            art.save();
            art.beginPath();
            art.moveTo(seam[0] + near, 0);
            trace(near, 1, SEGMENTS);
            trace(far, SEGMENTS, 0);
            art.closePath();
            art.clip();
            art.setGlobalAlpha(alpha);
            art.drawImage(preview, offset, 0, width, height);
            art.restore();
        }

        /** Layers a broad violet halo under a sharp, bright electric core. */
        private void drawSeam(double energy)
        {
            art.beginPath();
            art.moveTo(seam[0], 0);
            trace(0, 1, SEGMENTS);
            stroke(VIOLET, 25, energy * 0.16);
            stroke(VIOLET, 11, energy * 0.46);
            stroke(LAVENDER, 4.3, energy * 0.88);
            stroke(WHITE, 1.45, energy);
        }

        /** Adds short forks and sparks travelling ahead of the advancing edge. */
        private void drawArcs(double progress, double energy)
        {
            for(int arc = 0; arc < 12; arc++)
            {
                int point = 1 + arc * 3;
                double pulse = (progress * 2.9 + arc * 0.618) % 1;
                double alpha = energy * Math.sin(pulse * Math.PI);
                double x = seam[point];
                double y = yAt(point);
                double reach = (13 + (arc % 4) * 9) * (0.30 + 0.70 * pulse);
                double tilt = (arc % 2 == 0 ? 1 : -1) * (5 + arc % 5 * 3);
                double forkX = x + reach * 0.58;
                double forkY = y + tilt * 0.46;
                art.beginPath();
                art.moveTo(x, y);
                art.lineTo(x + reach * 0.25, y - tilt * 0.34);
                art.lineTo(forkX, forkY);
                art.lineTo(x + reach, y + tilt);
                art.moveTo(forkX, forkY);
                art.lineTo(forkX + 7, forkY - tilt);
                stroke(VIOLET, 5, alpha * 0.42);
                stroke(LAVENDER, 1.4, alpha);
                art.setGlobalAlpha(alpha);
                art.setFill(WHITE);
                art.fillOval(x + reach + 4, y + tilt - 1, 2.3, 2.3);
            }
        }

        /** Traces the seam in either direction, with a horizontal offset. */
        private void trace(double offset, int first, int last)
        {
            int step = first <= last ? 1 : -1;
            for(int i = first; i != last + step; i += step) art.lineTo(seam[i] + offset, yAt(i));
        }

        /** Maps the seam's vertices to the full height of the window. */
        private double yAt(int point)
        {
            return height * point / SEGMENTS;
        }

        /** Strokes the current path with one layer of light. */
        private void stroke(Color colour, double width, double alpha)
        {
            art.setGlobalAlpha(alpha);
            art.setStroke(colour);
            art.setLineWidth(width);
            art.stroke();
        }
    }

    /** Eases a value in the unit interval. */
    private static double smooth(double value)
    {
        double t = Math.clamp(value, 0, 1);
        return t * t * (3 - 2 * t);
    }
}
