package utilities;

import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import javax.sound.sampled.FloatControl;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.UnsupportedAudioFileException;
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
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.stage.Window;

/** Plays audio feedback for controls, tournament actions, and reveals. */
public final class ButtonSounds
{
    private static final Object MUTE_CONDITION = new Object();
    private static final EventType<SoundRequest> PLAY_SOUND = new EventType<>(Event.ANY, "PLAY_SOUND");

    private enum Sound
    {
        UP("/audio/button-press.wav"),
        DOWN("/audio/button-press-down.wav"),
        PAGE_FORWARD("/audio/page-forward.wav"),
        PAGE_BACK("/audio/page-back.wav"),
        VIEWER_PORTAL("/audio/viewer-portal-open.wav"),
        CUTSCENE_REVEAL("/audio/cutscene-reveal.wav"),
        SCHEDULE_COMPLETE("/audio/schedule-generated.wav"),
        GAME_ENDED("/audio/game-ended.wav"),
        PLAYOFF_CARD_FALL("/audio/playoff-card-fall.wav"),
        PLAYOFF_CARD_LAND("/audio/playoff-card-land.wav"),
        WARNING_ALERT("/audio/warning-alert.wav"),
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
    }

    private static final class SoundRequest extends Event
    {
        private final Sound sound;

        SoundRequest(Sound sound)
        {
            super(PLAY_SOUND);
            this.sound = sound;
        }
    }

    private final ScheduledExecutorService playback =
        Executors.newSingleThreadScheduledExecutor(Thread.ofPlatform().daemon().name("button-sound").factory());
    private final AtomicBoolean pressPending = new AtomicBoolean();
    private final EnumMap<Sound, List<Clip>> clips = new EnumMap<>(Sound.class);
    private CutsceneCloseSound cutsceneClose;
    private ScheduledFuture<?> pendingWarning;

    private final EventHandler<ActionEvent> buttonAction = event -> {
        if(event.getTarget() instanceof ButtonBase button && !button.isDisabled())
        {
            Sound sound = buttonSound(button);
            if(sound != null) play(sound);
        }
    };
    private final EventHandler<MouseEvent> spinnerPress = this::playSpinnerPress;
    private final EventHandler<KeyEvent> navigationKey = this::playNavigationKey;
    private final EventHandler<SoundRequest> soundRequested =
        event -> playback.execute(() -> playRequestedSound(event.sound));
    private final ListChangeListener<Window> windowsChanged = change -> {
        while(change.next())
        {
            for(Window window : change.getRemoved()) detach(window.getScene());
            for(Window window : change.getAddedSubList()) attach(window.getScene());
        }
    };

    /** Plays the vortex cue when a viewer enters or leaves. */
    public static void playViewerPortal(Node source)
    {
        Event.fireEvent(source, new SoundRequest(Sound.VIEWER_PORTAL));
    }

    /** Plays the electric sweep as a cutscene comes into view. */
    public static void playCutsceneReveal(Node source)
    {
        Event.fireEvent(source, new SoundRequest(Sound.CUTSCENE_REVEAL));
    }

    /** Starts the reversed sweep and signals once the audio device has begun playing it. */
    public static CompletableFuture<Void> playCutsceneClose(Scene scene)
    {
        if(!(scene.getProperties().get(ButtonSounds.class) instanceof ButtonSounds sounds))
            return CompletableFuture.completedFuture(null);

        CompletableFuture<Void> started = new CompletableFuture<>();
        sounds.playback.execute(() -> {
            CutsceneCloseSound cue = sounds.cutsceneClose;
            if(cue == null) started.complete(null);
            else Thread.startVirtualThread(() -> cue.play(started));
        });
        return started;
    }

    /** Requests the warning cue once the popup is visible and the portal audio has finished. */
    public static void playWarningAlert(Node source)
    {
        Event.fireEvent(source, new SoundRequest(Sound.WARNING_ALERT));
    }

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

    public static void playPlayoffCardFall(Node source)
    {
        Event.fireEvent(source, new SoundRequest(Sound.PLAYOFF_CARD_FALL));
    }

    public static void playPlayoffCardLand(Node source)
    {
        Event.fireEvent(source, new SoundRequest(Sound.PLAYOFF_CARD_LAND));
    }

    public static void playSchedulePickup(Node source)
    {
        Event.fireEvent(source, new SoundRequest(Sound.SCHEDULE_PICKUP));
    }

    public static void playScheduleDrop(Node source)
    {
        Event.fireEvent(source, new SoundRequest(Sound.SCHEDULE_DROP));
    }

