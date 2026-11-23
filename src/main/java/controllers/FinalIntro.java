package controllers;

import java.io.IOException;
import java.net.URL;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import javax.sound.sampled.LineEvent;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.UnsupportedAudioFileException;
import javafx.animation.AnimationTimer;
import javafx.application.Platform;
import javafx.css.PseudoClass;
import javafx.geometry.Insets;
import javafx.geometry.Point2D;
import javafx.geometry.Pos;
import javafx.geometry.VPos;
import javafx.scene.AccessibleRole;
import javafx.scene.SnapshotParameters;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Button;
import javafx.scene.effect.DropShadow;
import javafx.scene.image.Image;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Paint;
import javafx.scene.paint.RadialGradient;
import javafx.scene.paint.Stop;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;
import javafx.scene.text.TextAlignment;

/** Hosts the placement-game scene and returns control to the scoreboard after Continue. */
final class FinalIntro extends StackPane
{
    enum Match
    {
        CHAMPIONSHIP("Final", 144, 62, "#fffaca", "#ffe76d", "#edb926", "#cf8f15", "#ffe76d", "#f5af32"),
        THIRD_PLACE("Third Place Final", 92, 52, "#ffe5c8", "#de9c5e", "#be7b43", "#a7643a", "#ffc18c", "#d78c52");

        private final String title;
        private final double fontSize;
        private final double streakLength;
        private final Color highlight;
        private final Color accent;
        private final Color glow;
        private final LinearGradient fill;
        private TitleLayer titleLayer;

        Match(String title, double fontSize, double streakLength, String highlight, String midtone, String shadow,
            String base, String accent, String glow)
        {
            this.title = title;
            this.fontSize = fontSize;
            this.streakLength = streakLength;
            this.highlight = Color.web(highlight);
            this.accent = Color.web(accent);
            this.glow = Color.web(glow);
            fill = new LinearGradient(0, 0, 0, 1, true, CycleMethod.NO_CYCLE,
                new Stop(0.15, this.highlight), new Stop(0.44, Color.web(midtone)),
                new Stop(0.74, Color.web(shadow)), new Stop(1, Color.web(base)));
        }

        String title() { return title; }

        private TitleLayer titleLayer()
        {
            if(titleLayer == null) titleLayer = rasterizeTitle(this);
            return titleLayer;
        }
    }

    private static final double WIDTH = 1280;
    private static final double HEIGHT = 720;
    private static final double LAUNCH = 0.82;
    private static final double IMPACT = 1.66;
    private static final double SETTLE = 2.72;
    private static final Point2D LANDING = new Point2D(956, 401);
    private static final Color PALE_GOLD = Color.web("#fffaca");
    private static final Color GOLD = Color.web("#ffe76d");
    private static final Color AMBER = Color.web("#f5af32");
    private static final Color PINK = Color.web("#f650d0");
    private static final Color CYAN = Color.web("#61edff");
    private static final Color MATCHUP_BACKGROUND = Color.web("#090c24", 0.88);
    private static final double TITLE_MAX_WIDTH = 720;
    private static final double TITLE_RASTER_SCALE = 1.5;
    private static final double NAMEPLATE_WIDTH = 370;
    private static final double NAMEPLATE_HEIGHT = 92;
    private static final double MATCHUP_WIDTH = 2 * NAMEPLATE_WIDTH + 90;
    private static final double MATCHUP_HEIGHT = NAMEPLATE_HEIGHT + 12;
    private static final double MATCHUP_RASTER_SCALE = 1.5;
    private static final RadialGradient TITLE_SCRIM = new RadialGradient(0, 0, 0.5, 0.5, 0.5, true,
        CycleMethod.NO_CYCLE, new Stop(0, Color.rgb(7, 5, 33, 0.83)),
        new Stop(0.62, Color.rgb(7, 5, 33, 0.65)), new Stop(1, Color.TRANSPARENT));
    private static final Font PLAYER_NAME_FONT = new Font("Segoe UI Black Italic", 64);
    private static final Font VERSUS_FONT = Font.font("Segoe UI", FontWeight.BOLD, 23);
    private static final TrailSegment[] COMET_TAIL = createCometTail();

