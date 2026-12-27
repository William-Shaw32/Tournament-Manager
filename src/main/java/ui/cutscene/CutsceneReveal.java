package ui.cutscene;

import ui.motion.WindowTransition;
import javafx.application.ConditionalFeature;
import javafx.application.Platform;
import javafx.event.EventHandler;
import javafx.scene.Scene;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Stop;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.StrokeLineCap;
import javafx.stage.Popup;
import javafx.stage.Stage;
import javafx.stage.WindowEvent;
import ui.sound.ButtonSounds;

/** Reveals or withdraws a still cutscene through a travelling violet discharge. */
final class CutsceneReveal
{
    private static final long DURATION_NANOS = 760_000_000L;
    private static final int MARGIN = 32;
    private static final int SEGMENTS = 36;
    private static final Color VIOLET = Color.web("#8e35ff");
    private static final Color LAVENDER = Color.web("#ce79ff");
    private static final Color WHITE = Color.web("#f9eaff");

    private final Stage window;
    private final Scene scene;
    private final boolean closing;
    private final Runnable onFinished;
    private final Popup layer = new Popup();
    private final WindowTransition transition = new WindowTransition(this::snapshot);
    private final EventHandler<WindowEvent> hidden = event -> finish(false);
    private boolean finished;

    private CutsceneReveal(Stage window, boolean closing, Runnable onFinished)
    {
        this.window = window;
        this.scene = window.getScene();
        this.closing = closing;
        this.onFinished = onFinished;
        window.addEventHandler(WindowEvent.WINDOW_HIDDEN, hidden);
        transition.enqueue();
    }

    /** Waits for JavaFX to lay out and render the arena before starting the reveal or the cutscene. */
    static void show(Stage window, Runnable onRevealed)
    {
        boolean animate = Platform.isSupported(ConditionalFeature.TRANSPARENT_WINDOW);
        if(animate) window.setOpacity(0);
        window.show();
        if(animate) new CutsceneReveal(window, false, onRevealed);
        else window.getScene().snapshot(frame -> {
            if(window.isShowing()) Platform.runLater(onRevealed);
            return null;
        }, null);
    }

    /** Retracts the last frame before the caller dismisses the cutscene. */
    static void close(Stage window, Runnable onClosed)
    {
        if(Platform.isSupported(ConditionalFeature.TRANSPARENT_WINDOW))
            new CutsceneReveal(window, true, onClosed);
        else onClosed.run();
    }

    /** Uses the composited scene as a still image for the window transition. */
    private void snapshot()
    {
        scene.snapshot(frame -> {
            Platform.runLater(() -> {
                if(!finished) play(frame.getImage());
            });
            return null;
        }, null);
    }

    /** Draws in a transparent layer aligned over the native cutscene window. */
    private void play(Image preview)
    {
        Sweep sweep = new Sweep(preview, scene.getWidth(), scene.getHeight());
        layer.setAutoFix(false);
        layer.setHideOnEscape(false);
        layer.getContent().add(sweep.surface);
        sweep.draw(closing ? 1 : 0);
        layer.show(window, window.getX() + scene.getX() - MARGIN, window.getY() + scene.getY() - MARGIN);
        transition.play(DURATION_NANOS, () -> ButtonSounds.playCutsceneSweep(scene, closing),
            progress -> {
                if(closing) window.setOpacity(0);
                sweep.draw(closing ? 1 - progress : progress);
            }, () -> finish(true));
    }

    /** Hands off after the overlay and its sound are gone, or cleans up a hidden stage. */
    private void finish(boolean completed)
    {
        if(finished) return;
        finished = true;
        window.removeEventHandler(WindowEvent.WINDOW_HIDDEN, hidden);
        layer.hide();
        transition.finish();
        if(completed)
        {
            if(!closing) window.setOpacity(1);
            Platform.runLater(onFinished);
        }
    }

    /** Composites a fixed preview and repaints only the narrow strip carrying the lightning. */
    private static final class Sweep
    {
        private static final double EDGE_LEFT = 92;
        private static final double EDGE_RIGHT = 70;
        private static final double SEAM_REACH = 15;
        private static final int STRIPS_PER_SEGMENT = 3;
        private static final int HALO_WIDTH = 28;
        private static final LinearGradient AURA = new LinearGradient(-89, 0, 12, 0, false, CycleMethod.NO_CYCLE,
            new Stop(0, Color.TRANSPARENT), new Stop(0.69, VIOLET.deriveColor(0, 1, 1, 0.13)),
            new Stop(1, LAVENDER.deriveColor(0, 1, 1, 0.40)));
        private static final Image HALO = createHalo();

        private final Pane surface;
        private final Rectangle exposed;
        private final Canvas edge;
        private final GraphicsContext art;
        private final Image preview;
        private final double width;
        private final double height;
        private final double[] seam = new double[SEGMENTS + 1];
        private final double[] stripEdges = new double[SEGMENTS * STRIPS_PER_SEGMENT];
        private final double stripHeight;

