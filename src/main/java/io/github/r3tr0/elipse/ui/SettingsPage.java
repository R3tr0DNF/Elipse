package io.github.r3tr0.elipse.ui;

import io.github.r3tr0.elipse.config.LauncherConfig;
import io.github.r3tr0.elipse.launch.JavaInstallation;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.TextFormatter;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.UnaryOperator;

/** Ajustes globales soportados por el backend: Java, RAM, argumentos JVM y directorio. */
final class SettingsPage {

    private SettingsPage() {
    }

    static Node build(ElipseFxApplication app) {
        LauncherConfig config = app.config();
        VBox page = new VBox(14);
        page.getStyleClass().add("page");
        page.setPadding(new Insets(20, 28, 18, 28));
        page.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);

        // --- Java ---------------------------------------------------------------
        TextField javaPath = new TextField(config.getJavaPath());
        javaPath.setPromptText("Java del sistema (automático)");
        javaPath.setAccessibleText("Ruta al ejecutable de Java");
        HBox.setHgrow(javaPath, Priority.ALWAYS);
        Label javaError = errorLabel();
        Label javaLabel = Ui.label("RUTA DE JAVA (OPCIONAL)", "field-label");
        javaLabel.setLabelFor(javaPath);
        javaPath.textProperty().addListener((observable, oldValue, newValue) -> setFieldError(javaPath, javaError, null));

        Button browse = new Button("Buscar…");
        browse.getStyleClass().add("btn-ghost");
        browse.setGraphic(Icons.icon("folder", 15, "ic-muted"));
        browse.setGraphicTextGap(6);
        browse.setOnAction(event -> {
            FileChooser chooser = new FileChooser();
            chooser.setTitle("Selecciona java.exe");
            chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Java executable", "java.exe", "java"));
            var file = chooser.showOpenDialog(app.stage());
            if (file != null) {
                javaPath.setText(file.toPath().toAbsolutePath().toString());
            }
        });

        Button detect = new Button("Detectar");
        detect.getStyleClass().add("btn-ghost");
        detect.setGraphic(Icons.icon("search", 15, "ic-muted"));
        detect.setGraphicTextGap(6);

        Button automatic = new Button("Automático");
        automatic.getStyleClass().add("btn-ghost");
        automatic.setGraphic(Icons.icon("refresh", 15, "ic-muted"));
        automatic.setGraphicTextGap(6);
        automatic.setTooltip(new Tooltip("Dejar la ruta vacía para detectar y usar el Java adecuado automáticamente"));
        automatic.setAccessibleText("Usar Java automático");
        automatic.setOnAction(event -> {
            javaPath.setText("");
            app.setStatus("Java automático seleccionado. Recuerda guardar los ajustes.");
        });

        HBox javaRow = new HBox(8, javaPath, browse, detect, automatic);
        javaRow.setAlignment(Pos.CENTER_LEFT);
        VBox javaField = new VBox(5, javaLabel, javaRow, javaError);

        Label detectionSummary = Ui.label(
                "Elipse busca Java en JAVA_HOME, PATH, el registro de Windows y las carpetas habituales de JDK/JRE.",
                "form-hint");
        VBox detectedList = new VBox(6);
        detectedList.setVisible(false);
        detectedList.setManaged(false);

        detect.setOnAction(event -> {
            detect.setDisable(true);
            detect.setText("Buscando…");
            app.detectJavaInstallations(results -> {
                detect.setDisable(false);
                detect.setText("Detectar");
                populateDetected(app, javaPath, detectionSummary, detectedList, results);
            }, error -> {
                detect.setDisable(false);
                detect.setText("Detectar");
                app.showError("No se pudo detectar Java", error);
            });
        });

        VBox javaCard = settingsCard("coffee", "Java",
                "Ruta al ejecutable de Java. Si se deja vacía, Elipse detecta y usa automáticamente el Java más adecuado para cada versión de Minecraft.",
                javaField, detectionSummary, detectedList);
        VBox.setVgrow(javaCard, Priority.NEVER);