    public void install()
    {
        playback.execute(this::load);
        Window.getWindows().addListener(windowsChanged);
        for(Window window : Window.getWindows()) attach(window.getScene());
    }

    public void close()
    {
        Window.getWindows().removeListener(windowsChanged);
        for(Window window : Window.getWindows()) detach(window.getScene());
        playback.execute(() -> {
            cancelPendingWarning();
            if(cutsceneClose != null) cutsceneClose.close();
            clips.values().forEach(voices -> voices.forEach(Clip::close));
            playback.shutdown();
        });
    }

    private void attach(Scene scene)
    {
        if(scene == null) return;
        scene.getProperties().put(ButtonSounds.class, this);
        scene.addEventFilter(ActionEvent.ACTION, buttonAction);
        scene.addEventFilter(MouseEvent.MOUSE_PRESSED, spinnerPress);
        scene.addEventFilter(KeyEvent.KEY_PRESSED, navigationKey);
        scene.addEventHandler(PLAY_SOUND, soundRequested);
    }

    private void detach(Scene scene)
    {
        if(scene == null) return;
        scene.getProperties().remove(ButtonSounds.class);
        scene.removeEventFilter(ActionEvent.ACTION, buttonAction);
        scene.removeEventFilter(MouseEvent.MOUSE_PRESSED, spinnerPress);
        scene.removeEventFilter(KeyEvent.KEY_PRESSED, navigationKey);
        scene.removeEventHandler(PLAY_SOUND, soundRequested);
    }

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

    /** Keeps warning and portal audio separate, including when a warning is dismissed quickly. */
    private void playRequestedSound(Sound sound)
    {
        if(sound == Sound.WARNING_ALERT)
        {
            cancelPendingWarning();
            playWarningAfterPortal();
            return;
        }
        if(sound == Sound.VIEWER_PORTAL)
        {
            cancelPendingWarning();
            for(Clip warning : clips.getOrDefault(Sound.WARNING_ALERT, List.of()))
                if(warning.isRunning()) warning.stop();
        }
        playClip(sound);
    }

    /** Uses the clip position to check again after playback should have drained. */
    private void playWarningAfterPortal()
    {
        List<Clip> portals = clips.get(Sound.VIEWER_PORTAL);
        if(portals != null && !portals.isEmpty())
        {
            Clip portal = portals.getFirst();
            if(portal.isRunning())
            {
                long remaining = portal.getMicrosecondLength() - portal.getMicrosecondPosition();
                pendingWarning = playback.schedule(this::playWarningAfterPortal,
                    Math.max(10_000, remaining), TimeUnit.MICROSECONDS);
                return;
            }
        }
        pendingWarning = null;
        playClip(Sound.WARNING_ALERT);
    }

    /** Discards a warning cue that is still waiting for the opening portal. */
    private void cancelPendingWarning()
    {
        if(pendingWarning == null) return;
        pendingWarning.cancel(false);
        pendingWarning = null;
    }

    private void playClip(Sound sound)
    {
        List<Clip> voices = clips.get(sound);
        if(voices == null || voices.isEmpty()) return;
        Clip clip = voices.stream().filter(voice -> !voice.isRunning()).findFirst().orElse(voices.getFirst());
        if(clip.isRunning()) clip.stop();
        clip.setFramePosition(0);
        clip.start();
    }

    private void load()
    {
        for(Sound sound : Sound.values()) loadVoice(sound);
        // Give fast spinner taps a second voice in each direction.
        loadVoice(Sound.UP);
        loadVoice(Sound.DOWN);
        cutsceneClose = CutsceneCloseSound.load();
    }

    private void loadVoice(Sound sound)
    {
        var source = ButtonSounds.class.getResource(sound.resource);
        if(source == null) return;
        Clip clip = null;
        try(var sample = AudioSystem.getAudioInputStream(source))
        {
            clip = AudioSystem.getClip();
            clip.open(sample);
            if(sound.gainDecibels != 0 && clip.isControlSupported(FloatControl.Type.MASTER_GAIN))
            {
                FloatControl gain = (FloatControl)clip.getControl(FloatControl.Type.MASTER_GAIN);
                gain.setValue(Math.clamp(sound.gainDecibels, gain.getMinimum(), gain.getMaximum()));
            }
            clips.computeIfAbsent(sound, key -> new ArrayList<>(2)).add(clip);
        }
        catch(IOException | LineUnavailableException | UnsupportedAudioFileException | IllegalArgumentException exception)
        {
            if(clip != null) clip.close();
        }
    }
}