    private final Canvas canvas = new Canvas();
    private final Button continueButton = new Button("Continue");
    private final Match match;
    private final TitleLayer titleLayer;
    private final Image matchupLayer;
    private final ChampionshipEntrance championshipEntrance;
    private final Runnable onFinished;
    private Clip soundtrack;
    private double elapsed;
    private boolean started;
    private boolean finished;
    private final AnimationTimer animation = new AnimationTimer() {
        private long start;

        @Override
        public void handle(long now)
        {
            if(start == 0) start = now;
            elapsed = (now - start) / 1_000_000_000.0;
            canvas.setOpacity(0.64 + 0.36 * ease(0, 0.17, elapsed));
            drawFrame(elapsed);
            if(elapsed >= SETTLE) showContinue();
        }
    };

    FinalIntro(Match match, String playerA, String playerB, Runnable onFinished)
    {
        this.match = match;
        this.onFinished = onFinished;
        setId("finalIntro");
        getStyleClass().add("final-intro");
        pseudoClassStateChanged(PseudoClass.getPseudoClass("third-place"), match == Match.THIRD_PLACE);
        setMinSize(0, 0);
        if(match == Match.CHAMPIONSHIP)
        {
            championshipEntrance = new ChampionshipEntrance(playerA, playerB, this::showContinue);
            titleLayer = null;
            matchupLayer = null;
            getChildren().add(championshipEntrance);
        }
        else
        {
            championshipEntrance = null;
            titleLayer = match.titleLayer();
            matchupLayer = rasterizeMatchup(playerA, playerB, match.accent);
            canvas.setManaged(false);
            canvas.setMouseTransparent(true);
            canvas.setAccessibleRole(AccessibleRole.IMAGE_VIEW);
            canvas.setAccessibleText(match.title() + ". " + playerA + "  vs  " + playerB);
            getChildren().add(canvas);
        }
        continueButton.setId("continueFinalIntro");
        continueButton.getStyleClass().add("final-intro-continue");
        continueButton.setVisible(false);
        continueButton.setDisable(true);
        continueButton.setOnAction(event -> dismiss());
        StackPane.setAlignment(continueButton, Pos.BOTTOM_RIGHT);
        StackPane.setMargin(continueButton, new Insets(16));
        getChildren().add(continueButton);
    }

    void play()
    {
        if(started || finished) return;
        started = true;
        if(championshipEntrance != null)
        {
            championshipEntrance.play();
            return;
        }
        canvas.setOpacity(0.64);
        animation.start();
        Thread.startVirtualThread(this::loadSound);
    }

    private void showContinue()
    {
        if(finished || continueButton.isVisible()) return;
        continueButton.setDisable(false);
        continueButton.setVisible(true);
        continueButton.setDefaultButton(true);
        continueButton.requestFocus();
    }

    void dismiss()
    {
        if(finished) return;
        finished = true;
        if(championshipEntrance != null)
            championshipEntrance.stop();
        else
        {
            animation.stop();
            releaseSoundtrack();
        }
        onFinished.run();
    }

    private void releaseSoundtrack()
    {
        Clip clip = soundtrack;
        if(clip == null) return;
        soundtrack = null;
        clip.stop();
        Thread.startVirtualThread(clip::close);
    }

    @Override
    protected void layoutChildren()
    {
        if(championshipEntrance != null)
        {
            super.layoutChildren();
            return;
        }
        Insets frame = getInsets();
        canvas.relocate(frame.getLeft(), frame.getTop());
        canvas.setWidth(Math.max(0, getWidth() - frame.getLeft() - frame.getRight()));
        canvas.setHeight(Math.max(0, getHeight() - frame.getTop() - frame.getBottom()));
        super.layoutChildren();
        drawFrame(elapsed);
    }

