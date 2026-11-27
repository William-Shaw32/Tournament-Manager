package controllers;

import javafx.geometry.Rectangle2D;
import javafx.scene.image.Image;

/** Identifies the matching tiles in the musician sprite sheets. */
enum MusicianSprite
{
    BASS, GUITAR, SAX, DRUMS, SINGER, KEYTAR;

    private static final int TILE_SIZE = 512;

    /** Provides the shared artwork for each musician's resting pose. */
    static Image portraits()
    {
        return Portraits.IMAGE;
    }

    /** Locates this musician in any of the matching sprite sheets. */
    Rectangle2D viewport()
    {
        int index = ordinal();
        return new Rectangle2D(index % 3 * TILE_SIZE, index / 3 * TILE_SIZE, TILE_SIZE, TILE_SIZE);
    }

    private static final class Portraits
    {
        private static final Image IMAGE =
            new Image(MusicianSprite.class.getResource("/images/podium-musicians.png").toExternalForm());
    }
}
