package ui.main;

import static org.junit.Assert.*;
import ui.style.DynamicColouringUtilities;
import java.util.List;
import model.Game;
import model.Player;
import model.Schedule;
import javafx.application.ConditionalFeature;
import javafx.application.Platform;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.CheckBox;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.Pagination;
import javafx.scene.control.Spinner;
import javafx.scene.control.TableView;
import javafx.scene.image.ImageView;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.Test;

/** Whole tournaments from setup to the podium. */
public class TournamentFlowUiTest extends MainScreenTest
{
    private static Label bracketSlot(Stage intro, Game match, int slotIndex)
    {
        VBox card = (VBox)intro.getScene().getRoot().lookupAll(".bracket-match").stream()
            .filter(node -> node.getUserData() == match).findFirst().orElseThrow();
        return (Label)card.getChildren().get(slotIndex);
    }

    @Test public void finalGameUnloadsBeforeThePodiumOpens() throws Exception
    {
        onFxThread(30, () ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                dragSchedule(controller, 3, 2);
                startTournament(stage, controller);
                letAnimationRun(0.1);
                Schedule schedule = schedule(controller);
                while(schedule.getNumGamesRemaining() > 1)
                {
                    spinner(controller, "player1Spinner").getValueFactory().setValue(11);
                    button(controller, "endGameButton").fire();
                    settleScoreboard();
                }
                spinner(controller, "player1Spinner").getValueFactory().setValue(11);
                button(controller, "endGameButton").fire();
                assertTrue(scoreboardPlaying(controller));
                assertNull("The podium waits for the old game to leave", openIntro(stage, "podiumIntro"));
                for(int wait = 0; wait < 40 && scoreboardPlaying(controller); wait++) letAnimationRun(0.05);
                assertNull("Without playoffs, the podium waits for Award Victors", openIntro(stage, "podiumIntro"));
                assertEquals("Award Victors", button(controller, "endGameButton").getText());
                button(controller, "endGameButton").fire();
                Stage podium = null;
                for(int wait = 0; wait < 80 && podium == null; wait++)
                {
                    letAnimationRun(0.05);
                    podium = openIntro(stage, "podiumIntro");
                }
                assertNotNull(podium);
                Button continueButton = (Button)podium.getScene().lookup("#continuePodiumIntro");
                assertNotNull(continueButton);
                for(int step = 0; step < 40 && !continueButton.isVisible(); step++) letAnimationRun(0.25);
                assertTrue(continueButton.isVisible());
                continueCeremony(podium, continueButton);
            }
            finally { stage.close(); }
        });
    }

    @SuppressWarnings("unchecked")
    @Test public void integratedKeepStatsRestartAndWithdrawalWithViewerOpen() throws Exception
    {
        onFxThread(() ->
        {
            Stage stage = new Stage();
            MainController controller = null;
            try
            {
                controller = main(stage);
                for(int i = 0; i < 4; i++) button(controller, "addPlayerButton").fire();
                spinner(controller, "gamesEachSpinner").getValueFactory().setValue(2);
                button(controller, "generateScheduleButton").fire();
                button(controller, "viewGameHistoryButton").fire();
                Stage viewer = part(controller, "historyStage");
                TableView<Game> log = (TableView<Game>)viewer.getScene().lookup("#gameHistoryTable");
                startTournament(stage, controller);
                Schedule first = schedule(controller);
                answerNextDialog(ButtonBar.ButtonData.CANCEL_CLOSE);
                button(controller, "startEndTournamentButton").fire();
                assertSame(first, schedule(controller));
                assertEquals("End Tournament", button(controller, "startEndTournamentButton").getText());
                for(int game = 0; game < 4; game++)
                {
                    spinner(controller, "player1Spinner").getValueFactory().setValue(11);
                    button(controller, "endGameButton").fire();
                }
                button(controller, "endGameButton").fire(); // Award Victors.
                finishCeremony(stage, "podiumIntro"); // End Tournament stays blocked until the podium closes.
                List<Player> roster = players(controller);
                var kept = new java.util.IdentityHashMap<Player, Player.Statistics>();
                for(Player player : roster) kept.put(player, player.statistics());
                assertTrue("The finished standings hold medals", roster.stream().anyMatch(player -> player.getPlacement() > 0));
                answerNextDialog(ButtonBar.ButtonData.NO); // Keep Stats.
                button(controller, "startEndTournamentButton").fire();
                assertTrue(schedule(controller).isEmpty());
                // A finished tournament resets with the same animations as an early end, with no game left to unload.
                assertFalse("No game is left to unload", scoreboardPlaying(controller));
                javafx.scene.Group textOverlay = field(part(controller, "textMotion"), "overlay");
                assertTrue("The round title fades away", textOverlay.getChildren().stream().anyMatch(javafx.scene.image.ImageView.class::isInstance));
                assertTrue(roster.stream().allMatch(player -> player.getPlacement() == 0));
                letAnimationRun(0.05);
                Object award = part(controller, "standingAward");
                assertTrue("Medal rows sweep back to colour", (boolean)invoke(award, "isPlaying"));
                letAnimationRun(0.8);
                assertFalse((boolean)invoke(award, "isPlaying"));
                assertTrue("Nothing is left behind", textOverlay.getChildren().stream().noneMatch(javafx.scene.image.ImageView.class::isInstance));
                // Setup returns to the defaults for this roster, not the last tournament's choices.
                assertEquals(Integer.valueOf(roster.size() - 1), spinner(controller, "gamesEachSpinner").getValue());
                assertEquals(Integer.valueOf(0), spinner(controller, "playersAdvancingSpinner").getValue());
                assertTrue(log.getItems().isEmpty());
                assertTrue(button(controller, "viewGameHistoryButton").isDisabled());
                for(Player player : roster) assertEquals(kept.get(player), player.statistics());

                spinner(controller, "gamesEachSpinner").getValueFactory().setValue(2);
                button(controller, "generateScheduleButton").fire();
                assertEquals(4, log.getItems().size());
                startTournament(stage, controller);
                Game result = currentGame(controller);
                spinner(controller, "player1Spinner").getValueFactory().setValue(11);
                button(controller, "endGameButton").fire();
                TableView<Player> table = node(controller, "playersTableView");
                table.getSelectionModel().select(result.getWinner());
                confirmRemoval("longer");
                button(controller, "removePlayerButton").fire();
                assertEquals(3, roster.size());
                for(Player player : roster) assertEquals("Only second-tournament result is discounted",
                    kept.get(player), player.statistics());
                assertTrue(log.getItems().stream().anyMatch(Game::isDiscounted));
            }
            finally
            {
                if(controller != null)
                {
                    Stage viewer = part(controller, "historyStage");
                    if(viewer != null) viewer.close();
                }
                stage.close();
            }
        });
    }

    @SuppressWarnings("unchecked")
    @Test public void integratedBracketOnlyWithByesBronzeAndFrozenStats()
        throws Exception
    {
        onFxThread(40, () ->
        {
            Stage stage = new Stage();
            MainController controller = null;
            try
            {
                controller = main(stage);
                for(int i = 0; i < 5; i++) button(controller, "addPlayerButton").fire();
                spinner(controller, "gamesEachSpinner").getValueFactory().setValue(0);
                spinner(controller, "playersAdvancingSpinner").getValueFactory().setValue(5);
                ((javafx.scene.control.CheckBox)node(controller, "thirdPlaceGameCheckBox")).setSelected(true);
                button(controller, "generateScheduleButton").fire();
                button(controller, "viewGameHistoryButton").fire();
                answerNextDialog(ButtonBar.ButtonData.CANCEL_CLOSE);
                button(controller, "startEndTournamentButton").fire();
                assertFalse(schedule(controller).playoffsStarted());
                assertNull(showingIntro(stage, "openingIntro"));
                assertNull(showingIntro(stage, "playoffIntro"));
                answerNextDialog(ButtonBar.ButtonData.NO); // Preserve seed order.
                startTournament(stage, controller);
                Schedule schedule = schedule(controller);
                assertTrue(schedule.playoffsStarted());
                assertEquals(5, schedule.getNumGamesRemaining()); // Four elimination games plus bronze.
                skipAndContinuePlayoffIntro(stage, controller);
                assertFalse(spinner(controller, "player1Spinner").isDisabled());
                Parent root = stage.getScene().getRoot();
                Button endGame = button(controller, "endGameButton");
                Spinner<Integer> score = spinner(controller, "player1Spinner");
                Spinner<Integer> otherScore = spinner(controller, "player2Spinner");
                Label firstLabel = node(controller, "player1ScoreLabel");
                Label secondLabel = node(controller, "player2ScoreLabel");
                for(int game = 0; game < 5; game++)
                {
                    Game current = currentGame(controller);
                    assertTrue(current.isReady());
                    assertNull(root.lookup("#finalIntro"));
                    assertNull(showingIntro(stage, "finalIntro"));
                    if(current.isThirdPlace())
                    {
                        assertEquals(current.getPlayerA().getName(), firstLabel.getText());
                        assertEquals(current.getPlayerB().getName(), secondLabel.getText());
                        assertFalse(score.isDisabled());
                        assertFalse(otherScore.isDisabled());
                        assertEquals("End Game", endGame.getText());
                    }
                    if(current == schedule.getChampionshipGame())
                    {
                        assertEquals("", firstLabel.getText());
                        assertEquals("", secondLabel.getText());
                        assertTrue(score.isDisabled());
                        assertTrue(otherScore.isDisabled());
                        assertEquals(Integer.valueOf(0), score.getValue());
                        assertEquals(Integer.valueOf(0), otherScore.getValue());
                        assertEquals("Start Final", endGame.getText());
                        assertFalse(endGame.isDisabled());

                        endGame.fire();
                        Stage intro = showingIntro(stage, "finalIntro");
                        assertNotNull(intro);
                        assertFalse(current.getPlayed());
                        assertNull(current.getScoreA());
                        assertNull(current.getScoreB());
                        assertEquals("Final", intro.getTitle());
                        assertEquals(Modality.WINDOW_MODAL, intro.getModality());
                        assertFalse(intro.isFullScreen());
                        assertFalse(intro.isResizable());
                        assertTrue(intro.getWidth() <= stage.getWidth() * 0.72 + 1);
                        assertTrue(intro.getHeight() <= stage.getHeight() * 0.72 + 1);
                        Button continueButton = (Button)intro.getScene().lookup("#continueFinalIntro");
                        assertNotNull(continueButton);
                        assertEquals("Continue", continueButton.getText());
                        assertFalse(continueButton.isVisible());
                        assertTrue(endGame.isDisabled());
                        assertTrue(score.isDisabled());
                        root.applyCss();
                        root.layout();
                        letAnimationRun(5.1);
                        assertTrue(intro.isShowing());
                        assertFalse(continueButton.isVisible());
                        assertTrue(continueButton.isDisabled());
                        assertTrue(score.isDisabled());
                        for(int step = 0; step < 40 && !continueButton.isVisible(); step++)
                            letAnimationRun(0.5);
                        assertTrue(continueButton.isVisible());
                        assertFalse(continueButton.isDisabled());
                        assertTrue(score.isDisabled());
                        continueCeremony(intro, continueButton);
                        root.applyCss();
                        root.layout();
                        assertFalse(intro.isShowing());
                        // The final is ready to score, and End Game waits for a score that can end it.
                        assertTrue(endGame.isDisabled());
                        assertFalse(score.isDisabled());
                        assertFalse(otherScore.isDisabled());
                        assertSame(current, currentGame(controller));
                        assertFalse(current.getPlayed());
                        assertEquals(DynamicColouringUtilities.scoreCardBackground(current.getPlayerA().getColour()),
                            firstLabel.getBackground());
                        assertEquals(DynamicColouringUtilities.scoreCardBackground(current.getPlayerB().getColour()),
                            secondLabel.getBackground());
                    }
                    score.getValueFactory().setValue(11);
                    endGame.fire();
                    assertEquals(Integer.valueOf(11), current.getScoreA());
                    if(current == schedule.getChampionshipGame())
                    {
                        var startTimes = standingDelays(controller);
                        assertEquals("1st and 2nd are awarded by the final", 2, startTimes.size());
                        for(double delay : startTimes.values())
                            assertEquals("Finalists receive their trophies together", 0, delay, 0.01);
                    }

                    if(game == 1 || game == 3 || game == 4)
                    {
                        assertNull("A round recap plays only when advancing to another round", showingIntro(stage, "playoffIntro"));
                        continue;
                    }

                    Stage recap = showingIntro(stage, "playoffIntro");
                    assertNotNull("Expected a recap after the last game in the round", recap);
                    if(Platform.isSupported(ConditionalFeature.TRANSPARENT_WINDOW))
                        assertEquals("The recap starts inside the portal", 0, recap.getOpacity(), 0.01);
                    assertNull(showingIntro(stage, "finalIntro"));
                    assertEquals("", firstLabel.getText());
                    assertEquals("", secondLabel.getText());
                    int nextRound = schedule.getRoundIndex(game + 1);
                    for(Game match : schedule.getGamesInRound(nextRound))
                    {
                        String beforeA = match.getSlotA().getSourceGame() == null ? match.getPlayerA().getName() : "TBD";
                        String beforeB = match.getSlotB().getSourceGame() == null ? match.getPlayerB().getName() : "TBD";
                        assertEquals(beforeA, bracketSlot(recap, match, 0).getText());
                        assertEquals(beforeB, bracketSlot(recap, match, 1).getText());
                    }
                    assertSame(recap, skipPlayoffIntro(stage, controller));
                    for(Game match : schedule.getGamesInRound(nextRound))
                    {
                        assertEquals(match.getPlayerA().getName(), bracketSlot(recap, match, 0).getText());
                        assertEquals(match.getPlayerB().getName(), bracketSlot(recap, match, 1).getText());
                    }
                    continueCeremony(recap, (Button)recap.getScene().lookup("#continuePlayoffIntro"));
                    assertSame(schedule.getGame(game + 1), currentGame(controller));
                    // The next game is ready to score, and End Game waits for a score that can end it.
                    assertFalse(score.isDisabled());
                    assertTrue(endGame.isDisabled());
                }
                assertEquals(0, schedule.getNumGamesRemaining());
                assertTrue(endGame.isDisabled());
                assertTrue(score.isDisabled());
                assertTrue(otherScore.isDisabled());
                List<Player> roster = players(controller);
                for(Player player : roster) assertEquals(0, player.getGamesPlayed());
                for(int position = 1; position <= 3; position++)
                {
                    final int expected = position;
                    assertEquals(1, roster.stream().filter(player -> player.getPlacement() == expected).count());
                }
                Stage viewer = part(controller, "historyStage");
                var pages = (javafx.scene.control.Pagination)viewer.getScene().lookup("#historyPagination");
                pages.setCurrentPageIndex(schedule.getNumRounds() - 1);
                TableView<Game> log = (TableView<Game>)viewer.getScene().lookup("#gameHistoryTable");
                assertEquals(2, log.getItems().size());
                for(Game game : log.getItems()) assertTrue(game.getPlayed());
            }
            finally
            {
                if(controller != null)
                {
                    Stage viewer = part(controller, "historyStage");
                    if(viewer != null) viewer.close();
                }
                stage.close();
            }
        });
    }

    @Test public void endingEarlyAnimatesEverythingThatResets() throws Exception
    {
        onFxThread(40, () ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                for(int i = 0; i < 5; i++) button(controller, "addPlayerButton").fire();
                spinner(controller, "gamesEachSpinner").getValueFactory().setValue(0);
                spinner(controller, "playersAdvancingSpinner").getValueFactory().setValue(4);
                button(controller, "generateScheduleButton").fire();
                answerNextDialog(ButtonBar.ButtonData.NO); // Preserve seed order.
                startTournament(stage, controller);
                skipAndContinuePlayoffIntro(stage, controller);
                settleScoreboard();
                letAnimationRun(0.5);
                List<Player> roster = players(controller);
                assertTrue("One player did not qualify", roster.stream().filter(Player::isEliminated).count() == 1);
                Label heading = node(controller, "scoreboardRoundLabel");
                assertFalse("A playoff game is on the scoreboard", heading.getText().isEmpty());

                // Answer "end early?" with Yes, then keep the stats.
                ButtonBar.ButtonData[] answers = {ButtonBar.ButtonData.YES, ButtonBar.ButtonData.NO};
                int[] answered = {0};
                javafx.animation.AnimationTimer answerer = new javafx.animation.AnimationTimer()
                {
                    DialogPane last;
                    @Override public void handle(long now)
                    {
                        if(answered[0] >= answers.length) { stop(); return; }
                        for(Window window : Window.getWindows())
                            if(window.isShowing() && window.getScene() != null && window.getScene().getRoot() instanceof DialogPane pane
                                && pane != last && pane.getButtonTypes().stream().anyMatch(b -> b.getButtonData() == answers[answered[0]]))
                            {
                                last = pane;
                                ButtonType answer = pane.getButtonTypes().stream()
                                    .filter(b -> b.getButtonData() == answers[answered[0]]).findFirst().orElseThrow();
                                answered[0]++;
                                ((Button)pane.lookupButton(answer)).fire();
                                return;
                            }
                    }
                };
                answerer.start();
                button(controller, "startEndTournamentButton").fire();
                answerer.stop();
                assertEquals(2, answered[0]);

                // Everything resets at once, and each change animates.
                assertTrue("The game unloads from the scoreboard", scoreboardPlaying(controller));
                javafx.scene.Group textOverlay = field(part(controller, "textMotion"), "overlay");
                assertTrue("The heading fades away", textOverlay.getChildren().stream().anyMatch(javafx.scene.image.ImageView.class::isInstance));
                assertTrue(roster.stream().noneMatch(Player::isEliminated));
                Object award = part(controller, "standingAward");
                letAnimationRun(0.05);
                assertTrue("Eliminated rows sweep back to colour", (boolean)invoke(award, "isPlaying"));
                letAnimationRun(0.8);
                assertFalse((boolean)invoke(award, "isPlaying"));
                assertFalse(scoreboardPlaying(controller));
                assertTrue("Nothing is left behind", textOverlay.getChildren().stream().noneMatch(javafx.scene.image.ImageView.class::isInstance));
            }
            finally { stage.close(); }
        });
    }

    @Test public void aRoundRobinWaitsForAwardVictorsBeforeLocking() throws Exception
    {
        onFxThread(35, () ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                dragSchedule(controller, 3, 2);
                startTournament(stage, controller);
                settleScoreboard();
                Button modify = button(controller, "generateScheduleButton");
                assertFalse("Modify is available during round robin play", modify.isDisabled());
                Schedule schedule = schedule(controller);
                while(schedule.getNumGamesRemaining() > 0)
                {
                    spinner(controller, "player1Spinner").getValueFactory().setValue(11);
                    button(controller, "endGameButton").fire();
                    if(schedule.getNumGamesRemaining() > 0) settleScoreboard();
                }
                assertFalse("Until the victors are awarded, playoffs can still be added", modify.isDisabled());
                assertEquals("Award Victors", button(controller, "endGameButton").getText());
                button(controller, "endGameButton").fire();
                assertTrue("Once the victors are awarded, nothing can be modified", modify.isDisabled());
                invoke(controller, "editBracket");
                assertFalse("A stale press cannot reopen the settings", editing(controller));
                assertFalse(schedule.hasPlayoffs());
                for(int wait = 0; wait < 80 && scoreboardPlaying(controller); wait++) letAnimationRun(0.05);
                finishCeremony(stage, "podiumIntro");
            }
            finally { stage.close(); }
        });
    }
}