    private void loadSound()
    {
        URL cue = FinalIntro.class.getResource("/audio/final-intro.wav");
        if(cue == null) return;
        Clip clip = null;
        try(var samples = AudioSystem.getAudioInputStream(cue))
        {
            clip = AudioSystem.getClip();
            clip.open(samples);
            Clip ready = clip;
            Platform.runLater(() -> {
                long position = (long)(elapsed * 1_000_000);
                if(finished || position >= ready.getMicrosecondLength())
                {
                    Thread.startVirtualThread(ready::close);
                    return;
                }
                soundtrack = ready;
                ready.setMicrosecondPosition(position);
                ready.addLineListener(event -> {
                    if(event.getType() == LineEvent.Type.STOP)
                        Platform.runLater(() -> {
                            if(soundtrack == ready) releaseSoundtrack();
                        });
                });
                ready.start();
            });
        }
        catch(IOException | UnsupportedAudioFileException | LineUnavailableException | IllegalArgumentException | SecurityException exception)
        {
            if(clip != null) clip.close();
            // A missing audio mixer still allows the cutscene to play silently.
        }
    }

    private void drawFrame(double time)
    {
        double scale = Math.min(canvas.getWidth() / WIDTH, canvas.getHeight() / HEIGHT);
        if(scale <= 0) return;
        GraphicsContext art = canvas.getGraphicsContext2D();
        art.clearRect(0, 0, canvas.getWidth(), canvas.getHeight());
        art.save();
        art.translate((canvas.getWidth() - WIDTH * scale) / 2, (canvas.getHeight() - HEIGHT * scale) / 2);
        art.scale(scale, scale);
        art.beginPath();
        art.rect(0, 0, WIDTH, HEIGHT);
        art.clip();

        // The comet, table and rider share the same camera so the impact stays on the table.
        art.save();
        double pushIn = 1.018 + 0.055 * ease(0, SETTLE, time);
        double afterImpact = Math.max(0, time - IMPACT);
        double bounce = 4.5 * Math.sin(afterImpact * 58) * Math.exp(-afterImpact * 18);
        art.translate(WIDTH / 2, HEIGHT / 2 + bounce);
        art.scale(pushIn, pushIn);
        art.translate(-WIDTH / 2, -HEIGHT / 2);
        art.drawImage(Artwork.TABLE, 0, 0, WIDTH, HEIGHT);
        drawBassist(art, time);
        drawComet(art, time);
        if(time >= IMPACT) drawImpact(art, afterImpact);
        art.restore();

        if(time > IMPACT) drawTitle(art, time);
        art.restore();
    }

    private static void drawBassist(GraphicsContext art, double time)
    {
        double glide = ease(0, SETTLE, time);
        double idle = ease(2.12, SETTLE, time);
        double beat = time * Math.PI * 2 / 0.415;
        double hover = time * Math.PI * 2 / 1.65;
        double x = 191 + 930 * glide;
        double groove = Math.sin(beat) * 8 + Math.sin(time * 4.5) * 12;
        double y = 194 - 24 * glide + groove * (1 - idle) + Math.sin(hover) * 10 * idle;
        double size = 370 - 100 * glide;
        art.save();
        art.translate(x, y);
        art.rotate(-5 + 4 * Math.sin(beat * 0.5) * (1 - idle) + 1.5 * Math.sin(hover) * idle);
        for(int i = 0; i < 9; i++)
        {
            double phase = (time * (0.9 + i * 0.02) + i / 9.0) % 1;
            double sparkX = -0.20 * size - phase * (75 + i * 4);
            double sparkY = size * 0.31 + Math.sin(phase * 4 + i) * (4 + phase * 14);
            double radius = (1 - phase) * (2 + i % 3);
            art.setFill(withOpacity(i % 2 == 0 ? CYAN : PINK, (0.68 - 0.34 * idle) * (1 - phase)));
            art.fillOval(sparkX, sparkY, radius * 2.7, radius);
        }
        art.drawImage(Artwork.BASSIST, -size / 2, -size / 3, size, size * 2 / 3);
        art.restore();
    }

