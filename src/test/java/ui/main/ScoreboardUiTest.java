package ui.main;

import static org.junit.Assert.*;

import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Spinner;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.text.Text;
import javafx.stage.Stage;
import model.Game;
import model.Schedule;
import org.junit.Test;

/** Entering scores and moving between games on the scoreboard. */
public class ScoreboardUiTest extends MainScreenTest
{
    /** Passing through 6–7 or holding until it stops there never starts the celebration. */
    @Test public void holdingScoreArrowsSkipsSixSeven() throws Exception
    {
        onFxThread(30, () ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                dragSchedule(controller, 4, 3);
                startTournament(stage, controller);
                settleScoreboard();
                Spinner<Integer> first = spinner(controller, "player1Spinner");
                Spinner<Integer> second = spinner(controller, "player2Spinner");
                first.getValueFactory().setValue(6);
                second.getValueFactory().setValue(6);
                Node arrow = second.lookup(".increment-arrow-button");
                pressArrow(arrow);
                assertNull(root(stage).lookup("#sixSeven"));
                letAnimationRun(.95);
                releaseArrow(arrow);
                assertTrue(second.getValue() > 7);
                assertNull(root(stage).lookup("#sixSeven"));

                second.getValueFactory().setValue(9);
                for(int i = 0; i < 2; i++)
                    second.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.DOWN, false, false, false, false));
                second.fireEvent(new KeyEvent(KeyEvent.KEY_RELEASED, "", "", KeyCode.DOWN, false, false, false, false));
                assertEquals(Integer.valueOf(7), second.getValue());
                assertNull(root(stage).lookup("#sixSeven"));
                first.getValueFactory().setValue(5);
                first.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.UP, false, false, false, false));
                assertNull(root(stage).lookup("#sixSeven"));
                first.fireEvent(new KeyEvent(KeyEvent.KEY_RELEASED, "", "", KeyCode.UP, false, false, false, false));
                assertNotNull(root(stage).lookup("#sixSeven"));
            }
            finally { stage.close(); }
        });
    }

    /** Only a single step to the ordered score takes over the screen, and everything but the scores is locked. */
    @Test public void sixSevenLocksTheRestOfTheScreenUntilTheBandLeaves() throws Exception
    {
        onFxThread(35, () ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                dragSchedule(controller, 4, 3);
                startTournament(stage, controller);
                settleScoreboard();
                Spinner<Integer> first = spinner(controller, "player1Spinner");
                Spinner<Integer> second = spinner(controller, "player2Spinner");
                first.getValueFactory().setValue(7);
                second.getValueFactory().setValue(6);
                assertNull(root(stage).lookup("#sixSeven"));
                first.getValueFactory().setValue(6);
                Node arrow = second.lookup(".increment-arrow-button");
                pressArrow(arrow);
                assertNull(root(stage).lookup("#sixSeven"));
                releaseArrow(arrow);
                assertNotNull(root(stage).lookup("#sixSeven"));
                letAnimationRun(.88);
                assertEquals(Integer.valueOf(7), second.getValue());
                Button end = button(controller, "startEndTournamentButton");
                pressSpace(end);
                assertFalse("The rest of the screen is locked", end.isArmed());
                letAnimationRun(5);
                var layers = ((javafx.scene.Group)root(stage).lookup("#sixSeven")).getChildren();
                assertEquals("sixSevenNumber", layers.getFirst().getId());
                assertEquals("discoBall", layers.get(1).getId());
                assertNotNull(root(stage).lookup("#sixSeven"));
                for(int i = 0; i < 40 && root(stage).lookup("#sixSeven") != null; i++) letAnimationRun(.1);
                assertNull(root(stage).lookup("#sixSeven"));
                assertEquals(Integer.valueOf(7), second.getValue());
                pressSpace(end);
                assertTrue("The screen works again afterwards", end.isArmed());
            }
            finally { stage.close(); }
        });
    }

    /** Changing either score cuts the show short, and coming back to 6–7 starts it again. */
    @Test public void leavingSixSevenSendsTheBandAwayEarly() throws Exception
    {
        onFxThread(30, () ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                dragSchedule(controller, 4, 3);
                startTournament(stage, controller);
                settleScoreboard();
                Spinner<Integer> first = spinner(controller, "player1Spinner");
                Spinner<Integer> second = spinner(controller, "player2Spinner");
                Button end = button(controller, "startEndTournamentButton");
                first.getValueFactory().setValue(6);
                second.getValueFactory().setValue(6);
                step(second, true);
                // Once the band is on, and again before it has come back in.
                for(double wait : new double[] {2, 0.1})
                {
                    assertNotNull(root(stage).lookup("#sixSeven"));
                    letAnimationRun(wait);
                    step(first, true);
                    assertEquals("The scores still work", Integer.valueOf(7), first.getValue());
                    letAnimationRun(.7);
                    assertNull("The band has left", root(stage).lookup("#sixSeven"));
                    assertEquals("The score is left alone", Integer.valueOf(7), second.getValue());
                    step(first, false);
                }

                // The screen is given back before the band has finished leaving.
                letAnimationRun(.5);
                second.getValueFactory().setValue(8);
                assertNotNull(root(stage).lookup("#sixSeven"));
                pressSpace(end);
                assertTrue(end.isArmed());
                // A new show can start while the last one is still leaving, and outlasts it.
                step(second, false);
                letAnimationRun(.7);
                assertEquals(1, root(stage).lookupAll("#sixSeven").size());
            }
            finally { stage.close(); }
        });
    }

    private static void pressSpace(Button button)
    {
        button.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.SPACE, false, false, false, false));
    }

    private static void pressArrow(Node arrow)
    {
        javafx.event.Event.fireEvent(arrow, new MouseEvent(MouseEvent.MOUSE_PRESSED, 1, 1, 1, 1, MouseButton.PRIMARY, 1,
            false, false, false, false, true, false, false, false, false, true, null));
    }

    private static void releaseArrow(Node arrow)
    {
        javafx.event.Event.fireEvent(arrow, new MouseEvent(MouseEvent.MOUSE_RELEASED, 1, 1, 1, 1, MouseButton.PRIMARY, 1,
            false, false, false, false, false, false, false, false, false, true, null));
    }

    @Test public void endingAGameUnloadsItThenLoadsTheNextOverTheUpdatedScoreboard() throws Exception
    {
        onFxThread(30, () ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                dragSchedule(controller, 4, 3);
                startTournament(stage, controller);
                letAnimationRun(0.1);
                Schedule schedule = schedule(controller);
                Game finished = schedule.getGame(0);
                Game next = schedule.getGame(1);
                Spinner<Integer> firstScore = spinner(controller, "player1Spinner");
                firstScore.getValueFactory().setValue(11);
                button(controller, "endGameButton").fire();

                assertTrue("The result is saved immediately", finished.getPlayed());
                assertTrue(scoreboardPlaying(controller));
                Label firstCard = node(controller, "player1ScoreLabel");
                assertEquals("The real scoreboard is already on the next game", next.getPlayerA().getName(), firstCard.getText());
                assertEquals(Integer.valueOf(0), firstScore.getValue());
                assertEquals("The old score covers the reset field", 0, firstScore.getEditor().getOpacity(), 0.01);

                javafx.event.Event.fireEvent(firstScore, new javafx.scene.input.KeyEvent(javafx.scene.input.KeyEvent.KEY_PRESSED,
                    "", "", javafx.scene.input.KeyCode.UP, false, false, false, false));
                assertEquals("Scores cannot change during the unload", Integer.valueOf(0), firstScore.getValue());

                for(int wait = 0; wait < 40 && scoreboardPlaying(controller); wait++) letAnimationRun(0.05);
                assertFalse(scoreboardPlaying(controller));
                assertEquals(1, firstScore.getEditor().getOpacity(), 0.01);
                assertFalse(firstScore.isDisabled());
                assertSame(next, currentGame(controller));
            }
            finally { stage.close(); }
        });
    }

    @Test public void gameLoadsInAfterTheOpeningCutsceneCloses() throws Exception
    {
        onFxThread(30, () ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                dragSchedule(controller, 4, 3);
                button(controller, "startEndTournamentButton").fire();
                Label firstCard = node(controller, "player1ScoreLabel");
                Spinner<Integer> firstScore = spinner(controller, "player1Spinner");
                assertEquals("The scoreboard stays empty during the cutscene", "", firstCard.getText());
                assertFalse(scoreboardPlaying(controller));

                finishOpeningIntro(stage);
                assertFalse("The game is on the real scoreboard", firstCard.getText().isEmpty());
                assertTrue("The load animation starts when the cutscene closes", scoreboardPlaying(controller));
                assertFalse("Scores are usable as the game loads", firstScore.isDisabled());
                javafx.event.Event.fireEvent(firstScore, new javafx.scene.input.KeyEvent(javafx.scene.input.KeyEvent.KEY_PRESSED,
                    "", "", javafx.scene.input.KeyCode.UP, false, false, false, false));
                assertEquals(Integer.valueOf(1), firstScore.getValue());
                for(int wait = 0; wait < 40 && scoreboardPlaying(controller); wait++) letAnimationRun(0.05);
                assertFalse(scoreboardPlaying(controller));
                assertEquals(1, firstScore.getEditor().getOpacity(), 0.01);
            }
            finally { stage.close(); }
        });
    }

    @Test public void spinnerNumbersCrossfadeInTheDirectionTheyChange() throws Exception
    {
        onFxThread(30, () ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                dragSchedule(controller, 4, 3);
                startTournament(stage, controller);
                settleScoreboard();
                letAnimationRun(0.3);
                Spinner<Integer> score = spinner(controller, "player1Spinner");
                Text shown = (Text)score.getEditor().lookup(".text");

                step(score, true);
                assertEquals("The value changes immediately", Integer.valueOf(1), score.getValue());
                assertEquals("1", score.getEditor().getText());
                assertEquals("The old number drifts out", 1, ghosts(score));
                assertTrue("A rising number arrives from below", shown.getTranslateY() > 0);
                assertTrue(shown.getOpacity() < 1);

                step(score, true);
                step(score, true);
                assertEquals("Quick taps replace the change in flight", 1, ghosts(score));
                assertEquals(Integer.valueOf(3), score.getValue());
                step(score, false);
                assertTrue("A falling number arrives from above", shown.getTranslateY() < 0);

                letAnimationRun(0.3);
                assertEquals(0, ghosts(score));
                assertEquals(0, shown.getTranslateY(), 0.01);
                assertEquals(1, shown.getOpacity(), 0.01);

                score.getValueFactory().setValue(5);
                assertEquals("A value the app sets still fades", 1, ghosts(score));
                assertEquals("A value the app sets has no direction", 0, shown.getTranslateY(), 0.01);
                assertTrue(shown.getOpacity() < 1);
                letAnimationRun(0.5);

                step(score, true);
                step(score, true);
                button(controller, "endGameButton").fire();
                assertEquals("Ending a game leaves no stray numbers", 0, ghosts(score));
                assertEquals(0, shown.getTranslateY(), 0.01);
            }
            finally { stage.close(); }
        });
    }

    @Test public void endingAGameLeavesFocusOnTheScoresNotTheScoreToWin() throws Exception
    {
        onFxThread(30, () ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                dragSchedule(controller, 4, 3);
                startTournament(stage, controller);
                settleScoreboard();
                letAnimationRun(0.3);
                javafx.scene.control.TextField target = node(controller, "scoreToWinTextField");
                target.setText("");
                Button endGame = button(controller, "endGameButton");
                spinner(controller, "player1Spinner").getValueFactory().setValue(3);
                assertFalse(endGame.isDisabled());
                endGame.requestFocus();
                assertTrue(endGame.isFocused());
                endGame.fire();
                for(int wait = 0; wait < 80 && scoreboardPlaying(controller); wait++) letAnimationRun(0.05);
                letAnimationRun(0.3);
                assertTrue("End Game waits for the next score", endGame.isDisabled());
                assertFalse("The empty score to win is not singled out", target.isFocused());
            }
            finally { stage.close(); }
        });
    }

    @Test public void holdingAScoreUpStopsAtTheScoreToWinOnce() throws Exception
    {
        onFxThread(30, () ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                dragSchedule(controller, 4, 3);
                ((javafx.scene.control.TextField)node(controller, "scoreToWinTextField")).setText("11");
                startTournament(stage, controller);
                settleScoreboard();
                letAnimationRun(0.3);
                Spinner<Integer> score = spinner(controller, "player1Spinner");
                Node up = score.lookup(".increment-arrow-button");

                // Holding from below stops on the score to win.
                pressArrow(up);
                letAnimationRun(2);
                releaseArrow(up);
                assertEquals("A hold from below stops at the score to win", Integer.valueOf(11), score.getValue());

                // Holding again from there keeps going.
                pressArrow(up);
                letAnimationRun(0.8);
                releaseArrow(up);
                assertTrue("A second hold goes past it", score.getValue() > 12);

                // Single clicks are not affected.
                score.getValueFactory().setValue(10);
                step(score, true);
                step(score, true);
                assertEquals(Integer.valueOf(12), score.getValue());

                // Holding the Up key stops the same way.
                score.getValueFactory().setValue(8);
                score.requestFocus();
                for(int repeat = 0; repeat < 8; repeat++)
                    javafx.event.Event.fireEvent(score, new javafx.scene.input.KeyEvent(javafx.scene.input.KeyEvent.KEY_PRESSED,
                        "", "", javafx.scene.input.KeyCode.UP, false, false, false, false));
                javafx.event.Event.fireEvent(score, new javafx.scene.input.KeyEvent(javafx.scene.input.KeyEvent.KEY_RELEASED,
                    "", "", javafx.scene.input.KeyCode.UP, false, false, false, false));
                assertEquals("A held Up key stops at the score to win", Integer.valueOf(11), score.getValue());
            }
            finally { stage.close(); }
        });
    }

    @Test public void scoreToWinBlocksEarlyFinishAndAllowsExactOrHigherScores() throws Exception
    {
        onFxThread(() ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                assertEquals("End Game", button(controller, "endGameButton").getText());
                for(int i = 0; i < 4; i++) button(controller, "addPlayerButton").fire();
                spinner(controller, "gamesEachSpinner").getValueFactory().setValue(2);
                ((javafx.scene.control.TextField)node(controller, "scoreToWinTextField")).setText("11");
                button(controller, "generateScheduleButton").fire();
                startTournament(stage, controller);
                Schedule schedule = schedule(controller);
                Button endGame = button(controller, "endGameButton");
                // Below the score to win, or tied, End Game stays disabled rather than warning.
                for(int[] scores : new int[][] {{10, 9}, {9, 10}, {12, 12}, {0, 0}})
                {
                    spinner(controller, "player1Spinner").getValueFactory().setValue(scores[0]);
                    spinner(controller, "player2Spinner").getValueFactory().setValue(scores[1]);
                    Game current = currentGame(controller);
                    assertTrue("End Game is disabled at " + scores[0] + "-" + scores[1], endGame.isDisabled());
                    endGame.fire();
                    assertSame(current, currentGame(controller));
                    assertFalse(current.getPlayed());
                    assertEquals(0, current.getPlayerA().getGamesPlayed());
                    assertEquals(0, current.getPlayerB().getGamesPlayed());
                    assertEquals(4, schedule.getNumGamesRemaining());
                }
                // Lowering the target mid-game can make the current score enough.
                spinner(controller, "player1Spinner").getValueFactory().setValue(7);
                spinner(controller, "player2Spinner").getValueFactory().setValue(5);
                assertTrue(endGame.isDisabled());
                ((javafx.scene.control.TextField)node(controller, "scoreToWinTextField")).setText("7");
                assertFalse("A lower target enables End Game", endGame.isDisabled());
                ((javafx.scene.control.TextField)node(controller, "scoreToWinTextField")).setText("11");
                assertTrue(endGame.isDisabled());
                for(int[] scores : new int[][] {{11, 9}, {8, 12}})
                {
                    Game current = currentGame(controller);
                    spinner(controller, "player1Spinner").getValueFactory().setValue(scores[0]);
                    spinner(controller, "player2Spinner").getValueFactory().setValue(scores[1]);
                    assertFalse("A winning score enables End Game", endGame.isDisabled());
                    endGame.fire();
                    assertTrue(current.getPlayed());
                    assertEquals(Integer.valueOf(scores[0]), current.getScoreA());
                    assertEquals(Integer.valueOf(scores[1]), current.getScoreB());
                }
                assertEquals(2, schedule.getNumGamesRemaining());
            }
            finally { stage.close(); }
        });
    }
}
