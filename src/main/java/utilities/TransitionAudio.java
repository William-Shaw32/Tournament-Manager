package utilities;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.SourceDataLine;
import javax.sound.sampled.UnsupportedAudioFileException;
import utilities.ButtonSounds.Cue;

/** Streams consecutive transition cues over one pre-opened, low-latency audio line. */
final class TransitionAudio
{
    private static final int RATE = 44_100;
    private static final int FRAME_SIZE = 4;
    private static final int BUFFER_FRAMES = (int)Math.ceil(RATE * 0.045);
    private static final AudioFormat FORMAT = new AudioFormat(RATE, 16, 2, true, false);
    private final ExecutorService worker =
        Executors.newSingleThreadExecutor(Thread.ofPlatform().daemon().name("transition-audio").factory());
    private final Map<String, byte[]> samples = new HashMap<>();
    private SourceDataLine line;
    private volatile boolean closed;

    /** Loads PCM and opens the output device in the background. */
    void prepare(Iterable<String> resources)
    {
        worker.execute(() -> {
            for(String resource : resources) load(resource);
            if(samples.isEmpty() || closed) return;
            try
            {
                line = AudioSystem.getSourceDataLine(FORMAT);
                line.open(FORMAT, BUFFER_FRAMES * FRAME_SIZE);
            }
            catch(LineUnavailableException | IllegalArgumentException unavailable)
            {
                if(line != null) line.close();
                line = null;
            }
        });
    }

    /** Enqueues a cue on the audio worker and exposes the playback state to JavaFX. */
    Cue play(String resource)
    {
        Cue cue = new Cue();
        worker.execute(() -> playSample(samples.get(resource), cue));
        return cue;
    }

    /** Keeps the audio line off the JavaFX thread, including at shutdown. */
    void close()
    {
        closed = true;
        worker.execute(() -> {
            if(line != null) line.close();
        });
        worker.shutdown();
    }

    /** Loads stereo PCM and expands mono effects to the same format as the window cues. */
    private void load(String resource)
    {
        var source = TransitionAudio.class.getResource(resource);
        if(source == null) return;
        try(var sample = AudioSystem.getAudioInputStream(source))
        {
            try(var pcm = AudioSystem.getAudioInputStream(FORMAT, sample))
            {
                samples.put(resource, pcm.readAllBytes());
            }
        }
        catch(IOException | UnsupportedAudioFileException | IllegalArgumentException unavailable)
        {
            // Missing audio should never prevent a window from opening.
        }
    }

    /** Waits for the playhead to start, then drains the final device buffer before the next cue. */
    private void playSample(byte[] pcm, Cue cue)
    {
        if(pcm == null || line == null || closed || cue.cancelled)
        {
            cue.finished = true;
            return;
        }

        long firstFrame = line.getLongFramePosition();
        long timeout = System.nanoTime() + 2_000_000_000L;
        int written = 0;
        try
        {
            line.start();
            while(!closed && !cue.cancelled && System.nanoTime() < timeout)
            {
                int writable = Math.min(pcm.length - written, line.available());
                writable -= writable % FRAME_SIZE;
                if(writable > 0) written += line.write(pcm, written, writable);

                long playedFrames = line.getLongFramePosition() - firstFrame;
                if(playedFrames > 0 && !cue.started) cue.started = true;
                if(written == pcm.length && cue.hasStarted())
                {
                    if(!cue.cancelled) line.drain();
                    break;
                }
                Thread.sleep(4);
            }
        }
        catch(InterruptedException interrupted)
        {
            Thread.currentThread().interrupt();
        }
        finally
        {
            line.stop();
            line.flush();
            cue.finished = true;
        }
    }
}
