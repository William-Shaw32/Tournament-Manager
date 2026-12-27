package ui.cutscene;

import javafx.animation.Animation;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.scene.Group;
import javafx.scene.effect.DropShadow;
import javafx.scene.paint.Color;
import javafx.scene.shape.Arc;
import javafx.scene.shape.ArcType;
import javafx.scene.shape.Circle;
import javafx.scene.shape.CubicCurve;
import javafx.scene.shape.Ellipse;
import javafx.scene.shape.Polygon;
import javafx.scene.shape.Polyline;
import javafx.scene.shape.Shape;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.shape.StrokeLineJoin;
import javafx.scene.transform.Rotate;
import javafx.scene.transform.Scale;
import javafx.util.Duration;

/** Short stage-light accents for the podium musicians' emotes. */
final class PodiumEmoteEffects
{
    private static final Color AQUA = Color.web("#74efff");
    private static final Color WARM_WHITE = Color.web("#fff4c6");
    private static final Color GOLD = Color.web("#ffd37d");
    private static final Color ORANGE = Color.web("#ff996d");
    private static final Color PINK = Color.web("#ff86d5");
    private static final Color LAVENDER = Color.web("#c3a4ff");
    private static final Color MINT = Color.web("#a5ffc4");

    /** Each musician's glow, how long it lasts, and how far it drifts and turns as it fades. */
    enum Style
    {
        HOVERBOARD(AQUA, 450, -16, 7, 5),
        GUITAR(PINK, 400, 10, -7, -8),
        SAX(GOLD, 500, 17, -16, -5),
        DRUMS(ORANGE, 380, 0, -6, 5),
        SINGER(LAVENDER, 490, 0, -17, 17),
        KEYTAR(MINT, 430, 12, -8, -5);

        private final Color glow;
        private final double millis;
        private final double driftX;
        private final double driftY;
        private final double turn;

        Style(Color glow, double millis, double driftX, double driftY, double turn)
        {
            this.glow = glow;
            this.millis = millis;
            this.driftX = driftX;
            this.driftY = driftY;
            this.turn = turn;
        }
    }

    private PodiumEmoteEffects() {}

    /**
     * Adds an instrument's burst of light to a layer. It pops in, grows as it drifts away, and removes itself
     * @param x The centre of the instrument
     * @return The burst, ready to be played
     */
    static Animation flash(Group layer, Style style, double x, double y)
    {
        Group marks = switch(style)
        {
            case HOVERBOARD -> hoverboard();
            case GUITAR -> guitar();
            case SAX -> sax();
            case DRUMS -> drums();
            case SINGER -> singer();
            case KEYTAR -> keytar();
        };

        marks.setManaged(false);
        marks.setMouseTransparent(true);
        marks.setLayoutX(x);
        marks.setLayoutY(y);
        marks.setOpacity(0);
        marks.setEffect(new DropShadow(7, style.glow));
        Scale expansion = new Scale(0.64, 0.64, 0, 0);
        Rotate twist = new Rotate(0, 0, 0);
        marks.getTransforms().addAll(expansion, twist);
        layer.getChildren().add(marks);

        Timeline sequence = new Timeline(
            new KeyFrame(Duration.millis(58),
                new KeyValue(marks.opacityProperty(), 0.88, Interpolator.EASE_OUT)),
            new KeyFrame(Duration.millis(style.millis * 0.40),
                new KeyValue(expansion.xProperty(), 0.93, Interpolator.EASE_OUT),
                new KeyValue(expansion.yProperty(), 0.93, Interpolator.EASE_OUT),
                new KeyValue(marks.opacityProperty(), 0.76)),
            new KeyFrame(Duration.millis(style.millis),
                new KeyValue(expansion.xProperty(), 1.12, Interpolator.EASE_OUT),
                new KeyValue(expansion.yProperty(), 1.12, Interpolator.EASE_OUT),
                new KeyValue(twist.angleProperty(), style.turn, Interpolator.EASE_OUT),
                new KeyValue(marks.translateXProperty(), style.driftX, Interpolator.EASE_OUT),
                new KeyValue(marks.translateYProperty(), style.driftY, Interpolator.EASE_OUT),
                new KeyValue(marks.opacityProperty(), 0, Interpolator.EASE_IN)));
        sequence.setOnFinished(event -> layer.getChildren().remove(marks));
        return sequence;
    }

    /** Trails of light streaming off the board. */
    private static Group hoverboard()
    {
        return new Group(
            curve(AQUA, 3.2, 78, -13, 17, 2, -25, 32, -99, 15),
            curve(LAVENDER, 3, 61, 2, 9, 18, -34, 42, -89, 31),
            curve(WARM_WHITE, 2, 69, -18, 51, -15, 26, -9, 2, 1),
            curve(AQUA, 1.7, -25, 7, -48, 10, -61, 10, -81, 6),
            ray(LAVENDER, 2.2, -66, -3, -77, -5, -88, -9),
            new Circle(-98, -8, 2.2, GOLD),
            new Circle(-104, 25, 2.6, AQUA),
            star(84, -11, 7, WARM_WHITE));
    }

