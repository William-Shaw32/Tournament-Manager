package controllers;

import java.io.IOException;
import java.util.concurrent.CompletableFuture;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.UnsupportedAudioFileException;
import javafx.application.Platform;

/** Loads the arena's crowd reaction while the ceremony window paints. */
final class PodiumAudio
{
    private final CompletableFuture<Clip> loaded = new CompletableFuture<>();
    private boolean startRequested;
    private boolean closed;

    PodiumAudio()
    {
        Thread.startVirtualThread(() -> loaded.complete(loadClip()));
    }

    /** Called on the JavaFX thread after the ceremony window's first paint. */
    void startWhenReady(Runnable begin)
    {
        if(startRequested || closed) return;
        startRequested = true;
        loaded.thenAccept(clip -> Platform.runLater(() -> {
            if(closed) return;
            try
            {
                if(clip != null) clip.start();
            }
            catch(IllegalStateException | SecurityException exception)
            {
                // The ceremony can still play if the audio line is no longer available.
            }
            begin.run();
        }));
    }

    /** Called on the JavaFX thread when the ceremony is dismissed. */
    void close()
    {
        if(closed) return;
        closed = true;
        // Release the line even if it only becomes available after dismissal.
        loaded.thenAccept(clip -> {
            if(clip != null) Thread.startVirtualThread(() -> {
                try { clip.stop(); }
                finally { clip.close(); }
            });
        });
    }

    private static Clip loadClip()
    {
        var source = PodiumAudio.class.getResource("/audio/opening-arena.wav");
        if(source == null) return null;
        Clip clip = null;
        try(var samples = AudioSystem.getAudioInputStream(source))
        {
            clip = AudioSystem.getClip();
            clip.open(samples);
            return clip;
        }
        catch(IOException | UnsupportedAudioFileException | LineUnavailableException | IllegalArgumentException | SecurityException exception)
        {
            if(clip != null) clip.close();
            return null;
        }
    }
}
