package ui.schedule;

import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.css.PseudoClass;
import javafx.fxml.FXML;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Control;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.Pagination;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.Tooltip;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.util.Duration;
import model.Game;
import model.Schedule;
import model.Tournament;
import ui.bracket.BracketDiagram;
import ui.input.ClickAway;
import ui.motion.FloatingNotice;
import ui.motion.PageMarker;
import ui.motion.ScheduleReveal;
import ui.motion.ScheduleSlide;
import ui.motion.ScrollBarFade;
import ui.motion.TextMotion;

/** The right panel: the schedule one round at a time, with its settings above it. */
public final class SchedulePanel
{
    /**
     * What the panel asks for when it is used
     * @param viewGameLog Opens the game log
     * @param viewBracket Opens the bracket
     * @param moveGame Moves a game to a new place in the whole schedule
     * @param revealChanged A reveal of the games has started or finished
     */
    public record Actions(Runnable viewGameLog, Runnable viewBracket, GameMove moveGame, Runnable revealChanged) {}

    /** Moves a game to an insertion point in the order before it is removed. */
    @FunctionalInterface
    public interface GameMove
    {
        void move(int oldIndex, int newIndex);
    }

    private static final PseudoClass EDIT_MODE = PseudoClass.getPseudoClass("edit-mode");
    private static final double ROW_HEIGHT = 36;
    /** The room the list's borders take above and below its rows, and a pixel over since some display scales round them up. */
    private static final double LIST_BORDERS = 5;
    /** The list is this tall even with fewer games in it. */
    private static final double SHORTEST_LIST = ROW_HEIGHT * ScheduleRows.MINIMUM_SHOWN + LIST_BORDERS;
    /** The least it shrinks to on a small screen to keep clear of something below it. */
    private static final double CROWDED_LIST = ROW_HEIGHT * 4 + LIST_BORDERS;
    /** Hiding the schedule is a rare, small change, so it fades as quickly as the controls do. */
    private static final Duration FADE = Duration.millis(220);

    @FXML private VBox schedulePanel;
    @FXML private VBox scheduleHeader;
    @FXML private VBox scheduleBody;
    @FXML private Region paginationSpacer;
    @FXML private StackPane roundNavigation;
    @FXML private ToggleButton hideScheduleToggle;
    @FXML private ToggleButton editScheduleToggle;
    @FXML private Button viewGameHistoryButton;
    @FXML private Button viewBracketButton;
    @FXML private Label roundTitleLabel;
    @FXML private ListView<Game> scheduleListView;
    @FXML private Pagination roundsPagination;
    @FXML private ScheduleSettings settingsController;

    private StackPane root;
    private Tournament tournament;
    private Actions actions;
    private ScheduleReveal reveal;
    private ScheduleSlide slide;
    private ScheduleDrag drag;
    private PageMarker pageMarker;
    private DiscountSweep discountSweep;
    private FloatingNotice bracketLimitNotice;
    private TextMotion textMotion;
    private Timeline fade;
    /** What the list shows now, to tell turning a page from changing the schedule. */
    private Schedule shownSchedule;
    private int shownRound = -1;
    private int shownRoundStart;
    private boolean reorderLocked = true;
    /** The strip at the bottom of the panel that the list stays out of. */
    private double clearBelow;

    /** Sets the panel up as it looks before there are any players. */
    @FXML private void initialize()
    {
        roundsPagination.setDisable(true);
        editScheduleToggle.setDisable(true);
        viewBracketButton.setDisable(true);
        viewBracketButton.setTooltip(new Tooltip("View Bracket"));
        scheduleListView.setFixedCellSize(ROW_HEIGHT);
        scheduleListView.setMinHeight(SHORTEST_LIST);
        scheduleListView.setPrefHeight(SHORTEST_LIST);
        // The list can only be shorter than usual while it is keeping clear of something below it.
        scheduleListView.prefHeightProperty().addListener((property, before, after) ->
            scheduleListView.setMinHeight(Math.min(SHORTEST_LIST, after.doubleValue())));
        scheduleListView.setMaxHeight(Region.USE_PREF_SIZE);
        VBox.setVgrow(scheduleListView, Priority.NEVER);
        editScheduleToggle.selectedProperty().addListener((property, before, after) ->
            scheduleListView.pseudoClassStateChanged(EDIT_MODE, after));
        roundsPagination.currentPageIndexProperty().addListener((property, before, after) -> showRound());
        schedulePanel.heightProperty().addListener((property, before, after) -> fitList());
        scheduleHeader.heightProperty().addListener((property, before, after) -> fitList());
    }

