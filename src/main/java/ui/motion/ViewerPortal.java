package ui.motion;

import java.util.Optional;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.application.ConditionalFeature;
import javafx.application.Platform;
import javafx.beans.InvalidationListener;
import javafx.event.ActionEvent;
import javafx.event.Event;
import javafx.event.EventHandler;
import javafx.scene.Scene;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.DialogEvent;
import javafx.scene.effect.BlurType;
import javafx.scene.effect.Effect;
import javafx.scene.effect.InnerShadow;
import javafx.scene.image.Image;
import javafx.scene.input.InputEvent;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.RadialGradient;
import javafx.scene.paint.Stop;
import javafx.scene.shape.ArcType;
import javafx.scene.shape.StrokeLineCap;
import javafx.stage.Popup;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.stage.WindowEvent;
import javafx.util.Duration;
import ui.cursor.PaddleCursor;
import ui.sound.ButtonSounds;

/** Animates a viewer or dialog entering or leaving through an electric vortex. */
public final class ViewerPortal
{
    private static final long DURATION_NANOS = 820_000_000;
    private static final double MARGIN = 32;
    private static final Color BLUE = Color.web("#3082ff");
    private static final Color CYAN = Color.web("#62e7ff");
    private static final Color WHITE = Color.web("#e3fbff");
    private static final RadialGradient HALO = new RadialGradient(0, 0, 0.5, 0.5, 0.5, true,
        CycleMethod.NO_CYCLE, new Stop(0.33, Color.TRANSPARENT), new Stop(0.67, Color.web("#293bcb", 0.48)),
        new Stop(0.77, Color.web("#3d85ff", 0.66)), new Stop(1, Color.TRANSPARENT));
    private static final RadialGradient THROAT = new RadialGradient(0, 0, 0.5, 0.5, 0.5, true,
        CycleMethod.NO_CYCLE, new Stop(0.12, Color.web("#020416")), new Stop(0.65, Color.web("#090b38")),
        new Stop(0.88, Color.web("#182a78")), new Stop(1, Color.web("#3b82ed")));

    private final Stage viewer;
    private final Scene scene;
    private final boolean closing;
    private final double vortexScale;
    private final Popup overlay = new Popup();
    private final InvalidationListener geometryChanged = ignored -> finish(true);
    private final EventHandler<WindowEvent> viewerHidden = event -> finish(false);
    private final WindowTransition transition = new WindowTransition(this::snapshot);
    private boolean finished;
    private boolean closePending;
    private boolean reopenPending;
    private Runnable onComplete;

    private ViewerPortal(Stage viewer, boolean closing, double vortexScale)
    {
        this.viewer = viewer;
        this.closing = closing;
        this.vortexScale = vortexScale;
        scene = viewer.getScene();
        overlay.setAutoFix(false);
        overlay.setHideOnEscape(false);
    }

    /** Lets an opening click paint before the owner starts building a viewer window. */
    public static void openAfterClick(Window owner, Runnable open)
    {
        PaddleCursor.afterContactFrame(owner.getScene(), () -> {
            if(owner.isShowing()) open.run();
        });
    }

    /** Starts the effect only when a viewer actually opens, including when it reopens after a close. */
    public static void show(Stage viewer)
    {
        show(viewer, 1, null);
    }

    /** Opens a viewer with the given vortex scale and runs an optional action after it emerges. */
    public static void show(Stage viewer, double vortexScale, Runnable onOpened)
    {
        if(viewer.isShowing())
        {
            ViewerPortal active = activePortal(viewer);
            if(active != null && active.closing && !active.reopenPending)
            {
                active.reopenPending = true;
                Runnable onClosed = active.onComplete;
                active.onComplete = () -> {
                    if(onClosed != null) onClosed.run();
                    Platform.runLater(() -> show(viewer, vortexScale, onOpened));
                };
            }
            return;
        }
        if(!Platform.isSupported(ConditionalFeature.TRANSPARENT_WINDOW))
        {
            viewer.show();
            ButtonSounds.playViewerPortal(viewer.getScene());
            if(onOpened != null) onOpened.run();
            return;
        }

        ViewerPortal portal = new ViewerPortal(viewer, false, vortexScale);
        portal.onComplete = onOpened;
        viewer.setOpacity(0);
        viewer.show();
        portal.capture();
    }

