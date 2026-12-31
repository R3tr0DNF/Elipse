package io.github.r3tr0.elipse.ui;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.layout.StackPane;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Relaciona cada versión de Minecraft Java con el arte de su update (procedente de
 * https://github.com/TQNL/minecraft-update-artwork) y construye las miniaturas usadas en la UI.
 *
 * <p>Las versiones de parche heredan el arte de su drop (por ejemplo 26.4.1 -> Deep Freeze
 * o 1.21.10 -> The Copper Age). Las versiones anteriores a Redstone Update o sin arte en el
 * archivo (1.4, 1.6, 1.7, clásicas y snapshots antiguos) devuelven {@code null} y usan el
 * icono de cubo como respaldo.</p>
 */
final class VersionArtwork {

    private static final String RESOURCE_DIRECTORY = "/images/versions/";

    private static final Map<String, String> UPDATE_NAMES = new LinkedHashMap<>();

    static {
        UPDATE_NAMES.put("deep-freeze", "Deep Freeze");
        UPDATE_NAMES.put("wilderness-bound", "Wilderness Bound");
        UPDATE_NAMES.put("chaos-cubed", "Chaos Cubed");
        UPDATE_NAMES.put("tiny-takeover", "Tiny Takeover");
        UPDATE_NAMES.put("mounts-of-mayhem", "Mounts of Mayhem");
        UPDATE_NAMES.put("the-copper-age", "The Copper Age");
        UPDATE_NAMES.put("chase-the-skies", "Chase the Skies");
        UPDATE_NAMES.put("spring-to-life", "Spring to Life");
        UPDATE_NAMES.put("the-garden-awakens", "The Garden Awakens");
        UPDATE_NAMES.put("bundles-of-bravery", "Bundles of Bravery");
        UPDATE_NAMES.put("tricky-trials", "Tricky Trials");
        UPDATE_NAMES.put("armored-paws", "Armored Paws");
        UPDATE_NAMES.put("bats-and-pots", "Bats and Pots");
        UPDATE_NAMES.put("trails-tales", "Trails & Tales");
        UPDATE_NAMES.put("the-wild-update", "The Wild Update");
        UPDATE_NAMES.put("caves-cliffs-part-ii", "Caves & Cliffs: Part II");
        UPDATE_NAMES.put("caves-cliffs-part-i", "Caves & Cliffs: Part I");
        UPDATE_NAMES.put("nether-update", "Nether Update");
        UPDATE_NAMES.put("buzzy-bees", "Buzzy Bees");
        UPDATE_NAMES.put("village-pillage", "Village & Pillage");
        UPDATE_NAMES.put("update-aquatic", "Update Aquatic");
        UPDATE_NAMES.put("world-of-color-update", "World of Color Update");
        UPDATE_NAMES.put("exploration-update", "Exploration Update");
        UPDATE_NAMES.put("frostburn-update", "Frostburn Update");
        UPDATE_NAMES.put("combat-update", "Combat Update");
        UPDATE_NAMES.put("bountiful-update", "Bountiful Update");
        UPDATE_NAMES.put("redstone-update", "Redstone Update");
    }

    private record Rule(String prefix, String slug) {
    }

    private static final List<Rule> RULES = buildRules();

    private VersionArtwork() {
    }

    private static List<Rule> buildRules() {
        List<Rule> rules = new ArrayList<>();
        // Drops de 2026 (numeración por año).
        rules.add(new Rule("26.4", "deep-freeze"));
        rules.add(new Rule("26.3", "wilderness-bound"));
        rules.add(new Rule("26.2", "chaos-cubed"));
        rules.add(new Rule("26.1", "tiny-takeover"));
        // Drops de 1.21 en adelante.
        rules.add(new Rule("1.21.11", "mounts-of-mayhem"));
        rules.add(new Rule("1.21.10", "the-copper-age"));
        rules.add(new Rule("1.21.9", "the-copper-age"));
        rules.add(new Rule("1.21.8", "chase-the-skies"));
        rules.add(new Rule("1.21.7", "chase-the-skies"));
        rules.add(new Rule("1.21.6", "chase-the-skies"));
        rules.add(new Rule("1.21.5", "spring-to-life"));
        rules.add(new Rule("1.21.4", "the-garden-awakens"));
        rules.add(new Rule("1.21.3", "bundles-of-bravery"));
        rules.add(new Rule("1.21.2", "bundles-of-bravery"));
        rules.add(new Rule("1.21.1", "tricky-trials"));
        rules.add(new Rule("1.21", "tricky-trials"));
        rules.add(new Rule("1.20.6", "armored-paws"));
        rules.add(new Rule("1.20.5", "armored-paws"));
        rules.add(new Rule("1.20.4", "bats-and-pots"));
        rules.add(new Rule("1.20.3", "bats-and-pots"));
        rules.add(new Rule("1.20", "trails-tales"));
        rules.add(new Rule("1.19", "the-wild-update"));
        rules.add(new Rule("1.18", "caves-cliffs-part-ii"));
        rules.add(new Rule("1.17", "caves-cliffs-part-i"));
        rules.add(new Rule("1.16", "nether-update"));
        rules.add(new Rule("1.15", "buzzy-bees"));
        rules.add(new Rule("1.14", "village-pillage"));
        rules.add(new Rule("1.13", "update-aquatic"));
        rules.add(new Rule("1.12", "world-of-color-update"));
        rules.add(new Rule("1.11", "exploration-update"));
        rules.add(new Rule("1.10", "frostburn-update"));
        rules.add(new Rule("1.9", "combat-update"));
        rules.add(new Rule("1.8", "bountiful-update"));
        rules.add(new Rule("1.5", "redstone-update"));
        // Primero los prefijos más largos para que 1.21.11 no caiga en 1.21.
        rules.sort(Comparator.comparingInt((Rule rule) -> rule.prefix().length()).reversed());
        return List.copyOf(rules);
    }

    private static Rule ruleFor(String versionId) {
        if (versionId == null) {
            return null;
        }
        String id = versionId.trim();
        if (id.isEmpty()) {
            return null;
        }
        for (Rule rule : RULES) {
            if (matches(id, rule.prefix())) {
                return rule;
            }
        }
        return null;
    }

    private static boolean matches(String id, String prefix) {
        if (!id.startsWith(prefix)) {
            return false;
        }
        if (id.length() == prefix.length()) {
            return true;
        }
        char next = id.charAt(prefix.length());
        return next == '.' || next == '-';
    }

    /** Nombre del update asociado a la versión, o {@code null} si no tiene arte en el archivo. */
    static String updateName(String versionId) {
        Rule rule = ruleFor(versionId);
        return rule == null ? null : UPDATE_NAMES.get(rule.slug());
    }

    /** Imagen 16:9 del update que corresponde a la versión, o {@code null} si no hay arte. */
    static Image image(String versionId) {
        Rule rule = ruleFor(versionId);
        if (rule == null) {
            return null;
        }
        return Ui.loadImage(RESOURCE_DIRECTORY + rule.slug() + ".jpg");
    }

    /**
     * Miniatura rectangular con el arte de la versión. Si no existe arte se mantiene el
     * icono de cubo dentro del mismo espacio para no desalinear las filas.
     */
    static StackPane thumbnail(String versionId, double width, double height, double radius) {
        StackPane frame = new StackPane();
        frame.getStyleClass().add("version-thumb");
        frame.setMinSize(width, height);
        frame.setPrefSize(width, height);
        frame.setMaxSize(width, height);
        frame.setAlignment(Pos.CENTER);

        Image image = image(versionId);
        String update = updateName(versionId);
        if (image != null) {
            frame.setPadding(new Insets(2));
            CoverPane cover = new CoverPane(image, 0.5, 0.44);
            cover.setRadius(Math.max(2, radius - 2));
            cover.setMinSize(0, 0);
            cover.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
            frame.getChildren().add(cover);

            if (update != null) {
                Tooltip.install(frame, new Tooltip(update));
            }
        } else {
            frame.getStyleClass().add("version-thumb-empty");
            double tileSize = Math.max(26, Math.min(height - 6, 36));
            StackPane fallback = Ui.iconTile("cube", Math.max(13, tileSize * 0.46), tileSize);
            frame.getChildren().add(fallback);
        }
        frame.setAccessibleText("Miniatura de Minecraft " + versionId
                + (update == null ? ", sin arte disponible" : ", " + update));
        return frame;
    }
}