        // --- Memoria ------------------------------------------------------------
        UnaryOperator<TextFormatter.Change> digits = change ->
                change.getControlNewText().matches("\\d{0,6}") ? change : null;
        TextField minimum = new TextField(Integer.toString(config.getRamMinimum()));
        minimum.setPromptText("1024");
        minimum.setPrefWidth(170);
        minimum.setMaxWidth(170);
        minimum.setAccessibleText("Memoria mínima en megabytes");
        minimum.setTextFormatter(new TextFormatter<>(digits));
        TextField maximum = new TextField(Integer.toString(config.getRamAllocation()));
        maximum.setPromptText("4096");
        maximum.setPrefWidth(170);
        maximum.setMaxWidth(170);
        maximum.setAccessibleText("Memoria máxima en megabytes");
        maximum.setTextFormatter(new TextFormatter<>(digits));
        Label minError = errorLabel();
        Label maxError = errorLabel();
        minimum.textProperty().addListener((observable, oldValue, newValue) -> setFieldError(minimum, minError, null));
        maximum.textProperty().addListener((observable, oldValue, newValue) -> setFieldError(maximum, maxError, null));

        Label ramSummary = Ui.label("", "ram-summary");
        Runnable refreshRamSummary = () -> {
            try {
                ramSummary.setText("Máximo actual: " + Ui.formatRam(Integer.parseInt(maximum.getText().trim())));
            } catch (NumberFormatException ignored) {
                ramSummary.setText("Máximo actual: —");
            }
        };
        maximum.textProperty().addListener((observable, oldValue, newValue) -> refreshRamSummary.run());
        refreshRamSummary.run();

        VBox minGroup = fieldGroup("MÍNIMA (MB)", minimum, "Al menos 256 MB", minError);
        VBox maxGroup = fieldGroup("MÁXIMA (MB)", maximum, "Al menos 512 MB", maxError);
        HBox memoryRow = new HBox(18, minGroup, maxGroup, Ui.hSpacer(), ramSummary);
        memoryRow.setAlignment(Pos.BOTTOM_LEFT);
        VBox memoryCard = settingsCard("chip", "Memoria",
                "Memoria mínima y máxima que Elipse asigna a Minecraft. Se aplica a todas las versiones.",
                memoryRow);

        // --- Argumentos JVM -----------------------------------------------------
        TextArea jvm = new TextArea(String.join(System.lineSeparator(), config.getCustomJvmArguments()));
        jvm.setPromptText("Un argumento por línea, por ejemplo: -XX:+UseG1GC");
        jvm.setPrefRowCount(4);
        jvm.setPrefHeight(112);
        jvm.setMaxHeight(132);
        jvm.setWrapText(false);
        jvm.setAccessibleText("Argumentos JVM personalizados, uno por línea");
        jvm.getStyleClass().add("settings-textarea");
        VBox jvmCard = settingsCard("terminal", "Argumentos JVM",
                "Un argumento por línea. Elipse ya controla -Xms, -Xmx, classpath y la librería nativa; esos valores no se pueden duplicar.",
                jvm);

        // --- Directorio ---------------------------------------------------------
        String directory = app.backend().getGameDirectory().toString();
        HBox pathBox = new HBox(9);
        pathBox.getStyleClass().add("path-box");
        pathBox.setAlignment(Pos.CENTER_LEFT);
        Label pathLabel = Ui.label(directory, "path-text");
        pathLabel.setMinWidth(0);
        pathLabel.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(pathLabel, Priority.ALWAYS);
        Tooltip.install(pathLabel, new Tooltip(directory));
        Button copyPath = new Button();
        copyPath.getStyleClass().addAll("icon-button", "icon-button-small");
        copyPath.setGraphic(Icons.icon("copy", 14, "ic-muted"));
        copyPath.setTooltip(new Tooltip("Copiar ruta completa"));
        copyPath.setAccessibleText("Copiar ruta del directorio de Minecraft");
        copyPath.setOnAction(event -> {
            Ui.copyToClipboard(directory);
            app.setStatus("Ruta copiada al portapapeles");
        });
        pathBox.getChildren().addAll(Icons.icon("folder", 16, "ic-muted"), pathLabel, copyPath);