    /** Retracts a viewer through a vortex of the given scale before closing it. */
    public static void close(Stage viewer, double vortexScale, Runnable onClosed)
    {
        if(!viewer.isShowing()) return;
        if(!Platform.isSupported(ConditionalFeature.TRANSPARENT_WINDOW))
        {
            onClosed.run();
            return;
        }

        ViewerPortal active = activePortal(viewer);
        if(active != null)
        {
            if(active.closing || active.closePending) return;
            active.closePending = true;
            Runnable onOpened = active.onComplete;
            active.onComplete = () -> {
                if(onOpened != null) onOpened.run();
                close(viewer, vortexScale, onClosed);
            };
            return;
        }

        ViewerPortal portal = new ViewerPortal(viewer, true, vortexScale);
        portal.onComplete = onClosed;
        portal.capture();
    }

    /** Brings roster dialogs through the same portal as the viewers. */
    public static <R> Optional<R> showAndWait(Dialog<R> dialog)
    {
        return showAndWait(dialog, () -> {});
    }

    /** Opens decisions and warnings through the portal, then plays the warning cue. */
    public static Optional<ButtonType> showAndWait(Alert alert)
    {
        if(alert.getButtonTypes().size() > 1) return showAndWait(alert, () -> {});
        if(alert.getAlertType() == Alert.AlertType.WARNING)
            return showAndWait(alert, () -> ButtonSounds.playWarningAlert(alert.getDialogPane()));
        return showWithRimFlash(alert);
    }

    /** Highlights the inside edge of the message while its contents stay visible and usable. */
    private static Optional<ButtonType> showWithRimFlash(Alert alert)
    {
        var pane = alert.getDialogPane();
        Window window = pane.getScene().getWindow();
        Effect previousEffect = pane.getEffect();
        Color edgeLight = CYAN.deriveColor(0, 1, 1, 0.75);
        InnerShadow rim = new InnerShadow(BlurType.GAUSSIAN, edgeLight, 19, 0.35, 0, 0);
        rim.setInput(previousEffect);
        Timeline flash = new Timeline(
            new KeyFrame(Duration.ZERO, new KeyValue(rim.colorProperty(), edgeLight)),
            new KeyFrame(Duration.millis(55), new KeyValue(rim.colorProperty(), edgeLight)),
            new KeyFrame(Duration.millis(260), new KeyValue(rim.colorProperty(), Color.TRANSPARENT, Interpolator.EASE_OUT)));
        flash.setOnFinished(event -> pane.setEffect(previousEffect));
        EventHandler<WindowEvent> entered = event -> {
            pane.setEffect(rim);
            flash.playFromStart();
        };
        window.addEventHandler(WindowEvent.WINDOW_SHOWN, entered);
        try
        {
            return alert.showAndWait();
        }
        finally
        {
            window.removeEventHandler(WindowEvent.WINDOW_SHOWN, entered);
            flash.stop();
            pane.setEffect(previousEffect);
        }
    }

