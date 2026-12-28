package ui.main;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Optional;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.geometry.Bounds;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.util.Duration;
import model.Tournament;
import ui.dialog.Alerts;
import ui.motion.ViewerPortal;
import ui.update.UpdateButton;
import update.Release;
import update.Updater;

/**
 * Offers a new version of the app between tournaments, and restarts into it when asked. An update never
 * interrupts a tournament, and never discards players without asking first.
 */
final class UpdateFlow
{
    /** The strip the schedule leaves for the button: its height, the margin under it, and a gap above. */
    private static final double BUTTON_SPACE = 56;
    /** Long enough for the button to have faded in and settled where it belongs. */
    private static final Duration SETTLED = Duration.seconds(2);

    private final Tournament tournament;
    private final TournamentScreen screen;
    private final UpdateButton button;
    private final Updater updater;
    private final Runnable closeApp;
    /** The version on offer, or null while there is none. */
    private Release release;
    /** The download under way, or null while there is none. */
    private Updater.Download download;
    /** Whether the button was last told to show, for noting only the changes. */
    private boolean offered;

    /** @param closeApp Closes the app so that the installer can replace it */
    UpdateFlow(Tournament tournament, TournamentScreen screen, UpdateButton button, Updater updater, Runnable closeApp)
    {
        this.tournament = tournament;
        this.screen = screen;
        this.button = button;
        this.updater = updater;
        this.closeApp = closeApp;
        button.setOnAction(event -> press());
    }

    /** Looks for a new version in the background. */
    void check() { updater.check(found -> Platform.runLater(() -> offer(found))); }

    private void offer(Release found)
    {
        release = found;
        if(tournament.isActive()) updater.note("The button waits for the tournament to end");
        refresh();
    }

    /** Shows the button only between tournaments. */
    void refresh()
    {
        boolean offering = release != null && !tournament.isActive();
        if(download == null) button.showAvailable();
        screen.schedule().keepClearBelow(offering ? BUTTON_SPACE : 0);
        button.show(offering);
        if(offering != offered) noteButton(offering);
        offered = offering;
    }

    /** Writes down how the button really ended up on the screen, in case someone cannot see it. */
    private void noteButton(boolean offering)
    {
        if(!offering)
        {
            updater.note("The button hides during a tournament");
            return;
        }
        PauseTransition settle = new PauseTransition(SETTLED);
        settle.setOnFinished(event -> {
            Scene scene = button.getScene();
            Bounds place = button.localToScene(button.getLayoutBounds());
            updater.note(String.format(Locale.ROOT,
                "The button is %s from %.0f,%.0f to %.0f,%.0f in a window of %.0f by %.0f, scaled %.0f%%",
                button.isVisible() && button.getOpacity() > 0 ? "showing" : "not showing", place.getMinX(), place.getMinY(),
                place.getMaxX(), place.getMaxY(), scene.getWidth(), scene.getHeight(),
                scene.getWindow() == null ? 0 : scene.getWindow().getOutputScaleX() * 100));
        });
        settle.play();
    }

    /** Starts the update, or cancels it while it is still downloading. */
    private void press()
    {
        if(download != null)
        {
            if(button.isCancelReady()) stop();
        }
        else if(release != null && !tournament.isActive() && mayRestart()) startDownload();
    }

    /** Asks before players and their schedule are lost, if there are any. */
    private boolean mayRestart()
    {
        if(tournament.getPlayers().isEmpty()) return true;
        Alert warning = Alerts.confirmUpdate();
        warning.initOwner(screen.window());
        Optional<ButtonType> answer = ViewerPortal.showAndWait(warning);
        return answer.isPresent() && answer.get().getButtonData() == ButtonBar.ButtonData.YES;
    }

    /** Downloads the update. Nothing can be changed meanwhile, since the restart would lose it. */
    private void startDownload()
    {
        button.showDownloading();
        Updater.Download[] started = new Updater.Download[1];
        started[0] = updater.download(release, new Updater.Listener()
        {
            @Override public void progressed(double portion) { ifWanted(() -> button.showProgress(portion)); }

            @Override public void finished(Path arrived) { ifWanted(() -> install(arrived)); }

            @Override public void failed()
            {
                ifWanted(() -> giveUp("The update couldn't be downloaded. Check your internet connection and try again."));
            }

            /** Leaves out news of a download that was cancelled while the news was on its way. */
            private void ifWanted(Runnable news)
            {
                Platform.runLater(() -> { if(download != null && download == started[0]) news.run(); });
            }
        });
        download = started[0];
        screen.setLocked(true);
    }

    /** Hands over to the installer and closes the app, which the installer opens again. */
    private void install(Path installer)
    {
        // The button stops taking presses, and focus should not jump to whatever comes after it.
        button.getScene().getRoot().requestFocus();
        button.showInstalling();
        try { updater.install(installer); }
        catch(IOException problem)
        {
            giveUp("The update couldn't be installed. Please try again.");
            return;
        }
        closeApp.run();
    }

    /** Drops the download, gives the controls back and offers the update again. */
    private void stop()
    {
        download.cancel();
        download = null;
        screen.setLocked(false);
        refresh();
    }

    /** Offers the update again after explaining what went wrong. */
    private void giveUp(String reason)
    {
        stop();
        Alert explanation = Alerts.blocked(reason);
        explanation.initOwner(screen.window());
        ViewerPortal.showAndWait(explanation);
    }
}
