package ui.style;

import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.scene.paint.Paint;
import javafx.scene.shape.Circle;
import javafx.scene.shape.SVGPath;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.shape.StrokeLineJoin;

/** Draws the award icons on the player table's podium rows. */
public class Trophies
{
    private static final Color ORBIT = Color.web("#92dced");
    private static final Medal GOLD = new Medal("1st", Color.web("#ffda86"));
    private static final Medal SILVER = new Medal("2nd", Color.web("#d4e9f6"));
    private static final Medal BRONZE = new Medal("3rd", Color.web("#f4b393"));

    /** Draws the trophy for first, second, or third place. */
    public static Pane createTrophy(int placement)
    {
        Medal medal = placement == 1 ? GOLD : placement == 2 ? SILVER : BRONZE;
        Pane trophy = new Pane();
        trophy.getStyleClass().add("placement-trophy");
        trophy.setUserData(placement);
        trophy.setMinSize(48, 58);
        trophy.setPrefSize(48, 58);
        trophy.setMaxSize(48, 58);
        trophy.setMouseTransparent(true);
        trophy.setAccessibleText(medal.ordinal() + " place trophy");

        trophy.getChildren().addAll(
            path("M11 17H5V20Q5 29 16 30M37 17H43V20Q43 29 32 30", null, medal.colour(), 2.4),
            path("M9 12H39L37 24Q35 33 27 36V42H32Q35 42 35 45V47H13V45Q13 42 16 42H21V36Q13 33 11 24Z",
                medal.colour(), null, 0),
            path("M6 34C5 42 29 37 43 28", null, ORBIT, 1.35),
            new Circle(43, 28, 1.65, ORBIT));

        Label rank = new Label(medal.ordinal());
        rank.getStyleClass().add("trophy-ordinal");
        rank.setAlignment(Pos.CENTER);
        rank.resizeRelocate(9, 14, 30, 19);
        rank.setManaged(false);
        trophy.getChildren().add(rank);
        return trophy;
    }

    private static SVGPath path(String content, Paint fill, Paint stroke, double strokeWidth)
    {
        SVGPath shape = new SVGPath();
        shape.setContent(content);
        shape.setFill(fill);
        shape.setStroke(stroke);
        shape.setStrokeWidth(strokeWidth);
        shape.setStrokeLineCap(StrokeLineCap.ROUND);
        shape.setStrokeLineJoin(StrokeLineJoin.ROUND);
        return shape;
    }

    private record Medal(String ordinal, Color colour) {}
}
