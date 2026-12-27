package ui.cutscene;

import javafx.geometry.VPos;
import javafx.scene.Group;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Paint;
import javafx.scene.paint.Stop;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Line;
import javafx.scene.shape.Polygon;
import javafx.scene.shape.StrokeLineJoin;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;
import javafx.scene.transform.Scale;

/** The platforms and two sliding floor panels in the podium ceremony. */
final class PodiumStageArt
{
    private static final double PLATFORM_BOTTOM = 606;
    private static final double FRONT_EDGE = 29;
    private static final Color SEAM = Color.web("#080817");
    private static final Color INDIGO = Color.web("#615478");

    private PodiumStageArt() {}

    /**
     * Draws one step of the podium in its medal's metal, with its place on the front
     * @param x The middle of the step
     * @param top The height of its top edge on the stage
     * @param rank First, second, or third, as a number
     */
    static Group platform(double x, double top, int rank)
    {
        Plate metal = switch(rank)
        {
            case 1 -> new Plate(Color.web("#fff9ce"), Color.web("#f2c064"), Color.web("#574123"));
            case 2 -> new Plate(Color.web("#edfbff"), Color.web("#9bc6de"), Color.web("#35495a"));
            case 3 -> new Plate(Color.web("#ffe4c5"), Color.web("#e0a077"), Color.web("#563730"));
            default -> throw new IllegalArgumentException("Invalid podium rank: " + rank);
        };

        Group platform = new Group();
        platform.setLayoutX(x);
        platform.setLayoutY(top);
        double height = PLATFORM_BOTTOM - top;
        double faceCenter = (FRONT_EDGE + height) / 2;
        double plaqueHeight = Math.min(78, height - FRONT_EDGE - 14);
        double halfPlaque = plaqueHeight / 2;
        Color edge = metal.accent().deriveColor(0, 1, 1, 0.7);

        platform.getChildren().addAll(
            surface(vertical(Color.web("#262638"), Color.web("#171729"), Color.web("#0a0b18")), SEAM,
                -123, 26, 123, 26, 123, height - 8, 115, height, -115, height, -123, height - 8),
            surface(vertical(Color.web("#0e1020"), Color.web("#28283c"), Color.web("#171a2d")), INDIGO,
                -111, FRONT_EDGE + 8, 111, FRONT_EDGE + 8, 115, FRONT_EDGE + 14, 115, height - 13,
                108, height - 8, -108, height - 8, -115, height - 13, -115, FRONT_EDGE + 14),
            surface(vertical(Color.web("#26293d"), metal.shadow(), Color.web("#343244")), SEAM,
                -103, 0, 103, 0, 123, 26, 117, FRONT_EDGE, -117, FRONT_EDGE, -123, 26),
            surface(vertical(Color.web("#17192c"), Color.web("#242638"), metal.shadow()), edge,
                -95, 5, 95, 5, 108, 22, -108, 22),
            surface(vertical(metal.highlight(), metal.accent(), metal.shadow()), null,
                -123, 26, 123, 26, 117, FRONT_EDGE + 2, -117, FRONT_EDGE + 2),
            light(-107, height - 6, 107, height - 6, metal.accent().deriveColor(0, 1, 1, 0.52), 1.5),
            surface(vertical(Color.web("#2b293b"), Color.web("#101324"), Color.web("#1c1a2c")), edge,
                -39, faceCenter - halfPlaque, 39, faceCenter - halfPlaque, 49, faceCenter - halfPlaque + 9,
                49, faceCenter + halfPlaque - 9, 39, faceCenter + halfPlaque, -39, faceCenter + halfPlaque,
                -49, faceCenter + halfPlaque - 9, -49, faceCenter - halfPlaque + 9));

        for(int side : new int[]{-1, 1})
        {
            platform.getChildren().addAll(
                light(side * 55, faceCenter - 9, side * 98, faceCenter - 9, Color.web("#55556d"), 1),
                light(side * 60, faceCenter - 3, side * 96, faceCenter - 3, edge, 1.4),
                light(side * 65, faceCenter + 3, side * 93, faceCenter + 3, metal.shadow(), 1.4),
                new Circle(side * 103, faceCenter - 9, 2.2, metal.accent()));
        }

        Text place = new Text(Integer.toString(rank));
        place.setFont(Font.font("Segoe UI", FontWeight.BLACK, Math.min(58, plaqueHeight * 0.94)));
        place.setFill(vertical(metal.highlight(), metal.highlight(), metal.accent()));
        place.setTextOrigin(VPos.CENTER);
        place.setX(-place.getLayoutBounds().getWidth() / 2);
        place.setY(faceCenter - 1);
        platform.getChildren().add(place);
        return platform;
    }

    /** Draws one of the two doors in the stage floor. The right door is the left one mirrored. */
    static Group floorDoor(boolean left)
    {
        Color lamp = Color.web(left ? "#55b9d4" : "#9b80dd");
        Color dimLamp = lamp.deriveColor(0, 1, 1, 0.45);
        Group panel = new Group(
            surface(vertical(Color.web("#26253e"), Color.web("#19182d"), Color.web("#101024")), SEAM,
                226, 548, 640, 548, 640, 614, 174, 614),
            surface(vertical(Color.web("#302c43"), Color.web("#201d37"), Color.web("#24223b")), INDIGO,
                236, 554, 633, 554, 633, 605, 194, 605),
            surface(Color.web("#18192e"), Color.web("#3a3851"),
                250, 562, 567, 562, 584, 576, 582, 594, 224, 594),
            light(229, 550, 634, 550, dimLamp, 1.15),
            light(180, 611, 633, 611, dimLamp, 1.5),
            light(638, 551, 638, 609, lamp, 1.2),
            light(242, 567, 559, 567, Color.web("#494661"), 1),
            light(225, 589, 576, 589, Color.web("#2b2e46"), 1));
        for(int i = 0; i < 3; i++)
        {
            double x = 594 + 10 * i;
            panel.getChildren().add(light(x, 584, x + 5, 575, dimLamp, 1.7));
        }
        if(!left)
            panel.getTransforms().add(new Scale(-1, 1, 640, 0));
        return panel;
    }

    private static Polygon surface(Paint fill, Color stroke, double... points)
    {
        Polygon shape = new Polygon(points);
        shape.setFill(fill);
        shape.setStroke(stroke);
        shape.setStrokeLineJoin(StrokeLineJoin.ROUND);
        return shape;
    }

    private static Line light(double x1, double y1, double x2, double y2, Color color, double width)
    {
        Line line = new Line(x1, y1, x2, y2);
        line.setStroke(color);
        line.setStrokeWidth(width);
        return line;
    }

    private static LinearGradient vertical(Color top, Color middle, Color bottom)
    {
        return new LinearGradient(0, 0, 0, 1, true, CycleMethod.NO_CYCLE,
            new Stop(0, top), new Stop(0.48, middle), new Stop(1, bottom));
    }

    private record Plate(Color highlight, Color accent, Color shadow) {}
}
