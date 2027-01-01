package ui.standings;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyDoubleProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.css.PseudoClass;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import model.Player;
import model.PlayoffLineup;
import model.StandingsSnapshot;
import model.Tournament;
import ui.input.ClickAway;
import ui.motion.ScrollBarFade;
import ui.motion.TableReorder;
import ui.motion.TextMotion;
import ui.motion.VisibilityFade;
import ui.sound.ButtonSounds;

/** The left panel: adding and removing players, and the table of how each of them is doing. */
public final class StandingsPanel
{
    /**
     * What the panel asks for when it is used
     * @param add Adds a player
     * @param remove Removes the selected player
     * @param rename Gives a player a new name
     * @param selectionChanged Another row, or none, is now selected
     * @param optInOrOut Opts a player into the playoffs, or out if they are in
     */
    public record Actions(Runnable add, Consumer<Player> remove, BiConsumer<Player, String> rename,
        Runnable selectionChanged, Consumer<Player> optInOrOut) {}

    /** How long a removed player's row takes to go out, which the rows around it wait for. */
    public static final double DEPARTURE_MILLIS = PlayerRowAnimation.DEPARTURE_MILLIS;

    private static final PseudoClass STATS_FROZEN = PseudoClass.getPseudoClass("stats-frozen");
    /** The gap left below the table, matching the margin beside it so it never runs to the window's edge. */
    private static final double BOTTOM_MARGIN = 24;
    /** A brief look at the finished trophies before a cutscene takes over. */
    private static final double AWARD_LANDING_MILLIS = 160;

    @FXML private VBox standingsPanel;
    @FXML private VBox standingsHeader;
    @FXML private Button addPlayerButton;
    @FXML private Button removePlayerButton;
    @FXML private Label statsLabel;
    @FXML private TableView<Player> playersTableView;
    @FXML private TableColumn<Player, String> nameColumn;
    @FXML private TableColumn<Player, Integer> winsColumn;
    @FXML private TableColumn<Player, Integer> playedColumn;
    @FXML private TableColumn<Player, Double> ratioColumn;

    private final BooleanProperty tournamentActive = new SimpleBooleanProperty(false);
    private Tournament tournament;
    private Actions actions;
    private PlayerRowAnimation rowAnimation;
    private StandingAward award;
    private TableReorder<Player> reorder;
    private PlayoffTags tags;

    /** Sets the table up hidden, before there are any players. */
    @FXML private void initialize()
    {
        playersTableView.setVisible(false);
        statsLabel.setVisible(false);
        removePlayerButton.setDisable(true);
        // Changes during a tournament make a sound of their own once they have been confirmed.
        ButtonSounds.muteWhile(addPlayerButton, tournamentActive);
        ButtonSounds.muteWhile(removePlayerButton, tournamentActive);
        PlayersTable.installRows(playersTableView, player -> award.isHeld(player));
        PlayersTable.installNames(nameColumn, player -> award.isHeld(player));
        PlayersTable.installValues(nameColumn, winsColumn, playedColumn, ratioColumn);
        ScrollBarFade.install(playersTableView);
        // The table fills the panel below its heading, so it follows the size of both.
        standingsPanel.heightProperty().addListener((property, before, after) -> fitTable());
        standingsHeader.heightProperty().addListener((property, before, after) -> fitTable());
        ClickAway.install(playersTableView, target -> ClickAway.isWithin(target, removePlayerButton),
            () -> playersTableView.getSelectionModel().clearSelection());
    }

    /**
     * Joins the panel to the rest of the screen
     * @param root The main screen, which animations are drawn over
     * @param scoreboardMoving Whether a game is still moving on or off the scoreboard
     */
    public void connect(StackPane root, Tournament tournament, Actions actions, BooleanSupplier scoreboardMoving)
    {
        this.tournament = tournament;
        this.actions = actions;
        // Created first, so that rows in motion are drawn over the tags.
        tags = new PlayoffTags(root, playersTableView, actions.optInOrOut(), () -> scoreboardMoving.getAsBoolean()
            || reorder.isPlaying() || award.isPlaying() || rowAnimation.isPlaying());
        rowAnimation = new PlayerRowAnimation(root, playersTableView);
        award = new StandingAward(root, playersTableView, nameColumn);
        reorder = new TableReorder<>(root, playersTableView);
        playersTableView.getSelectionModel().selectedItemProperty().addListener(
            (property, before, after) -> actions.selectionChanged().run());
    }