    private static void drawComet(GraphicsContext art, double time)
    {
        if(time < LAUNCH || time > IMPACT + 0.16) return;
        double fade = 1 - ease(IMPACT, IMPACT + 0.16, time);
        double progress = (time - LAUNCH) / (IMPACT - LAUNCH);
        Point2D ball = cometPosition(Math.min(1, progress));
        art.save();
        art.setLineCap(StrokeLineCap.ROUND);
        art.setGlobalAlpha(fade);
        for(TrailSegment segment : COMET_TAIL)
        {
            double start = Math.min(1, progress - segment.offset());
            if(start < 0) continue;
            Point2D from = cometPosition(start);
            Point2D to = cometPosition(Math.min(1, start + 0.01));
            art.setStroke(segment.glow());
            art.setLineWidth(segment.glowWidth());
            line(art, from, to);
            art.setStroke(segment.core());
            art.setLineWidth(segment.coreWidth());
            line(art, from, to);
        }
        drawHalo(art, ball.getX(), ball.getY(), 36, 0.65 * fade);
        art.setFill(GOLD);
        art.fillOval(ball.getX() - 12, ball.getY() - 12, 24, 24);
        art.setFill(PALE_GOLD);
        art.fillOval(ball.getX() - 8, ball.getY() - 8, 11, 10);
        art.restore();
    }

    private static TrailSegment[] createCometTail()
    {
        TrailSegment[] tail = new TrailSegment[23];
        for(int i = 0; i < tail.length; i++)
        {
            double strength = (i + 1.0) / tail.length;
            double offset = 0.23 * (1 - (double)i / tail.length);
            tail[i] = new TrailSegment(offset, 25 * strength, 9 * strength,
                withOpacity(PINK.interpolate(AMBER, strength), strength * 0.34),
                withOpacity(AMBER.interpolate(PALE_GOLD, strength), strength));
        }
        return tail;
    }

    private record TrailSegment(double offset, double glowWidth, double coreWidth, Color glow, Color core) {}

    private static Point2D cometPosition(double t)
    {
        double back = 1 - t;
        double a = back * back * back;
        double b = 3 * back * back * t;
        double c = 3 * back * t * t;
        double d = t * t * t;
        return new Point2D(-154 * a + 195 * b + 665 * c + LANDING.getX() * d,
            655 * a + 115 * b + 34 * c + LANDING.getY() * d);
    }

    private static void drawImpact(GraphicsContext art, double age)
    {
        if(age >= 1) return;
        double x = LANDING.getX();
        double y = LANDING.getY();
        art.save();
        art.beginPath();
        art.moveTo(431, 405);
        art.lineTo(735, 357);
        art.lineTo(1095, 407);
        art.lineTo(906, 490);
        art.closePath();
        art.clip();
        for(int i = 0; i < 3; i++)
        {
            double life = (age - i * 0.10) / 0.76;
            if(life < 0 || life >= 1) continue;
            double radius = 16 + life * 224;
            art.setStroke(withOpacity(i == 1 ? GOLD : PALE_GOLD, 0.8 * (1 - life)));
            art.setLineWidth(5 * (1 - life) + 1);
            art.strokeOval(x - radius, y - radius * 0.29, 2 * radius, radius * 0.58);
        }
        art.restore();

        drawHalo(art, x, y, 64 + age * 115, 0.70 * (1 - ease(0, 0.37, age)));
        if(age < 0.21)
            star(art, x, y, 40 * (1 - ease(0, 0.21, age)), PALE_GOLD, 1 - ease(0, 0.26, age));
        for(int i = 0; i < 25; i++)
        {
            double speed = 65 + (i * 71) % 210;
            double angle = i * 2.39996;
            double dx = Math.cos(angle) * speed * age;
            double dy = Math.sin(angle) * speed * age * 0.52 - age * 45;
            double life = age / (0.46 + i % 5 * 0.10);
            if(life >= 1) continue;
            Color spark = i % 6 == 0 ? PINK : (i % 4 == 0 ? CYAN : PALE_GOLD);
            double size = (5 + i % 4) * (1 - life);
            star(art, x + dx, y + dy, size, spark, (1 - life) * 0.92);
        }
    }

