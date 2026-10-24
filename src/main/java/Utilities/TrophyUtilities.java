package utilities;

import javafx.scene.control.Label;
import javafx.scene.effect.DropShadow;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.SVGPath;
import javafx.scene.shape.StrokeLineJoin;

/**
 * This class draws playful vector trophies for the player table's podium rows
 * The trophies are display-only and do not replace the player's original colour
 * @author William Shaw
 */
public class TrophyUtilities
{
    /**
     * This function creates a slightly crooked trophy sticker with a small staple at the top
     * @param placement The awarded place, from 1 to 3
     * @return A gold, silver, or bronze trophy with the ordinal printed on its cup
     */
    public static Pane createTrophy(int placement)
    {
        Pane trophy = new Pane();
        trophy.getStyleClass().add("placement-trophy");
        trophy.setUserData(placement);
        trophy.setMinSize(48, 58);
        trophy.setPrefSize(48, 58);
        trophy.setMaxSize(48, 58);
        trophy.setMouseTransparent(true);
        trophy.setRotate(placement == 2 ? 5 : -5);
        trophy.setEffect(new DropShadow(3, 1, 2, Color.color(0, 0, 0, 0.35)));

        Color colour = Color.web(placement == 1 ? "#f3c34f" : placement == 2 ? "#c5d6e4" : "#e1a16c");
        Color outline = Color.web(placement == 1 ? "#906326" : placement == 2 ? "#627c92" : "#955e3c");
        addOutlinedPath(trophy, "M12 12H5V19Q5 28 16 29L17 25Q9 25 9 19V16H12Z", colour, outline);
        addOutlinedPath(trophy, "M36 12H43V19Q43 28 32 29L31 25Q39 25 39 19V16H36Z", colour, outline);
        addOutlinedPath(trophy, "M21 33H27V43H32V48H16V43H21Z", colour, outline);
        addOutlinedPath(trophy, "M13 46H35L37 52H11Z", colour.darker(), outline);
        addOutlinedPath(trophy, "M9 8H39L36 26Q34 35 24 36Q14 35 12 26Z", colour, outline);

        // A broad little shine keeps the cup cartoon-like rather than realistically metallic
        SVGPath shine = new SVGPath();
        shine.setContent("M13 11H35L34 15H14Z");
        shine.setFill(Color.color(1, 1, 1, 0.35));
        trophy.getChildren().add(shine);

        String ordinal = placement == 1 ? "1st" : placement == 2 ? "2nd" : "3rd";
        Label rank = new Label(ordinal);
        rank.getStyleClass().add("trophy-ordinal");
        rank.resizeRelocate(10, 15, 28, 17);
        rank.setManaged(false);
        trophy.getChildren().add(rank);
        trophy.setAccessibleText(ordinal + " place trophy");

        // A tiny crooked staple makes the trophy feel tacked onto the row
        Rectangle staple = new Rectangle(18, 3, 12, 4);
        staple.setArcWidth(3);
        staple.setArcHeight(3);
        staple.setFill(Color.web("#edf2f5"));
        staple.setStroke(Color.web("#647888"));
        staple.setStrokeWidth(1);
        staple.setRotate(-8);
        trophy.getChildren().add(staple);
        return trophy;
    }

    /**
     * This function gives a vector piece a soft white sticker edge and a simple coloured outline
     * @param trophy The trophy receiving this piece
     * @param content The vector path for the piece
     * @param colour The cup's medal colour
     * @param outline The darker cartoon outline
     */
    private static void addOutlinedPath(Pane trophy, String content, Color colour, Color outline)
    {
        SVGPath backing = new SVGPath();
        backing.setContent(content);
        backing.setFill(Color.web("#fff9e9"));
        backing.setStroke(Color.web("#fff9e9"));
        backing.setStrokeWidth(5);
        backing.setStrokeLineJoin(StrokeLineJoin.ROUND);
        SVGPath front = new SVGPath();
        front.setContent(content);
        front.setFill(colour);
        front.setStroke(outline);
        front.setStrokeWidth(1.4);
        front.setStrokeLineJoin(StrokeLineJoin.ROUND);
        trophy.getChildren().addAll(backing, front);
    }
}
