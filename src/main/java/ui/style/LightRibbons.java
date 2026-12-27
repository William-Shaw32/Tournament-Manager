package ui.style;

import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Stop;
import javafx.scene.shape.StrokeLineCap;

/** Draws the twin ribbons of light that lead player colours on and off the main screen. */
public final class LightRibbons
{
    private LightRibbons() {}

    /**
     * Draws the ribbons trailing behind a moving point of light
     * @param head The horizontal position of the point of light
     * @param revealed How far the sweep has travelled, from 0 to 1
     * @param scale The ribbon size relative to a player table row
     */
    public static void draw(GraphicsContext art, double width, double height, double head, double revealed,
        Color glow, Color highlight, double scale)
    {
        double tail = Math.min(116 * scale, width * 0.46);
        double strength = Math.sin(Math.PI * revealed);
        art.setLineCap(StrokeLineCap.ROUND);
        for(int ribbon = 0; ribbon < 2; ribbon++)
        {
            art.beginPath();
            art.moveTo(head, height * 0.5);
            for(int point = 1; point <= 22; point++)
            {
                double distance = point / 22.0;
                double angle = (distance * 1.20 - revealed * 0.82) * Math.TAU + ribbon * Math.PI;
                double x = head - tail * distance + 14 * scale * distance * Math.cos(angle);
                double y = height * (0.5 + 0.31 * distance * Math.sin(angle));
                art.lineTo(x, y);
            }
            double alpha = strength * (ribbon == 0 ? 1 : 0.55);
            art.setStroke(new LinearGradient(head - tail, 0, head, 0, false, CycleMethod.NO_CYCLE,
                new Stop(0, Color.TRANSPARENT), new Stop(0.60, glow), new Stop(1, highlight)));
            art.setGlobalAlpha(alpha * 0.20);
            art.setLineWidth(12 * scale);
            art.stroke();
            art.setGlobalAlpha(alpha * 0.84);
            art.setLineWidth((ribbon == 0 ? 2.5 : 1.5) * scale);
            art.stroke();
        }
        double radius = 2.3 * scale;
        art.setGlobalAlpha(strength);
        art.setFill(highlight);
        art.fillOval(head - radius, height * 0.5 - radius, radius * 2, radius * 2);
    }
}
