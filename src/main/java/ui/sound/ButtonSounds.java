package ui.sound;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import javafx.beans.value.ObservableBooleanValue;
import javafx.collections.ListChangeListener;
import javafx.event.ActionEvent;
import javafx.event.Event;
import javafx.event.EventHandler;
import javafx.event.EventType;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.Pagination;
import javafx.scene.control.Spinner;
import javafx.scene.input.InputEvent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.stage.Window;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import javax.sound.sampled.FloatControl;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.UnsupportedAudioFileException;

/** Plays audio feedback for controls, tournament actions, and reveals. */
public final class ButtonSounds
{
    private static final Object MUTE_CONDITION = new Object();
    private static final EventType<SoundRequest> PLAY_SOUND = new EventType<>(Event.ANY, "PLAY_SOUND");
    /** A sound cut short gets quieter over this many steps, since stopping it at full volume would click. */
    private static final int FADE_STEPS = 10;
    private static final int FADE_STEP_MILLIS = 20;
    private static final float FADE_STEP_DECIBELS = 4f;

    /** Every sound and its recording, with any change to its volume. */
    private enum Sound
    {
        UP("/audio/button-press.wav"),
        DOWN("/audio/button-press-down.wav"),
        PAGE_FORWARD("/audio/page-forward.wav"),
        PAGE_BACK("/audio/page-back.wav"),
        VIEWER_PORTAL("/audio/viewer-portal-open.wav"),
        CUTSCENE_REVEAL("/audio/cutscene-reveal.wav"),
        CUTSCENE_CLOSE("/audio/cutscene-reveal-reverse.wav"),
        SCHEDULE_COMPLETE("/audio/schedule-generated.wav"),
        GAME_ENDED("/audio/game-ended.wav"),
        SIX_SEVEN("/audio/six-seven.wav"),
        PLAYOFF_CARD_FALL("/audio/playoff-card-fall.wav"),
        PLAYOFF_CARD_LAND("/audio/playoff-card-land.wav"),
        WARNING_ALERT("/audio/warning-alert.wav"),
        EDIT_CONFIRMED("/audio/edit-confirmed.wav"),
        DATAPAD_PAGE("/audio/datapad-page.wav"),
        SCHEDULE_PICKUP("/audio/button-press.wav", -14f),
        SCHEDULE_DROP("/audio/button-press-down.wav", -8f);

        private final String resource;
        private final float gainDecibels;

        Sound(String resource)
        {
            this(resource, 0f);
        }

        Sound(String resource, float gainDecibels)
        {
            this.resource = resource;
            this.gainDecibels = gainDecibels;
        }

        /** Shares the window audio lane for cues that commonly lead into or out of a transition. */
        boolean isPaced()
        {
            return switch(this)
            {
                case VIEWER_PORTAL, CUTSCENE_REVEAL, CUTSCENE_CLOSE, WARNING_ALERT,
                    GAME_ENDED, SCHEDULE_COMPLETE, EDIT_CONFIRMED -> true;
                default -> false;
            };
        }
    }

    /** Asks for a sound from anywhere in a window, so that callers need only something in that window. */
    private static final class SoundRequest extends Event
    {
        private final Sound sound;
        private final boolean stop;

        SoundRequest(Sound sound)
        {
            this(sound, false);
        }

        /** @param stop Whether to fade the sound out if it is still playing, rather than play it */
        SoundRequest(Sound sound, boolean stop)
        {
            super(PLAY_SOUND);
            this.sound = sound;
            this.stop = stop;
        }
    }

    /** Playback state observed by a window while it animates. */
    public static final class Cue
    {
        volatile boolean started;
        volatile boolean finished;
        volatile boolean cancelled;

        public boolean hasStarted() { return started; }
        public boolean isFinished() { return finished; }
        public void cancel() { cancelled = true; }
    }

    private final ExecutorService playback =
        Executors.newSingleThreadExecutor(Thread.ofPlatform().daemon().name("button-sound").factory());
    private final AtomicBoolean pressPending = new AtomicBoolean();
    private final EnumMap<Sound, List<Clip>> clips = new EnumMap<>(Sound.class);
    private final TransitionAudio transitionAudio = new TransitionAudio();
    private final AudioWake wake = new AudioWake();
    private Cue scheduleCue;
    /** Counts the long sounds started and cut short, so an old fade never quietens a new sound. */
    private int fade;

