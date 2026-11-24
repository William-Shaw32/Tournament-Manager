package utilities;

import java.io.IOException;
import java.util.concurrent.CompletableFuture;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.SourceDataLine;
import javax.sound.sampled.UnsupportedAudioFileException;

/** Streams the closing cue with a small buffer so the sweep can follow the audio device. */
final class CutsceneCloseSound
{
    private static final double BUFFER_SECONDS = 0.045;
    private final SourceDataLine line;
    private final byte[] pcm;
    private final int frameSize;

    private CutsceneCloseSound(SourceDataLine line, byte[] pcm, int frameSize)
    {
        this.line = line;
        this.pcm = pcm;
        this.frameSize = frameSize;
    }

    /** Loads the sample and opens its output line before a cutscene needs it. */
    static CutsceneCloseSound load()
    {
        var resource = CutsceneCloseSound.class.getResource("/audio/cutscene-reveal-reverse.wav");
        if(resource == null) return null;

        SourceDataLine line = null;
        try(var sample = AudioSystem.getAudioInputStream(resource))
        {
            var format = sample.getFormat();
            byte[] pcm = sample.readAllBytes();
            int bufferFrames = (int)Math.ceil(format.getFrameRate() * BUFFER_SECONDS);
            line = AudioSystem.getSourceDataLine(format);
            line.open(format, bufferFrames * format.getFrameSize());
            return new CutsceneCloseSound(line, pcm, format.getFrameSize());
        }
        catch(IOException | LineUnavailableException | UnsupportedAudioFileException | IllegalArgumentException exception)
        {
            if(line != null) line.close();
            return null;
        }
    }

    /** Signals after the playhead moves, and discards the queued audio if the sweep times out. */
    synchronized void play(CompletableFuture<Void> started)
    {
        if(started.isCancelled() || !line.isOpen())
        {
            started.complete(null);
            return;
        }

        long initialFrame = line.getLongFramePosition();
        int written = 0;
        try
        {
            line.start();
            while(line.isOpen() && !started.isCancelled())
            {
                int writable = Math.min(pcm.length - written, line.available());
                writable -= writable % frameSize;
                if(writable > 0) written += line.write(pcm, written, writable);

                if(written > 0 && line.getLongFramePosition() > initialFrame) started.complete(null);
                if(written == pcm.length && started.isDone())
                {
                    if(!started.isCancelled()) line.drain();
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
            started.complete(null);
        }
    }

    /** Releases the pre-opened audio line at app shutdown. */
    void close()
    {
        line.close();
    }
}