        HBox scopeNote = new HBox(9);
        scopeNote.getStyleClass().add("info-strip");
        scopeNote.setAlignment(Pos.TOP_LEFT);
        Label scopeText = Ui.label(
                "Alcance actual: Elipse todavía no guarda resolución ni directorios independientes por instalación. Esta pantalla solo expone Java, RAM y argumentos JVM globales.",
                "info-text");
        scopeText.setWrapText(true);
        HBox.setHgrow(scopeText, Priority.ALWAYS);
        scopeNote.getChildren().addAll(Icons.icon("info", 16, "ic-tile"), scopeText);

        VBox dirCard = settingsCard("folder", "Directorio de Minecraft",
                "Carpeta global donde se descargan y ejecutan todas las versiones.",
                pathBox, scopeNote);

        // --- Guardar ------------------------------------------------------------
        Button save = new Button("Guardar ajustes");
        save.getStyleClass().add("btn-primary");
        save.setGraphic(Icons.icon("check", 16, "ic-on-accent"));
        save.setGraphicTextGap(8);
        save.setOnAction(event -> {
            String pathMessage = validateJavaPath(javaPath.getText());
            int min = 0;
            int max = 0;
            String minMessage = null;
            String maxMessage = null;
            try {
                min = Integer.parseInt(minimum.getText().trim());
                if (min < 256) {
                    minMessage = "La memoria mínima debe ser de al menos 256 MB.";
                }
            } catch (NumberFormatException error) {
                minMessage = "Escribe un número entero (mínimo 256 MB).";
            }
            try {
                max = Integer.parseInt(maximum.getText().trim());
                if (max < 512) {
                    maxMessage = "La memoria máxima debe ser de al menos 512 MB.";
                }
            } catch (NumberFormatException error) {
                maxMessage = "Escribe un número entero (mínimo 512 MB).";
            }
            if (minMessage == null && maxMessage == null && min > max) {
                maxMessage = "Debe ser mayor o igual que la memoria mínima (" + min + " MB).";
            }
            setFieldError(javaPath, javaError, pathMessage);
            setFieldError(minimum, minError, minMessage);
            setFieldError(maximum, maxError, maxMessage);
            if (pathMessage != null) {
                javaPath.requestFocus();
                return;
            }
            if (minMessage != null) {
                minimum.requestFocus();
                return;
            }
            if (maxMessage != null) {
                maximum.requestFocus();
                return;
            }
            try {
                List<String> arguments = jvm.getText().lines().map(String::trim).filter(line -> !line.isBlank()).toList();
                app.applySettings(javaPath.getText(), min, max, arguments);
            } catch (Exception error) {
                app.showError("No se pudieron guardar los ajustes", error);
            }
        });

        VBox titleBox = new VBox(3);
        titleBox.getChildren().addAll(
                Ui.label("Ajustes", "page-title"),
                Ui.label("Configuración global para Java, memoria y argumentos de inicio.", "page-subtitle")
        );
        HBox header = new HBox(12, titleBox, Ui.hSpacer(), save);
        header.setAlignment(Pos.CENTER_LEFT);
        header.setMaxWidth(1040);
        StackPane headerWrap = new StackPane(header);
        headerWrap.setAlignment(Pos.CENTER);
        headerWrap.setMaxWidth(Double.MAX_VALUE);

        VBox content = new VBox(14);
        content.setMaxWidth(1040);
        content.getChildren().addAll(javaCard, memoryCard, jvmCard, dirCard);
        StackPane wrapper = new StackPane(content);
        wrapper.setAlignment(Pos.TOP_CENTER);
        wrapper.setMaxWidth(Double.MAX_VALUE);
        ScrollPane scroll = new ScrollPane(wrapper);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        scroll.getStyleClass().addAll("clean-scroll", "page-scroll");
        scroll.setMinHeight(0);
        VBox.setVgrow(scroll, Priority.ALWAYS);

