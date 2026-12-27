package ui.standings;

import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import model.Player;
import ui.standings.StandingAward.Placed;

/**
 * A row whose own light unloads as a medal's light carries in its trophy. Its layers are the surface,
 * both lights, table text, trophy, name, and the leading ribbons.
 */
final class AwardRow extends StandingRow
{
    private static final double UNLOAD_MILLIS = 200;
    private static final double BETWEEN_MILLIS = 30;
    private static final double LOAD_MILLIS = 320;
    static final double DURATION_MILLIS = UNLOAD_MILLIS + BETWEEN_MILLIS + LOAD_MILLIS;
    private static final Color TABLE_SURFACE = Color.web("#101a2d");
    private static final Color[] MEDAL_LIGHT = {null, Color.web("#ffe173"), Color.web("#bceeff"), Color.web("#ffb785")};

    private final ImageView oldLight;
    private final ImageView newLight;
    private final ImageView trophy;
    private final ImageView name;
    private final ImageView fullName;
    private final Rectangle fullNameClip = new Rectangle();
    private final Rectangle oldMask = new Rectangle();
    private final Rectangle newMask = new Rectangle();
    private final Placed trophyPlace;
    private final Placed namePlace;
    private final Placed restingPlace;
    private final double cellRight;
    private final Color oldGlow;
    private final Color newGlow;

    AwardRow(Player player, Image oldImage, Image newImage, Placed foreground, Placed trophyPlace,
        Placed namePlace, Placed restingPlace, double cellRight)
    {
        super(player, foreground.bounds().getWidth(), foreground.bounds().getHeight());
        this.trophyPlace = trophyPlace;
        this.namePlace = namePlace;
        this.restingPlace = restingPlace;
        this.cellRight = cellRight;
        oldGlow = glowOf(player);
        newGlow = MEDAL_LIGHT[player.getPlacement()];
        Rectangle surface = new Rectangle(width, height, TABLE_SURFACE);
        oldLight = view(oldImage, width, height);
        newLight = view(newImage, width, height);
        ImageView text = view(foreground.image(), width, height);
        trophy = view(trophyPlace.image(), trophyPlace.bounds().getWidth(), trophyPlace.bounds().getHeight());
        name = view(namePlace.image(), namePlace.bounds().getWidth(), namePlace.bounds().getHeight());
        trophy.setLayoutY(trophyPlace.bounds().getMinY());
        name.setLayoutX(namePlace.bounds().getMinX());
        name.setLayoutY(namePlace.bounds().getMinY());
        fullName = view(restingPlace.image(), restingPlace.bounds().getWidth(), restingPlace.bounds().getHeight());
        fullName.setLayoutY(restingPlace.bounds().getMinY());
        fullNameClip.setHeight(restingPlace.bounds().getHeight());
        fullName.setClip(fullNameClip);
        oldMask.setWidth(width);
        oldMask.setHeight(height);
        newMask.setWidth(width);
        newMask.setHeight(height);
        layer.getChildren().addAll(surface, oldLight, newLight, text, trophy, fullName, name, ribbons);
    }

    @Override double durationMillis() { return DURATION_MILLIS; }

    @Override protected void draw(double time)
    {
        double unload = Math.clamp(time / UNLOAD_MILLIS, 0, 1);
        double load = Math.clamp((time - UNLOAD_MILLIS - BETWEEN_MILLIS) / LOAD_MILLIS, 0, 1);
        double revealed = ease(load);
        double head = headAt(revealed);

        oldLight.setVisible(unload < 1);
        if(unload < 1)
        {
            double retreat = 1 - ease(unload);
            double oldHead = headAt(retreat);
            showBefore(oldLight, oldMask, oldHead + 18);
            if(unload > 0) ribbon(oldHead, retreat, oldGlow);
        }
        newLight.setVisible(load > 0);
        if(load > 0)
        {
            showBefore(newLight, newMask, head + 18);
            if(load < 1) ribbon(head, revealed, newGlow);
        }
        placeTrophyAndName(load, head);
    }

    /** The trophy rides in on the light, then shoves the name over when it reaches it. */
    private void placeTrophyAndName(double load, double head)
    {
        double trophyWidth = trophyPlace.bounds().getWidth();
        double finalTrophy = trophyPlace.bounds().getMinX();
        double finalName = namePlace.bounds().getMinX();
        double restingName = restingPlace.bounds().getMinX();
        double gap = finalName - (finalTrophy + trophyWidth);
        double travel = 1 - Math.pow(1 - Math.min(1, load / 0.84), 3);
        double x = -trophyWidth - 8 + (finalTrophy + trophyWidth + 8) * travel;
        x = Math.min(x, head - trophyWidth + 6);
        trophy.setVisible(load > 0);
        trophy.setLayoutX(x);
        double nameX = Math.min(Math.max(finalName, restingName), Math.max(restingName, x + trophyWidth + gap));
        fullName.setLayoutX(nameX);
        fullNameClip.setWidth(Math.max(0, cellRight - nameX));
        // A long name settles into its shortened form as it reaches its final spot.
        double settle = ease(Math.clamp((load - 0.8) / 0.2, 0, 1));
        fullName.setOpacity(1 - settle);
        name.setOpacity(settle);
        double landing = Math.clamp((load - 0.66) / 0.34, 0, 1);
        double pop = 1 + 0.14 * Math.sin(Math.PI * landing);
        trophy.setScaleX(pop);
        trophy.setScaleY(pop);
    }
}
