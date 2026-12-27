package ui.gamelog;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.css.PseudoClass;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.IndexedCell;
import javafx.scene.control.Label;
import javafx.scene.control.Pagination;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.paint.Paint;
import javafx.scene.shape.SVGPath;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.shape.StrokeLineJoin;
import javafx.scene.text.Text;
import javafx.util.Duration;
import model.Game;
import model.Schedule;
import ui.motion.PageMarker;
import ui.motion.ScheduleReveal;
import ui.motion.ScheduleSlide;
import ui.motion.ScrollBarFade;
import ui.motion.TableReorder;
import ui.motion.TextMotion;
import ui.schedule.ScheduleRows;
import ui.style.ViewerHeading;

/** Read-only, live view of one schedule round at a time. */
public final class GameLogView extends VBox
{
    /** Matches the crossfade on text. */
    private static final Duration ICON_FADE = Duration.millis(360);
    private final Label roundTitle = new Label();
    private final HBox heading = new ViewerHeading("Game Log");
    private final TableView<Game> table = new TableView<>();
    private final Label emptyMessage = new Label("No games in this round");
    private final Pagination pages = new Pagination(1, 0);
    private Schedule schedule = new Schedule();
    /** Results, names, and statuses crossfade in place as they change, just as on the main screen. */
    private final TextMotion textMotion = new TextMotion(this);
    /** How each game's status was last shown, so a change can crossfade from it in whichever row shows it. */
    private final Map<Game, StatusLook> shownStatuses = new IdentityHashMap<>();
    private TableColumn<Game, String> statusColumn;
    private final ScheduleSlide roundSlide;
    private final TableReorder<Game> reorder;
    private final ScheduleReveal reveal;
    private double requestedHeight = -1;
    private boolean jumping;
    private boolean rememberPending;

    private record StatusLook(String text, Paint fill, String icon, Paint iconStroke) {}

