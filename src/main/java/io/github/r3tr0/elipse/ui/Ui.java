package io.github.r3tr0.elipse.ui;

import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.animation.ParallelTransition;
import javafx.animation.ScaleTransition;
import javafx.animation.Transition;
import javafx.animation.TranslateTransition;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.text.Font;
import javafx.util.Duration;

import java.io.InputStream;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Small shared helpers for the JavaFX views. */
final class Ui {

    private static final List<String> FONT_FILES = List.of(
            "/fonts/Inter-Regular.ttf",
            "/fonts/Inter-Medium.ttf",
            "/fonts/Inter-SemiBold.ttf",
            "/fonts/Inter-Bold.ttf",
            "/fonts/Inter-ExtraBold.ttf",
            "/fonts/InterDisplay-Bold.ttf",
            "/fonts/InterDisplay-ExtraBold.ttf"
    );

    private static final DateTimeFormatter DATE_FORMAT =
            DateTimeFormatter.ofPattern("d MMM yyyy", Locale.forLanguageTag("es-ES"));
    private static final Map<String, Image> IMAGE_CACHE = new ConcurrentHashMap<>();
    private static final Interpolator MOTION_EASE = Interpolator.SPLINE(0.16, 1.0, 0.3, 1.0);
    private static final String MOTION_KEY = "elipse.motion";
    private static boolean fontsLoaded;

    private Ui() {
    }

    static void loadFonts() {
        if (fontsLoaded) {
            return;
        }
        fontsLoaded = true;
        for (String resource : FONT_FILES) {
            try (InputStream stream = Ui.class.getResourceAsStream(resource)) {
                if (stream != null) {
                    Font.loadFont(stream, 12);
                }
            } catch (Exception ignored) {
                // A missing font falls back to the platform sans-serif family.
            }
        }
    }

    static Label label(String text, String... classes) {
        Label label = new Label(text);
        for (String styleClass : classes) {
            if (styleClass != null && !styleClass.isBlank()) {
                label.getStyleClass().addAll(styleClass.trim().split("\\s+"));
            }
        }
        return label;
    }

    static Region hSpacer() {
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        return spacer;
    }

    static Region vSpacer() {
        Region spacer = new Region();
        VBox.setVgrow(spacer, Priority.ALWAYS);
        return spacer;
    }

    /** Honours the platform's reduced-motion accessibility preference when available. */
    static boolean reducedMotion() {
        try {
            Platform.Preferences preferences = Platform.getPreferences();
            return preferences != null && preferences.isReducedMotion();
        } catch (RuntimeException ignored) {
            return false;
        }
    }

    /** Fades and slides a node into place; used for pages, cards and refreshed details. */
    static void playEntrance(Node node, double offsetY, long delayMillis, double durationMillis) {
        if (node == null) {
            return;
        }
        stopMotion(node);
        if (reducedMotion() || durationMillis <= 0) {
            node.setOpacity(1);
            node.setTranslateY(0);
            return;
        }
        node.setOpacity(0);
        node.setTranslateY(offsetY);
        long safeDelay = Math.max(0, delayMillis);
        Duration duration = Duration.millis(durationMillis);
        FadeTransition fade = new FadeTransition(duration, node);
        fade.setFromValue(0);
        fade.setToValue(1);
        TranslateTransition slide = new TranslateTransition(duration, node);
        slide.setFromY(offsetY);
        slide.setToY(0);
        slide.setInterpolator(MOTION_EASE);
        ParallelTransition motion = new ParallelTransition(fade, slide);
        motion.setDelay(Duration.millis(safeDelay));
        motion.setOnFinished(event -> {
            if (node.getProperties().get(MOTION_KEY) == motion) {
                node.getProperties().remove(MOTION_KEY);
                node.setOpacity(1);
            }
        });
        node.getProperties().put(MOTION_KEY, motion);
        motion.play();
    }

