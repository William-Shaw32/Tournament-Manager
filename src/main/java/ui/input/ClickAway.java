package ui.input;

import java.util.function.Predicate;
import javafx.event.EventHandler;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.input.MouseEvent;

/** Reacts to presses that land outside a control, such as to clear its selection. */
public final class ClickAway
{
    private ClickAway() {}

    /**
     * Watches every press in the control's window
     * @param control The control to watch around
     * @param ignored Where a press outside the control should still do nothing
     * @param action Runs for each press anywhere else
     */
    public static void install(Node control, Predicate<Node> ignored, Runnable action)
    {
        EventHandler<MouseEvent> pressed = event -> {
            if(event.getTarget() instanceof Node target && (isWithin(target, control) || ignored.test(target))) return;
            action.run();
        };
        control.sceneProperty().addListener((property, before, after) -> follow(before, after, pressed));
        follow(null, control.getScene(), pressed);
    }

    private static void follow(Scene before, Scene after, EventHandler<MouseEvent> pressed)
    {
        if(before != null) before.removeEventFilter(MouseEvent.MOUSE_PRESSED, pressed);
        if(after != null) after.addEventFilter(MouseEvent.MOUSE_PRESSED, pressed);
    }

    /** Whether a node is this container or anywhere inside it. */
    public static boolean isWithin(Node node, Node container)
    {
        for(Node at = node; at != null; at = at.getParent()) if(at == container) return true;
        return false;
    }
}
