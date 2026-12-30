package ui.scoreboard;

import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.Stop;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.shape.StrokeLineJoin;

/** Jointed disco sleeves and white gloves, mirrored about each performer's centre. */
final class SixSevenArms
{
    private static final Color INK = Color.web("#170929");
    private static final LinearGradient SATIN = new LinearGradient(0, 0, 0, 1, true, CycleMethod.NO_CYCLE,
        new Stop(0, Color.WHITE), new Stop(.5, Color.web("#f7f4ff")), new Stop(1, Color.web("#aca1d5")));

    private SixSevenArms() {}

    /** The upper arm passes behind the shoulder pad while the glove passes in front of the prop. */
    static void draw(GraphicsContext arm, GraphicsContext glove, Color colour, int side,
        double x, double y, boolean open)
    {
        double shoulder = 256 + side * 53;
        double elbow = 256 + side * (open ? 103 : 95);
        double bend = Math.min(253, 205 + (y - 130) * .4);
        double wrist = x - (open ? 19 * side : 0);
        arm.setLineCap(StrokeLineCap.ROUND);
        arm.setLineJoin(StrokeLineJoin.ROUND);
        double[] xs = {shoulder, elbow, wrist};
        double[] ys = {177, bend, y + 10};
        arm.setStroke(INK);
        arm.setLineWidth(46);
        arm.strokePolyline(xs, ys, 3);
        arm.setStroke(colour.deriveColor(0, 1, .54, 1));
        arm.setLineWidth(37);
        arm.strokePolyline(xs, ys, 3);
        arm.setStroke(colour);
        arm.setLineWidth(29);
        arm.strokePolyline(xs, ys, 3);
        arm.setStroke(colour.interpolate(Color.WHITE, .46));
        arm.setLineWidth(7);
        arm.strokeLine(elbow, bend - 6, wrist, y + 4);

        glove.save();
        glove.translate(x, y);
        glove.scale(side, 1);
        glove.setStroke(INK);
        glove.setLineWidth(4);
        glove.setFill(Color.GOLD);
        glove.fillOval(-36, -5, 43, 32);
        glove.strokeOval(-36, -5, 43, 32);
        glove.setFill(SATIN);
        if(open)
        {
            glove.beginPath();
            glove.moveTo(-23, 4);
            glove.bezierCurveTo(-21, -8, -32, -23, -21, -24);
            glove.bezierCurveTo(-13, -25, -11, -12, -2, -11);
            glove.bezierCurveTo(20, -13, 35, -38, 40, -23);
            glove.bezierCurveTo(54, -27, 48, -14, 46, -12);
            glove.bezierCurveTo(58, -9, 41, 8, 23, 14);
            glove.quadraticCurveTo(-12, 26, -23, 4);
            glove.closePath();
            glove.fill();
            glove.stroke();
            glove.setLineWidth(2.5);
            glove.strokeLine(40, -23, 19, -8);
            glove.strokeLine(46, -12, 24, 1);
        }
        else
        {
            glove.fillRoundRect(-22, -23, 48, 45, 24, 24);
            glove.strokeRoundRect(-22, -23, 48, 45, 24, 24);
            for(int finger = -11; finger <= 11; finger += 11)
                glove.strokeLine(8, finger, 24, finger);
        }
        glove.restore();
    }
}