    /** Enters a list of cards in sequence so the eye follows the content order. */
    static void playStaggered(List<? extends Node> nodes, double offsetY, long delayMillis,
                              long stepMillis, double durationMillis) {
        if (nodes == null || nodes.isEmpty()) {
            return;
        }
        for (int index = 0; index < nodes.size(); index++) {
            long delay = delayMillis + Math.min(index, 9) * stepMillis;
            playEntrance(nodes.get(index), offsetY, delay, durationMillis);
        }
    }

    /** Subtle fade, scale and optional slide for floating panels and dialogs. */
    static void playPopIn(Node node, double offsetY, long delayMillis, double durationMillis) {
        if (node == null) {
            return;
        }
        stopMotion(node);
        if (reducedMotion() || durationMillis <= 0) {
            node.setOpacity(1);
            node.setScaleX(1);
            node.setScaleY(1);
            if (offsetY != 0) {
                node.setTranslateY(0);
            }
            return;
        }
        node.setOpacity(0);
        node.setScaleX(0.97);
        node.setScaleY(0.97);
        if (offsetY != 0) {
            node.setTranslateY(offsetY);
        }
        long safeDelay = Math.max(0, delayMillis);
        Duration duration = Duration.millis(durationMillis);
        FadeTransition fade = new FadeTransition(duration, node);
        fade.setFromValue(0);
        fade.setToValue(1);
        ScaleTransition scale = new ScaleTransition(duration, node);
        scale.setFromX(0.97);
        scale.setFromY(0.97);
        scale.setToX(1);
        scale.setToY(1);
        scale.setInterpolator(MOTION_EASE);
        ParallelTransition motion = new ParallelTransition(fade, scale);
        if (offsetY != 0) {
            TranslateTransition slide = new TranslateTransition(duration, node);
            slide.setFromY(offsetY);
            slide.setToY(0);
            slide.setInterpolator(MOTION_EASE);
            motion.getChildren().add(slide);
        }
        motion.setDelay(Duration.millis(safeDelay));
        motion.setOnFinished(event -> {
            if (node.getProperties().get(MOTION_KEY) == motion) {
                node.getProperties().remove(MOTION_KEY);
                node.setOpacity(1);
                node.setScaleX(1);
                node.setScaleY(1);
                if (offsetY != 0) {
                    node.setTranslateY(0);
                }
            }
        });
        node.getProperties().put(MOTION_KEY, motion);
        motion.play();
    }

    /** Simple fade used for scrim layers behind dialogs and the version picker. */
    static void playFadeIn(Node node, long delayMillis, double durationMillis) {
        if (node == null) {
            return;
        }
        stopMotion(node);
        if (reducedMotion() || durationMillis <= 0) {
            node.setOpacity(1);
            return;
        }
        node.setOpacity(0);
        FadeTransition fade = new FadeTransition(Duration.millis(durationMillis), node);
        fade.setFromValue(0);
        fade.setToValue(1);
        fade.setDelay(Duration.millis(Math.max(0, delayMillis)));
        fade.setOnFinished(event -> {
            if (node.getProperties().get(MOTION_KEY) == fade) {
                node.getProperties().remove(MOTION_KEY);
                node.setOpacity(1);
            }
        });
        node.getProperties().put(MOTION_KEY, fade);
        fade.play();
    }

    private static void stopMotion(Node node) {
        Object running = node.getProperties().remove(MOTION_KEY);
        if (running instanceof Transition transition) {
            transition.stop();
        }
    }

    /** A small pointer response: linked cards lift one or two pixels on hover. */
    static void addHoverLift(Node node, double dy) {
        TranslateTransition lift = new TranslateTransition(Duration.millis(110), node);
        lift.setToY(dy);
        lift.setInterpolator(Interpolator.EASE_OUT);
        TranslateTransition rest = new TranslateTransition(Duration.millis(130), node);
        rest.setToY(0);
        rest.setInterpolator(Interpolator.EASE_OUT);
        node.setOnMouseEntered(event -> {
            rest.stop();
            if (reducedMotion()) {
                node.setTranslateY(0);
                return;
            }
            lift.playFromStart();
        });
        node.setOnMouseExited(event -> {
            lift.stop();
            if (reducedMotion()) {
                node.setTranslateY(0);
                return;
            }
            rest.playFromStart();
        });
    }