    /** The settings above the schedule. */
    public ScheduleSettings getSettings() { return settingsController; }

    /**
     * Joins the panel to the rest of the screen
     * @param root The main screen, which animations are drawn over
     * @param scoreEntered Whether the game being played already has a score
     * @param rosterAnimating Whether a player's row is still joining or leaving the standings
     */
    public void connect(StackPane root, Tournament tournament, Actions actions, BooleanSupplier scoreEntered,
        BooleanSupplier rosterAnimating)
    {
        this.root = root;
        root.heightProperty().addListener((property, before, after) -> fitList());
        this.tournament = tournament;
        this.actions = actions;
        // The bright marker slides from the page that was shown to the new one.
        pageMarker = new PageMarker(root, roundsPagination);
        reveal = new ScheduleReveal(scheduleListView, actions.revealChanged());
        slide = new ScheduleSlide(root, scheduleListView);
        Function<Game, Color> accent = game -> ScheduleRows.accent(game, tournament.getSchedule());
        drag = new ScheduleDrag(scheduleListView, root, accent, new DragHost(scoreEntered));
        ScheduleRows.install(scheduleListView, drag, accent);
        ScrollBarFade.installStyled(scheduleListView);
        // Newly discounted games are struck through only once the removal has fully played out.
        discountSweep = new DiscountSweep(scheduleListView, () -> rosterAnimating.getAsBoolean()
            || reveal.isPlaying() || slide.isPlaying() || pageMarker.isPlaying());
        explainDisabledBracket();
        ClickAway.install(scheduleListView, SchedulePanel::isInsideControl, () -> Platform.runLater(() -> {
            scheduleListView.getSelectionModel().clearSelection();
            root.requestFocus();
        }));
    }

    public void animateText(TextMotion textMotion)
    {
        this.textMotion = textMotion;
        settingsController.animateText(textMotion);
    }

    private static boolean isInsideControl(Node node)
    {
        for(Node at = node; at != null; at = at.getParent()) if(at instanceof Control) return true;
        return false;
    }

    /** Explains a bracket too large to show, with the same notice as a locked game, when its button is pressed. */
    private void explainDisabledBracket()
    {
        bracketLimitNotice = new FloatingNotice(root, BracketDiagram.LIMIT_MESSAGE);
        // A disabled button takes no presses of its own, so they are watched for from the screen.
        root.addEventFilter(MouseEvent.MOUSE_PRESSED, event -> {
            if(!viewBracketButton.isDisabled() || !viewBracketButton.isVisible() || !isBracketTooLarge()) return;
            Bounds button = viewBracketButton.localToScene(viewBracketButton.getLayoutBounds());
            if(button == null || !button.contains(event.getSceneX(), event.getSceneY())) return;
            bracketLimitNotice.show(button, button.getCenterX(), true);
        });
    }

    private boolean isBracketTooLarge()
    {
        Schedule schedule = tournament.getSchedule();
        return schedule.getPlayoffPlayerCount() > BracketDiagram.MAX_PLAYERS && !BracketDiagram.isShowable(schedule);
    }

    @FXML private void viewGameHistory() { actions.viewGameLog().run(); }

    @FXML private void viewBracket() { actions.viewBracket().run(); }

    // ===== Controls =====

    /**
     * Keeps the controls consistent with the stage of the tournament
     * @param editing Whether play is paused to edit the schedule
     * @param locked Whether nothing may change because the app is about to restart into an update
     */
    public void refresh(boolean editing, boolean locked)
    {
        settingsController.refresh(editing, locked);
        Schedule schedule = tournament.getSchedule();
        viewGameHistoryButton.setDisable(schedule.isEmpty());
        // Leaves reorder mode when there is nothing to reorder.
        if(schedule.isEmpty()) editScheduleToggle.setSelected(false);
        reorderLocked = locked || editing || schedule.isEmpty();
        editScheduleToggle.setDisable(reorderLocked);
        boolean tooLarge = isBracketTooLarge();
        viewBracketButton.setDisable(schedule.getPlayoffPlayerCount() < 2 || tooLarge);
        viewBracketButton.getTooltip().setText(tooLarge ? BracketDiagram.LIMIT_MESSAGE : "View Bracket");
    }

