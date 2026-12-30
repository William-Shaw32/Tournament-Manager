package ui.scoreboard;

import javafx.scene.Group;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.RadialGradient;
import javafx.scene.paint.Stop;
import javafx.scene.shape.ArcType;
import javafx.scene.shape.Line;
import javafx.scene.shape.Polygon;
import javafx.scene.transform.Rotate;
import javafx.scene.transform.Scale;

/** A spinning mirror ball and its moving lights, behind the six musicians. */
final class DiscoBall extends Group
{
    private static final Color[] LIGHTS = {
        Color.CYAN, Color.web("#ff389c"), Color.web("#ffce39"),
        Color.web("#ab65ff"), Color.web("#42ffae"), Color.web("#4daaff")
    };
    private final Group rays = new Group();
    private final Rotate sweep = new Rotate();
    private final Scale reach = new Scale();
    private final Canvas globe = new Canvas(400, 400);
    private final Line cord = new Line();

    /** Pairs each broad wash of colour with a thin, brighter shaft. */
    DiscoBall()
    {
        setId("discoBall");
        for(int i = 0; i < 18; i++)
        {
            Color colour = LIGHTS[i % LIGHTS.length];
            rays.getChildren().addAll(beam(i * 20, .10, colour, .35),
                beam(i * 20 + 3, .012, colour, .60));
        }
        rays.getTransforms().addAll(sweep, reach);
        globe.setLayoutX(-200);
        globe.setLayoutY(-200);
        cord.setStroke(Color.LIGHTCYAN);
        getChildren().addAll(rays, cord, globe);
    }

    /** The beam fades towards its far end, beyond the edge of the window. */
    private static Polygon beam(double angle, double spread, Color colour, double intensity)
    {
        Polygon beam = new Polygon(0, 0, 1000, -1000 * spread, 1000, 1000 * spread);
        beam.getTransforms().add(new Rotate(angle));
        beam.setFill(new LinearGradient(0, 0, 1, 0, true, CycleMethod.NO_CYCLE,
            new Stop(0, colour.deriveColor(0, 1, 1, intensity)),
            new Stop(1, colour.deriveColor(0, 1, 1, .04))));
        return beam;
    }

    /**
     * Shares the band's clock so the ball leaves with the last dancer
     * @param stay How much of the show remains, from 1 down to 0 as it is cut short
     */
    void frame(double seconds, double stay, double width, double height)
    {
        double slide = stay * Math.clamp(Math.min(seconds / .85, (SixSevenOverlay.SECONDS - seconds) / .72), 0, 1);
        double size = Math.min(width / 1280, height / 720);
        setLayoutX(width * .455);
        setLayoutY(-105 * size + (height * .17 + 105 * size) * slide * slide * (3 - 2 * slide));
        cord.setStartY(-height);
        cord.setEndY(-62 * size);
        cord.setStrokeWidth(2.5 * size);
        globe.setScaleX(size / 2);
        globe.setScaleY(size / 2);
        double length = Math.hypot(width, height) / 1000;
        reach.setX(length);
        reach.setY(length);
        sweep.setAngle(seconds * 23);
        rays.setOpacity(slide * (.88 + .12 * Math.cos(seconds * 7.8)));
        draw(globe.getGraphicsContext2D(), seconds);
    }

    /** Draws the globe at double resolution, with a tilted neon orbit and bright reflections. */
    private static void draw(GraphicsContext g, double seconds)
    {
        g.clearRect(0, 0, 400, 400);
        g.save();
        g.translate(200, 200);
        g.setFill(Color.GOLD);
        g.fillRoundRect(-21, -132, 42, 24, 10, 10);
        g.rotate(-14);
        g.setFill(new RadialGradient(0, 0, .5, .5, .5, true, CycleMethod.NO_CYCLE,
            new Stop(0, Color.WHITE), new Stop(.55, Color.DEEPSKYBLUE),
            new Stop(1, Color.TRANSPARENT)));
        g.fillOval(-190, -190, 380, 380);
        g.setStroke(Color.HOTPINK);
        g.setLineWidth(9);
        g.strokeOval(-177, -38, 354, 76);
        g.setFill(Color.web("#180937"));
        g.fillOval(-122, -122, 244, 244);
        mirrors(g, seconds);
        g.setStroke(Color.LIGHTCYAN);
        g.setLineWidth(4);
        g.strokeOval(-121, -121, 242, 242);
        g.setStroke(Color.DEEPPINK);
        g.setLineWidth(12);
        g.strokeArc(-177, -38, 354, 76, 180, 180, ArcType.OPEN);
        g.setStroke(Color.LIGHTYELLOW);
        g.setLineWidth(5);
        g.strokeArc(-177, -38, 354, 76, 180, 180, ArcType.OPEN);
        g.setFill(Color.WHITE);
        for(int i = 0; i < 3; i++)
        {
            double x = i == 0 ? -52 : i == 1 ? 97 : -112;
            double y = i == 0 ? -68 : i == 1 ? -23 : 27;
            double r = 25 + 10 * Math.sin(seconds * 5 + i * 2);
            g.fillPolygon(new double[]{x, x+5, x+r, x+5, x, x-5, x-r, x-5},
                new double[]{y-r, y-5, y, y+5, y+r, y+5, y, y-5}, 8);
        }
        g.restore();
    }

    /** Projects rows of coloured mirror tiles onto the visible half of a rotating sphere. */
    private static void mirrors(GraphicsContext g, double seconds)
    {
        double step = Math.PI / 14;
        double offset = seconds * .83 % step;
        for(int row = -7; row < 7; row++)
        {
            double top = row * step + .012;
            double bottom = (row + 1) * step - .012;
            double a = 120 * Math.cos(top);
            double b = 120 * Math.cos(bottom);
            double y = 120 * Math.sin(top);
            double z = 120 * Math.sin(bottom);
            for(int col = -8; col < 7; col++)
            {
                double angle = col * step + offset;
                double left = Math.sin(Math.max(-Math.PI / 2, angle + .012));
                double right = Math.sin(Math.min(Math.PI / 2, angle + step - .012));
                if(left >= right) continue;
                double shine = Math.pow(Math.cos(angle * 3 + row * .35), 8);
                double hue = 220 + 105 * Math.sin(angle * 2 + row * .44);
                g.setFill(Color.hsb(hue, .83 - .76 * shine, .7 + .3 * shine));
                g.fillPolygon(new double[]{a * left, a * right, b * right, b * left},
                    new double[]{y, y, z, z}, 4);
            }
        }
    }
}
