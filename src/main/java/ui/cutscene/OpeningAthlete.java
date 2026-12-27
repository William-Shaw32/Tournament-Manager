package ui.cutscene;

import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Paint;
import javafx.scene.paint.Stop;
import javafx.scene.shape.ArcType;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.shape.StrokeLineJoin;

/** A side-on athlete in retro space stagewear, drawn around their feet. */
final class OpeningAthlete
{
    private static final Color INK = Color.web("#08091d");
    private static final Color SEAL = Color.web("#18142e");
    private static final Color CHROME_SHADOW = Color.web("#514b81");
    private static final Color GLINT = Color.web("#f0ffff");
    private static final Color VISOR_MID = Color.web("#141131");
    private static final Color PADDLE_RIM = Color.web("#ffd0a3");
    private static final LinearGradient CHROME = metal(Color.web("#fff9e8"), Color.web("#9ba8dd"),
        Color.web("#494371"));
    private static final LinearGradient VISOR = new LinearGradient(0.18, 0, 0.75, 1, true, CycleMethod.NO_CYCLE,
        new Stop(0, Color.web("#7094b9")), new Stop(0.28, Color.web("#2a2e58")),
        new Stop(0.52, VISOR_MID), new Stop(0.83, Color.web("#0b081b")), new Stop(1, Color.web("#583e67")));
    private static final LinearGradient PADDLE = metal(Color.web("#ffaf75"), Color.web("#e84655"),
        Color.web("#801e46"));

    private final Color light;
    private final Color suit;
    private final Color dark;
    private final Color trim;
    private final Paint fabric;
    private final Paint farFabric;

    OpeningAthlete(boolean left)
    {
        light = Color.web(left ? "#b4ffed" : "#ffe0f3");
        suit = Color.web(left ? "#168e9d" : "#bf409d");
        dark = Color.web(left ? "#143957" : "#54234d");
        trim = Color.web(left ? "#ffdc70" : "#ffb578");
        fabric = metal(light.interpolate(suit, 0.64), suit, dark);
        farFabric = metal(suit, dark, SEAL);
    }

    /**
     * Draws the athlete standing at a point on the floor
     * @param facing 1 to face right and -1 to face left, with values between them part way through a turn
     * @param stridePhase Where the legs are in their stride, in radians
     * @param walk How much of the stride shows, from 0 standing still to 1 walking
     * @param salute How far the paddle is raised, from 0 to 1
     * @param bow How far the athlete is bowing, from 0 to 1
     */
    void draw(GraphicsContext art, double x, double floor, double facing, double stridePhase,
        double walk, double salute, double bow)
    {
        draw(art, x, floor, facing, stridePhase, walk, salute, bow, 0, 0);
    }

    /** The paddle-hand wave uses a 0–1 lift and a phase in radians. */
    void draw(GraphicsContext art, double x, double floor, double facing, double stridePhase,
        double walk, double salute, double bow, double wave, double wavePhase)
    {
        art.save();
        art.translate(x, floor);
        art.scale(facing, 1);
        art.setLineCap(StrokeLineCap.ROUND);
        art.setLineJoin(StrokeLineJoin.ROUND);

        double stride = Math.sin(stridePhase);
        double lift = Math.cos(stridePhase);
        double hip = -105 - 3 * walk * Math.abs(stride) + 8 * bow;
        drawLeg(art, -11, hip + 3, -14 + stride * walk * 30, Math.max(0, lift) * walk * 18, bow, false);
        drawLeg(art, 9, hip, 13 - stride * walk * 30, Math.max(0, -lift) * walk * 18, bow, true);

        art.translate(0, hip);
        art.rotate(5 * walk + 52 * bow - 3 * wave);
        drawFarArm(art, stride * walk, salute, bow);
        drawTorso(art);
        art.save();
        art.translate(0, -82);
        art.rotate(-7 * wave);
        art.translate(0, 82);
        drawHelmet(art);
        art.restore();
        drawPaddleArm(art, stride * walk, salute, bow, wave, wavePhase);
        art.restore();
    }