    /** Keeps the dialog modal until its exit animation finishes and its result can be applied. */
    private static <R> Optional<R> showAndWait(Dialog<R> dialog, Runnable onOpened)
    {
        Stage window = (Stage)dialog.getDialogPane().getScene().getWindow();
        boolean animate = Platform.isSupported(ConditionalFeature.TRANSPARENT_WINDOW);
        EventHandler<WindowEvent> entered = event -> {
            if(!animate)
            {
                onOpened.run();
                return;
            }
            ViewerPortal portal = new ViewerPortal(window, false, 1);
            portal.onComplete = onOpened;
            portal.capture();
        };
        // Route the title-bar close through the dialog's cancel result and animated exit.
        EventHandler<WindowEvent> nativeClose = event -> {
            event.consume();
            dialog.close();
        };
        EventHandler<Event> blockInput = Event::consume;
        var previousCloseHandler = dialog.getOnCloseRequest();
        EventHandler<DialogEvent> close = event -> {
            if(previousCloseHandler != null) previousCloseHandler.handle(event);
            if(event.isConsumed()) return;
            event.consume();
            // JavaFX has already converted the first response. Keep it while the vortex closes.
            dialog.setOnCloseRequest(Event::consume);
            window.addEventFilter(InputEvent.ANY, blockInput);
            window.addEventFilter(ActionEvent.ACTION, blockInput);
            Runnable exit = () -> {
                ViewerPortal portal = new ViewerPortal(window, true, 1);
                portal.onComplete = () -> {
                    dialog.setOnCloseRequest(null);
                    dialog.close();
                };
                portal.capture();
            };
            ViewerPortal active = activePortal(window);
            if(active == null) exit.run();
            else active.onComplete = () -> {
                onOpened.run();
                exit.run();
            };
        };
        window.addEventHandler(WindowEvent.WINDOW_SHOWN, entered);
        if(animate)
        {
            window.setOpacity(0);
            window.addEventFilter(WindowEvent.WINDOW_CLOSE_REQUEST, nativeClose);
            dialog.setOnCloseRequest(close);
        }
        try
        {
            return dialog.showAndWait();
        }
        finally
        {
            window.removeEventHandler(WindowEvent.WINDOW_SHOWN, entered);
            if(animate)
            {
                window.removeEventFilter(WindowEvent.WINDOW_CLOSE_REQUEST, nativeClose);
                window.removeEventFilter(InputEvent.ANY, blockInput);
                window.removeEventFilter(ActionEvent.ACTION, blockInput);
                dialog.setOnCloseRequest(previousCloseHandler);
                window.setOpacity(1);
            }
        }
    }

    /** Handles native close requests while leaving programmatic teardown immediate. */
    public static void enableClosing(Stage viewer)
    {
        if(Platform.isSupported(ConditionalFeature.TRANSPARENT_WINDOW))
            viewer.addEventHandler(WindowEvent.WINDOW_CLOSE_REQUEST, event -> closeRequested(viewer, event));
    }

    /** Lets a requested exit follow the entrance and absorbs duplicate close requests. */
    private static void closeRequested(Stage viewer, WindowEvent event)
    {
        if(event.isConsumed() || !viewer.isShowing() || viewer.isIconified()) return;
        event.consume();
        close(viewer, 1, viewer::hide);
    }

    /** Finds the pending or playing transition for a viewer. */
    private static ViewerPortal activePortal(Stage viewer)
    {
        return (ViewerPortal)viewer.getProperties().get(ViewerPortal.class);
    }

    /** Tracks the pending window even if another transition is still using the screen. */
    private void capture()
    {
        viewer.getProperties().put(ViewerPortal.class, this);
        viewer.addEventHandler(WindowEvent.WINDOW_HIDDEN, viewerHidden);
        transition.enqueue();
    }

    /** Captures the current view once its CSS and layout have settled. */
    private void snapshot()
    {
        // Wait for the viewer's CSS and layout pulse, so the first reveal works on a cold open too.
        scene.snapshot(frame -> {
            Platform.runLater(() -> {
                if(!finished) play(frame.getImage());
            });
            return null;
        }, null);
    }

