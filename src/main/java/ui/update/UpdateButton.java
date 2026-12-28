package ui.update;

import javafx.animation.Animation;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.PauseTransition;
import javafx.animation.Timeline;
import javafx.scene.control.Button;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.SVGPath;
import javafx.util.Duration;
import ui.motion.VisibilityFade;

/**
 * The button in the corner that offers a new version. While the version downloads, its gold fills the
 * button from the left, so that it doubles as the progress bar. Pointing at it then offers to cancel.
 */
public final class UpdateButton extends Button
{
    private static final String DOWNLOAD_ICON = "M5 0h2v5h3L6 9.5 2 5h3z M0 11h12v2H0z";
    private static final String CANCEL_ICON =
        "M1.5 1L6 5.5 10.5 1 12 2.5 7.5 7 12 11.5 10.5 13 6 8.5 1.5 13 0 11.5 4.5 7 0 2.5z";
    private static final Duration FILL = Duration.millis(180);

    /** The button before it fills, and the gold over it, which is cut off at the progress so far. */
    private final HBox empty = layer("update-empty");
    private final HBox gold = layer("update-gold");
    private final Rectangle filled = new Rectangle();
    private Timeline filling;
    private boolean downloading;
    /** Keeps the press that starts the download, or a double click, from cancelling it straight away. */
    private final PauseTransition settling = new PauseTransition(Duration.seconds(1));

    /** Creates the button hidden, as it stays unless there is an update. */
    public UpdateButton()
    {
        getStyleClass().add("update-button");
        setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
        setGraphic(new StackPane(empty, gold));
        filled.heightProperty().bind(gold.heightProperty());
        // Both layers share one size, so their words line up exactly where the gold stops.
        gold.setMinWidth(USE_PREF_SIZE);
        setVisible(false);
        settling.setOnFinished(event -> nameDownload());
        hoverProperty().addListener((property, before, after) -> nameDownload());
        focusVisibleProperty().addListener((property, before, after) -> nameDownload());
        showAvailable();
    }

    private static HBox layer(String style)
    {
        SVGPath icon = new SVGPath();
        icon.getStyleClass().add("update-icon");
        HBox layer = new HBox(icon, new Label());
        layer.getStyleClass().addAll("update-layer", style);
        return layer;
    }

    /** Fades the button in or out. */
    public void show(boolean visible) { VisibilityFade.show(this, visible); }

    /** Offers the update, ready to be pressed. */
    public void showAvailable()
    {
        stopDownloading();
        gold.setClip(null);
        say("Update Available", DOWNLOAD_ICON);
        setDisable(false);
    }

    /** Empties the button, ready to fill as the update arrives. */
    public void showDownloading()
    {
        stopFilling();
        filled.setWidth(0);
        gold.setClip(filled);
        downloading = true;
        settling.playFromStart();
        nameDownload();
        setDisable(false);
    }

    /** Whether pressing the button now is meant to cancel the download. */
    public boolean isCancelReady() { return downloading && settling.getStatus() != Animation.Status.RUNNING; }

    /** Says what is happening, or what a press would do while the button is pointed at or reached by keyboard. */
    private void nameDownload()
    {
        if(!downloading) return;
        if(isCancelReady() && (isHover() || isFocusVisible())) say("Cancel", CANCEL_ICON);
        else say("Downloading", DOWNLOAD_ICON);
    }

    /**
     * Fills the button to show how much has arrived
     * @param portion From 0 to 1
     */
    public void showProgress(double portion)
    {
        stopFilling();
        filling = new Timeline(new KeyFrame(FILL,
            new KeyValue(filled.widthProperty(), gold.getWidth() * portion, Interpolator.EASE_OUT)));
        filling.play();
    }

    /** Shows that everything has arrived and the app is about to restart. */
    public void showInstalling()
    {
        stopDownloading();
        gold.setClip(null);
        say("Installing", DOWNLOAD_ICON);
        setDisable(true);
    }

    private void stopDownloading()
    {
        stopFilling();
        downloading = false;
        settling.stop();
    }

    private void stopFilling()
    {
        if(filling != null) filling.stop();
        filling = null;
    }

    private void say(String words, String icon)
    {
        for(HBox layer : new HBox[] {empty, gold})
        {
            ((SVGPath)layer.getChildren().get(0)).setContent(icon);
            ((Label)layer.getChildren().get(1)).setText(words);
        }
        setAccessibleText(words);
    }
}