        page.getChildren().addAll(headerWrap, scroll);
        return page;
    }

    private static Label errorLabel() {
        Label label = Ui.label("", "field-error");
        label.setWrapText(true);
        label.setVisible(false);
        label.setManaged(false);
        return label;
    }

    private static void setFieldError(TextField field, Label error, String message) {
        boolean invalid = message != null && !message.isBlank();
        error.setText(invalid ? message : "");
        error.setVisible(invalid);
        error.setManaged(invalid);
        if (invalid) {
            if (!field.getStyleClass().contains("field-invalid")) {
                field.getStyleClass().add("field-invalid");
            }
        } else {
            field.getStyleClass().remove("field-invalid");
        }
    }

    private static String validateJavaPath(String raw) {
        String value = raw == null ? "" : raw.trim();
        if (value.isEmpty()) {
            return null;
        }
        final Path path;
        try {
            path = Path.of(value);
        } catch (RuntimeException error) {
            return "La ruta contiene caracteres no válidos.";
        }
        if (!path.isAbsolute() || !Files.isRegularFile(path)) {
            return "Usa una ruta absoluta a un archivo java.exe existente.";
        }
        return null;
    }

    private static void populateDetected(ElipseFxApplication app, TextField javaPath, Label summary,
                                         VBox detectedList, List<JavaInstallation> results) {
        detectedList.getChildren().clear();
        if (results == null || results.isEmpty()) {
            summary.setText("No se detectaron instalaciones de Java en las rutas habituales.");
            detectedList.setVisible(false);
            detectedList.setManaged(false);
            app.setStatus("No se detectaron instalaciones de Java.");
            return;
        }
        summary.setText("Se detectaron " + results.size()
                + (results.size() == 1 ? " instalación." : " instalaciones.") + " Elige una para usarla:");
        for (JavaInstallation java : results) {
            HBox row = new HBox(9);
            row.getStyleClass().add("detected-row");
            row.setAlignment(Pos.CENTER_LEFT);

            VBox text = new VBox(2);
            text.setMinWidth(0);
            text.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(text, Priority.ALWAYS);
            Label titleLabel = Ui.label(java.displayName(), "detected-title");
            String pathText = java.executable().toString();
            Label pathLabel = Ui.label(pathText, "detected-path");
            pathLabel.setMinWidth(0);
            pathLabel.setMaxWidth(Double.MAX_VALUE);
            Tooltip.install(pathLabel, new Tooltip(pathText));
            text.getChildren().addAll(titleLabel, pathLabel);

            Button use = new Button("Usar");
            use.getStyleClass().add("link-button");
            use.setOnAction(event -> {
                javaPath.setText(pathText);
                app.setStatus("Java seleccionado. Recuerda guardar los ajustes.");
            });
            row.getChildren().addAll(Icons.icon("coffee", 15, "ic-muted"), text, use);
            detectedList.getChildren().add(row);
        }
        detectedList.setVisible(true);
        detectedList.setManaged(true);
        app.setStatus("Se detectaron " + results.size() + " instalaciones de Java.");
    }

    private static VBox fieldGroup(String labelText, TextField field, String hint, Label error) {
        Label label = Ui.label(labelText, "field-label");
        label.setLabelFor(field);
        Label help = Ui.label(hint, "form-hint");
        return new VBox(5, label, field, help, error);
    }

    private static VBox settingsCard(String iconName, String title, String description, Node... content) {
        VBox card = new VBox(12);
        card.getStyleClass().add("settings-card");
        card.setMaxWidth(Double.MAX_VALUE);

        HBox header = new HBox(11);
        header.setAlignment(Pos.TOP_LEFT);
        VBox text = new VBox(2);
        HBox.setHgrow(text, Priority.ALWAYS);
        Label descriptionLabel = Ui.label(description, "settings-desc");
        descriptionLabel.setWrapText(true);
        text.getChildren().addAll(Ui.label(title, "section-title"), descriptionLabel);
        header.getChildren().addAll(Ui.iconTile(iconName, 18, 38), text);

        card.getChildren().add(header);
        card.getChildren().addAll(content);
        return card;
    }
}