    /** Keeps the controls that wait for a reveal consistent with it. */
    public void refreshRevealControls(boolean editing, boolean locked)
    {
        roundsPagination.setDisable(tournament.getSchedule().isEmpty() || reveal.isPlaying());
        settingsController.refreshGenerate(editing, isRevealing(), locked);
    }

    // ===== Rounds =====

    /** Matches the number of pages to the schedule, staying on the same one if it still exists. */
    public void fitPages()
    {
        drag.interrupt();
        int rounds = tournament.getSchedule().getNumRounds();
        int page = roundsPagination.getCurrentPageIndex();
        PageMarker.setPageCount(roundsPagination, Math.max(1, rounds), textMotion);
        roundsPagination.setCurrentPageIndex(Math.min(page, Math.max(0, rounds - 1)));
    }

    /** Shows the chosen round's games, or nothing when there is no schedule. */
    public void showGames()
    {
        if(!tournament.getSchedule().isEmpty())
        {
            showRound();
            return;
        }
        // The round title fades away with the schedule's own clearing sweep.
        if(!roundTitleLabel.getText().isEmpty()) textMotion.fadeOut(roundTitleLabel);
        roundTitleLabel.setText("");
        // The outgoing rows stay laid out until their sweep has finished.
        if(reveal.isClearing()) return;
        scheduleListView.getItems().clear();
        fitList();
    }

    /** Shows the games of the round the page is on. */
    public void showRound()
    {
        Schedule schedule = tournament.getSchedule();
        if(schedule.isEmpty()) return;
        drag.interrupt();
        reveal.stop();
        slide.stop();
        int round = roundsPagination.getCurrentPageIndex();
        if(round >= schedule.getNumRounds()) return;
        // Moving between rounds of the same schedule slides the games. A new schedule has its own reveal.
        int step = schedule == shownSchedule ? Integer.compare(round, shownRound) : 0;
        ScheduleSlide.Leaving leaving = step == 0 ? null : slide.capture();
        String previousTitle = roundTitleLabel.getText();
        roundTitleLabel.setText(schedule.getRoundName(round));
        // Paging forward slides the title in from the right, and paging back from the left.
        textMotion.slide(roundTitleLabel, previousTitle, Integer.compare(round, shownRound));
        shownRound = round;
        shownRoundStart = schedule.getRoundStartIndex(round);
        scheduleListView.getItems().setAll(schedule.getGamesInRound(round));
        fitList();
        slide.play(leaving, step);
        shownSchedule = schedule;
    }

    /** Shows the round again only if its games are no longer in the order shown. */
    public void showRoundIfReordered()
    {
        List<Game> games = tournament.getSchedule().getGamesInRound(roundsPagination.getCurrentPageIndex());
        if(!scheduleListView.getItems().equals(games)) showRound();
    }

    /** Turns to a round. */
    public void turnTo(int round) { roundsPagination.setCurrentPageIndex(round); }

    /** Turns back a page if this round is showing, so its games can be put in order out of sight. */
    public void leaveRound(int round)
    {
        if(roundsPagination.getCurrentPageIndex() == round) turnTo(round - 1);
    }

    /** Redraws the games where they are, after a result. */
    public void refreshRows() { scheduleListView.refresh(); }

    /** Crossfades a player's new name wherever it is shown. */
    public void renamed(String before, String after) { textMotion.fadeText(scheduleListView, before, after); }

    /** Strikes through games of the round being shown that have just stopped counting. */
    public void strikeOut(List<Game> discounted)
    {
        discountSweep.play(isShowing() ? discounted : List.of());
    }

    private void fitList() { if(reveal != null) reveal.resizeTo(preferredListHeight()); }

