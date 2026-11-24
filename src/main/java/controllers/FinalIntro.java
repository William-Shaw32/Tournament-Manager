package controllers;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.layout.StackPane;

/** Hosts the championship entrance and returns control to the scoreboard after Continue. */
final class FinalIntro extends StackPane
{
    private final Button continueButton = new Button("Continue");
    private final ChampionshipEntrance championshipEntrance;
    private final Runnable onFinished;
    private boolean started;
    private boolean finished;

    FinalIntro(String playerA, String playerB, Runnable onFinished)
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
        continueButton.setOnAction(event -> dismiss());
        StackPane.setAlignment(continueButton, Pos.BOTTOM_RIGHT);
        StackPane.setMargin(continueButton, new Insets(16));
        getChildren().add(continueButton);
    }

    void play()
    {
        if(started || finished) return;
        started = true;
        championshipEntrance.play();
    }

    private void showContinue()
    {
        if(finished || continueButton.isVisible()) return;
        continueButton.setDisable(false);
        continueButton.setVisible(true);
        continueButton.setDefaultButton(true);
        continueButton.requestFocus();
    }

    void dismiss()
    {
        if(finished) return;
        finished = true;
        championshipEntrance.stop();
        onFinished.run();
    }
}
