package io.github.r3tr0.elipse.ui;

import javafx.scene.Group;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Ellipse;
import javafx.scene.shape.SVGPath;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.shape.StrokeLineJoin;

import java.util.Map;

/**
 * Vector iconography for the launcher. Every icon is a 24x24 outline path drawn with a
 * consistent stroke, so the interface never mixes Unicode glyphs with real icons.
 */
final class Icons {

    private static final Map<String, String> PATHS = Map.ofEntries(
            Map.entry("home", "M3.2 10.9 12 3.6l8.8 7.3 M5.6 9.7V19.6a.9.9 0 0 0 .9.9h11a.9.9 0 0 0 .9-.9V9.7 M9.7 20.5v-5.6h4.6v5.6"),
            Map.entry("cube", "M12 2.8 20 7.4v9.2L12 21.2 4 16.6V7.4L12 2.8Z M4.2 7.5 12 12l7.8-4.5 M12 12v9.1"),
            Map.entry("mods", "M12 2.8 20 7.4v9.2L12 21.2 4 16.6V7.4L12 2.8Z M4.2 7.5 12 12l7.8-4.5 M12 12v9.1 M12 5.7v3.5 M10.2 7.45h3.6"),
            Map.entry("layers", "M12 3.4 21 8l-9 4.6L3 8l9-4.6Z M3 12.1l9 4.6 9-4.6 M3 16.2l9 4.6 9-4.6"),
            Map.entry("console", "M4.2 17.4 10.2 11.4 4.2 5.4 M12.4 19h7.4"),
            Map.entry("settings", "M4 6.5h8.2 M16.6 6.5H20 M14.6 4.5v4 M4 12h2.2 M10.6 12H20 M8.6 10v4 M4 17.5h9.2 M17.6 17.5H20 M15.6 15.5v4"),
            Map.entry("play", "M7.2 4.9v14.2a.7.7 0 0 0 1.1.6l11-7.1a.7.7 0 0 0 0-1.2l-11-7.1a.7.7 0 0 0-1.1.6Z"),
            Map.entry("pause", "M8.6 5.4v13.2 M15.4 5.4v13.2"),
            Map.entry("chevron-down", "m6.5 9.3 5.5 5.4 5.5-5.4"),
            Map.entry("chevron-right", "m9.3 6.5 5.4 5.5-5.4 5.5"),
            Map.entry("arrow-left", "M19 12H5 M11 18l-6-6 6-6"),
            Map.entry("arrow-right", "M5 12h14 M13 6l6 6-6 6"),
            Map.entry("plus", "M12 5.2v13.6 M5.2 12h13.6"),
            Map.entry("check", "m5.2 12.6 4.2 4.2 9.4-10"),
            Map.entry("check-circle", "M21 12a9 9 0 1 1-18 0 9 9 0 0 1 18 0Z M8.2 12.4l2.6 2.6 5.1-5.4"),
            Map.entry("chip", "M7 7h10v10H7z M9.6 2.8v4.2 M14.4 2.8v4.2 M9.6 17v4.2 M14.4 17v4.2 M2.8 9.6H7 M2.8 14.4H7 M17 9.6h4.2 M17 14.4h4.2"),
            Map.entry("terminal", "M5 8.2l4.4 3.9L5 16 M11.4 16.6H19"),
            Map.entry("tag", "M3.8 12.4V5a1.2 1.2 0 0 1 1.2-1.2h7.4a1.5 1.5 0 0 1 1.06.44l6.3 6.3a1.5 1.5 0 0 1 0 2.12l-7.4 7.4a1.5 1.5 0 0 1-2.12 0l-6.3-6.3a1.5 1.5 0 0 1-.44-1.06Z M8 8h.01"),
            Map.entry("calendar", "M4.5 6.2h15v13.6h-15z M8 3.2v5 M16 3.2v5 M4.5 10.6h15"),
            Map.entry("coffee", "M4.2 9.2h11.6v5.2a4.4 4.4 0 0 1-4.4 4.4H8.6a4.4 4.4 0 0 1-4.4-4.4V9.2Z M15.8 10.2h1.6a2.6 2.6 0 0 1 0 5.2h-1.6 M7.4 3.4c0 1.1-.9 1.3-.9 2.4 M10.8 3.4c0 1.1-.9 1.3-.9 2.4 M14.2 3.4c0 1.1-.9 1.3-.9 2.4"),
            Map.entry("download", "M12 3.6v11 M7.4 10.4 12 15l4.6-4.6 M4.6 19.6h14.8"),
            Map.entry("upload", "M12 15.2V4.2 M7.4 8.6 12 4l4.6 4.6 M4.6 19.6h14.8"),
            Map.entry("copy", "M9.2 8.8h9.6a1 1 0 0 1 1 1v9.6a1 1 0 0 1-1 1H9.2a1 1 0 0 1-1-1V9.8a1 1 0 0 1 1-1Z M5.2 15.2h-.8a1 1 0 0 1-1-1V4.6a1 1 0 0 1 1-1h9.6a1 1 0 0 1 1 1v.8"),
            Map.entry("search", "M11 18.8a7.8 7.8 0 1 0 0-15.6 7.8 7.8 0 0 0 0 15.6Z M20.6 20.6l-4.2-4.2"),
            Map.entry("x", "M6.2 6.2l11.6 11.6 M17.8 6.2 6.2 17.8"),
            Map.entry("exclamation", "M12 4.4v9.7 M12 18.5h.01"),
            Map.entry("minus", "M5.2 12h13.6"),
            Map.entry("square", "M5.6 5.6h12.8v12.8H5.6z"),
            Map.entry("folder", "M3.6 7.6A1.6 1.6 0 0 1 5.2 6h4.1l2 2.2h7.5a1.6 1.6 0 0 1 1.6 1.6v8.2a1.6 1.6 0 0 1-1.6 1.6H5.2a1.6 1.6 0 0 1-1.6-1.6V7.6Z"),
            Map.entry("user", "M19.4 20.4a7.4 7.4 0 0 0-14.8 0 M12 12.4a4 4 0 1 0 0-8 4 4 0 0 0 0 8Z"),
            Map.entry("trash", "M4 7h16 M9.5 7V4.8h5V7 M6.5 7l.8 12.2a1 1 0 0 0 1 .8h7.4a1 1 0 0 0 1-.8L17.5 7 M10 11v5.4 M14 11v5.4"),
            Map.entry("image", "M4 5.2h16v13.6H4z M4 15.4l4.6-4.6 4 4 3-3 4.4 4.4 M15.6 9.4h.01"),
            Map.entry("info", "M21 12a9 9 0 1 1-18 0 9 9 0 0 1 18 0Z M12 11v5.2 M12 7.8h.01"),
            Map.entry("alert", "M12 3.6 21.2 19.6H2.8L12 3.6Z M12 9.6v4.4 M12 16.9h.01"),
            Map.entry("refresh", "M20 11.2A8.2 8.2 0 0 0 5.2 6.8L4 8.6 M4 4.2v4.4h4.4 M4 12.8a8.2 8.2 0 0 0 14.8 4.4L20 15.4 M20 19.8v-4.4h-4.4")
    );

