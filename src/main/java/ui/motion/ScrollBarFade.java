package ui.motion;

import javafx.animation.AnimationTimer;
import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.application.Platform;
import javafx.css.PseudoClass;
import javafx.scene.Node;
import javafx.scene.control.Control;
import javafx.scene.control.ScrollBar;
import javafx.util.Duration;

/**
 * Fades a scrolling view's scrollbars in when they come into view, such as when a table grows past its
 * space, rather than having them pop up. The schedule and game log hide theirs during a sweep, and their
 * stylesheets fade them out and back in. For those views, {@link #installStyled} lets the stylesheet fade
 * a scrollbar that appears outside a sweep too, such as when paging to a longer round.
 */
public final class ScrollBarFade
{
    private static final Duration FADE = Duration.millis(220);
    /** The schedule's and game log's state for keeping scrollbars out of a sweep. */
    private static final PseudoClass HIDDEN = PseudoClass.getPseudoClass("hide-scrollbars");
    /** Briefly marks a scrollbar that has just appeared, so its stylesheet can fade it in. */
    private static final PseudoClass ARRIVING = PseudoClass.getPseudoClass("arriving");
    private static final Object WATCHED = new Object();

    private ScrollBarFade() {}

    /** Watches this view's scrollbars, including any its skin creates later. */
    public static void install(Control view)
    {
        view.skinProperty().addListener((property, before, after) -> Platform.runLater(() -> watch(view)));
        Platform.runLater(() -> watch(view));
    }

    private static void fadeIn(ScrollBar bar)
    {
        if(bar.getScene() == null || bar.getScene().getWindow() == null || !bar.getScene().getWindow().isShowing()) return;
        FadeTransition appear = new FadeTransition(FADE, bar);
        appear.setFromValue(0);
        appear.setToValue(1);
        appear.setInterpolator(Interpolator.EASE_OUT);
        appear.play();
    }

    /**
     * For a view whose stylesheet fades its scrollbars, such as the schedule, starts a scrollbar that
     * appears outside a sweep from clear so the stylesheet fades it in.
     */
    public static void installStyled(Control view)
    {
        view.skinProperty().addListener((property, before, after) -> Platform.runLater(() -> watchStyled(view)));
        Platform.runLater(() -> watchStyled(view));
    }

    /** Has the stylesheet fade in each of a view's scroll bars whenever it appears. Each bar is watched only once. */
    private static void watchStyled(Control view)
    {
        for(Node node : view.lookupAll(".scroll-bar"))
        {
            if(!(node instanceof ScrollBar bar) || bar.getProperties().putIfAbsent(WATCHED, Boolean.TRUE) != null) continue;
            bar.visibleProperty().addListener((property, was, is) -> {
                // During a sweep the stylesheet already brings it back once the sweep ends.
                if(!is || view.getPseudoClassStates().contains(HIDDEN) || bar.getScene() == null) return;
                bar.pseudoClassStateChanged(ARRIVING, true);
                // Clear for one frame, then released, so the stylesheet's fade carries it in.
                new AnimationTimer()
                {
                    private int frames;
                    @Override public void handle(long now)
                    {
                        if(++frames < 2) return;
                        stop();
                        bar.pseudoClassStateChanged(ARRIVING, false);
                    }
                }.start();
            });
        }
    }

    /** Fades in each of a view's scroll bars whenever it appears. Each bar is watched only once. */
    private static void watch(Control view)
    {
        for(Node node : view.lookupAll(".scroll-bar"))
        {
            if(!(node instanceof ScrollBar bar) || bar.getProperties().putIfAbsent(WATCHED, Boolean.TRUE) != null) continue;
            bar.visibleProperty().addListener((property, was, is) -> {
                if(is) fadeIn(bar);
            });
        }
    }
}
