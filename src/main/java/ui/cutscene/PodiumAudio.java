package ui.cutscene;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import java.util.concurrent.CompletableFuture;
import javafx.application.Platform;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.UnsupportedAudioFileException;

/** Loads the podium cheer and its looping crowd ambience while the window paints. */
final class PodiumAudio
{
    private static final float SETTLE_AT_SECONDS = 5.70f;
    private static final float CROSSFADE_SECONDS = 0.65f;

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
                if(clip != null) clip.loop(Clip.LOOP_CONTINUOUSLY);
            }
            catch(IllegalStateException | SecurityException exception)
            {
                // The ceremony can still play if the audio line is no longer available.
            }
            begin.run();
        }));
    }

    /** Silences the crowd before the reverse sweep without closing its audio line. */
    void pause()
    {
        Clip clip = loaded.getNow(null);
        if(clip != null) Thread.startVirtualThread(clip::stop);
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

    /** Opens the crowd recordings, or returns null so that the ceremony goes ahead without them. */
    private static Clip loadClip()
    {
        var reactionSource = PodiumAudio.class.getResource("/audio/opening-arena.wav");
        var idleSource = PodiumAudio.class.getResource("/audio/championship-crowd-idle.wav");
        if(reactionSource == null || idleSource == null) return null;
        Clip clip = null;
        try(var reaction = AudioSystem.getAudioInputStream(reactionSource);
            var idle = AudioSystem.getAudioInputStream(idleSource))
        {
            clip = AudioSystem.getClip();
            openWithIdleLoop(clip, reaction, idle);
            return clip;
        }
        catch(IOException | UnsupportedAudioFileException | LineUnavailableException | IllegalArgumentException | SecurityException exception)
        {
            if(clip != null) clip.close();
            return null;
        }
    }

    /**
     * Joins the cheering to the quieter crowd that follows it, and loops only the quiet part. The crowd settles
     * down once and then carries on for as long as the podium is open.
     */
    private static void openWithIdleLoop(Clip clip, AudioInputStream reaction, AudioInputStream idle)
        throws IOException, LineUnavailableException
    {
        AudioFormat format = reaction.getFormat();
        if(!format.matches(idle.getFormat()) || !AudioFormat.Encoding.PCM_SIGNED.equals(format.getEncoding())
            || format.getSampleSizeInBits() != 16)
            throw new IllegalArgumentException("The crowd recordings must use matching signed 16-bit PCM.");

        int frameSize = format.getFrameSize();
        int fadeStart = Math.round(SETTLE_AT_SECONDS * format.getFrameRate());
        int fadeFrames = Math.round(CROSSFADE_SECONDS * format.getFrameRate());
        int loopStart = fadeStart + fadeFrames;
        int fadeBytes = fadeFrames * frameSize;
        byte[] reactionPcm = reaction.readNBytes(loopStart * frameSize);
        byte[] idlePcm = idle.readAllBytes();
        if(reactionPcm.length != loopStart * frameSize || idlePcm.length < fadeBytes)
            throw new IllegalArgumentException("The crowd recordings must cover the full crossfade.");

        // The cheering comes first, then the quiet crowd from the point where the fade has finished.
        byte[] combinedPcm = Arrays.copyOf(reactionPcm, reactionPcm.length + idlePcm.length);
        System.arraycopy(idlePcm, fadeBytes, combinedPcm, reactionPcm.length, idlePcm.length - fadeBytes);
        // Bring back the idle frames used by the crossfade to complete the loop.
        System.arraycopy(idlePcm, 0, combinedPcm, combinedPcm.length - fadeBytes, fadeBytes);

        ByteOrder order = format.isBigEndian() ? ByteOrder.BIG_ENDIAN : ByteOrder.LITTLE_ENDIAN;
        ByteBuffer reactionSamples = ByteBuffer.wrap(reactionPcm).order(order);
        ByteBuffer idleSamples = ByteBuffer.wrap(idlePcm).order(order);
        ByteBuffer combinedSamples = ByteBuffer.wrap(combinedPcm).order(order);
        for(int frame = 0; frame < fadeFrames; frame++)
        {
            // Fading along a quarter circle keeps the crowd's loudness steady throughout.
            double angle = (Math.PI / 2) * frame / (fadeFrames - 1);
            double reactionGain = Math.cos(angle);
            double idleGain = Math.sin(angle);
            for(int channel = 0; channel < format.getChannels(); channel++)
            {
                int idleOffset = frame * frameSize + channel * Short.BYTES;
                int reactionOffset = fadeStart * frameSize + idleOffset;
                long blended = Math.round(reactionSamples.getShort(reactionOffset) * reactionGain
                    + idleSamples.getShort(idleOffset) * idleGain);
                combinedSamples.putShort(reactionOffset, (short) Math.clamp(blended, Short.MIN_VALUE, Short.MAX_VALUE));
            }
        }
        clip.open(format, combinedPcm, 0, combinedPcm.length);
        clip.setLoopPoints(loopStart, clip.getFrameLength() - 1);
    }
}