    /** Animates changes to the numbers in the table. */
    public void animateText(TextMotion textMotion)
    {
        textMotion.install(winsColumn);
        textMotion.install(playedColumn);
        textMotion.installFade(ratioColumn);
    }

    @FXML private void addPlayer() { actions.add().run(); }

    @FXML private void removePlayer()
    {
        Player selected = playersTableView.getSelectionModel().getSelectedItem();
        if(selected != null) actions.remove().accept(selected);
    }

    @FXML private void onNameEditCommit(TableColumn.CellEditEvent<Player, String> event)
    {
        actions.rename().accept(event.getRowValue(), event.getNewValue());
    }

    /**
     * Keeps the controls consistent with the stage of the tournament
     * @param editing Whether play is paused to edit the schedule
     * @param introducing Whether a cutscene that leads into a game is showing
     * @param locked Whether nothing may change because the app is about to restart into an update
     */
    public void refresh(boolean editing, boolean introducing, boolean locked)
    {
        boolean active = tournament.isActive();
        boolean rosterLocked = locked || (active && (editing || tournament.isEntryClosed()));
        playersTableView.pseudoClassStateChanged(STATS_FROZEN, tournament.getSchedule().playoffsStarted());
        addPlayerButton.setDisable(rosterLocked);
        removePlayerButton.setDisable(playersTableView.getSelectionModel().getSelectedItem() == null || rosterLocked
            || (active && tournament.getPlayers().size() <= 2));
        playersTableView.setEditable(!editing && !introducing && !locked);
    }

    /** Notes a tournament starting or ending. */
    public void showActive(boolean active)
    {
        tournamentActive.set(active);
        if(active)
        {
            addPlayerButton.setDisable(false);
            rowAnimation.clear();
        }
    }

    // ===== Opting in and out =====

    /**
     * Shows a tag beside each player to opt them in or out of the playoffs
     * @param lineup Who is in the playoffs, or null when that cannot be chosen
     * @param disabled Whether nobody can be opted in or out for now
     */
    public void showLineup(PlayoffLineup lineup, boolean disabled)
    {
        // With no bracket there is nothing to opt into.
        if(lineup == null || lineup.getSpots() == 0) tags.hide();
        else tags.show(lineup, disabled);
    }

    /** Explains beside a player's tag why they cannot opt out. */
    public void explainOptOut(Player player, String reason) { tags.explain(player, reason); }

    /** Whether the tags are on screen. */
    public ReadOnlyBooleanProperty tagsShowingProperty() { return tags.showingProperty(); }

    /** How far across the window the tags reach, in scene coordinates. */
    public ReadOnlyDoubleProperty tagsRightEdgeProperty() { return tags.rightEdgeProperty(); }

    // ===== Rows =====

    /** Redraws the rows where they are, after a name or result changes. */
    public void refreshRows() { playersTableView.refresh(); }

    /** Shows the roster in its current order. */
    public void showRoster()
    {
        playersTableView.getItems().setAll(tournament.getPlayers());
        fitTable();
        playersTableView.refresh();
    }

    /** Shows the roster in its current order, unless it already is, so rows still settling are not cut short. */
    public void showRosterIfReordered()
    {
        if(!playersTableView.getItems().equals(tournament.getPlayers()))
            playersTableView.getItems().setAll(tournament.getPlayers());
        playersTableView.refresh();
    }

    /** Adds a player to the bottom of the table during setup. */
    public void addRow(Player player)
    {
        // The table and its heading fade in with the first player.
        VisibilityFade.show(playersTableView, true);
        VisibilityFade.show(statsLabel, true);
        double heightBefore = playersTableView.getHeight();
        playersTableView.getItems().add(player);
        fitTable();
        PlayersTable.easeGrowth(playersTableView, heightBefore);
        rowAnimation.added(player);
    }