    /**
     * Keeps a strip clear at the bottom of the panel for something shown there. A list long enough to reach it
     * glides to its new height.
     * @param height The height of the strip, or 0 to give the list all the room there is
     */
    public void keepClearBelow(double height)
    {
        if(height == clearBelow) return;
        clearBelow = height;
        if(reveal.isPlaying()) fitList();
        else reveal.glideTo(preferredListHeight());
    }

    /** The height that fits the round's games, up to the room there is for them. */
    private double preferredListHeight()
    {
        // On a small screen the panel can be a little taller than the window, by an amount that depends on this list.
        double shown = Math.min(schedulePanel.getHeight(), root.getHeight());
        double available = shown - scheduleHeader.getHeight() - paginationSpacer.getHeight()
            - roundsPagination.getHeight() - schedulePanel.getSpacing() * 2 - LIST_BORDERS - clearBelow;
        double content = ROW_HEIGHT * scheduleListView.getItems().size() + LIST_BORDERS;
        double shortest = clearBelow == 0 ? SHORTEST_LIST : Math.clamp(available, CROWDED_LIST, SHORTEST_LIST);
        return Math.max(shortest, Math.min(content, available));
    }

    // ===== Revealing and hiding =====

    /** Whether games are being revealed, rather than cleared away. */
    public boolean isRevealing() { return reveal.isPlaying() && !reveal.isClearing(); }

    public void stopReveal() { reveal.stop(); }

    /** Reveals every game of a new schedule from its first round. */
    public void revealAll()
    {
        turnTo(0);
        if(isShowing()) reveal.play();
    }

    /**
     * Turns to a round and reveals the games in it that are still to be played
     * @param firstPending The first of those games
     * @param ready Reports when the reveal may begin, or null to begin at once
     */
    public void revealRemaining(int round, int firstPending, BooleanSupplier ready)
    {
        if(!isShowing()) return;
        turnTo(round);
        reveal.playRemaining(firstPending, ready);
    }

    /** Sweeps the games away. Call this while the schedule is still there, just before it is discarded. */
    public void sweepAway()
    {
        drag.interrupt();
        if(!tournament.getSchedule().isEmpty() && isShowing()) reveal.playClear();
    }

    private boolean isShowing() { return scheduleBody.isVisible(); }

    /** Hides or shows the schedule, first ending anything still moving in it when it is hidden. */
    @FXML private void toggleHideSchedule()
    {
        boolean show = !hideScheduleToggle.isSelected();
        if(!show)
        {
            drag.interrupt();
            reveal.stop();
            slide.stop();
        }
        fade(show);
    }

    /** Fades the schedule and its rounds out before hiding them, or shows them and fades them back in. */
    private void fade(boolean show)
    {
        if(fade != null) fade.stop();
        List<Node> parts = List.of(scheduleBody, roundNavigation);
        if(show) for(Node part : parts)
        {
            if(!part.isVisible()) part.setOpacity(0);
            part.setVisible(true);
        }
        fade = new Timeline(new KeyFrame(FADE, parts.stream()
            .map(part -> new KeyValue(part.opacityProperty(), show ? 1 : 0, Interpolator.EASE_BOTH))
            .toArray(KeyValue[]::new)));
        fade.setOnFinished(event -> {
            fade = null;
            if(show) return;
            for(Node part : parts)
            {
                part.setVisible(false);
                part.setOpacity(1);
            }
        });
        fade.play();
    }

    /** Lets games be dragged within the round being shown. */
    private final class DragHost implements ScheduleDrag.Host
    {
        private final BooleanSupplier scoreEntered;

        DragHost(BooleanSupplier scoreEntered) { this.scoreEntered = scoreEntered; }

        // Not isDisabled(), which is also true while a cutscene disables the whole window.
        @Override public boolean isReordering() { return !reorderLocked && editScheduleToggle.isSelected(); }

        @Override public boolean isBusy() { return reveal.isPlaying() || slide.isPlaying(); }

        @Override public boolean isScoreEntered() { return scoreEntered.getAsBoolean(); }

        @Override public int currentRow() { return tournament.getCurrentGameIndex() - shownRoundStart; }

        @Override public void moveRow(int oldRow, int newRow)
        {
            actions.moveGame().move(shownRoundStart + oldRow, shownRoundStart + newRow);
        }

        @Override public void slotsChanged() { reveal.slideTo(preferredListHeight()); }
    }
}
