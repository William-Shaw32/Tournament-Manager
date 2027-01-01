package ui.standings;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import javafx.application.Platform;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.ReadOnlyDoubleProperty;
import javafx.beans.property.ReadOnlyDoubleWrapper;
import javafx.css.PseudoClass;
import javafx.geometry.Bounds;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.skin.VirtualFlow;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.Rectangle;
import model.Player;
import model.PlayoffLineup;
import ui.motion.FloatingNotice;
import ui.motion.VisibilityFade;

/**
 * The tags stuck to the outside of the players table between the round robin and the playoffs, one for each
 * row. Pressing one opts that player in or out. They are drawn over the scoreboard, which is empty by then,
 * and follow their rows as the table scrolls.
 */
final class PlayoffTags
{
    private static final PseudoClass PLAYING = PseudoClass.getPseudoClass("playing");
    private static final PseudoClass BLOCKED = PseudoClass.getPseudoClass("blocked");
    private static final double WIDTH = 74;
    private static final double HEIGHT = 36;
    /** How far below the top of its row a tag sits, like the tab on a folder. */
    private static final double DROP = 8;
    /** Tucks the tags under the table's border, so there is no gap between them and their rows. */
    private static final double TUCK = 1;

    private final StackPane root;
    private final TableView<Player> table;
    private final Consumer<Player> press;
    private final BooleanSupplier busy;
    private final Group overlay = new Group();
    /** Keeps the tags level with the table's scrolling area. */
    private final Rectangle clip = new Rectangle();
    private final Map<Player, Button> tags = new IdentityHashMap<>();
    private final Map<String, FloatingNotice> notices = new HashMap<>();
    private final ReadOnlyBooleanWrapper showing = new ReadOnlyBooleanWrapper();
    private final ReadOnlyDoubleWrapper rightEdge = new ReadOnlyDoubleWrapper();
    private final Runnable pulse = this::pulse;
    private Scene pulseScene;

    /**
     * @param root The main screen, which the tags are drawn over
     * @param press Opts a player in or out
     * @param busy Whether the table or scoreboard is still moving, which the tags wait for
     */
    PlayoffTags(StackPane root, TableView<Player> table, Consumer<Player> press, BooleanSupplier busy)
    {
        this.root = root;
        this.table = table;
        this.press = press;
        this.busy = busy;
        overlay.setId("playoffTags");
        overlay.setManaged(false);
        overlay.setAutoSizeChildren(false);
        overlay.setVisible(false);
        overlay.setClip(clip);
        root.getChildren().add(overlay);
    }

    /** Whether the tags are on screen, or on their way in. */
    ReadOnlyBooleanProperty showingProperty() { return showing.getReadOnlyProperty(); }

    /** How far across the window the tags reach, in scene coordinates. */
    ReadOnlyDoubleProperty rightEdgeProperty() { return rightEdge.getReadOnlyProperty(); }

    /**
     * Shows who is in and who is out, as soon as nothing else is moving
     * @param lineup Who is in the playoffs
     * @param disabled Whether nobody can be opted in or out for now
     */
    void show(PlayoffLineup lineup, boolean disabled)
    {
        List<Player> players = table.getItems();
        tags.entrySet().removeIf(tag -> {
            if(players.contains(tag.getKey())) return false;
            overlay.getChildren().remove(tag.getValue());
            return true;
        });
        for(Player player : players)
        {
            Button tag = tags.computeIfAbsent(player, this::createTag);
            boolean playing = lineup.isPlaying(player);
            tag.setText(playing ? "Opt Out" : "Opt In");
            tag.pseudoClassStateChanged(PLAYING, playing);
            tag.pseudoClassStateChanged(BLOCKED, playing && !lineup.canOptOut(player));
            tag.setDisable(disabled);
        }
        Scene scene = root.getScene();
        if(pulseScene == null && scene != null)
        {
            pulseScene = scene;
            // The rows have to be laid out before the tags can line up with them.
            pulseScene.addPostLayoutPulseListener(pulse);
        }
        Platform.requestNextPulse();
    }

    /** Fades the tags away. */
    void hide()
    {
        if(pulseScene != null) pulseScene.removePostLayoutPulseListener(pulse);
        pulseScene = null;
        setShowing(false);
    }

    /** Explains beside a player's tag why they cannot opt out. */
    void explain(Player player, String reason)
    {
        Button tag = tags.get(player);
        if(tag == null || !tag.isVisible()) return;
        Bounds bounds = tag.localToScene(tag.getLayoutBounds());
        notices.computeIfAbsent(reason, message -> new FloatingNotice(root, message))
            .show(bounds, bounds.getCenterX(), false);
    }

    private Button createTag(Player player)
    {
        Button tag = new Button();
        tag.getStyleClass().add("playoff-tag");
        tag.setUserData(player);
        tag.setVisible(false);
        tag.setOnAction(event -> press.accept(player));
        // A wheel turned over a tag scrolls the table it belongs to.
        tag.addEventHandler(ScrollEvent.SCROLL, event -> {
            if(table.lookup(".virtual-flow") instanceof VirtualFlow<?> flow) flow.scrollPixels(-event.getDeltaY());
            event.consume();
        });
        overlay.getChildren().add(tag);
        return tag;
    }

    /** Runs after each layout, keeping the tags beside their rows and out of the way of anything moving. */
    private void pulse()
    {
        boolean ready = !busy.getAsBoolean();
        if(ready) place();
        setShowing(ready);
        // The next frame is only certain to come while something is animating.
        if(!ready) Platform.requestNextPulse();
    }

    private void setShowing(boolean show)
    {
        overlay.setMouseTransparent(!show);
        VisibilityFade.show(overlay, show);
        showing.set(show);
    }

    /** Lines each tag up with its row, leaving out any row that has scrolled out of sight. */
    private void place()
    {
        if(!(table.lookup(".virtual-flow") instanceof VirtualFlow<?> flow)
            || !(flow.lookup(".clipped-container") instanceof Node viewport)) return;
        Bounds area = root.sceneToLocal(table.localToScene(table.getLayoutBounds()));
        Bounds visible = root.sceneToLocal(viewport.localToScene(viewport.getLayoutBounds()));
        double left = area.getMaxX() - TUCK;
        clip.setX(left);
        clip.setY(visible.getMinY());
        clip.setWidth(WIDTH);
        clip.setHeight(visible.getHeight());
        rightEdge.set(root.localToScene(left + WIDTH, 0).getX());
        for(int i = 0; i < table.getItems().size(); i++)
        {
            Player player = table.getItems().get(i);
            Button tag = tags.get(player);
            if(tag == null) continue;
            boolean shown = flow.getVisibleCell(i) instanceof TableRow<?> row && row.getItem() == player;
            tag.setVisible(shown);
            if(!shown) continue;
            Node row = flow.getVisibleCell(i);
            Bounds bounds = root.sceneToLocal(row.localToScene(row.getLayoutBounds()));
            tag.setAccessibleText(tag.getText() + ", " + player.getName());
            tag.resizeRelocate(left, Math.round(bounds.getMinY() + DROP), WIDTH, HEIGHT);
        }
    }
}