    /** Makes room for a player who has joined partway through, wherever they stand. */
    public void showGrownRoster()
    {
        double heightBefore = playersTableView.getHeight();
        showRoster();
        PlayersTable.easeGrowth(playersTableView, heightBefore);
    }

    /** Selects and lights up a player who has just joined. */
    public void highlightNewcomer(Player player)
    {
        playersTableView.getSelectionModel().select(player);
        rowAnimation.added(player);
        ButtonSounds.playPlayerAdded(addPlayerButton);
    }

    /** Keeps a copy of a player's row to go out, before the roster changes. */
    public void beginRemoving(Player player) { rowAnimation.removing(player); }

    public void clearSelection() { playersTableView.getSelectionModel().clearSelection(); }

    public void playRemoved() { ButtonSounds.playPlayerRemoved(removePlayerButton); }

    /** Whether a row is still lighting up or going out. */
    public boolean isRowAnimating() { return rowAnimation.isPlaying(); }

    private void fitTable()
    {
        PlayersTable.fit(playersTableView, standingsPanel.getHeight() - standingsHeader.getHeight()
            - standingsPanel.getSpacing() - BOTTOM_MARGIN);
    }

    // ===== Changes of order =====

    /** The order the table shows now, to animate from once it changes. */
    public List<Player> getShownOrder() { return new ArrayList<>(playersTableView.getItems()); }

    /**
     * Moves the loser and then the winner of a game to their new places
     * @return When the last of them settles, measured from now, or 0 when no one moves
     */
    public double playResult(List<Player> before, Player loser, Player winner, double delayMillis)
    {
        return reorder.play(before, tournament.getPlayers(), loser, winner, delayMillis);
    }

    /** Slides every row to its new place at once, like a shuffled deck. */
    public void playShuffle(List<Player> before) { reorder.playTogether(before, getShownOrder(), 0); }

    /** Glides the rows to their new places after the roster or schedule changes. */
    public void playChange(List<Player> before, double delayMillis)
    {
        reorder.glide(before, getShownOrder(), delayMillis);
    }

    public boolean isReordering() { return reorder.isPlaying(); }

    public void finishReorder() { reorder.finish(); }

    // ===== Medals and eliminations =====

    /**
     * Keeps every row whose standing has just changed looking as it did, until its change is revealed
     * @param inSequence True to start each row after the one below it, climbing the table
     * @return Whether anyone's standing changed
     */
    public boolean holdChanges(StandingsSnapshot before, boolean inSequence)
    {
        Map<Player, Double> delays = new LinkedHashMap<>();
        for(Player player : before.changedSince(tournament.getPlayers()))
            delays.put(player, inSequence ? delays.size() * StandingAward.SEQUENCE_STEP_MILLIS : 0.0);
        award.hold(delays);
        return !delays.isEmpty();
    }

    /** Plays any held changes after a delay. */
    public void revealChanges(double delayMillis) { award.reveal(delayMillis); }

    /**
     * Plays any held changes that a cutscene should wait for
     * @param startAt When the changes begin, measured from now
     * @return When the cutscene can open, or 0 when there is nothing to wait for
     */
    public double revealBeforeCutscene(double startAt)
    {
        if(!award.isPlaying()) return 0;
        award.reveal(startAt);
        return startAt + award.durationMillis() + AWARD_LANDING_MILLIS;
    }

    /** When a cutscene can open after the rows have settled, or 0 when none of them moved. */
    public static double afterReorder(double reorderEnds)
    {
        return reorderEnds > 0 ? reorderEnds + AWARD_LANDING_MILLIS : 0;
    }

    /** Shows every standing in its final state right away. */
    public void finishChanges() { award.finish(); }

    /** Keeps a copy of these rows, grey or with a medal, before they return to their own colour. */
    public void beginRestoring(Collection<Player> players) { award.prepareRestore(players); }

    /** Sweeps the kept rows back to their own colour. */
    public void playRestore() { award.playRestore(); }
}