    /**
     * Draws one leg. The boot comes first so that the flared trouser leg falls over it, and the far leg is drawn
     * in darker cloth than the near one.
     */
    private void drawLeg(GraphicsContext art, double hipX, double hipY, double bootX, double lift,
        double bow, boolean near)
    {
        double kneeX = (hipX + bootX) * 0.5 + 9 + 18 * bow + lift * 0.6;
        double kneeY = (hipY - lift) * 0.53;
        art.save();
        art.translate(bootX, -lift);
        art.beginPath();
        art.moveTo(-15, -24);
        art.lineTo(14, -22);
        art.quadraticCurveTo(21, -16, 29, -16);
        art.quadraticCurveTo(37, -16, 37, -8);
        art.lineTo(35, -1);
        art.lineTo(-17, -1);
        art.quadraticCurveTo(-20, -10, -15, -24);
        art.closePath();
        fillOutline(art, near ? CHROME : CHROME_SHADOW, 3);
        art.setStroke(near ? trim : suit);
        art.setLineWidth(3);
        art.strokeLine(-14, -6, 33, -6);
        art.restore();

        // The flared trouser leg, narrow at the knee and wide at the hem.
        double hem = -15 - lift;
        art.beginPath();
        art.moveTo(hipX - 16, hipY - 3);
        art.quadraticCurveTo(kneeX - 14, kneeY - 13, kneeX - 12, kneeY + 5);
        art.quadraticCurveTo(kneeX - 12, kneeY + 20, bootX - 24, hem);
        art.quadraticCurveTo(bootX - 2, hem + 5, bootX + 22, hem - 1);
        art.quadraticCurveTo(kneeX + 13, kneeY + 17, kneeX + 12, kneeY);
        art.quadraticCurveTo(kneeX + 10, kneeY - 17, hipX + 16, hipY - 4);
        art.closePath();
        fillOutline(art, near ? fabric : farFabric, 3);

        // The stripe running down the leg.
        art.beginPath();
        art.moveTo(hipX - 8, hipY + 4);
        art.quadraticCurveTo(kneeX - 6, kneeY - 17, kneeX - 6, kneeY + 5);
        art.quadraticCurveTo(kneeX - 7, kneeY + 19, bootX - 17, hem - 1);
        art.setStroke(near ? trim : suit);
        art.setLineWidth(3);
        art.stroke();
        if(near) sparkle(art, bootX + 8, hem - 12, 7, trim);
    }

    /** Draws the arm on the far side, before the body so that the body covers its shoulder. */
    private void drawFarArm(GraphicsContext art, double stride, double salute, double bow)
    {
        double elbowX = -41 - 14 * stride + 12 * salute;
        double handX = -30 - 21 * stride + 8 * salute + 24 * bow;
        drawSleeve(art, -22, -62, elbowX, -34, handX, -12, farFabric, suit, 0);
        rounded(art, handX - 8, -19, 16, 15, 9, dark);
    }

    /** Draws the jacket with its collar, chest trim, stars, and belt. */
    private void drawTorso(GraphicsContext art)
    {
        art.beginPath();
        art.moveTo(-25, -70);
        art.quadraticCurveTo(-15, -80, 6, -76);
        art.quadraticCurveTo(27, -77, 32, -61);
        art.bezierCurveTo(28, -43, 21, -31, 23, -7);
        art.quadraticCurveTo(2, 4, -26, -5);
        art.bezierCurveTo(-22, -25, -30, -47, -25, -70);
        art.closePath();
        fillOutline(art, fabric, 3.5);

        // The dark inset and oversized pointed collar are fabric, with no exposed face or skin.
        art.beginPath();
        art.moveTo(-10, -75);
        art.lineTo(22, -75);
        art.lineTo(15, -49);
        art.closePath();
        fillOutline(art, SEAL, 2);
        polygon(art, light, -22, -77, -9, -79, 11, -59, -13, -51);
        polygon(art, light, 19, -78, 33, -71, 30, -49, 17, -58);

        art.beginPath();
        art.moveTo(-24, -31);
        art.quadraticCurveTo(-10, -25, 22, -31);
        art.setStroke(trim);
        art.setLineWidth(4);
        art.stroke();
        sparkle(art, -10, -43, 8, trim);
        sparkle(art, 4, -32, 4, light);
        rounded(art, -25, -15, 49, 12, 5, dark);
        rounded(art, 3, -18, 17, 17, 5, trim);
        art.setFill(trim);
        art.fillRoundRect(-19, -10, 17, 2, 2, 2);
    }

