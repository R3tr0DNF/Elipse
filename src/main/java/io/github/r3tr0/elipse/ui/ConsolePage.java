package io.github.r3tr0.elipse.ui;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/** Consola de sesión: salida acumulada del launcher y de los procesos iniciados desde Elipse. */
final class ConsolePage {

    private ConsolePage() {
    }

    static Node build(ElipseFxApplication app) {
        VBox page = new VBox(14);
        page.getStyleClass().add("page");
        page.setPadding(new Insets(20, 28, 18, 28));
        page.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);

        VBox titles = new VBox(3);
        titles.getChildren().addAll(
                Ui.label("Consola", "page-title"),
                Ui.label("Registro completo de esta sesión: descargas, verificación, argumentos, Java y salida de Minecraft.", "page-subtitle")
        );

        Button clear = new Button("Limpiar");
        clear.getStyleClass().add("btn-ghost");
        clear.setGraphic(Icons.icon("trash", 15, "ic-muted"));
        clear.setGraphicTextGap(6);
        clear.setOnAction(event -> app.clearConsole());

        Button copy = new Button("Copiar logs");
        copy.getStyleClass().add("btn-ghost");
        copy.setGraphic(Icons.icon("copy", 15, "ic-muted"));
        copy.setGraphicTextGap(6);
        copy.setOnAction(event -> app.copyConsoleLogs());

        Button export = new Button("Exportar…");
        export.getStyleClass().add("btn-ghost");
        export.setGraphic(Icons.icon("download", 15, "ic-muted"));
        export.setGraphicTextGap(6);
        export.setOnAction(event -> app.exportConsoleLogs());

        HBox header = new HBox(8, titles, Ui.hSpacer(), clear, copy, export);
        header.setAlignment(Pos.CENTER_LEFT);

        VBox panel = new VBox();
        panel.getStyleClass().add("console-panel");
        panel.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
        VBox.setVgrow(panel, Priority.ALWAYS);

        HBox panelBar = new HBox(9);
        panelBar.getStyleClass().add("console-bar");
        panelBar.setAlignment(Pos.CENTER_LEFT);
        panelBar.setPadding(new Insets(10, 14, 10, 14));
        Label session = Ui.label("Sesión actual", "console-session");
        Region dot = new Region();
        dot.getStyleClass().add("status-dot");
        Label count = Ui.label("", "console-meta");
        panelBar.getChildren().addAll(dot, session, Ui.hSpacer(), Icons.icon("terminal", 14, "ic-muted"), count);

        Region divider = new Region();
        divider.getStyleClass().add("divider");
        divider.setMinHeight(1);
        divider.setPrefHeight(1);
        divider.setMaxHeight(1);

        TextArea area = new TextArea();
        area.setEditable(false);
        area.setWrapText(false);
        area.setAccessibleText("Salida de consola de la sesión actual");
        area.getStyleClass().add("console-output");
        area.setMaxHeight(Double.MAX_VALUE);
        VBox.setVgrow(area, Priority.ALWAYS);

        panel.getChildren().addAll(panelBar, divider, area);
        page.getChildren().addAll(header, panel);
        app.attachConsole(area, count);
        return page;
    }
}
