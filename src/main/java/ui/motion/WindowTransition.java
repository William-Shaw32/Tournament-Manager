package ui.motion;

import java.util.ArrayDeque;
import java.util.function.DoubleConsumer;
import java.util.function.Supplier;
import javafx.animation.AnimationTimer;
import javafx.animation.PauseTransition;
import javafx.util.Duration;
import ui.sound.ButtonSounds.Cue;

/** Gives window effects one animation lane, including the snapshot and audio handoffs. */
public final class WindowTransition
{
    private static final ArrayDeque<WindowTransition> waiting = new ArrayDeque<>();
    private static final long AUDIO_START_TIMEOUT = 1_500_000_000L;
    private static final long AUDIO_END_GRACE = 250_000_000L;
    private static final long MAX_FRAME_STEP = 50_000_000L;
    private static WindowTransition active;
    private static boolean settling;

    private final Runnable prepare;
    private AnimationTimer timer;
    private Cue cue;

    public WindowTransition(Runnable prepare)
    {
        this.prepare = prepare;
    }

    /** Waits until the previous overlay is gone before capturing another window. */
    public void enqueue()
    {
        waiting.addLast(this);
        startNext();
    }

    /** Starts the visuals on the cue's first audible frame and waits for its tail at the end. */
    public void play(long durationNanos, Supplier<Cue> audio, DoubleConsumer draw, Runnable onFinished)
    {
        timer = new AnimationTimer()
        {
            private long requestedAt;
            private long previousFrame;
            private long elapsed;
            private long drawnLastFrameAt;

            @Override
            public void handle(long now)
            {
                if(cue == null)
                {
                    cue = audio.get();
                    requestedAt = now;
                }
                if(previousFrame == 0)
                {
                    if(!cue.hasStarted() && !cue.isFinished())
                    {
                        if(now - requestedAt < AUDIO_START_TIMEOUT) return;
                        cue.cancel();
                    }
                }
                // A late pulse must not jump past the reveal after a slow native window handoff.
                else elapsed += Math.min(now - previousFrame, MAX_FRAME_STEP);
                previousFrame = now;
                if(elapsed < durationNanos) draw.accept((double)elapsed / durationNanos);
                else
                {
                    if(drawnLastFrameAt == 0)
                    {
                        draw.accept(1);
                        drawnLastFrameAt = now;
                    }
                    if(cue.isFinished() || now - drawnLastFrameAt >= AUDIO_END_GRACE) onFinished.run();
                }
            }
        };
        timer.start();
    }

    /** Removes a hidden window from the queue or releases the active transition. */
    public void finish()
    {
        if(active != this)
        {
            waiting.remove(this);
            return;
        }
        if(timer != null) timer.stop();
        if(cue != null && !cue.isFinished()) cue.cancel();
        active = null;
        settling = true;
        PauseTransition gap = new PauseTransition(Duration.millis(65));
        gap.setOnFinished(event -> {
            settling = false;
            startNext();
        });
        gap.play();
    }

    /** Starts the oldest pending window once there has been a pulse with the previous overlay gone. */
    private static void startNext()
    {
        if(active != null || settling || waiting.isEmpty()) return;
        active = waiting.removeFirst();
        active.prepare.run();
    }
}
