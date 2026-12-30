package ui.scoreboard;

import java.util.ArrayList;
import java.util.List;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.animation.Transition;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.event.EventHandler;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.InputEvent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.Rectangle;
import javafx.util.Duration;
import ui.input.ClickAway;
import ui.sound.ButtonSounds;
import ui.style.CutsceneArtwork;
import ui.style.MusicianSprite;

/**
 * The band takes over the main screen to celebrate a 6–7 score. Only the scores can be changed while it plays,
 * and the band leaves early once they no longer read 6–7.
 */
final class SixSevenOverlay
{
    static final double SECONDS = 7.6;
    /** How long the band takes to leave when the show is cut short. */
    private static final Duration LEAVE = Duration.millis(400);
    private final Image bodies = CutsceneArtwork.load(getClass(), "six-seven-bodies.png");
    private final Image props = CutsceneArtwork.load(getClass(), "six-seven-props.png");
    private final Image number = CutsceneArtwork.load(getClass(), "six-seven-number.png");
    /** The show that is on, or null once it has ended or started to leave. */
    private Show show;

    /**
     * Starts the show unless one is already on
     * @param root The main screen, which the show is drawn over
     * @param scores The controls that keep working during the show
     */
    void playOver(StackPane root, List<? extends Node> scores)
    {
        if(show != null || root.getScene() == null) return;
        show = new Show(root, scores);
        show.start();
    }

    /** Gives the screen back right away and hurries the band off it, if a show is on. */
    void leave()
    {
        if(show != null) show.leave();
    }

    /** Pops the number up behind the lights as the instruments leave the musicians' hands. */
    private static void showNumber(ImageView digits, double seconds, double stay, double width, double height)
    {
        double entrance = Math.clamp((seconds - 1.2) / .52, 0, 1);
        double exit = stay * Math.clamp((SECONDS - seconds) / .60, 0, 1);
        double scale = Interpolator.EASE_OUT.interpolate(0.0, 1.0, entrance)
            + .17 * Math.sin(Math.PI * entrance);
        digits.setScaleX(scale * exit);
        digits.setScaleY(scale * exit);
        digits.relocate((width - digits.getLayoutBounds().getWidth()) / 2,
            height * .56 - digits.getLayoutBounds().getHeight() / 2);
    }

    /** One performance, which may still be leaving the screen when the next one starts. */
    private final class Show
    {
        private final StackPane root;
        private final Scene scene;
        private final List<? extends Node> scores;
        private final Group layer = new Group();
        /** How much of the show remains, from 1 down to 0 as it is cut short. */
        private final DoubleProperty stay = new SimpleDoubleProperty(1);
        private final EventHandler<InputEvent> lock = this::block;
        /** The performance itself, or null until the artwork has loaded. */
        private Transition dance;

        Show(StackPane root, List<? extends Node> scores)
        {
            this.root = root;
            this.scene = root.getScene();
            this.scores = scores;
            layer.setId("sixSeven");
            layer.setManaged(false);
            // The scores underneath still answer the mouse.
            layer.setMouseTransparent(true);
            Rectangle clip = new Rectangle();
            clip.widthProperty().bind(root.widthProperty());
            clip.heightProperty().bind(root.heightProperty());
            layer.setClip(clip);
        }

        /** Locks the rest of the screen immediately, including while the artwork finishes loading. */
        void start()
        {
            root.getChildren().add(layer);
            scene.addEventFilter(InputEvent.ANY, lock);
            CutsceneArtwork.whenReady(this::perform, bodies, props, number);
        }

        private void block(InputEvent event)
        {
            if(event.getTarget() instanceof Node target
                && scores.stream().anyMatch(score -> ClickAway.isWithin(target, score))) return;
            // A control the mouse leaves has to hear about it, or it stays lit afterwards.
            if(event.getEventType() == MouseEvent.MOUSE_EXITED || event.getEventType() == MouseEvent.MOUSE_EXITED_TARGET)
                return;
            // Tab still moves between the scores.
            if(event instanceof KeyEvent key && key.getCode() == KeyCode.TAB) return;
            event.consume();
        }

        private void perform()
        {
            // The score may have changed while the artwork loaded.
            if(show != this) return;
            if(bodies.isError() || props.isError())
            {
                unlock();
                root.getChildren().remove(layer);
                return;
            }
            ImageView digits = new ImageView(number);
            digits.setId("sixSevenNumber");
            digits.setPreserveRatio(true);
            digits.fitWidthProperty().bind(root.widthProperty().multiply(.56));
            digits.fitHeightProperty().bind(root.heightProperty().multiply(.60));
            DiscoBall ball = new DiscoBall();
            layer.getChildren().addAll(digits, ball);
            List<SixSevenPerformer> band = new ArrayList<>();
            for(MusicianSprite musician : MusicianSprite.values())
                band.add(new SixSevenPerformer(layer, musician, bodies, props));
            dance = new Transition()
            {
                {
                    setCycleDuration(Duration.seconds(SECONDS));
                    setInterpolator(Interpolator.LINEAR);
                }

                @Override protected void interpolate(double fraction)
                {
                    double seconds = fraction * SECONDS;
                    showNumber(digits, seconds, stay.get(), root.getWidth(), root.getHeight());
                    ball.frame(seconds, stay.get(), root.getWidth(), root.getHeight());
                    for(SixSevenPerformer performer : band)
                        performer.frame(seconds, stay.get(), root.getWidth(), root.getHeight());
                }
            };
            dance.setOnFinished(event -> {
                unlock();
                root.getChildren().remove(layer);
            });
            ButtonSounds.playSixSeven(root);
            dance.play();
        }

        /** The band keeps dancing as it goes, whatever part of the show it had reached. */
        void leave()
        {
            unlock();
            if(dance == null)
            {
                root.getChildren().remove(layer);
                return;
            }
            ButtonSounds.stopSixSeven(root);
            Timeline exit = new Timeline(new KeyFrame(LEAVE, event -> {
                dance.stop();
                root.getChildren().remove(layer);
            }, new KeyValue(stay, 0, Interpolator.EASE_BOTH)));
            exit.play();
        }

        /** Gives the rest of the screen back, and lets another show start. */
        private void unlock()
        {
            scene.removeEventFilter(InputEvent.ANY, lock);
            if(show == this) show = null;
        }
    }
}
