package ui.scoreboard;

import javafx.geometry.Rectangle2D;
import javafx.scene.Group;
import javafx.scene.canvas.Canvas;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.paint.Color;
import javafx.scene.transform.Scale;
import ui.style.MusicianSprite;

/** One dancer, with separate sleeves, gloves and flying props in 512-pixel sprite coordinates. */
final class SixSevenPerformer
{
    /** Centre on screen, entrance delay, sleeve colour, and the instrument's resting position and scale. */
    private record Part(double x, double y, double delay, String colour, double px, double py, double size,
        double leftX, double leftY, double rightX, double rightY) {}

    private final Part part;
    private final Group actor = new Group();
    private final Scale scale = new Scale(1, 1, 0, 0);
    private final Canvas sleeves = new Canvas(512, 512);
    private final Canvas gloves = new Canvas(512, 512);
    private final Group instruments = new Group();
    private final Color colour;
    private final boolean drums;
    private final boolean singer;

    /** Spreads the musicians around the scores, with the drummer low enough to see over the kit. */
    SixSevenPerformer(Group layer, MusicianSprite musician, Image bodies, Image props)
    {
        part = switch(musician)
        {
            case BASS -> new Part(.14, .28, .08, "#bf10e6", 277, 207, .69, 193, 276, 344, 149);
            case GUITAR -> new Part(.32, .74, .22, "#087aff", 263, 231, .72, 181, 292, 333, 168);
            case SAX -> new Part(.85, .32, .16, "#00ccb2", 303, 219, .54, 287, 237, 311, 183);
            case DRUMS -> new Part(.84, .79, .03, "#ff7515", 256, 127, .41, 120, 168, 392, 168);
            case SINGER -> new Part(.60, .21, .26, "#fa087e", 328, 281, .88, 111, 220, 328, 194);
            case KEYTAR -> new Part(.12, .72, .13, "#e5deff", 267, 246, .73, 168, 270, 355, 216);
        };
        colour = Color.web(part.colour);
        drums = musician == MusicianSprite.DRUMS;
        singer = musician == MusicianSprite.SINGER;
        Rectangle2D tile = musician.viewport();
        ImageView body = new ImageView(bodies);
        body.setViewport(tile);
        for(int i = 0; i < (drums ? 2 : 1); i++)
        {
            ImageView prop = new ImageView(props);
            prop.setViewport(drums ? new Rectangle2D(tile.getMinX() + 256 * i, tile.getMinY(), 256, 512) : tile);
            prop.setFitWidth((drums ? 256 : 512) * part.size);
            prop.setFitHeight(512 * part.size);
            instruments.getChildren().add(prop);
        }
        actor.getTransforms().add(scale);
        actor.getChildren().addAll(sleeves, body, instruments, gloves);
        layer.getChildren().add(actor);
    }

    /**
     * Slides from the nearest side, dips, tosses, then alternates the palms until sliding away
     * @param stay How much of the show remains, from 1 down to 0 as it is cut short
     */
    void frame(double seconds, double stay, double width, double height)
    {
        double t = seconds - part.delay;
        double size = 272 * Math.min(width / 1280, height / 720);
        double zoom = size / 512;
        double side = part.x < .5 ? -1 : 1;
        double slide = stay * (smooth(t / .57) - smooth((t - 6.72) / .58));
        double x = side < 0 ? -size : width;
        actor.setLayoutX(x + (width * part.x - size / 2 - x) * slide);
        actor.setLayoutY(height * part.y - size / 2);
        scale.setX(zoom);
        scale.setY(zoom);

        // Give the toss a beat of its own before the palms start alternating.
        double dip = smooth((t - .64) / .34) - smooth((t - .98) / .26);
        double lift = smooth((t - .98) / .36);
        double release = t - 1.19;
        double dance = smooth((t - 1.85) / .36);
        double beat = Math.sin((t - 2.1) * 7.8 + part.delay * 4);
        double bounce = drums ? 0 : 14 * dip + 9 * beat * beat * dance;
        scale.setY(zoom * (1 - bounce / 512));
        actor.setTranslateY(bounce * zoom);
        double flight = Math.max(0, release / 1.35);
        instruments.setVisible(flight < 1);
        for(int i = 0; i < instruments.getChildren().size(); i++)
        {
            ImageView prop = (ImageView)instruments.getChildren().get(i);
            double spin = drums ? (i == 0 ? -1 : 1) : side;
            double centre = drums ? 256 + spin * 165 : part.px;
            prop.setX(centre - prop.getFitWidth() / 2 + spin * flight * 183);
            prop.setY(part.py - prop.getFitHeight() / 2 + 21 * dip - 92 * lift - 1390 * flight);
            prop.setRotate(spin * (drums ? 16 : 0) + spin * flight * 530);
        }

        sleeves.getGraphicsContext2D().clearRect(0, 0, 512, 512);
        gloves.getGraphicsContext2D().clearRect(0, 0, 512, 512);
        for(int hand = -1; hand <= 1; hand += 2)
        {
            double startX = hand < 0 ? part.leftX : part.rightX;
            double startY = hand < 0 ? part.leftY : part.rightY;
            double palmX = startX + (256 + hand * 154 - startX) * smooth(release / .28);
            double palmY = startY + dip * 21 + (68 - startY) * lift
                + dance * ((drums ? 145 : 176) + hand * beat * (drums ? 58 : 76) - 68);
            SixSevenArms.draw(sleeves.getGraphicsContext2D(), gloves.getGraphicsContext2D(),
                colour, hand, palmX, palmY, lift > .63 || (singer && hand < 0));
        }
    }

    /** Eases into and out of one movement. */
    private static double smooth(double value)
    {
        double u = Math.clamp(value, 0, 1);
        return u * u * (3 - 2 * u);
    }
}
