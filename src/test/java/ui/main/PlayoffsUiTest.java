package ui.main;

import static org.junit.Assert.*;

import java.util.ArrayList;
import java.util.List;
import javafx.application.ConditionalFeature;
import javafx.application.Platform;
import javafx.collections.ListChangeListener;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.Pagination;
import javafx.scene.control.TableView;
import javafx.stage.Modality;
import javafx.stage.Popup;
import javafx.stage.Stage;
import javafx.stage.Window;
import model.Game;
import model.Player;
import model.Schedule;
import org.junit.Test;

/** Seeding, third place, and playing through the bracket. */
public class PlayoffsUiTest extends MainScreenTest
{
    /** Plays four players straight from the round robin into a final, with or without a game for third. */
    @SuppressWarnings("unchecked")
    private static void playStraightToTheFinal(boolean thirdPlaceGame) throws Exception
    {
        onFxThread(60, () ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                for(int i = 0; i < 4; i++) button(controller, "addPlayerButton").fire();
                spinner(controller, "playersAdvancingSpinner").getValueFactory().setValue(2);
                ((CheckBox)node(controller, "thirdPlaceGameCheckBox")).setSelected(thirdPlaceGame);
                button(controller, "generateScheduleButton").fire();
                startTournament(stage, controller);
                finishPreliminaryGames(controller);
                Button endGame = button(controller, "endGameButton");
                endGame.fire();
                Schedule schedule = schedule(controller);
                List<Player> players = List.copyOf(players(controller));
                for(int i = 0; i < 4; i++)
                    assertEquals("Only players with no games left are out", i >= 2 && !thirdPlaceGame, players.get(i).isEliminated());
                assertEquals("The standings award third at once", thirdPlaceGame ? 0 : 3, players.get(2).getPlacement());
                skipAndContinuePlayoffIntro(stage, controller);
                settleScoreboard();
                if(thirdPlaceGame)
                {
                    assertSame(schedule.getThirdPlaceGame(), currentGame(controller));
                    spinner(controller, "player2Spinner").getValueFactory().setValue(11);
                    endGame.fire();
                    settleScoreboard();
                    assertEquals("Fourth can win third", 3, players.get(3).getPlacement());
                    assertTrue(players.get(2).isEliminated());
                }
                assertSame(schedule.getChampionshipGame(), currentGame(controller));
                assertEquals("Start Final", endGame.getText());
                endGame.fire();
                finishCeremony(stage, "finalIntro");
                spinner(controller, "player1Spinner").getValueFactory().setValue(11);
                endGame.fire();
                assertEquals(1, players.get(0).getPlacement());
                assertEquals(2, players.get(1).getPlacement());
                assertEquals(3, players.get(thirdPlaceGame ? 3 : 2).getPlacement());
                assertEquals(0, schedule.getNumGamesRemaining());
            }
            finally { stage.close(); }
        });
    }

    /** Notes any time the games already on screen change places. */
    private static List<String> watchForReordering(javafx.collections.ObservableList<Game> rows, String where)
    {
        var jumps = new ArrayList<String>();
        var shown = new ArrayList<>(rows);
        rows.addListener((ListChangeListener<Game>)change -> {
            if(rows.size() == shown.size() && rows.containsAll(shown) && !rows.equals(shown))
                jumps.add(where + ": " + shown + " became " + rows);
            shown.clear();
            shown.addAll(rows);
        });
        return jumps;
    }

    @Test public void singleGameBracketShowsPlayoffIntroThenStartFinal() throws Exception
    {
        onFxThread(() ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                for(int i = 0; i < 4; i++) button(controller, "addPlayerButton").fire();
                spinner(controller, "gamesEachSpinner").getValueFactory().setValue(0);
                spinner(controller, "playersAdvancingSpinner").getValueFactory().setValue(2);
                button(controller, "generateScheduleButton").fire();
                Schedule schedule = schedule(controller);
                Game championship = schedule.getChampionshipGame();
                assertNotNull(championship);
                assertEquals(1, schedule.getNumGamesRemaining());

                answerNextDialog(ButtonBar.ButtonData.NO); // Preserve seed order.
                button(controller, "startEndTournamentButton").fire();
                assertNull(showingIntro(stage, "openingIntro"));
                assertNull(showingIntro(stage, "finalIntro"));
                skipAndContinuePlayoffIntro(stage, controller);
                assertNull(showingIntro(stage, "finalIntro"));
                assertSame(championship, currentGame(controller));

                Button startFinal = button(controller, "endGameButton");
                assertEquals("Start Final", startFinal.getText());
                assertFalse(startFinal.isDisabled());
                assertTrue(spinner(controller, "player1Spinner").isDisabled());
                startFinal.fire();
                Stage finalIntro = showingIntro(stage, "finalIntro");
                assertNotNull(finalIntro);
                assertEquals("Final", finalIntro.getTitle());
                assertFalse(championship.getPlayed());
                assertEquals(1, schedule.getNumGamesRemaining());
                assertTrue(startFinal.isDisabled());
            }
            finally { stage.close(); }
        });
    }

    @SuppressWarnings("unchecked")
    @Test public void bracketOnlyShuffleShowsPlayoffIntroBeforeScoring() throws Exception
    {
        onFxThread(30, () ->
        {
            Stage stage = new Stage();
            var transitions = new ArrayList<String>();
            ListChangeListener<Window> observe = change -> {
                while(change.next())
                    for(Window window : change.getAddedSubList())
                        if(window instanceof Popup popup && popup.getOwnerWindow() instanceof Stage intro
                            && intro.getOwner() == stage)
                        {
                            String id = intro.getScene().getRoot().getId();
                            if("openingIntro".equals(id) || "playoffIntro".equals(id)) transitions.add(id);
                        }
            };
            Window.getWindows().addListener(observe);
            try
            {
                MainController controller = main(stage);
                for(int i = 0; i < 5; i++) button(controller, "addPlayerButton").fire();
                spinner(controller, "gamesEachSpinner").getValueFactory().setValue(0);
                spinner(controller, "playersAdvancingSpinner").getValueFactory().setValue(5);
                button(controller, "generateScheduleButton").fire();
                answerNextDialog(ButtonBar.ButtonData.YES); // Shuffle seed order.
                List<Player> unshuffled = new ArrayList<>(((TableView<Player>)node(controller, "playersTableView")).getItems());
                button(controller, "startEndTournamentButton").fire();
                if(!unshuffled.equals(((TableView<Player>)node(controller, "playersTableView")).getItems()))
                    assertTrue("The shuffled seeds slide into place", reorderPlaying(controller));
                Schedule schedule = schedule(controller);
                Game first = schedule.getGame(0);
                Stage ceremony = showingIntro(stage, "openingIntro");
                for(int step = 0; step < 60 && ceremony == null; step++)
                {
                    letAnimationRun(0.05);
                    ceremony = openIntro(stage, "openingIntro");
                }
                assertNotNull(ceremony);
                assertEquals(Modality.WINDOW_MODAL, ceremony.getModality());
                assertNull(showingIntro(stage, "playoffIntro"));
                // The seeds are locked in and shown everywhere before the ceremony introduces the first game.
                assertTrue(schedule.playoffsStarted());
                assertTrue(button(controller, "endGameButton").isDisabled());
                assertTrue(spinner(controller, "player1Spinner").isDisabled());
                assertTrue(spinner(controller, "player2Spinner").isDisabled());
                Label leftPlayer = (Label)ceremony.getScene().lookup("#openingPlayerA");
                Label rightPlayer = (Label)ceremony.getScene().lookup("#openingPlayerB");
                assertNotNull(leftPlayer);
                assertNotNull(rightPlayer);
                assertNull(ceremony.getScene().lookup("#continueOpeningIntro"));
                for(int step = 0; step < 260 && ceremony.isShowing(); step++) letAnimationRun(0.05);
                assertFalse(ceremony.isShowing());
                assertTrue(schedule.playoffsStarted());
                assertEquals(first.getPlayerA().getName(), leftPlayer.getText());
                assertEquals(first.getPlayerB().getName(), rightPlayer.getText());
                skipAndContinuePlayoffIntro(stage, controller);
                if(Platform.isSupported(ConditionalFeature.TRANSPARENT_WINDOW))
                    assertEquals(List.of("openingIntro", "openingIntro", "playoffIntro", "playoffIntro"), transitions);
                assertSame(first, currentGame(controller));
                assertFalse(spinner(controller, "player1Spinner").isDisabled());
                assertFalse(spinner(controller, "player2Spinner").isDisabled());
            }
            finally
            {
                Window.getWindows().removeListener(observe);
                stage.close();
            }
        });
    }

    @SuppressWarnings("unchecked")
    @Test public void withNoRoundRobinSeedsThreeAndFourPlayForThird() throws Exception
    {
        onFxThread(60, () ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                for(int i = 0; i < 4; i++) button(controller, "addPlayerButton").fire();
                spinner(controller, "gamesEachSpinner").getValueFactory().setValue(0);
                spinner(controller, "playersAdvancingSpinner").getValueFactory().setValue(2);
                ((CheckBox)node(controller, "thirdPlaceGameCheckBox")).setSelected(true);
                button(controller, "generateScheduleButton").fire();
                answerNextDialog(ButtonBar.ButtonData.NO); // Preserve seed order.
                startTournament(stage, controller);
                Schedule schedule = schedule(controller);
                List<Player> players = List.copyOf(players(controller));
                for(Player player : players) assertFalse(player.isEliminated());
                skipAndContinuePlayoffIntro(stage, controller);
                settleScoreboard();
                Game bronze = schedule.getThirdPlaceGame();
                assertSame(bronze, currentGame(controller));
                assertSame(players.get(2), bronze.getPlayerA());
                assertSame(players.get(3), bronze.getPlayerB());
                spinner(controller, "player1Spinner").getValueFactory().setValue(11);
                button(controller, "endGameButton").fire();
                settleScoreboard();
                assertEquals(3, players.get(2).getPlacement());
                assertSame(schedule.getChampionshipGame(), currentGame(controller));
                assertEquals("Start Final", button(controller, "endGameButton").getText());
                button(controller, "endGameButton").fire();
                finishCeremony(stage, "finalIntro");
                spinner(controller, "player2Spinner").getValueFactory().setValue(11);
                button(controller, "endGameButton").fire();
                assertEquals(1, players.get(1).getPlacement());
                assertEquals(2, players.get(0).getPlacement());
            }
            finally { stage.close(); }
        });
    }

    @Test public void twoSpotsAndAThirdPlaceGameSkipTheSemifinals() throws Exception
    {
        playStraightToTheFinal(true);
    }

    @Test public void twoSpotsWithoutAGameAwardThirdFromTheStandings() throws Exception
    {
        playStraightToTheFinal(false);
    }

    @SuppressWarnings("unchecked")
    @Test public void playoffRoundsAreOrderedByRestBeforeTheyComeIntoView() throws Exception
    {
        onFxThread(60, () ->
        {
            Stage stage = new Stage();
            try
            {
                MainController controller = main(stage);
                for(int i = 0; i < 8; i++) button(controller, "addPlayerButton").fire();
                spinner(controller, "gamesEachSpinner").getValueFactory().setValue(1);
                spinner(controller, "playersAdvancingSpinner").getValueFactory().setValue(8);
                button(controller, "generateScheduleButton").fire();
                button(controller, "viewGameHistoryButton").fire();
                Stage log = part(controller, "gameLog.stage");
                TableView<Game> logTable = (TableView<Game>)log.getScene().lookup("#gameHistoryTable");
                Pagination logPages = field(part(controller, "gameLog.view"), "pages");
                startTournament(stage, controller);
                settleScoreboard();
                Schedule schedule = schedule(controller);
                Pagination pages = node(controller, "roundsPagination");
                ListView<Game> list = node(controller, "scheduleListView");
                // A cutscene can turn the page forward again within the same click, so every page shown is noted.
                List<Integer> pagesShown = new ArrayList<>();
                pages.currentPageIndexProperty().addListener((property, before, after) -> pagesShown.add(after.intValue()));
                List<String> jumps = watchForReordering(list.getItems(), "Schedule");
                List<String> logJumps = watchForReordering(logTable.getItems(), "Game log");

                Game last = null;
                for(int round = 0; round < 2; round++)
                {
                    int next = round + 1;
                    for(int game = 0; game < 4; game++)
                    {
                        // Look ahead at the round that is about to be ordered.
                        if(game == 3)
                        {
                            pages.setCurrentPageIndex(next);
                            logPages.setCurrentPageIndex(next);
                            letAnimationRun(0.5);
                            pagesShown.clear();
                        }
                        last = currentGame(controller);
                        spinner(controller, "player1Spinner").getValueFactory().setValue(11);
                        button(controller, "endGameButton").fire();
                        if(game < 3) settleScoreboard();
                    }
                    if(round == 0)
                    {
                        settleScoreboard();
                        assertEquals("Seeds stay in bracket order until the playoffs start", List.of(1, 4, 2, 3),
                            schedule.getGamesInRound(next).stream().map(game -> game.getSlotA().getSeed()).toList());
                        pages.setCurrentPageIndex(next);
                        logPages.setCurrentPageIndex(next);
                        letAnimationRun(0.5);
                        pagesShown.clear();
                        button(controller, "endGameButton").fire(); // Start Playoffs.
                    }
                    assertEquals("The schedule goes back to the finished round", (Integer)round, pagesShown.getFirst());
                    assertEquals("and so does the game log", round, logPages.getCurrentPageIndex());
                    if(round == 0) skipAndContinuePlayoffIntro(stage, controller);
                    else continuePlayoffIntro(stage, skipPlayoffIntro(stage, controller));
                    settleScoreboard();
                    assertEquals("The next round comes into view", next, pages.getCurrentPageIndex());
                    assertEquals("already in its order", schedule.getGamesInRound(next), list.getItems());
                    Game first = schedule.getGamesInRound(next).getFirst();
                    Game finished = last;
                    java.util.function.Predicate<Game> rested = game -> java.util.stream.Stream.of(finished.getPlayerA(), finished.getPlayerB())
                        .noneMatch(player -> game.getPlayerA() == player || game.getPlayerB() == player);
                    assertTrue(schedule.getGamesInRound(next).stream().anyMatch(rested));
                    assertTrue("Nobody opens it straight after playing", rested.test(first));
                    assertSame(first, currentGame(controller));
                }
                assertEquals("No visible game changes places", List.of(), jumps);
                assertEquals(List.of(), logJumps);
            }
            finally { stage.close(); }
        });
    }
}