    public GameLogView()
    {
        getStylesheets().add(getClass().getResource("/css/main-view.css").toExternalForm());
        getStylesheets().add(getClass().getResource("/css/game-log.css").toExternalForm());
        getStyleClass().add("history-root");
        setPadding(new Insets(14, 22, 18, 22));
        setSpacing(12);
        setAlignment(Pos.TOP_CENTER);
        roundTitle.setId("historyRoundTitle");
        roundTitle.getStyleClass().add("history-round-title");
        table.setId("gameHistoryTable");
        table.setEditable(false);
        table.setSelectionModel(null);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setFixedCellSize(52);
        emptyMessage.getStyleClass().add("history-empty");
        table.setPlaceholder(emptyMessage);
        // The message fades in when a round turns out empty, rather than popping up.
        table.getItems().addListener((javafx.collections.ListChangeListener<Game>)change -> {
            if(table.getItems().isEmpty() && getScene() != null) textMotion.fadeIn(emptyMessage);
        });
        table.setRowFactory(ignored -> new TableRow<>()
        {
            @Override protected void updateItem(Game game, boolean empty)
            {
                super.updateItem(game, empty);
                pseudoClassStateChanged(PseudoClass.getPseudoClass("championship"),
                    !empty && game != null && game == schedule.getChampionshipGame());
                pseudoClassStateChanged(PseudoClass.getPseudoClass("third-place"),
                    !empty && game != null && game.isThirdPlace());
            }
        });
        TableColumn<Game, String> a = column("Player A", 230, game -> playerName(game, true));
        a.getStyleClass().addAll("history-player", "history-player-a");
        TableColumn<Game, String> score = column("Score", 110, GameLogView::score);
        score.getStyleClass().add("history-score");
        TableColumn<Game, String> b = column("Player B", 230, game -> playerName(game, false));
        b.getStyleClass().add("history-player");
        TableColumn<Game, String> status = column("Status", 160, GameLogView::status);
        status.setCellFactory(ignored -> new TableCell<>()
        {
            @Override protected void updateItem(String item, boolean empty)
            {
                // A game whose status changes, such as when it is played or discounted, crossfades its
                // wording, colour, and icon from how it was last shown, whichever row now shows it.
                Game game = getTableRow() == null ? null : getTableRow().getItem();
                StatusLook before = empty || game == null ? null : shownStatuses.get(game);
                // The row may be a fresh cell that joins the window afterwards. The crossfade waits for layout.
                boolean changed = before != null && item != null && !item.equals(before.text());
                super.updateItem(item, empty);
                setText(empty ? null : item);
                setGraphic(null);
                getStyleClass().removeAll("status-played", "status-discounted", "status-upcoming");
                if(!empty && item != null)
                {
                    getStyleClass().add("status-" + item.toLowerCase(java.util.Locale.ROOT));
                    SVGPath icon = new SVGPath();
                    icon.getStyleClass().add("status-icon");
                    icon.setContent(switch(item)
                    {
                        case "Played" -> "M5 2H3v13h10V2h-2 M5 1h6v3H5z M5 7h6 M5 10h6";
                        case "Discounted" -> "M4 4l8 8 M12 4l-8 8";
                        default -> "M8 1a7 7 0 1 0 0 14a7 7 0 1 0 0-14 M8 4v4l3 2";
                    });
                    StackPane graphic = new StackPane(icon);
                    graphic.setMinSize(16, 16);
                    graphic.setPrefSize(16, 16);
                    graphic.setMaxSize(16, 16);
                    graphic.setMouseTransparent(true);
                    setGraphicTextGap(8);
                    setGraphic(graphic);
                    if(changed)
                    {
                        textMotion.fadeChange(this, before.text(), before.fill());
                        crossfadeIcon(graphic, icon, before);
                    }
                }
                rememberStatusesAfterLayout();
            }
        });
        statusColumn = status;
        textMotion.installFade(a);
        textMotion.installFade(score);
        textMotion.installFade(b);
        table.getColumns().addAll(java.util.List.of(a, score, b, status));
        pages.setId("historyPagination");
        pages.getStyleClass().add("gold-pagination");
        pages.setMaxPageIndicatorCount(5);
        pages.setMinHeight(38);
        pages.setPrefHeight(38);
        pages.setMaxHeight(38);
        getChildren().addAll(heading, roundTitle, table, pages);
        // Changing round slides the rows and title the way the user paged, just like the schedule,
        // and the bright page marker slides to the new page.
        roundSlide = new ScheduleSlide(this, table, () -> {
            List<Node> rows = new ArrayList<>();
            for(Node node : table.lookupAll(".table-row-cell"))
                if(node instanceof TableRow<?> row && !row.isEmpty()) rows.add(row);
            return rows;
        });
        new PageMarker(this, pages);
        reorder = new TableReorder<>(this, table);
        ScrollBarFade.installStyled(table);
        reveal = new ScheduleReveal(table, new ScheduleReveal.Rows()
        {
            @Override public List<Game> items() { return table.getItems(); }
            @Override public double cellSize() { return table.getFixedCellSize(); }
            @Override public void scrollTo(int index) { table.scrollTo(index); }
            @Override public Node animated(IndexedCell<?> cell) { return cell instanceof TableRow<?> row && !row.isEmpty() ? row : null; }
        }, this::updateControls);
        pages.currentPageIndexProperty().addListener((obs, oldPage, newPage) -> {
            // Jumping to the round about to be revealed simply shows it, ready for the reveal.
            if(jumping)
            {
                roundSlide.stop();
                showRound();
                return;
            }
            var leaving = roundSlide.capture();
            String previousTitle = roundTitle.getText();
            showRound();
            int direction = Integer.compare(newPage.intValue(), oldPage.intValue());
            roundSlide.play(leaving, direction);
            textMotion.slide(roundTitle, previousTitle, direction);
        });
    }

