package controllers;

import data_classes.Game;
import data_classes.Schedule;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.Pagination;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TableRow;
import javafx.css.PseudoClass;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.SVGPath;
import utilities.MainControllerUtilities;

/** Read-only, live view of one schedule round at a time. */
public final class GameHistoryView extends VBox
{
    private final Label roundTitle = new Label();
    private final HBox heading = MainControllerUtilities.createViewerHeading("Game Log");
    private final TableView<Game> table = new TableView<>();
    private final Pagination pages = new Pagination(1, 0);
    private Schedule schedule = new Schedule();

    public GameHistoryView()
    {
        getStylesheets().add(getClass().getResource("/css/main-view.css").toExternalForm());
        getStylesheets().add(getClass().getResource("/css/game-history.css").toExternalForm());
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
        Label empty = new Label("No games in this round");
        empty.getStyleClass().add("history-empty");
        table.setPlaceholder(empty);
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
        TableColumn<Game, String> score = column("Score", 110, GameHistoryView::score);
        score.getStyleClass().add("history-score");
        TableColumn<Game, String> b = column("Player B", 230, game -> playerName(game, false));
        b.getStyleClass().add("history-player");
        TableColumn<Game, String> status = column("Status", 160, GameHistoryView::status);
        status.setCellFactory(ignored -> new TableCell<>()
        {
            @Override protected void updateItem(String item, boolean empty)
            {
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
                }
            }
        });
        table.getColumns().addAll(java.util.List.of(a, score, b, status));
        pages.setId("historyPagination");
        pages.getStyleClass().add("gold-pagination");
        pages.setMaxPageIndicatorCount(5);
        pages.setMinHeight(38);
        pages.setPrefHeight(38);
        pages.setMaxHeight(38);
        pages.currentPageIndexProperty().addListener((obs, oldPage, newPage) -> showRound());
        getChildren().addAll(heading, roundTitle, table, pages);
    }

    @Override protected void layoutChildren()
    {
        double minimum = minimumTableHeight();
        int additionalRows = Math.max(0, table.getItems().size() - MainControllerUtilities.MIN_GAME_ROWS);
        double contentHeight = minimum + table.getFixedCellSize() * additionalRows;
        double available = Math.max(minimum, getHeight() - surroundingHeight());
        double height = Math.min(contentHeight, available);
        table.setMinHeight(minimum);
        table.setPrefHeight(height);
        table.setMaxHeight(height);
        super.layoutChildren();
    }

    @Override protected double computeMinHeight(double width)
    {
        return minimumTableHeight() + surroundingHeight();
    }

    private double minimumTableHeight()
    {
        double headerHeight = table.lookup(".column-header-background") instanceof Region header ? header.prefHeight(-1) : 32;
        return headerHeight + table.getFixedCellSize() * MainControllerUtilities.MIN_GAME_ROWS
            + table.getInsets().getTop() + table.getInsets().getBottom();
    }

    private double surroundingHeight()
    {
        return getInsets().getTop() + getInsets().getBottom() + heading.prefHeight(-1)
            + roundTitle.prefHeight(-1) + pages.prefHeight(-1) + getSpacing() * 3;
    }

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
        int page = Math.min(pages.getCurrentPageIndex(), Math.max(0, schedule.getNumRounds() - 1));
        pages.setPageCount(Math.max(1, schedule.getNumRounds()));
        pages.setDisable(schedule.isEmpty());
        pages.setCurrentPageIndex(page);
        showRound();
    }

    private void showRound()
    {
        int page = Math.min(Math.max(0, pages.getCurrentPageIndex()), Math.max(0, schedule.getNumRounds() - 1));
        roundTitle.setText(schedule.isEmpty() ? "No Schedule" : schedule.getRoundName(page));
        table.getItems().setAll(schedule.getGamesInRound(page));
        table.refresh();
        requestLayout();
    }
}
