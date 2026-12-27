package ui.sound;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.SourceDataLine;

/**
 * Keeps the audio output awake while someone is using the app. Bluetooth headphones let their link
 * fall asleep after a few seconds of quiet and miss the start of the next sound while it wakes, which
 * swallows short clicks entirely. Any mouse or key activity starts a stream of silence, so by the time
 * a button is reached the link is already awake. The stream stops after a quiet spell, which lets the
 * computer and headphones sleep as usual.
 */
final class AudioWake
{
    private static final AudioFormat FORMAT = new AudioFormat(44_100, 16, 2, true, false);
    /** Silence is written in 20 ms pieces, with about 100 ms waiting in the device. */
    private static final int CHUNK_BYTES = 44_100 / 50 * 4;
    private static final long DEFAULT_IDLE_NANOS = 90_000_000_000L;
    /** After the output fails to open, wait before trying again rather than on every mouse move. */
    private static final long RETRY_NANOS = 30_000_000_000L;

    private final long idleNanos;
    private final Object lock = new Object();
    private volatile long lastActivity;
    private volatile boolean closed;
    private boolean streaming;
    private long retryAt;

    AudioWake()
    {
        this(DEFAULT_IDLE_NANOS);
    }

    /** @param idleNanos How long the stream keeps going after the last activity */
    AudioWake(long idleNanos)
    {
        this.idleNanos = idleNanos;
    }

    /** Notes that someone is using the app, starting the silent stream if it has stopped. */
    void activity()
    {
        long now = System.nanoTime();
        lastActivity = now;
        if(closed) return;
        synchronized(lock)
        {
            if(streaming || retryAt != 0 && now - retryAt < 0) return;
            streaming = true;
        }
        Thread.ofPlatform().daemon().name("audio-wake").start(this::stream);
    }

    /** Whether the silent stream is currently running. */
    boolean isStreaming()
    {
        synchronized(lock) { return streaming; }
    }

    /** Stops the stream for good. */
    void close()
    {
        closed = true;
    }

    /** Plays silence until the app has been left alone for a while, then lets the audio output go. */
    private void stream()
    {
        boolean opened = false;
        while(true)
        {
            SourceDataLine line = null;
            try
            {
                line = AudioSystem.getSourceDataLine(FORMAT);
                line.open(FORMAT, CHUNK_BYTES * 5);
                line.start();
                opened = true;
                byte[] silence = new byte[CHUNK_BYTES];
                // Writing blocks while the device buffer is full, which paces the loop.
                while(!closed && System.nanoTime() - lastActivity < idleNanos)
                    line.write(silence, 0, silence.length);
            }
            catch(LineUnavailableException | IllegalArgumentException | SecurityException unavailable)
            {
                opened = false;
            }
            finally
            {
                if(line != null)
                {
                    line.stop();
                    line.close();
                }
            }
            synchronized(lock)
            {
                if(!opened) retryAt = System.nanoTime() + RETRY_NANOS;
                // Activity that arrived just as the stream ran out keeps it going.
                if(opened && !closed && System.nanoTime() - lastActivity < idleNanos) continue;
                streaming = false;
                return;
            }
        }
    }
}