    private final EventHandler<ActionEvent> buttonAction = event -> {
        if(event.getTarget() instanceof ButtonBase button && !button.isDisabled())
        {
            Sound sound = buttonSound(button);
            if(sound != null) play(sound);
        }
    };
    /** Any movement or key wakes the audio output, so the sound for the coming click is heard. */
    private final EventHandler<InputEvent> activity = event -> wake.activity();
    private final EventHandler<MouseEvent> spinnerPress = this::playSpinnerPress;
    private final EventHandler<KeyEvent> navigationKey = this::playNavigationKey;
    private final EventHandler<SoundRequest> soundRequested = event -> {
        if(event.stop) playback.execute(() -> fadeOut(event.sound, ++fade, 1));
        else playRequestedSound(event.sound);
    };
    private final ListChangeListener<Window> windowsChanged = change -> {
        while(change.next())
        {
            for(Window window : change.getRemoved()) detach(window.getScene());
            for(Window window : change.getAddedSubList()) attach(window.getScene());
        }
    };

    /** Plays the vortex cue when a viewer enters or leaves. */
    public static Cue playViewerPortal(Scene scene)
    {
        return playTransition(scene, Sound.VIEWER_PORTAL);
    }

    /** Plays the electric sweep in the matching direction and reports when it is audible. */
    public static Cue playCutsceneSweep(Scene scene, boolean closing)
    {
        return playTransition(scene, closing ? Sound.CUTSCENE_CLOSE : Sound.CUTSCENE_REVEAL);
    }

    /**
     * Plays the soft pop for a change that has been applied, such as a confirmed edit or the end of a
     * tournament. It shares the window audio lane, so a schedule sound requested after it waits until
     * it has finished.
     */
    public static Cue playChangesApplied(Scene scene)
    {
        return playTransition(scene, Sound.EDIT_CONFIRMED);
    }

    /** Lets transitions proceed immediately if the app has no audio service installed. */
    private static Cue playTransition(Scene scene, Sound sound)
    {
        if(scene.getProperties().get(ButtonSounds.class) instanceof ButtonSounds sounds)
            return sounds.transitionAudio.play(sound.resource);
        Cue silent = new Cue();
        silent.finished = true;
        return silent;
    }

    /** Requests the warning cue once the popup is visible and the portal audio has finished. */
    public static void playWarningAlert(Node source)
    {
        Event.fireEvent(source, new SoundRequest(Sound.WARNING_ALERT));
    }

    /** Keeps a button silent for as long as a condition holds. */
    public static void muteWhile(ButtonBase button, ObservableBooleanValue condition)
    {
        button.getProperties().put(MUTE_CONDITION, condition);
    }

    public static void playPlayerAdded(Node source)
    {
        Event.fireEvent(source, new SoundRequest(Sound.UP));
    }

    public static void playPlayerRemoved(Node source)
    {
        Event.fireEvent(source, new SoundRequest(Sound.DOWN));
    }

    public static void playScheduleGenerated(Node source)
    {
        Event.fireEvent(source, new SoundRequest(Sound.SCHEDULE_COMPLETE));
    }

    public static void playGameEnded(Node source)
    {
        Event.fireEvent(source, new SoundRequest(Sound.GAME_ENDED));
    }

    /** Starts the bass rise with the band's entrance so the first blast lands on the reveal. */
    public static void playSixSeven(Node source)
    {
        Event.fireEvent(source, new SoundRequest(Sound.SIX_SEVEN));
    }

    /** Fades the bass away when the celebration is cut short. */
    public static void stopSixSeven(Node source)
    {
        Event.fireEvent(source, new SoundRequest(Sound.SIX_SEVEN, true));
    }

    public static void playPlayoffCardFall(Node source)
    {
        Event.fireEvent(source, new SoundRequest(Sound.PLAYOFF_CARD_FALL));
    }

    public static void playPlayoffCardLand(Node source)
    {
        Event.fireEvent(source, new SoundRequest(Sound.PLAYOFF_CARD_LAND));
    }

    /** Plays the low power hum of the info datapad folding one page away and opening the next. */
    public static void playDatapadPage(Node source)
    {
        Event.fireEvent(source, new SoundRequest(Sound.DATAPAD_PAGE));
    }