    /** Draws the neck ring, the shell, and the dark visor with its reflections. */
    private void drawHelmet(GraphicsContext art)
    {
        rounded(art, -24, -84, 51, 19, 9, SEAL);
        rounded(art, -25, -86, 53, 12, 8, CHROME);

        art.beginPath();
        art.moveTo(-38, -96);
        art.bezierCurveTo(-47, -105, -46, -128, -27, -138);
        art.bezierCurveTo(-14, -147, 16, -146, 30, -134);
        art.bezierCurveTo(43, -126, 52, -104, 40, -93);
        art.quadraticCurveTo(22, -77, -13, -81);
        art.quadraticCurveTo(-32, -85, -38, -96);
        art.closePath();
        fillOutline(art, fabric, 3.5);

        art.beginPath();
        art.moveTo(-22, -130);
        art.bezierCurveTo(4, -145, 32, -135, 42, -115);
        art.bezierCurveTo(50, -100, 40, -92, 25, -90);
        art.quadraticCurveTo(3, -85, -17, -97);
        art.quadraticCurveTo(-36, -110, -22, -130);
        art.closePath();
        fillOutline(art, VISOR, 3);
        art.setStroke(trim);
        art.setLineWidth(2);
        art.strokeArc(-13, -135, 56, 43, 37, 118, ArcType.OPEN);
        art.setStroke(GLINT);
        art.setLineWidth(2.5);
        art.strokeArc(-7, -131, 43, 29, 49, 57, ArcType.OPEN);
        art.setStroke(light);
        art.setLineWidth(1.8);
        art.strokeArc(-14, -126, 57, 37, 265, 42, ArcType.OPEN);

        sparkle(art, -10, -122, 7, GLINT);
        art.setStroke(trim);
        art.setLineWidth(2);
        art.strokeLine(-36, -102, -31, -93);
        art.strokeLine(-20, -84, 19, -82);
    }

    /**
     * Draws the near arm and its paddle. The walk, salute, and bow set the arm's pose, and a wave then carries it
     * from there up to a raised position.
     */
    private void drawPaddleArm(GraphicsContext art, double stride, double salute, double bow, double wave, double phase)
    {
        double shoulderX = 5;
        double shoulderY = -60;
        double elbowX = 10 + 18 * stride + 35 * salute + 8 * bow;
        double elbowY = -34 - 19 * salute + 8 * bow;
        double handX = 31 + 27 * stride + 47 * salute + 6 * bow;
        double handY = -13 - 41 * salute + 5 * bow;
        double paddleAngle = 60 - 66 * salute + 5 * bow - 12 * stride;
        if(wave > 0)
        {
            // Turning each part of the arm around its joint keeps its length as it swings up.
            double upperLength = Math.hypot(elbowX - shoulderX, elbowY - shoulderY);
            double forearmLength = Math.hypot(handX - elbowX, handY - elbowY);
            double upperAngle = Math.atan2(elbowY - shoulderY, elbowX - shoulderX);
            double forearmAngle = Math.atan2(handY - elbowY, handX - elbowX);
            double rock = Math.sin(phase) * wave;

            // Raise the elbow from the front shoulder, then rock the forearm and wrist.
            upperAngle = mix(upperAngle, Math.toRadians(23), wave);
            forearmAngle = mix(forearmAngle, Math.toRadians(-55 + 8 * rock), wave);
            elbowX = shoulderX + upperLength * Math.cos(upperAngle);
            elbowY = shoulderY + upperLength * Math.sin(upperAngle);
            handX = elbowX + forearmLength * Math.cos(forearmAngle);
            handY = elbowY + forearmLength * Math.sin(forearmAngle);
            paddleAngle = mix(paddleAngle, -58 + 15 * rock, wave);
        }
        drawSleeve(art, shoulderX, shoulderY, elbowX, elbowY, handX, handY, fabric, trim, wave);

        art.save();
        // The paddle is drawn pointing right from the hand, then turned to its angle.
        art.translate(handX, handY);
        art.rotate(paddleAngle);
        rounded(art, -6, -4, 27, 8, 4, CHROME);
        art.beginPath();
        art.moveTo(13, -5);
        art.quadraticCurveTo(16, -7, 21, -13);
        art.bezierCurveTo(32, -23, 48, -15, 48, 0);
        art.bezierCurveTo(48, 15, 32, 23, 21, 13);
        art.quadraticCurveTo(16, 7, 13, 5);
        art.closePath();
        fillOutline(art, PADDLE, 2.6);
        art.setStroke(PADDLE_RIM);
        art.setLineWidth(1.7);
        art.strokeArc(20, -15, 26, 30, 49, 121, ArcType.OPEN);
        rounded(art, -8, -7, 16, 14, 8, SEAL);
        art.setStroke(suit);
        art.setLineWidth(1.2);
        art.strokeLine(-1, -6, -1, 4);
        art.strokeLine(3, -5, 3, 3);
        art.restore();
    }

