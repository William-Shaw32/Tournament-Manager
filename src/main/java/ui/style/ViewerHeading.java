package ui.style;

import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;

/** The title between two streaks of light that tops the bracket, the game log, and the playoff cutscene. */
public final class ViewerHeading extends HBox
{
    public ViewerHeading(String text)
    {
        super(15);
        Label title = new Label(text);
        title.getStyleClass().add("viewer-title");
        getChildren().setAll(streak("viewer-streak-left"), title, streak("viewer-streak-right"));
        setAlignment(Pos.CENTER);
        getStyleClass().add("viewer-heading");
    }

    private static Region streak(String side)
    {
        Region streak = new Region();
        streak.getStyleClass().addAll("viewer-streak", side);
        return streak;
    }
}
