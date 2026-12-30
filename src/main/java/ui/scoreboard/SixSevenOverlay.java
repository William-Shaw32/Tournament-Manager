package ui.scoreboard;

import java.util.ArrayList;
import java.util.List;
import javafx.animation.Interpolator;
import javafx.animation.Transition;
import javafx.event.EventHandler;
import javafx.scene.Group;
import javafx.scene.Scene;
import javafx.scene.control.Spinner;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.InputEvent;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.Rectangle;
import javafx.util.Duration;
import ui.sound.ButtonSounds;
import ui.style.CutsceneArtwork;
import ui.style.MusicianSprite;

/** The band takes over the main screen for one unskippable 6–7 celebration. */
final class SixSevenOverlay
{
    static final double SECONDS = 7.6;
    private final Image bodies = CutsceneArtwork.load(getClass(), "six-seven-bodies.png");
    private final Image props = CutsceneArtwork.load(getClass(), "six-seven-props.png");
    private final Image number = CutsceneArtwork.load(getClass(), "six-seven-number.png");
    private boolean playing;

    /** Also blocks repeats from the score spinners' own timers. */
    boolean isPlaying() { return playing; }

    /** Locks input immediately, including while the artwork finishes loading. */
    void playOver(StackPane root)
    {
        Scene scene = root.getScene();
        if(playing || scene == null) return;
        playing = true;
        Group layer = new Group();
        layer.setId("sixSeven");
        layer.setManaged(false);
        Rectangle clip = new Rectangle();
        clip.widthProperty().bind(root.widthProperty());
        clip.heightProperty().bind(root.heightProperty());
        layer.setClip(clip);
        root.getChildren().add(layer);
        EventHandler<InputEvent> lock = event -> {
            // Let the original spinner press finish so its repeat timer stops.
            if(event.getEventType() == MouseEvent.MOUSE_RELEASED || event.getEventType() == KeyEvent.KEY_RELEASED)
            {
                if(event.getTarget() instanceof javafx.scene.Node node)
                    for(; node != null; node = node.getParent())
                        if(node instanceof Spinner<?>) return;
            }
            event.consume();
        };
        scene.addEventFilter(InputEvent.ANY, lock);
        Runnable finish = () -> {
            scene.removeEventFilter(InputEvent.ANY, lock);
            root.getChildren().remove(layer);
            playing = false;
        };
        CutsceneArtwork.whenReady(() -> {
            if(bodies.isError() || props.isError())
            {
                finish.run();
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
            Transition dance = new Transition()
            {
                {
                    setCycleDuration(Duration.seconds(SECONDS));
                    setInterpolator(Interpolator.LINEAR);
                }

                @Override protected void interpolate(double fraction)
                {
                    showNumber(digits, fraction * SECONDS, root.getWidth(), root.getHeight());
                    ball.frame(fraction * SECONDS, root.getWidth(), root.getHeight());
                    for(SixSevenPerformer performer : band)
                        performer.frame(fraction * SECONDS, root.getWidth(), root.getHeight());
                }
            };
            dance.setOnFinished(event -> finish.run());
            ButtonSounds.playSixSeven(root);
            dance.play();
        }, bodies, props, number);
    }

    /** Pops the number up behind the lights as the instruments leave the musicians' hands. */
    private static void showNumber(ImageView digits, double seconds, double width, double height)
    {
        double entrance = Math.clamp((seconds - 1.2) / .52, 0, 1);
        double exit = Math.clamp((SECONDS - seconds) / .60, 0, 1);
        double scale = Interpolator.EASE_OUT.interpolate(0.0, 1.0, entrance)
            + .17 * Math.sin(Math.PI * entrance);
        digits.setScaleX(scale * exit);
        digits.setScaleY(scale * exit);
        digits.relocate((width - digits.getLayoutBounds().getWidth()) / 2,
            height * .56 - digits.getLayoutBounds().getHeight() / 2);
    }
}