        Sweep(Image preview, double width, double height)
        {
            this.preview = preview;
            this.width = width;
            this.height = height;
            stripHeight = height / stripEdges.length;
            ImageView arena = new ImageView(preview);
            arena.setFitWidth(width);
            arena.setFitHeight(height);
            arena.setManaged(false);
            arena.relocate(MARGIN, MARGIN);
            exposed = new Rectangle(0, height);
            arena.setClip(exposed);

            edge = new Canvas(EDGE_LEFT + EDGE_RIGHT, height + 2 * MARGIN);
            edge.setManaged(false);
            art = edge.getGraphicsContext2D();
            art.setLineCap(StrokeLineCap.ROUND);
            surface = new Pane(arena, edge);
            double layerWidth = width + 2 * MARGIN;
            double layerHeight = height + 2 * MARGIN;
            surface.setPrefSize(layerWidth, layerHeight);
            surface.setClip(new Rectangle(layerWidth, layerHeight));
            surface.setMouseTransparent(true);
        }

        /** Draws the stable arena, echo bands, and the discharge in that order. */
        void draw(double progress)
        {
            double travel = Math.clamp((progress - 0.04) / 0.88, 0, 1);
            double head = -19 + (width + 38) * (0.7 * travel + 0.3 * smooth(travel));
            double energy = smooth(progress / 0.10) * smooth((1 - progress) / 0.14);
            // A rectangular clip exposes most of the preview without repainting it on the Canvas.
            exposed.setWidth(Math.clamp(head - SEAM_REACH, 0, width));
            edge.setVisible(energy > 0);
            if(energy == 0) return;

            edge.setLayoutX(MARGIN + head - EDGE_LEFT);
            art.clearRect(0, 0, edge.getWidth(), edge.getHeight());
            art.save();
            art.translate(EDGE_LEFT, MARGIN);
            for(int i = 0; i <= SEGMENTS; i++)
            {
                seam[i] = 9 * Math.sin(i * 0.49 - progress * 12)
                    + 4 * Math.sin(i * 2.4 + progress * 41) + 2 * Math.cos(i * 1.41 - progress * 67);
            }
            for(int strip = 0; strip < stripEdges.length; strip++)
            {
                int segment = strip / STRIPS_PER_SEGMENT;
                double portion = (strip % STRIPS_PER_SEGMENT + 0.5) / STRIPS_PER_SEGMENT;
                stripEdges[strip] = seam[segment] + (seam[segment + 1] - seam[segment]) * portion;
            }

            drawEdgeImage(head, false);
            art.setFill(AURA);
            art.setGlobalAlpha(energy);
            double left = Math.max(-head, -89);
            double right = Math.min(width - head, 12);
            if(right > left) art.fillRect(left, 0, right - left, height);

            art.setGlobalAlpha(energy * 0.23);
            drawEdgeImage(head, true);
            drawSeam(energy);
            drawArcs(progress, energy);
            art.restore();
        }

        /** Uses short image strips along the seam instead of allocating a raster mask each frame. */
        private void drawEdgeImage(double head, boolean echo)
        {
            double offset = echo ? -12 : 0;
            double minX = offset - head;
            double maxX = minX + width;
            double xScale = preview.getWidth() / width;
            double yScale = preview.getHeight() / height;
            for(int strip = 0; strip < stripEdges.length; strip++)
            {
                double boundary = stripEdges[strip];
                double left = Math.max(minX, echo ? boundary + 4 : -SEAM_REACH - 1);
                double right = Math.min(maxX, echo ? boundary + 15 : boundary);
                if(right <= left) continue;
                double y = strip * stripHeight;
                double span = right - left;
                art.drawImage(preview, (left - minX) * xScale, y * yScale,
                    span * xScale, stripHeight * yScale, left, y, span, stripHeight);
            }
        }

        /** Layers a broad violet halo under a sharp, bright electric core. */
        private void drawSeam(double energy)
        {
            art.setGlobalAlpha(energy);
            for(int strip = 0; strip < stripEdges.length; strip++)
                art.drawImage(HALO, stripEdges[strip] - HALO_WIDTH / 2.0, strip * stripHeight, HALO_WIDTH, stripHeight);
            art.beginPath();
            art.moveTo(seam[0], 0);
            for(int point = 1; point <= SEGMENTS; point++) art.lineTo(seam[point], yAt(point));
            stroke(WHITE, 1.45, energy);
        }

        /** Builds a reusable horizontal glow instead of rasterizing broad strokes every pulse. */
        private static Image createHalo()
        {
            var image = new WritableImage(HALO_WIDTH, 1);
            var pixels = image.getPixelWriter();
            for(int x = 0; x < HALO_WIDTH; x++)
            {
                double distance = Math.abs(2.0 * x / (HALO_WIDTH - 1) - 1);
                Color hue = LAVENDER.interpolate(VIOLET, smooth(distance * 2));
                double alpha = 0.85 * Math.pow(1 - distance, 2.8);
                pixels.setColor(x, 0, hue.deriveColor(0, 1, 1, alpha));
            }
            return image;
        }

        /** Adds short forks and sparks travelling ahead of the advancing edge. */
        private void drawArcs(double progress, double energy)
        {
            for(int arc = 0; arc < 8; arc++)
            {
                int point = 2 + arc * 4;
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
                stroke(LAVENDER, 1.4, alpha);
                art.setGlobalAlpha(alpha);
                art.setFill(WHITE);
                art.fillOval(x + reach + 4, y + tilt - 1, 2.3, 2.3);
            }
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