    private Icons() {
    }

    static StackPane icon(String name, double size, String... colorClasses) {
        String content = PATHS.get(name);
        if (content == null) {
            content = PATHS.get("cube");
        }
        double scale = size / 24.0;
        SVGPath path = new SVGPath();
        path.setContent(content);
        path.getStyleClass().add("icon-path");
        for (String colorClass : colorClasses) {
            path.getStyleClass().add(colorClass);
        }
        path.setScaleX(scale);
        path.setScaleY(scale);
        path.setStrokeWidth(1.7 / scale);
        path.setStrokeLineCap(StrokeLineCap.ROUND);
        path.setStrokeLineJoin(StrokeLineJoin.ROUND);
        path.setMouseTransparent(true);

        StackPane wrapper = new StackPane(path);
        wrapper.setMinSize(size, size);
        wrapper.setPrefSize(size, size);
        wrapper.setMaxSize(size, size);
        wrapper.setMouseTransparent(true);
        return wrapper;
    }

    /** Elipse brand mark: a lime ringed planet in the launcher's accent colour. */
    static StackPane logo(double size) {
        Color accent = Color.web("#A3E635");

        Circle planet = new Circle(12, 12, 5.1);
        planet.setFill(Color.TRANSPARENT);
        planet.setStroke(accent);
        planet.setStrokeWidth(2.9);

        Ellipse orbit = new Ellipse(12, 12, 10.1, 4.0);
        orbit.setRotate(-27);
        orbit.setFill(Color.TRANSPARENT);
        orbit.setStroke(accent);
        orbit.setStrokeWidth(2.2);

        Circle moon = new Circle(5.0, 5.4, 2.0);
        moon.setFill(accent);

        Group group = new Group(planet, orbit, moon);
        double scale = size / 24.0;
        group.setScaleX(scale);
        group.setScaleY(scale);

        StackPane wrapper = new StackPane(group);
        wrapper.setMinSize(size, size);
        wrapper.setPrefSize(size, size);
        wrapper.setMaxSize(size, size);
        wrapper.setMouseTransparent(true);
        return wrapper;
    }
}