    public static void playSchedulePickup(Node source)
    {
        Event.fireEvent(source, new SoundRequest(Sound.SCHEDULE_PICKUP));
    }

    public static void playScheduleDrop(Node source)
    {
        Event.fireEvent(source, new SoundRequest(Sound.SCHEDULE_DROP));
    }

    /** Loads the sounds and starts listening to every window, including those opened later. */
    public void install()
    {
        transitionAudio.prepare(Arrays.stream(Sound.values()).filter(Sound::isPaced)
            .map(sound -> sound.resource).toList());
        playback.execute(this::load);
        Window.getWindows().addListener(windowsChanged);
        for(Window window : Window.getWindows()) attach(window.getScene());
    }

    /** Stops listening, and releases the audio once the last sound asked for has been started. */
    public void close()
    {
        Window.getWindows().removeListener(windowsChanged);
        for(Window window : Window.getWindows()) detach(window.getScene());
        transitionAudio.close();
        wake.close();
        playback.execute(() -> {
            clips.values().forEach(voices -> voices.forEach(Clip::close));
            playback.shutdown();
        });
    }

    /** Listens to the controls in a window and answers its requests for sounds. */
    private void attach(Scene scene)
    {
        if(scene == null) return;
        scene.getProperties().put(ButtonSounds.class, this);
        scene.addEventFilter(InputEvent.ANY, activity);
        scene.addEventFilter(ActionEvent.ACTION, buttonAction);
        scene.addEventFilter(MouseEvent.MOUSE_PRESSED, spinnerPress);
        scene.addEventFilter(KeyEvent.KEY_PRESSED, navigationKey);
        scene.addEventHandler(PLAY_SOUND, soundRequested);
    }

    private void detach(Scene scene)
    {
        if(scene == null) return;
        scene.getProperties().remove(ButtonSounds.class);
        scene.removeEventFilter(InputEvent.ANY, activity);
        scene.removeEventFilter(ActionEvent.ACTION, buttonAction);
        scene.removeEventFilter(MouseEvent.MOUSE_PRESSED, spinnerPress);
        scene.removeEventFilter(KeyEvent.KEY_PRESSED, navigationKey);
        scene.removeEventHandler(PLAY_SOUND, soundRequested);
    }

    /** The sound for a press, or null for a button that stays silent. */
    private static Sound buttonSound(ButtonBase button)
    {
        if(button.getProperties().get(MUTE_CONDITION) instanceof ObservableBooleanValue muted && muted.get())
            return null;
        if("addPlayerButton".equals(button.getId())) return Sound.UP;
        if("removePlayerButton".equals(button.getId())) return Sound.DOWN;
        for(Node node = button.getParent(); node != null; node = node.getParent())
        {
            if(node instanceof Pagination pages)
            {
                var styles = button.getStyleClass();
                if(styles.contains("left-arrow-button")) return Sound.PAGE_BACK;
                if(styles.contains("right-arrow-button")) return Sound.PAGE_FORWARD;
                if(!styles.contains("number-button")) return null;
                // JavaFX numbers its buttons from one but indexes pages from zero.
                try
                {
                    int page = Integer.parseInt(button.getText()) - 1;
                    int current = pages.getCurrentPageIndex();
                    if(page == current) return null;
                    return page < current ? Sound.PAGE_BACK : Sound.PAGE_FORWARD;
                }
                catch(NumberFormatException exception) { return null; }
            }
        }
        return null;
    }

    /** Plays a sound for a press on either of a spinner's arrows. */
    private void playSpinnerPress(MouseEvent event)
    {
        if(event.getButton() != MouseButton.PRIMARY || !(event.getTarget() instanceof Node target)) return;
        Sound sound = null;
        for(Node node = target; node != null; node = node.getParent())
        {
            if(node instanceof Spinner<?> spinner)
            {
                if(sound != null && !spinner.isDisabled()) play(sound);
                return;
            }
            if(node.getStyleClass().contains("increment-arrow-button")) sound = Sound.UP;
            if(node.getStyleClass().contains("decrement-arrow-button")) sound = Sound.DOWN;
        }
    }

