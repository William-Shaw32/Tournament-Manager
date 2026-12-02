package utilities;

import java.util.ArrayDeque;
import java.util.IdentityHashMap;
import java.util.Map;
import javafx.animation.AnimationTimer;
import javafx.application.Platform;
import javafx.collections.ListChangeListener;
import javafx.event.EventHandler;
import javafx.geometry.Dimension2D;
import javafx.geometry.Point2D;
import javafx.scene.Cursor;
import javafx.scene.ImageCursor;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.canvas.Canvas;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Stop;
import javafx.stage.Stage;
import javafx.stage.Window;

/** Installs the app's paddle pointer and plays a short native cursor swing on press. */
public final class PaddleCursor
{
    private static final int SIZE = 32;
    private static final int HOTSPOT_X = 8;
    private static final int HOTSPOT_Y = 4;
    private static final long CONTACT_MILLIS = 52;
    private static final long SWING_MILLIS = 172;
    private static final Pose[] STRIKE = {
        new Pose(0,                0, 1.00, 1.00, 0.0),
        new Pose(0,                8, 0.94, 0.96, 0.0),
        new Pose(16,              15, 0.76, 0.92, 0.0),
        new Pose(28,              -7, 0.62, 0.95, 0.0),
        new Pose(CONTACT_MILLIS, -30, 0.76, 0.93, 1.2),
        new Pose(74,             -37, 1.02, 0.87, 2.9),
        new Pose(94,             -31, 0.95, 0.91, 1.9),
        new Pose(115,            -21, 0.92, 0.96, 0.7),
        new Pose(137,            -10, 0.95, 0.99, 0.0),
        new Pose(155,             -3, 0.98, 1.00, 0.0)
    };
    private final Map<Scene, Cursor> previous = new IdentityHashMap<>();
    private ImageCursor[] poses;
    private Scene swingingScene;
    private ImageCursor shownPose;
    private Point2D impactPoint;
    private final ArrayDeque<Runnable> afterContact = new ArrayDeque<>();
    private long swingStart;

    /** Paddle orientation at a given time after the press. */
    private record Pose(long millis, int angle, double width, double reach, double drop)
    {
    }

    private final AnimationTimer swing = new AnimationTimer()
    {
        @Override
        public void handle(long now)
        {
            advanceSwing(now);
        }
    };
    private final EventHandler<MouseEvent> press = this::press;
    private final EventHandler<MouseEvent> drag = event -> finishSwing();
    private final ListChangeListener<Window> windowsChanged = change -> {
        while(change.next())
        {
            for(Window window : change.getRemoved())
                if(window instanceof Stage) detach(window.getScene());
            for(Window window : change.getAddedSubList())
                if(window instanceof Stage) attach(window.getScene());
        }
    };

    /** Creates reusable frames and applies the pointer to the app's windows as they open. */
    public void install()
    {
        Dimension2D size = ImageCursor.getBestSize(SIZE, SIZE);
        if(size.getWidth() <= 0 || size.getHeight() <= 0) return;
        poses = new ImageCursor[STRIKE.length];
        for(int index = 0; index < STRIKE.length; index++)
            poses[index] = render(size, STRIKE[index]);
        Window.getWindows().addListener(windowsChanged);
        for(Window window : Window.getWindows())
            if(window instanceof Stage) attach(window.getScene());
    }

    /** Releases event filters and restores the original cursors when the app closes. */
    public void close()
    {
        Window.getWindows().removeListener(windowsChanged);
        finishSwing();
        for(Scene scene : previous.keySet().toArray(Scene[]::new)) detach(scene);
    }

    /** Lets a pending paddle hit paint before an action that may hold up the next UI frame. */
    public static void afterContactFrame(Scene scene, Runnable action)
    {
        if(scene.getProperties().get(PaddleCursor.class) instanceof PaddleCursor cursor
            && cursor.swingingScene == scene && cursor.impactPoint != null)
            cursor.afterContact.addLast(action);
        else action.run();
    }

    /** Sets the resting cursor while leaving control-level cursors available. */
    private void attach(Scene scene)
    {
        if(scene == null || previous.containsKey(scene)) return;
        Cursor cursor = scene.getCursor();
        if(cursor != null && cursor != Cursor.DEFAULT && cursor != Cursor.HAND) return;
        previous.put(scene, cursor);
        scene.getProperties().put(PaddleCursor.class, this);
        scene.setCursor(poses[0]);
        scene.addEventFilter(MouseEvent.MOUSE_PRESSED, press);
        scene.addEventFilter(MouseEvent.MOUSE_DRAGGED, drag);
    }

    /** Drops references to hidden windows and restores the cursor for later reopening. */
    private void detach(Scene scene)
    {
        if(!previous.containsKey(scene)) return;
        if(scene == swingingScene) finishSwing();
        scene.getProperties().remove(PaddleCursor.class, this);
        scene.removeEventFilter(MouseEvent.MOUSE_PRESSED, press);
        scene.removeEventFilter(MouseEvent.MOUSE_DRAGGED, drag);
        Cursor original = previous.remove(scene);
        if(scene.getCursor() == poses[0]) scene.setCursor(original);
    }