    /** Animates a snapshot over the viewer's exact screen position. */
    private void play(Image preview)
    {
        if(viewer.isIconified() || scene.getWidth() <= 0 || scene.getHeight() <= 0)
        {
            finish(true);
            return;
        }

        Canvas canvas = new Canvas(viewer.getWidth() + 2 * MARGIN, viewer.getHeight() + 2 * MARGIN);
        canvas.setMouseTransparent(true);
        overlay.getContent().add(canvas);
        Frame frame = new Frame(canvas, preview, scene, vortexScale);
        frame.draw(closing ? 1 : 0);
        overlay.show(viewer, viewer.getX() - MARGIN, viewer.getY() - MARGIN);

        // Drop the snapshot if it no longer lines up with the native window.
        viewer.xProperty().addListener(geometryChanged);
        viewer.yProperty().addListener(geometryChanged);
        viewer.widthProperty().addListener(geometryChanged);
        viewer.heightProperty().addListener(geometryChanged);
        viewer.iconifiedProperty().addListener(geometryChanged);
        transition.play(DURATION_NANOS, () -> ButtonSounds.playViewerPortal(scene),
            time -> {
                double progress = closing ? 1 - time : time;
                frame.draw(progress);
                viewer.setOpacity(ease(0.83, 0.98, progress));
            }, () -> finish(true));
    }

    /** Releases the overlay and completes the handoff unless the transition was interrupted. */
    private void finish(boolean completed)
    {
        if(finished) return;
        finished = true;
        viewer.getProperties().remove(ViewerPortal.class);
        viewer.removeEventHandler(WindowEvent.WINDOW_HIDDEN, viewerHidden);
        viewer.xProperty().removeListener(geometryChanged);
        viewer.yProperty().removeListener(geometryChanged);
        viewer.widthProperty().removeListener(geometryChanged);
        viewer.heightProperty().removeListener(geometryChanged);
        viewer.iconifiedProperty().removeListener(geometryChanged);
        overlay.hide();
        transition.finish();
        if(completed)
        {
            if(!closing) viewer.setOpacity(1);
            if(onComplete != null) onComplete.run();
        }
    }

    /** Smooths the movement at both ends of a transition. */
    private static double ease(double start, double end, double time)
    {
        double progress = Math.clamp((time - start) / (end - start), 0, 1);
        return progress * progress * (3 - 2 * progress);
    }

    /** Paints the rotating plasma and an upright window emerging through it. */
    private static final class Frame
    {
        private final GraphicsContext art;
        private final Image preview;
        private final double width;
        private final double height;
        private final double vortexScale;
        private final double centreX;
        private final double centreY;

        Frame(Canvas canvas, Image preview, Scene scene, double vortexScale)
        {
            art = canvas.getGraphicsContext2D();
            art.setLineCap(StrokeLineCap.ROUND);
            this.preview = preview;
            this.vortexScale = vortexScale;
            width = scene.getWidth();
            height = scene.getHeight();
            centreX = MARGIN + scene.getX() + width / 2;
            centreY = MARGIN + scene.getY() + height / 2;
        }

        /** Each normalized frame goes from ignition, to emergence, to the native-window handoff. */
        void draw(double time)
        {
            art.clearRect(0, 0, art.getCanvas().getWidth(), art.getCanvas().getHeight());
            art.save();
            art.translate(centreX, centreY);
            drawVortex(time);
            drawViewer(time);
            art.restore();
        }

        /** Draws a dark opening with rotating spiral arms, charged arcs, and scattering sparks. */
        private void drawVortex(double time)
        {
            double open = ease(0, 0.31, time);
            double collapse = ease(0.47, 0.88, time);
            double radius = vortexScale * (0.055 + open * 0.945) * (1 - collapse * 0.78);
            double energy = ease(0, 0.10, time) * (1 - ease(0.51, 0.89, time));
            double rx = Math.min(width * 0.41, height * 0.69) * radius;
            double ry = Math.min(height * 0.34, width * 0.30) * radius * (0.50 + open * 0.50);
            double spin = 690 * time;

            art.setGlobalAlpha(energy);
            art.setFill(HALO);
            art.fillOval(-1.3 * rx, -1.35 * ry, 2.6 * rx, 2.7 * ry);
            art.setFill(THROAT);
            art.fillOval(-rx, -ry, rx * 2, ry * 2);
            art.setStroke(BLUE);
            art.setLineWidth(2.4);
            art.strokeOval(-rx, -ry, rx * 2, ry * 2);
            for(int arm = 0; arm < 3; arm++)
            {
                double angle = spin + arm * 120;
                art.setGlobalAlpha(0.58 * energy);
                art.setStroke(BLUE);
                art.setLineWidth(6);
                arc(rx, ry, angle, 83);
                art.setGlobalAlpha(energy);
                art.setStroke(CYAN);
                art.setLineWidth(2.5);
                arc(rx, ry, angle + 24, 56);
                art.setStroke(WHITE);
                art.setLineWidth(1.1);
                arc(rx, ry, angle + 65, 15);
                spiral(rx, ry, angle, energy);
            }
            drawSparks(rx, ry, spin, time, energy);
            art.setGlobalAlpha(1);
        }

