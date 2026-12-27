package ui.cutscene;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

/** Hosts the championship entrance and returns control to the scoreboard after Continue. */
public final class FinalIntro extends StackPane implements Cutscene
{
    private final Button continueButton = new Button("Continue");
    private final ChampionshipEntrance championshipEntrance;
    private final Runnable onFinished;
    private boolean started;
    private boolean finished;

    public FinalIntro(String playerA, String playerB, Runnable onFinished)
    {
        this.onFinished = onFinished;
        setId("finalIntro");
        getStyleClass().add("final-intro");
        setMinSize(0, 0);
        championshipEntrance = new ChampionshipEntrance(playerA, playerB, this::showContinue);
        getChildren().add(championshipEntrance);
        continueButton.setId("continueFinalIntro");
        continueButton.getStyleClass().add("final-intro-continue");
        continueButton.setVisible(false);
        continueButton.setDisable(true);
        continueButton.setOnAction(event -> close());
        StackPane.setAlignment(continueButton, Pos.BOTTOM_RIGHT);
        StackPane.setMargin(continueButton, new Insets(16));
        getChildren().add(continueButton);
    }

    /** Reveals the arena before starting the entrance and crowd audio. */
    @Override public void show(Stage window)
    {
        if(started || finished) return;
        started = true;
        CutsceneReveal.show(window, championshipEntrance::play);
    }

    private void showContinue()
    {
        if(finished || continueButton.isVisible()) return;
        continueButton.setDisable(false);
        continueButton.setVisible(true);
        continueButton.setDefaultButton(true);
        continueButton.requestFocus();
    }

    /** Leaves the last moment of the ceremony still while the closing sweep runs. */
    private void close()
    {
        if(finished || !continueButton.isVisible()) return;
        continueButton.setVisible(false);
        championshipEntrance.pause();
        CutsceneReveal.close((Stage)getScene().getWindow(), this::dismiss);
    }

    /** Releases the ceremony after the closing sweep or when its owner closes. */
    @Override public void dismiss()
    {
        if(finished) return;
        finished = true;
        championshipEntrance.stop();
        onFinished.run();
    }
}