    private void drawTitle(GraphicsContext art, double time)
    {
        double reveal = ease(IMPACT, 1.96, time);
        art.save();
        art.translate(0, -60);
        art.setGlobalAlpha(reveal);
        art.drawImage(Artwork.SCRIM, 220, 59);

        art.translate(WIDTH / 2, 257 + 14 * (1 - reveal));
        double titleScale = 1 - 0.14 * (1 - reveal) + 0.035 * Math.sin(Math.PI * reveal);
        art.scale(titleScale, titleScale);
        art.save();
        art.translate(0, -18);
        // Match the softer fade of the original shadowed text during the reveal.
        art.setGlobalAlpha(reveal * reveal);
        Image title = titleLayer.image();
        double titleWidth = title.getWidth() / TITLE_RASTER_SCALE;
        double titleHeight = title.getHeight() / TITLE_RASTER_SCALE;
        art.drawImage(title, -titleWidth / 2, -titleHeight / 2, titleWidth, titleHeight);
        art.setGlobalAlpha(reveal);
        art.setStroke(withOpacity(match.accent, 0.8));
        art.setLineWidth(2);
        double streakStart = titleLayer.streakStart();
        double streakEnd = streakStart + reveal * match.streakLength;
        art.strokeLine(-streakEnd, 0, -streakStart, 0);
        art.strokeLine(streakStart, 0, streakEnd, 0);
        star(art, -streakEnd - 3, 0, 5 * reveal, match.highlight, 0.85);
        star(art, streakEnd + 3, 0, 5 * reveal, match.highlight, 0.85);
        art.restore();
        double nameReveal = ease(1.88, 2.20, time);
        if(nameReveal > 0)
        {
            art.setGlobalAlpha(nameReveal);
            double y = 106 + 10 * (1 - nameReveal) - MATCHUP_HEIGHT / 2;
            art.drawImage(matchupLayer, -MATCHUP_WIDTH / 2, y, MATCHUP_WIDTH, MATCHUP_HEIGHT);
        }
        art.restore();
    }

    private static void line(GraphicsContext art, Point2D from, Point2D to)
    {
        art.strokeLine(from.getX(), from.getY(), to.getX(), to.getY());
    }

    private static void drawHalo(GraphicsContext art, double x, double y, double radius, double opacity)
    {
        if(opacity <= 0) return;
        double previousOpacity = art.getGlobalAlpha();
        art.setGlobalAlpha(opacity);
        art.drawImage(Artwork.HALO, x - radius, y - radius, radius * 2, radius * 2);
        art.setGlobalAlpha(previousOpacity);
    }

    private static void star(GraphicsContext art, double x, double y, double size, Color colour, double opacity)
    {
        art.setFill(withOpacity(colour, opacity));
        double arm = size * 0.18;
        art.fillPolygon(new double[] {x, x + arm, x + size, x + arm, x, x - arm, x - size, x - arm},
            new double[] {y - size, y - arm, y, y + arm, y + size, y + arm, y, y - arm}, 8);
    }

    private static Color withOpacity(Color colour, double opacity)
    {
        return new Color(colour.getRed(), colour.getGreen(), colour.getBlue(), opacity);
    }

    private static double ease(double from, double to, double time)
    {
        double fraction = Math.clamp((time - from) / (to - from), 0, 1);
        return fraction * fraction * (3 - 2 * fraction);
    }

    private record TitleLayer(Image image, double streakStart) {}

    private static TitleLayer rasterizeTitle(Match match)
    {
        Font font = Font.font("Gill Sans Ultra Bold", FontWeight.EXTRA_BOLD, match.fontSize);
        Text measurement = new Text(match.title());
        measurement.setFont(font);
        double textWidth = measurement.getLayoutBounds().getWidth();
        if(textWidth > TITLE_MAX_WIDTH)
        {
            font = Font.font(font.getFamily(), FontWeight.EXTRA_BOLD, font.getSize() * TITLE_MAX_WIDTH / textWidth);
            measurement.setFont(font);
            textWidth = measurement.getLayoutBounds().getWidth();
        }
        double width = Math.ceil(textWidth) + 100;
        double height = Math.max(160, font.getSize() + 48);
        Canvas layer = new Canvas(width * TITLE_RASTER_SCALE, height * TITLE_RASTER_SCALE);
        GraphicsContext art = layer.getGraphicsContext2D();
        art.scale(TITLE_RASTER_SCALE, TITLE_RASTER_SCALE);
        art.translate(width / 2, height / 2);
        art.setTextAlign(TextAlignment.CENTER);
        art.setTextBaseline(VPos.CENTER);
        art.setFont(font);
        art.setFill(match.fill);
        art.setEffect(new DropShadow(20, match.glow));
        art.fillText(match.title(), 0, 0);
        art.setEffect(null);
        art.setStroke(withOpacity(match.highlight, 0.62));
        art.setLineWidth(1.15);
        art.strokeText(match.title(), 0, 0);
        return new TitleLayer(snapshotLayer(layer), textWidth / 2 + 20);
    }

