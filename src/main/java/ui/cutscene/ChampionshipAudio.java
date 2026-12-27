package ui.cutscene;

import java.io.IOException;
import java.util.concurrent.CompletableFuture;
import javafx.application.Platform;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import javax.sound.sampled.FloatControl;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.UnsupportedAudioFileException;

/** Preloads the arena ambience and spotlight reactions independently of the animation. */
final class ChampionshipAudio
{
    private static final int IDLE_CROWD = 3;
    private static final int SUSTAINED_CHEER = 4;
    private static final String[] TRACKS = {
        "/audio/championship-cheer-left.wav",
        "/audio/championship-cheer-right.wav",
        "/audio/championship-cheer-both.wav",
        "/audio/championship-crowd-idle.wav",
        "/audio/championship-crowd-cheering.wav"
    };

    private final CompletableFuture<Clip[]> loaded = new CompletableFuture<>();
    private Clip[] ready;
    private FloatControl cheerGain;
    private double cheerLevel;
    private boolean startRequested;
    private boolean closed;

    ChampionshipAudio()
    {
        Thread.startVirtualThread(() -> {
            Clip[] clips = new Clip[TRACKS.length];
            for(int i = 0; i < TRACKS.length; i++) clips[i] = loadClip(TRACKS[i]);
            loaded.complete(clips);
        });
    }

    /** Called on the JavaFX thread after the opening frame has painted. */
    void startWhenReady(Runnable start)
    {
        if(startRequested || closed) return;
        startRequested = true;
        loaded.thenAccept(clips -> Platform.runLater(() -> {
            if(closed) return;
            ready = clips;
            Clip cheer = ready[SUSTAINED_CHEER];
            if(cheer != null && cheer.isControlSupported(FloatControl.Type.MASTER_GAIN))
                cheerGain = (FloatControl) cheer.getControl(FloatControl.Type.MASTER_GAIN);
            start.run();
        }));
    }

    void startCrowd()
    {
        play(IDLE_CROWD, true);
    }

    /** Plays the reaction for the left player, right player, or both players. */
    void cheer(int moment)
    {
        play(moment, false);
    }

    /** Blends a continuous cheer into the idle crowd through the ceremony and exit. */
    void setCheerLevel(double level)
    {
        if(ready == null || cheerLevel == level) return;
        Clip clip = ready[SUSTAINED_CHEER];
        if(clip == null) return;
        boolean wasSilent = cheerLevel == 0;
        cheerLevel = level;
        try
        {
            if(level == 0)
            {
                clip.stop();
                return;
            }
            if(cheerGain != null)
            {
                float decibels = (float) (20 * Math.log10(level));
                cheerGain.setValue(Math.clamp(decibels, cheerGain.getMinimum(), cheerGain.getMaximum()));
            }
            if(wasSilent) play(SUSTAINED_CHEER, true);
        }
        catch(IllegalStateException | SecurityException exception)
        {
            // Keep the ceremony moving if the audio line becomes unavailable.
        }
    }

    /** Restarts one of the crowd recordings, either once or on a loop. */
    private void play(int track, boolean loop)
    {
        if(ready == null) return;
        Clip clip = ready[track];
        if(clip == null) return;
        try
        {
            clip.setFramePosition(0);
            if(loop) clip.loop(Clip.LOOP_CONTINUOUSLY);
            else clip.start();
        }
        catch(IllegalStateException | SecurityException exception)
        {
            // Keep the ceremony moving if the audio line becomes unavailable.
        }
    }

    /** Silences the crowd while keeping its clips open through the reverse sweep. */
    void pause()
    {
        Clip[] clips = ready;
        if(clips == null) return;
        Thread.startVirtualThread(() -> {
            for(Clip clip : clips)
                if(clip != null && clip.isRunning()) clip.stop();
        });
    }

    /** Closes existing and still-loading clips after dismissal on the JavaFX thread. */
    void close()
    {
        if(closed) return;
        closed = true;
        ready = null;
        cheerGain = null;
        loaded.thenAccept(clips -> Thread.startVirtualThread(() -> {
            for(Clip clip : clips) closeClip(clip);
        }));
    }

    /** Opens a recording, or returns null so that the ceremony goes ahead without it. */
    private static Clip loadClip(String path)
    {
        var source = ChampionshipAudio.class.getResource(path);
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
            closeClip(clip);
            return null;
        }
    }

    private static void closeClip(Clip clip)
    {
        if(clip == null) return;
        try
        {
            clip.close();
        }
        catch(IllegalStateException | SecurityException exception)
        {
            // Continue releasing any other clips.
        }
    }
}