    static String formatRam(int megabytes) {
        if (megabytes >= 1024) {
            if (megabytes % 1024 == 0) {
                return (megabytes / 1024) + " GB";
            }
            return String.format(Locale.US, "%.1f GB", megabytes / 1024.0);
        }
        return megabytes + " MB";
    }

    static String prettyDate(String releaseTime) {
        if (releaseTime == null || releaseTime.length() < 10) {
            return "Fecha no disponible";
        }
        try {
            return LocalDate.parse(releaseTime.substring(0, 10)).format(DATE_FORMAT);
        } catch (Exception ignored) {
            return releaseTime.substring(0, 10);
        }
    }

    static String typeLabel(String type) {
        if (type == null) {
            return "Versión";
        }
        return switch (type) {
            case "release" -> "Release";
            case "snapshot" -> "Snapshot";
            case "old_beta" -> "Beta antigua";
            case "old_alpha" -> "Alpha antigua";
            default -> type;
        };
    }

    static Image loadImage(String resource) {
        Image cached = IMAGE_CACHE.get(resource);
        if (cached != null) {
            return cached;
        }
        try (InputStream stream = Ui.class.getResourceAsStream(resource)) {
            if (stream == null) {
                return null;
            }
            Image image = new Image(stream);
            IMAGE_CACHE.put(resource, image);
            return image;
        } catch (Exception error) {
            return null;
        }
    }

    static void copyToClipboard(String text) {
        ClipboardContent content = new ClipboardContent();
        content.putString(text);
        Clipboard.getSystemClipboard().setContent(content);
    }

    /** A square icon tile used in lists, cards and empty states. */
    static StackPane iconTile(String iconName, double iconSize, double tileSize, String... extraClasses) {
        return iconTileColored(iconName, "ic-tile", iconSize, tileSize, extraClasses);
    }

    static StackPane iconTileColored(String iconName, String iconColorClass, double iconSize, double tileSize,
                                     String... extraClasses) {
        StackPane tile = new StackPane(Icons.icon(iconName, iconSize, iconColorClass));
        tile.getStyleClass().add("icon-tile");
        for (String extra : extraClasses) {
            tile.getStyleClass().add(extra);
        }
        tile.setMinSize(tileSize, tileSize);
        tile.setPrefSize(tileSize, tileSize);
        tile.setMaxSize(tileSize, tileSize);
        tile.setAlignment(Pos.CENTER);
        return tile;
    }

    /** Makes a plain container act like a single clickable row or card. */
    static void makeClickable(Region node, Runnable action) {
        makeClickable(node, null, action);
    }

    /** Makes a container keyboard-operable and gives it an explicit accessible name. */
    static void makeClickable(Region node, String accessibleText, Runnable action) {
        node.setCursor(javafx.scene.Cursor.HAND);
        node.setFocusTraversable(true);
        node.setAccessibleRole(AccessibleRole.BUTTON);
        if (accessibleText != null && !accessibleText.isBlank()) {
            node.setAccessibleText(accessibleText);
        }
        node.setOnMouseClicked(event -> action.run());
        node.setOnKeyPressed(event -> {
            if (event.getCode() == javafx.scene.input.KeyCode.ENTER
                    || event.getCode() == javafx.scene.input.KeyCode.SPACE) {
                action.run();
                event.consume();
            }
        });
    }

    static StackPane stack(Node... children) {
        StackPane stack = new StackPane(children);
        stack.setAlignment(Pos.CENTER);
        return stack;
    }
}