    /**
     * Draws a sleeve as one thick outlined stroke from shoulder to hand, with a cuff at the wrist
     * @param elbowDefinition 0 for a soft curve past the elbow, up to 1 for a bend right at it
     */
    private static void drawSleeve(GraphicsContext art, double shoulderX, double shoulderY, double elbowX,
        double elbowY, double handX, double handY, Paint cloth, Color cuff, double elbowDefinition)
    {
        art.beginPath();
        art.moveTo(shoulderX, shoulderY);
        if(elbowDefinition > 0)
        {
            double upperX = (shoulderX + elbowX) / 2;
            double upperY = (shoulderY + elbowY) / 2;
            double forearmX = (elbowX + handX) / 2;
            double forearmY = (elbowY + handY) / 2;
            art.quadraticCurveTo(upperX, upperY, mix((upperX + forearmX) / 2, elbowX, elbowDefinition),
                mix((upperY + forearmY) / 2, elbowY, elbowDefinition));
            art.quadraticCurveTo(forearmX, forearmY, handX, handY);
        }
        else art.quadraticCurveTo(elbowX, elbowY, handX, handY);
        art.setStroke(INK);
        art.setLineWidth(23);
        art.stroke();
        art.setStroke(cloth);
        art.setLineWidth(18);
        art.stroke();

        double length = Math.hypot(handX - elbowX, handY - elbowY);
        double dx = (handX - elbowX) / Math.max(1, length);
        double dy = (handY - elbowY) / Math.max(1, length);
        art.save();
        art.translate(handX - dx * 8, handY - dy * 8);
        art.rotate(Math.toDegrees(Math.atan2(dy, dx)));
        rounded(art, -4, -10, 9, 20, 4, cuff);
        art.restore();
    }

    private static double mix(double from, double to, double amount)
    {
        return from + (to - from) * amount;
    }

    private static void rounded(GraphicsContext art, double x, double y, double width, double height,
        double radius, Paint paint)
    {
        art.setFill(paint);
        art.fillRoundRect(x, y, width, height, radius, radius);
        art.setStroke(INK);
        art.setLineWidth(2.5);
        art.strokeRoundRect(x, y, width, height, radius, radius);
    }

    private static void polygon(GraphicsContext art, Paint paint, double... points)
    {
        art.beginPath();
        art.moveTo(points[0], points[1]);
        for(int index = 2; index < points.length; index += 2)
            art.lineTo(points[index], points[index + 1]);
        art.closePath();
        fillOutline(art, paint, 1.8);
    }

    /** Draws a four-pointed star with sides that curve inward. */
    private static void sparkle(GraphicsContext art, double x, double y, double size, Color colour)
    {
        art.beginPath();
        art.moveTo(x, y - size);
        art.quadraticCurveTo(x + 1, y - 1, x + size, y);
        art.quadraticCurveTo(x + 1, y + 1, x, y + size);
        art.quadraticCurveTo(x - 1, y + 1, x - size, y);
        art.quadraticCurveTo(x - 1, y - 1, x, y - size);
        art.closePath();
        art.setFill(colour);
        art.fill();
    }

    /** Fills the shape just traced and inks its edge. */
    private static void fillOutline(GraphicsContext art, Paint paint, double width)
    {
        art.setFill(paint);
        art.fill();
        art.setStroke(INK);
        art.setLineWidth(width);
        art.stroke();
    }

    private static LinearGradient metal(Color highlight, Color tone, Color shadow)
    {
        return new LinearGradient(0.08, 0, 0.75, 1, true, CycleMethod.NO_CYCLE, new Stop(0, highlight),
            new Stop(0.44, tone), new Stop(1, shadow));
    }
}
