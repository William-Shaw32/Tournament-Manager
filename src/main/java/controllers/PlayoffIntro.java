package controllers;

import java.util.ArrayList;
import java.util.List;
import controllers.BracketController.RevealSlot;
import data_classes.Schedule;
import javafx.animation.AnimationTimer;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.css.PseudoClass;
import javafx.geometry.Bounds;
import javafx.geometry.Pos;
import javafx.scene.CacheHint;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.Pane;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import javafx.util.Duration;
import utilities.ButtonSounds;
import utilities.MainControllerUtilities;

/** Reveals qualifiers and advancing players on the playoff bracket. */
final class PlayoffIntro extends BorderPane
{
    private static final double FIRST_REVEAL = 0.36;
    private static final double DROP_START = 0.35;
    private static final double IMPACT = 0.85;
    private static final double FALL_SOUND_LEAD = 0.20;
    private static final double LANDED = 1.02;
    private static final double REVEAL_INTERVAL = 1.34;
    private static final Interpolator FALL = Interpolator.SPLINE(0.55, 0.02, 0.81, 0.43);
    private static final PseudoClass PLACED = PseudoClass.getPseudoClass("placed");
    private static final PseudoClass QUALIFYING = PseudoClass.getPseudoClass("qualifying");

    private final Pane diagram;
    private final List<RevealSlot> slots;
    private final List<Label> flyingCards = new ArrayList<>();
    private final Runnable onFinished;
    private final Timeline timeline = new Timeline();
    private final Button skip = new Button("Skip");
    private final Button continueButton = new Button("Continue");
    private final AnimationTimer waitForPaint = new AnimationTimer()
    {
        private boolean hadFirstPulse;

        @Override
        public void handle(long now)
        {
            if(!hadFirstPulse)
            {
                hadFirstPulse = true;
                return;
            }
            stop();
            // Let the bracket paint before starting the drops.
            getScene().snapshot(frame -> {
                Platform.runLater(PlayoffIntro.this::startDrops);
                return null;
            }, null);
        }
    };
    private RevealSlot featuredSlot;
    private boolean playRequested;
    private boolean complete;
    private boolean dismissed;

    PlayoffIntro(Schedule schedule, int completedRound, Runnable onFinished)
    {
        this.onFinished = onFinished;
        int rounds = schedule.getPlayoffRounds().size();
        int openingMatches = 1 << Math.max(0, rounds - 1);
        double logicalWidth = Math.max(680, rounds * 220 + 20);
        double logicalHeight = Math.max(380, openingMatches * (openingMatches >= 16 ? 44 : 56) + 98);
        var reveal = BracketController.createRevealDiagram(schedule, schedule.getGamesInRound(completedRound),
            logicalWidth, logicalHeight);
        diagram = reveal.pane();
        slots = reveal.slots();
        setId("playoffIntro");
        getStyleClass().add("bracket-root");
        setMinSize(0, 0);

        setTop(MainControllerUtilities.createViewerHeading("Playoffs"));
        setCenter(new BracketViewport(diagram));

        if(completedRound < 0)
            for(RevealSlot slot : slots)
                slot.label().setId("playoffSeed" + slot.order());
        skip.setId("skipPlayoffIntro");
        skip.getStyleClass().add("playoff-intro-skip");
        skip.setOnAction(event -> finishPlacement());
        continueButton.setId("continuePlayoffIntro");
        continueButton.getStyleClass().add("playoff-intro-continue");
        continueButton.setVisible(false);
        continueButton.setDisable(true);
        continueButton.setOnAction(event -> {
            if(complete) dismiss();
        });
        StackPane buttons = new StackPane(skip, continueButton);
        buttons.setAlignment(Pos.CENTER_RIGHT);
        buttons.getStyleClass().add("playoff-intro-footer");
        setBottom(buttons);
    }

    void play()
    {
        if(playRequested || complete || dismissed) return;
        playRequested = true;
        skip.requestFocus();
        waitForPaint.start();
    }

    private void startDrops()
    {
        if(complete || dismissed) return;
        // Give each card its own reveal, drop, and landing. Gradually quicken larger brackets.
        double timeScale = 1.0 / (1 + Math.max(0, slots.size() - 8) / 24.0);
        double interval = REVEAL_INTERVAL * timeScale;
        for(int index = 0; index < slots.size(); index++)
            animateDrop(slots.get(index), FIRST_REVEAL + index * interval, timeScale);
        timeline.getKeyFrames().add(new KeyFrame(Duration.seconds(FIRST_REVEAL + slots.size() * interval)));
        diagram.applyCss();
        diagram.layout();
        timeline.setOnFinished(event -> finishPlacement());
        if(flyingCards.isEmpty()) finishPlacement();
        else timeline.play();
    }