        private void arc(double rx, double ry, double angle, double length)
        {
            art.strokeArc(-rx, -ry, 2 * rx, 2 * ry, angle, length, ArcType.OPEN);
        }

        /** Narrows each streak as it winds down toward the centre of the vortex. */
        private void spiral(double rx, double ry, double start, double energy)
        {
            art.setStroke(CYAN);
            for(int step = 0; step < 3; step++)
            {
                art.setLineWidth(3 - step * 0.85);
                art.setGlobalAlpha(energy * (0.76 - step * 0.22));
                art.beginPath();
                for(int point = step * 9; point <= (step + 1) * 9; point++)
                {
                    double t = point / 27.0;
                    double angle = Math.toRadians(start - 235 * t);
                    double radius = 1 - 0.91 * t;
                    double x = rx * radius * Math.cos(angle);
                    double y = -ry * radius * Math.sin(angle);
                    if(point == step * 9) art.moveTo(x, y);
                    else art.lineTo(x, y);
                }
                art.stroke();
            }
        }

        /** Sends short blue ion trails outward from the charged rim. */
        private void drawSparks(double rx, double ry, double spin, double time, double energy)
        {
            for(int spark = 0; spark < 24; spark++)
            {
                double orbit = (time * 2.5 + spark * 0.618) % 1;
                double angle = Math.toRadians(spin * 0.36 + spark * 137.5 + orbit * 23);
                double radius = 1 + 0.26 * orbit;
                double x = rx * radius * Math.cos(angle);
                double y = -ry * radius * Math.sin(angle);
                double trail = 0.025 + 0.065 * (1 - orbit);
                art.setGlobalAlpha(energy * Math.sin(Math.PI * orbit));
                art.setStroke(spark % 3 == 0 ? WHITE : CYAN);
                art.setLineWidth(spark % 3 == 0 ? 2 : 1.1);
                art.strokeLine(x, y, rx * (radius - trail) * Math.cos(angle - 0.065),
                    -ry * (radius - trail) * Math.sin(angle - 0.065));
            }
        }

        /** Keeps the viewer upright as it expands, with a fading blue rim to connect it to the portal. */
        private void drawViewer(double time)
        {
            double emerge = ease(0.28, 0.81, time);
            double scale = 0.14 + 0.86 * emerge;
            double visible = ease(0.28, 0.50, time);
            double w = width * scale;
            double h = height * scale;
            art.setGlobalAlpha(visible * (1 - ease(0.93, 1, time)));
            art.drawImage(preview, -w / 2, -h / 2, w, h);

            double charge = ease(0.30, 0.46, time) * (1 - ease(0.54, 0.93, time));
            art.setStroke(BLUE);
            art.setGlobalAlpha(charge * 0.30);
            art.setLineWidth(9);
            art.strokeRoundRect(-w / 2, -h / 2, w, h, 10, 10);
            art.setStroke(CYAN);
            art.setGlobalAlpha(charge * 0.9);
            art.setLineWidth(1.65);
            art.strokeRoundRect(-w / 2, -h / 2, w, h, 10, 10);
        }
    }
}