    private static Image rasterizeMatchup(String playerA, String playerB, Color accent)
    {
        Canvas layer = new Canvas(MATCHUP_WIDTH * MATCHUP_RASTER_SCALE, MATCHUP_HEIGHT * MATCHUP_RASTER_SCALE);
        GraphicsContext art = layer.getGraphicsContext2D();
        // Cache the whole matchup so neither name is rasterized during the reveal.
        art.scale(MATCHUP_RASTER_SCALE, MATCHUP_RASTER_SCALE);
        art.setTextAlign(TextAlignment.CENTER);
        art.setTextBaseline(VPos.CENTER);
        drawNameplate(art, playerA, 6, CYAN);
        drawNameplate(art, playerB, MATCHUP_WIDTH - NAMEPLATE_WIDTH - 6, PINK);

        double centerX = MATCHUP_WIDTH / 2;
        double centerY = MATCHUP_HEIGHT / 2;
        art.setFill(MATCHUP_BACKGROUND);
        art.fillOval(centerX - 25, centerY - 25, 50, 50);
        art.setStroke(withOpacity(accent, 0.63));
        art.setLineWidth(1.5);
        art.strokeOval(centerX - 25, centerY - 25, 50, 50);
        art.setFont(VERSUS_FONT);
        art.setFill(accent);
        art.setEffect(new DropShadow(4, accent));
        art.fillText("VS", centerX, centerY);
        return snapshotLayer(layer);
    }

    private static void drawNameplate(GraphicsContext art, String name, double x, Color accent)
    {
        art.setFill(MATCHUP_BACKGROUND);
        art.fillRoundRect(x, 6, NAMEPLATE_WIDTH, NAMEPLATE_HEIGHT, 26, 26);
        art.setStroke(withOpacity(accent, 0.65));
        art.setLineWidth(1.5);
        art.strokeRoundRect(x, 6, NAMEPLATE_WIDTH, NAMEPLATE_HEIGHT, 26, 26);
        art.setFont(PLAYER_NAME_FONT);
        art.setFill(new LinearGradient(0, 0, 0, 1, true, CycleMethod.NO_CYCLE,
            new Stop(0.18, Color.WHITE), new Stop(1, Color.WHITE.interpolate(accent, 0.42))));
        art.setEffect(new DropShadow(12, accent));
        art.fillText(name, x + NAMEPLATE_WIDTH / 2, MATCHUP_HEIGHT / 2, NAMEPLATE_WIDTH - 34);
        art.setEffect(null);
    }

    private static Image rasterizeOval(double width, double height, Paint fill)
    {
        Canvas layer = new Canvas(width, height);
        GraphicsContext art = layer.getGraphicsContext2D();
        art.setFill(fill);
        art.fillOval(0, 0, width, height);
        return snapshotLayer(layer);
    }

    private static Image snapshotLayer(Canvas layer)
    {
        SnapshotParameters parameters = new SnapshotParameters();
        parameters.setFill(Color.TRANSPARENT);
        return layer.snapshot(parameters, null);
    }

    /** Prepare reusable artwork on the first frame, before the comet and title reveal. */
    private static final class Artwork
    {
        private static final Image TABLE = new Image(FinalIntro.class.getResource("/images/final-space-table.png").toExternalForm());
        private static final Image BASSIST = new Image(FinalIntro.class.getResource("/images/final-hoverboard-bassist-visored.png").toExternalForm());
        private static final Image SCRIM = rasterizeOval(840, 405, TITLE_SCRIM);
        private static final Image HALO = rasterizeOval(256, 256, new RadialGradient(0, 0, 0.5, 0.5, 0.5, true,
            CycleMethod.NO_CYCLE, new Stop(0, AMBER), new Stop(1, withOpacity(AMBER, 0))));
    }
}