    private void animateDrop(RevealSlot reveal, double start, double timeScale)
    {
        Label target = reveal.label();
        Bounds slot = target.getParent().localToParent(target.localToParent(target.getLayoutBounds()));
        Label card = new Label(reveal.player().getName());
        card.getStyleClass().addAll("bracket-player", "playoff-falling-card");
        card.setStyle(target.getStyle());
        card.setManaged(false);
        card.setMouseTransparent(true);
        card.setCache(true);
        card.setCacheHint(CacheHint.SPEED);
        Color colour = reveal.player().getColour();
        BracketController.setCardColour(card, Color.color(colour.getRed(), colour.getGreen(), colour.getBlue()));
        card.resizeRelocate(slot.getMinX(), slot.getMinY(), slot.getWidth(), slot.getHeight());
        double dropHeight = Math.min(slot.getMinY() - 4, 100 + slot.getHeight());
        double drift = (reveal.order() % 2 == 0 ? -1 : 1) * 20;
        card.setTranslateY(-dropHeight);
        card.setTranslateX(drift);
        card.setOpacity(0);
        diagram.getChildren().add(card);

        flyingCards.add(card);
        double dropStart = start + DROP_START * timeScale;
        double impact = start + IMPACT * timeScale;
        // Keep the short whirl close to contact at every bracket speed.
        double fallSoundStart = Math.max(dropStart, impact - FALL_SOUND_LEAD);
        timeline.getKeyFrames().addAll(
            new KeyFrame(Duration.seconds(start), event -> highlightSlot(reveal),
                new KeyValue(card.opacityProperty(), 0)),
            new KeyFrame(Duration.seconds(start + 0.13 * timeScale),
                new KeyValue(card.opacityProperty(), 1, Interpolator.EASE_OUT)),
            new KeyFrame(Duration.seconds(dropStart),
                new KeyValue(card.translateYProperty(), -dropHeight),
                new KeyValue(card.translateXProperty(), drift)),
            new KeyFrame(Duration.seconds(fallSoundStart), event -> ButtonSounds.playPlayoffCardFall(this)),
            new KeyFrame(Duration.seconds(impact), event -> ButtonSounds.playPlayoffCardLand(this),
                new KeyValue(card.translateYProperty(), 2, FALL),
                new KeyValue(card.translateXProperty(), 0, Interpolator.EASE_OUT)),
            new KeyFrame(Duration.seconds(start + (IMPACT + 0.07) * timeScale),
                new KeyValue(card.translateYProperty(), -3, Interpolator.EASE_OUT)),
            new KeyFrame(Duration.seconds(start + LANDED * timeScale), event -> {
                diagram.getChildren().remove(card);
                place(reveal);
            },
                new KeyValue(card.translateYProperty(), 0, Interpolator.EASE_IN)));
    }

    private void highlightSlot(RevealSlot reveal)
    {
        if(featuredSlot != null) featuredSlot.label().pseudoClassStateChanged(QUALIFYING, false);
        featuredSlot = reveal;
        if(reveal != null) reveal.label().pseudoClassStateChanged(QUALIFYING, true);
    }

    private void place(RevealSlot reveal)
    {
        Label target = reveal.label();
        if(target.getPseudoClassStates().contains(PLACED)) return;
        target.setText(reveal.player().getName());
        BracketController.setCardColour(target, reveal.player().getColour());
        target.pseudoClassStateChanged(PLACED, true);
    }

    private void finishPlacement()
    {
        if(complete || dismissed) return;
        waitForPaint.stop();
        timeline.stop();
        highlightSlot(null);
        diagram.getChildren().removeAll(flyingCards);
        for(RevealSlot slot : slots) place(slot);
        timeline.getKeyFrames().clear();
        flyingCards.clear();
        complete = true;
        skip.setVisible(false);
        skip.setDisable(true);
        continueButton.setVisible(true);
        continueButton.setDisable(false);
        continueButton.setDefaultButton(true);
        continueButton.requestFocus();
    }

    void dismiss()
    {
        if(dismissed) return;
        dismissed = true;
        waitForPaint.stop();
        timeline.stop();
        onFinished.run();
    }

    /** Scales the entire bracket into view so even the last seed can be seen landing. */
    private static final class BracketViewport extends Pane
    {
        private final Pane diagram;

        private BracketViewport(Pane diagram)
        {
            this.diagram = diagram;
            setMinSize(0, 0);
            diagram.setManaged(false);
            Rectangle clip = new Rectangle();
            clip.widthProperty().bind(widthProperty());
            clip.heightProperty().bind(heightProperty());
            setClip(clip);
            getChildren().add(diagram);
        }

        @Override
        protected void layoutChildren()
        {
            double width = diagram.getPrefWidth();
            double height = diagram.getPrefHeight();
            if(width <= 0 || height <= 0) return;
            double scale = Math.min(getWidth() / width, getHeight() / height);
            diagram.resizeRelocate((getWidth() - width) / 2, (getHeight() - height) / 2, width, height);
            diagram.setScaleX(scale);
            diagram.setScaleY(scale);
        }
    }
}
