package utilities;

import static org.junit.Assert.*;
import static org.junit.Assume.*;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.SourceDataLine;
import org.junit.Test;

/** Checks that activity keeps the audio output awake and that it stops again after a quiet spell. */
public class AudioWakeTest
{
    /** Waits until the condition holds or the time runs out. */
    private static boolean within(long millis, java.util.function.BooleanSupplier condition) throws InterruptedException
    {
        long end = System.currentTimeMillis() + millis;
        while(System.currentTimeMillis() < end)
        {
            if(condition.getAsBoolean()) return true;
            Thread.sleep(10);
        }
        return condition.getAsBoolean();
    }

    @Test public void activityStreamsSilenceUntilAQuietSpell() throws Exception
    {
        AudioFormat format = new AudioFormat(44_100, 16, 2, true, false);
        assumeTrue("Needs an audio output", AudioSystem.isLineSupported(new DataLine.Info(SourceDataLine.class, format)));
        AudioWake wake = new AudioWake(400_000_000L);
        try
        {
            assertFalse(wake.isStreaming());
            wake.activity();
            assertTrue("Activity starts the stream", wake.isStreaming());
            // Steady activity keeps it going past the quiet spell.
            for(int i = 0; i < 8; i++)
            {
                Thread.sleep(100);
                wake.activity();
            }
            assertTrue("Ongoing activity keeps it awake", wake.isStreaming());
            assertTrue("A quiet spell stops it", within(2000, () -> !wake.isStreaming()));
            wake.activity();
            assertTrue("New activity starts it again", wake.isStreaming());
        }
        finally
        {
            wake.close();
        }
        assertTrue("Closing stops it", within(2000, () -> !wake.isStreaming()));
    }
}