    /** Arcs of sound and jagged bolts off the strings. */
    private static Group guitar()
    {
        return new Group(
            arc(PINK, 2, 10, 0, 47, 33, 0, 106, -27),
            arc(GOLD, 3.2, 14, -4, 64, 43, 3, 96, -27),
            ray(PINK, 4.3, 24, -6, 48, -29, 46, -13, 78, -35),
            ray(WARM_WHITE, 2.4, 36, -27, 48, -49, 51, -40, 64, -57),
            ray(GOLD, 2.3, 56, -2, 74, -6, 69, 4, 89, 1),
            star(64, -60, 8, WARM_WHITE),
            star(82, -38, 6, PINK));
    }

    /** Waves of sound that widen as they leave the bell. */
    private static Group sax()
    {
        return new Group(
            arc(ORANGE, 3.4, 17, -10, 13, 25, -26, 247, 38),
            arc(GOLD, 3, 37, -20, 19, 33, -32, 250, 38),
            arc(WARM_WHITE, 2.3, 59, -31, 25, 41, -18, 227, 38),
            curve(GOLD, 1.6, 12, -14, 35, -42, 62, -28, 79, -52),
            new Circle(70, -65, 3.1, ORANGE),
            new Circle(87, -40, 2.5, WARM_WHITE),
            star(84, -62, 7, GOLD));
    }

    /** A ring around the drum, with streaks flying up from it. */
    private static Group drums()
    {
        Ellipse impact = new Ellipse(0, 0, 53, 16);
        stroke(impact, ORANGE, 3);
        return new Group(impact,
            arc(WARM_WHITE, 2.6, 0, 0, 41, 12, 12, 146, 0),
            ray(GOLD, 3.8, -20, -15, -30, -41, -42, -47),
            ray(ORANGE, 2.8, -35, -11, -53, -22, -69, -25),
            ray(GOLD, 3.8, 19, -16, 37, -45),
            ray(ORANGE, 2.7, 37, -10, 58, -26, 72, -29),
            ray(WARM_WHITE, 2.6, 1, -16, 5, -47),
            star(-57, -41, 7, ORANGE),
            star(65, -43, 8, GOLD));
    }

    /** Rings and stars around the microphone. */
    private static Group singer()
    {
        return new Group(
            arc(LAVENDER, 2.9, 0, -10, 52, 22, 19, 231, -19),
            arc(AQUA, 1.8, -1, -10, 57, 28, -79, 113, -19),
            star(0, -10, 24, WARM_WHITE),
            star(40, -42, 14, PINK),
            star(-45, -19, 10, AQUA),
            star(53, 4, 8, LAVENDER),
            new Circle(-27, -39, 2.9, PINK),
            new Circle(29, -7, 2.1, AQUA));
    }

    /** A sound wave running along the keys, with bars rising from it. */
    private static Group keytar()
    {
        return new Group(
            ray(AQUA, 2.4, -13, 14, 3, 19, 14, 7, 23, 10, 36, -7, 55, -1, 66, -17, 90, -15),
            ray(MINT, 4.8, 2, -3, 2, -20),
            ray(LAVENDER, 4.8, 15, -8, 15, -35),
            ray(MINT, 4.8, 28, -14, 28, -42),
            ray(LAVENDER, 4.8, 41, -18, 41, -55),
            ray(MINT, 4.8, 54, -25, 54, -45),
            star(72, -43, 9, WARM_WHITE),
            new Circle(79, -28, 2.5, MINT));
    }

    private static CubicCurve curve(Color color, double width, double startX, double startY,
        double controlX1, double controlY1, double controlX2, double controlY2, double endX, double endY)
    {
        CubicCurve curve = new CubicCurve(startX, startY, controlX1, controlY1, controlX2, controlY2, endX, endY);
        stroke(curve, color, width);
        return curve;
    }

    private static Arc arc(Color color, double width, double x, double y, double radiusX, double radiusY,
        double start, double length, double angle)
    {
        Arc arc = new Arc(x, y, radiusX, radiusY, start, length);
        arc.setType(ArcType.OPEN);
        arc.getTransforms().add(new Rotate(angle, x, y));
        stroke(arc, color, width);
        return arc;
    }

    private static Polyline ray(Color color, double width, double... points)
    {
        Polyline ray = new Polyline(points);
        stroke(ray, color, width);
        return ray;
    }

    private static void stroke(Shape shape, Color color, double width)
    {
        shape.setFill(null);
        shape.setStroke(color);
        shape.setStrokeWidth(width);
        shape.setStrokeLineCap(StrokeLineCap.ROUND);
        shape.setStrokeLineJoin(StrokeLineJoin.ROUND);
    }

    private static Polygon star(double x, double y, double size, Color fill)
    {
        double notch = size * 0.20;
        double halfWidth = size * 0.70;
        Polygon star = new Polygon(x, y - size, x + notch, y - notch, x + halfWidth, y,
            x + notch, y + notch, x, y + size, x - notch, y + notch, x - halfWidth, y, x - notch, y - notch);
        star.setFill(fill);
        return star;
    }
}