    @Override protected void layoutChildren()
    {
        double minimum = minimumTableHeight();
        int additionalRows = Math.max(0, table.getItems().size() - ScheduleRows.MINIMUM_SHOWN);
        double contentHeight = minimum + table.getFixedCellSize() * additionalRows;
        double available = Math.max(minimum, getHeight() - surroundingHeight());
        double height = Math.min(contentHeight, available);
        table.setMinHeight(minimum);
        table.setMaxHeight(Region.USE_PREF_SIZE);
        // The height eases to fit the round, just like the schedule, scrolling once the window runs out.
        if(height != requestedHeight)
        {
            requestedHeight = height;
            reveal.resizeTo(height);
        }
        super.layoutChildren();
    }

    /**
     * Shows the round being played and reveals its games from the top, the same way the schedule does.
     * The log jumps to that round first.
     * @param round The round to reveal
     * @param firstPendingRow The first unfinished game in that round to reveal from, or -1 for every game
     * @param ready Reports when the reveal may begin, or null to begin at once
     */
    public void reveal(int round, int firstPendingRow, BooleanSupplier ready)
    {
        // A new schedule takes over from any clearing still under way, as it does in the schedule.
        reveal.stop();
        showRound();
        if(!isRoundShown(round))
        {
            jumping = true;
            try { pages.setCurrentPageIndex(round); }
            finally { jumping = false; }
        }
        applyCss();
        layout();
        if(firstPendingRow < 0) reveal.play();
        else reveal.playRemaining(firstPendingRow, ready);
    }

    /** Sweeps the round's games away in reverse, just as the schedule clears. */
    public void clear()
    {
        reveal.playClear();
    }

    private boolean isRoundShown(int round)
    {
        return pages.getCurrentPageIndex() == round;
    }

    @Override protected double computeMinHeight(double width)
    {
        return minimumTableHeight() + surroundingHeight();
    }

    private double minimumTableHeight()
    {
        double headerHeight = table.lookup(".column-header-background") instanceof Region header ? header.prefHeight(-1) : 32;
        return headerHeight + table.getFixedCellSize() * ScheduleRows.MINIMUM_SHOWN
            + table.getInsets().getTop() + table.getInsets().getBottom();
    }

    private double surroundingHeight()
    {
        return getInsets().getTop() + getInsets().getBottom() + heading.prefHeight(-1)
            + roundTitle.prefHeight(-1) + pages.prefHeight(-1) + getSpacing() * 3;
    }

    /** Creates a column whose text is worked out from each game. */
    private TableColumn<Game, String> column(String title, double width, java.util.function.Function<Game, String> text)
    {
        TableColumn<Game, String> column = new TableColumn<>(title);
        column.setPrefWidth(width);
        column.setMinWidth(title.equals("Score") ? 85 : 110);
        column.setSortable(false);
        column.setReorderable(false);
        column.setEditable(false);
        column.setCellValueFactory(cell -> new ReadOnlyStringWrapper(text.apply(cell.getValue())));
        return column;
    }

    /** The old status icon fades away over the new one as it fades in. */
    private static void crossfadeIcon(StackPane graphic, SVGPath icon, StatusLook before)
    {
        if(before.icon() == null) return;
        SVGPath old = new SVGPath();
        old.setContent(before.icon());
        old.setFill(Color.TRANSPARENT);
        old.setStroke(before.iconStroke());
        old.setStrokeWidth(1.5);
        old.setStrokeLineCap(StrokeLineCap.ROUND);
        old.setStrokeLineJoin(StrokeLineJoin.ROUND);
        graphic.getChildren().add(old);
        icon.setOpacity(0);
        Timeline fade = new Timeline(new KeyFrame(ICON_FADE,
            new KeyValue(old.opacityProperty(), 0, Interpolator.EASE_BOTH),
            new KeyValue(icon.opacityProperty(), 1, Interpolator.EASE_BOTH)));
        fade.setOnFinished(event -> graphic.getChildren().remove(old));
        fade.play();
    }

    /** The one game that moved to a new place in the same round, or null for any other change. */
    private static Game movedGame(List<Game> before, List<Game> after)
    {
        if(before.size() != after.size() || !before.containsAll(after)) return null;
        for(Game game : before)
        {
            List<Game> others = new ArrayList<>(before);
            others.remove(game);
            List<Game> otherAfter = new ArrayList<>(after);
            otherAfter.remove(game);
            if(others.equals(otherAfter)) return game;
        }
        return null;
    }