    /** Starts the swing immediately, without consuming the press or moving its target. */
    private void press(MouseEvent event)
    {
        if(event.getButton() != MouseButton.PRIMARY) return;
        Node picked = event.getPickResult().getIntersectedNode();
        if(picked == null) return;
        Scene scene = picked.getScene();
        if(scene == null) return;
        Cursor cursor = scene.getCursor();
        if(cursor != poses[0] && (scene != swingingScene || cursor != shownPose)) return;
        for(Node node = picked; node != null; node = node.getParent())
            if(node.getCursor() != null) return;

        finishSwing();
        swingingScene = scene;
        shownPose = poses[1];
        impactPoint = new Point2D(event.getSceneX(), event.getSceneY());
        swingStart = System.nanoTime();
        scene.setCursor(shownPose);
        swing.start();
    }

    /** Updates the hardware cursor and yields if another interaction has taken it over. */
    private void advanceSwing(long now)
    {
        if(swingingScene.getCursor() != shownPose)
        {
            finishSwing();
            return;
        }
        long elapsedMillis = Math.max(0, now - swingStart) / 1_000_000;
        if(impactPoint != null && elapsedMillis >= CONTACT_MILLIS)
        {
            // A busy UI can skip the wind-up frames. Give contact its own frame before recovering.
            swingStart = now - CONTACT_MILLIS * 1_000_000;
            elapsedMillis = CONTACT_MILLIS;
            PaddleImpact.playAt(swingingScene, impactPoint);
            impactPoint = null;
            releaseContactAction();
        }
        if(elapsedMillis >= SWING_MILLIS)
        {
            finishSwing();
            return;
        }
        int index = 1;
        while(index + 1 < STRIKE.length && elapsedMillis >= STRIKE[index + 1].millis()) index++;
        if(shownPose == poses[index]) return;
        shownPose = poses[index];
        swingingScene.setCursor(shownPose);
    }

    /** Settles the pointer before operations such as schedule dragging replace it. */
    private void finishSwing()
    {
        if(swingingScene == null) return;
        swing.stop();
        if(swingingScene.getCursor() == shownPose) swingingScene.setCursor(poses[0]);
        swingingScene = null;
        impactPoint = null;
        releaseContactAction();
    }

    /** Releases work after the current pulse, including when a drag or window hide cancels the swing. */
    private void releaseContactAction()
    {
        while(!afterContact.isEmpty()) Platform.runLater(afterContact.removeFirst());
    }

    /** Paints a crisp, high-contrast paddle around the same tip in each pose. */
    private static ImageCursor render(Dimension2D size, Pose pose)
    {
        Canvas canvas = new Canvas(size.getWidth(), size.getHeight());
        double scale = Math.min(size.getWidth(), size.getHeight()) / SIZE;
        var art = canvas.getGraphicsContext2D();
        art.scale(scale, scale);
        art.translate(HOTSPOT_X, HOTSPOT_Y);
        art.translate(0, pose.drop());
        art.rotate(-32 + pose.angle());
        art.scale(pose.width(), pose.reach());

        Color ink = Color.web("#180d23");
        art.setFill(ink);
        art.fillRoundRect(-3.8, 12, 7.6, 13.8, 3.5, 3.5);
        art.setFill(new LinearGradient(0, 0, 1, 0, true, CycleMethod.NO_CYCLE,
            new Stop(0, Color.web("#ffe3a4")), new Stop(1, Color.web("#bb6944"))));
        art.fillRoundRect(-2.4, 13, 4.8, 11.3, 2.6, 2.6);
        art.setFill(Color.web("#fff1c5"));
        art.fillRoundRect(-1.6, 17.4, 0.8, 5.1, 0.8, 0.8);

        art.setFill(ink);
        // The exposed side of the blade widens as its face turns away.
        double edge = Math.max(0, 1 - pose.width()) * 3.8;
        if(edge > 0)
        {
            art.fillOval(-8.4 + edge, -0.7, 16.8, 17.8);
            art.setFill(Color.web("#936bc8"));
            art.fillOval(-7.5 + edge, 0.1, 15, 16.2);
            art.setFill(ink);
        }
        art.fillOval(-8.4, -0.7, 16.8, 17.8);
        art.setFill(new LinearGradient(0, 0, 1, 1, true, CycleMethod.NO_CYCLE,
            new Stop(0, Color.web("#eafdff")), new Stop(0.43, Color.web("#64eaff")),
            new Stop(1, Color.web("#7664c7"))));
        art.fillOval(-7.3, 0.3, 14.6, 15.5);
        art.setFill(new LinearGradient(0, 0, 1, 1, true, CycleMethod.NO_CYCLE,
            new Stop(0, Color.web("#ff8bbf")), new Stop(0.46, Color.web("#ec397e")),
            new Stop(1, Color.web("#981948"))));
        art.fillOval(-6.2, 1.5, 12.4, 13);

        SnapshotParameters transparent = new SnapshotParameters();
        transparent.setFill(Color.TRANSPARENT);
        return new ImageCursor(canvas.snapshot(transparent, null), HOTSPOT_X * scale, HOTSPOT_Y * scale);
    }
}
