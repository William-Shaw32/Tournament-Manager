package ui.style;

import javafx.beans.InvalidationListener;
import javafx.beans.Observable;
import javafx.scene.image.Image;

/** Loads artwork in the background and waits for it before composing the window's first frame. */
public final class CutsceneArtwork
{
    private CutsceneArtwork() {}

    /** Starts decoding an image without blocking the JavaFX thread. */
    public static Image load(Class<?> owner, String filename)
    {
        return new Image(owner.getResource("/images/" + filename).toExternalForm(), true);
    }

    /** Runs the action once the supplied images have finished loading. */
    public static void whenReady(Runnable action, Image... images)
    {
        for(Image image : images)
        {
            if(image.getProgress() >= 1) continue;
            image.progressProperty().addListener(new InvalidationListener()
            {
                @Override
                public void invalidated(Observable property)
                {
                    if(image.getProgress() < 1) return;
                    property.removeListener(this);
                    whenReady(action, images);
                }
            });
            return;
        }
        action.run();
    }
}