    /** Remembers how each shown game's status looks once the table has been laid out. */
    private void rememberStatusesAfterLayout()
    {
        Scene scene = getScene();
        if(rememberPending || scene == null) return;
        rememberPending = true;
        Runnable remember = new Runnable()
        {
            @Override public void run()
            {
                scene.removePostLayoutPulseListener(this);
                rememberPending = false;
                for(Node node : table.lookupAll(".table-cell"))
                {
                    if(!(node instanceof TableCell<?, ?> cell) || cell.getTableColumn() != statusColumn || cell.isEmpty()
                        || !cell.isVisible() || cell.getParent() == null || !cell.getParent().isVisible()
                        || !(cell.getTableRow() != null && cell.getTableRow().getItem() instanceof Game game)
                        || !(cell.lookup(".text") instanceof Text text)) continue;
                    SVGPath icon = cell.getGraphic() instanceof StackPane holder && !holder.getChildren().isEmpty()
                        && holder.getChildren().getFirst() instanceof SVGPath path ? path : null;
                    shownStatuses.put(game, new StatusLook(cell.getText(), text.getFill(),
                        icon == null ? null : icon.getContent(), icon == null ? null : icon.getStroke()));
                }
            }
        };
        scene.addPostLayoutPulseListener(remember);
        Platform.requestNextPulse();
    }

    private static String playerName(Game game, boolean a)
    {
        if(game.isPlayoff()) return (a ? game.getSlotA() : game.getSlotB()).getName();
        return (a ? game.getPlayerA() : game.getPlayerB()).getName();
    }

    private static String score(Game game)
    {
        if(!game.getPlayed() || game.getScoreA() == null || game.getScoreB() == null) return "";
        return game.getScoreA() + "–" + game.getScoreB();
    }

    private static String status(Game game)
    {
        return game.isDiscounted() ? "Discounted" : game.getPlayed() ? "Played" : "Upcoming";
    }

    /** Preserve the viewer's chosen page, clamping only when rounds disappear. */
    public void refresh(Schedule schedule)
    {
        this.schedule = schedule;
        String previousTitle = roundTitle.getText();
        int page = Math.min(pages.getCurrentPageIndex(), Math.max(0, schedule.getNumRounds() - 1));
        PageMarker.setPageCount(pages, Math.max(1, schedule.getNumRounds()), textMotion);
        updateControls();
        pages.setCurrentPageIndex(page);
        showRound();
        // A new schedule, or none, changes the title in place.
        textMotion.fadeChange(roundTitle, previousTitle, null);
    }

    /** Turns back a page if this round is showing, so its games can be put in order out of sight. */
    public void leaveRound(int round)
    {
        if(round > 0 && pages.getCurrentPageIndex() == round) pages.setCurrentPageIndex(round - 1);
    }

    /** Pages are only available with a schedule, and not while its games are sweeping in or out. */
    private void updateControls()
    {
        pages.setDisable(schedule.isEmpty() || (reveal != null && reveal.isPlaying()));
    }

    /** Shows the games of the page that is turned to. */
    private void showRound()
    {
        int page = Math.min(Math.max(0, pages.getCurrentPageIndex()), Math.max(0, schedule.getNumRounds() - 1));
        roundTitle.setText(schedule.isEmpty() ? "No Schedule" : schedule.getRoundName(page));
        // Clearing keeps the outgoing games laid out until their sweep has finished, like the schedule.
        if(reveal.isClearing()) return;
        // Rows are replaced only when they change, so a refresh never interrupts a row on the move.
        List<Game> before = new ArrayList<>(table.getItems());
        List<Game> after = schedule.getGamesInRound(page);
        if(!before.equals(after))
        {
            Game moved = movedGame(before, after);
            table.getItems().setAll(after);
            // A game dragged to a new place in the schedule glides there in the log, like the standings.
            if(moved != null) reorder.play(before, after, List.of(moved), 0);
        }
        table.refresh();
        requestLayout();
    }
}