    /** Plays the same sounds when the arrow keys step a spinner or turn a page. */
    private void playNavigationKey(KeyEvent event)
    {
        if(event.isControlDown() || event.isAltDown() || event.isMetaDown() || event.isShiftDown()) return;
        KeyCode key = event.getCode();
        if(event.getTarget() instanceof Spinner<?> spinner && !spinner.isDisabled())
        {
            if(key == KeyCode.UP) play(Sound.UP);
            if(key == KeyCode.DOWN) play(Sound.DOWN);
        }
        else if(event.getTarget() instanceof Pagination pages && !pages.isDisabled())
        {
            if(key == KeyCode.LEFT && pages.getCurrentPageIndex() > 0) play(Sound.PAGE_BACK);
            if(key == KeyCode.RIGHT && pages.getCurrentPageIndex() < pages.getPageCount() - 1) play(Sound.PAGE_FORWARD);
        }
    }

    private void play(Sound sound)
    {
        // Coalesce requests if the audio device is busy. Never queue a backlog of clicks.
        if(!pressPending.compareAndSet(false, true)) return;
        playback.execute(() -> {
            try { playClip(sound); }
            finally { pressPending.set(false); }
        });
    }

    /** Queues the handoff cues without delaying ordinary control and card sounds. */
    private void playRequestedSound(Sound sound)
    {
        if(!sound.isPaced())
        {
            playback.execute(() -> playClip(sound));
            return;
        }
        if(sound == Sound.SCHEDULE_COMPLETE && scheduleCue != null) scheduleCue.cancel();
        Cue cue = transitionAudio.play(sound.resource);
        if(sound == Sound.SCHEDULE_COMPLETE) scheduleCue = cue;
    }

    /** Plays a sound on a free voice, or starts the first one again when all are busy. */
    private void playClip(Sound sound)
    {
        List<Clip> voices = clips.get(sound);
        if(voices == null || voices.isEmpty()) return;
        Clip clip = voices.stream().filter(voice -> !voice.isRunning()).findFirst().orElse(voices.getFirst());
        if(clip.isRunning()) clip.stop();
        if(sound == Sound.SIX_SEVEN)
        {
            fade++;
            setGain(clip, sound.gainDecibels);
        }
        clip.setFramePosition(0);
        clip.start();
    }

    /**
     * Quietens a sound one step at a time and then stops it, leaving other sounds free to play in between
     * @param started The fade this step belongs to, which ends if the sound is played again
     */
    private void fadeOut(Sound sound, int started, int step)
    {
        List<Clip> voices = clips.get(sound);
        if(started != fade || voices == null) return;
        for(Clip clip : voices)
        {
            if(step > FADE_STEPS) clip.stop();
            else setGain(clip, sound.gainDecibels - step * FADE_STEP_DECIBELS);
        }
        if(step <= FADE_STEPS)
            CompletableFuture.delayedExecutor(FADE_STEP_MILLIS, TimeUnit.MILLISECONDS, playback)
                .execute(() -> fadeOut(sound, started, step + 1));
    }

    /** Sets how loud a voice is, if the audio device allows it. */
    private static void setGain(Clip clip, float decibels)
    {
        if(!clip.isControlSupported(FloatControl.Type.MASTER_GAIN)) return;
        FloatControl gain = (FloatControl)clip.getControl(FloatControl.Type.MASTER_GAIN);
        gain.setValue(Math.clamp(decibels, gain.getMinimum(), gain.getMaximum()));
    }

    private void load()
    {
        for(Sound sound : Sound.values())
            if(!sound.isPaced()) loadVoice(sound);
        // Give fast spinner taps a second voice in each direction.
        loadVoice(Sound.UP);
        loadVoice(Sound.DOWN);
    }

    /** Loads one copy of a sound. One that cannot be opened is simply never heard. */
    private void loadVoice(Sound sound)
    {
        var source = ButtonSounds.class.getResource(sound.resource);
        if(source == null) return;
        Clip clip = null;
        try(var sample = AudioSystem.getAudioInputStream(source))
        {
            clip = AudioSystem.getClip();
            clip.open(sample);
            if(sound.gainDecibels != 0) setGain(clip, sound.gainDecibels);
            clips.computeIfAbsent(sound, key -> new ArrayList<>(2)).add(clip);
        }
        catch(IOException | LineUnavailableException | UnsupportedAudioFileException | IllegalArgumentException exception)
        {
            if(clip != null) clip.close();
        }
    }
}
