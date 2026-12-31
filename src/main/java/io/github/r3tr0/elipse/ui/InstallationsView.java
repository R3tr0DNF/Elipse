package io.github.r3tr0.elipse.ui;

import io.github.r3tr0.elipse.config.LauncherConfig;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.image.Image;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Instalaciones: lista de versiones vanilla presentes en el directorio global y panel de
 * detalle de la versión seleccionada. No simula instancias independientes.
 */
final class InstallationsView {

    private static final double CONTENT_MAX_WIDTH = 1440;
    private static final double DETAIL_MAX_WIDTH = 1180;
    private static final double ACTIONS_MAX_WIDTH = 420;

    private final ElipseFxApplication app;
    private final VBox root = new VBox();
    private final VBox detailHost = new VBox(10);
    private final VBox detailBody = new VBox();
    private final Map<String, HBox> cardsById = new HashMap<>();
    private ScrollPane listScroll;
    private ScrollPane detailScroll;
    private VBox listBox;
    private String shownVersion;
    private String animatedDetailVersion;

    InstallationsView(ElipseFxApplication app) {
        this.app = app;
        root.getStyleClass().add("page");
        root.setPadding(new Insets(20, 28, 18, 28));
        root.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
        root.setAlignment(Pos.TOP_CENTER);

        VBox shell = new VBox(16);
        shell.setFillWidth(true);
        shell.setMaxWidth(CONTENT_MAX_WIDTH);
        shell.setMaxHeight(Double.MAX_VALUE);
        VBox.setVgrow(shell, Priority.ALWAYS);

        HBox header = new HBox(12);
        header.setAlignment(Pos.CENTER_LEFT);
        VBox titles = new VBox(3);
        titles.getChildren().addAll(
                Ui.label("Tus instalaciones", "page-title"),
                Ui.label("Versiones de Minecraft instaladas en este equipo. Comparten la carpeta global de Minecraft.", "page-subtitle")
        );
        Button add = new Button("Nueva instalación");
        add.getStyleClass().add("btn-ghost");
        add.setGraphic(Icons.icon("plus", 16, "ic-tile"));
        add.setGraphicTextGap(7);
        add.setOnAction(event -> app.openCatalog());
        header.getChildren().addAll(titles, Ui.hSpacer(), add);
        shell.getChildren().add(header);

        List<String> installed = app.orderedInstalledVersions();
        if (installed.isEmpty()) {
            VBox empty = new VBox(13);
            empty.getStyleClass().add("empty-panel");
            empty.setAlignment(Pos.CENTER);
            empty.setMaxWidth(Double.MAX_VALUE);
            empty.setMaxHeight(Double.MAX_VALUE);
            empty.setPadding(new Insets(34));
            Label title = Ui.label("Todavía no tienes instalaciones", "empty-title");
            Label description = Ui.label(
                    "Elige una versión oficial en el catálogo. Elipse descargará y verificará los archivos la primera vez que juegues.",
                    "empty-desc");
            description.setWrapText(true);
            description.setMaxWidth(460);
            description.setAlignment(Pos.CENTER);
            Button explore = new Button("Explorar catálogo");
            explore.getStyleClass().add("btn-primary");
            explore.setGraphic(Icons.icon("download", 16, "ic-on-accent"));
            explore.setGraphicTextGap(8);
            explore.setOnAction(event -> app.openCatalog());
            empty.getChildren().addAll(Ui.iconTile("cube", 30, 62), title, description, explore);
            VBox.setVgrow(empty, Priority.ALWAYS);
            shell.getChildren().add(empty);
            root.getChildren().add(shell);
            return;
        }

        shownVersion = installed.contains(app.selectedVersion()) ? app.selectedVersion() : installed.get(0);

        VBox left = new VBox();
        left.setPrefWidth(324);
        left.setMinWidth(286);
        left.setMaxWidth(344);
        left.setMaxHeight(Double.MAX_VALUE);
        listBox = new VBox(8);
        listBox.setFillWidth(true);
        for (String id : installed) {
            HBox card = buildInstallationCard(id);
            cardsById.put(id, card);
            listBox.getChildren().add(card);
        }
        listScroll = new ScrollPane(listBox);
        listScroll.setFitToWidth(true);
        listScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        listScroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        listScroll.getStyleClass().add("clean-scroll");
        VBox.setVgrow(listScroll, Priority.ALWAYS);
        listScroll.viewportBoundsProperty().addListener((observable, oldBounds, newBounds) -> {
            if (newBounds.getHeight() > 0) {
                Platform.runLater(this::scrollSelectedIntoView);
            }
        });
        left.getChildren().add(listScroll);

        detailHost.getStyleClass().add("detail-panel");
        detailHost.setPadding(new Insets(16));
        detailHost.setMaxWidth(Double.MAX_VALUE);
        detailHost.setMaxHeight(Double.MAX_VALUE);
        HBox.setHgrow(detailHost, Priority.ALWAYS);

        detailBody.setFillWidth(true);
        detailBody.setAlignment(Pos.CENTER);
        detailScroll = new ScrollPane(detailBody);
        detailScroll.setFitToWidth(true);
        detailScroll.setFitToHeight(true);
        detailScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        detailScroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        detailScroll.getStyleClass().add("clean-scroll");
        detailScroll.setMinHeight(0);
        VBox.setVgrow(detailScroll, Priority.ALWAYS);
        detailHost.getChildren().add(detailScroll);

        HBox columns = new HBox(18, left, detailHost);
        columns.setMaxWidth(Double.MAX_VALUE);
        columns.setMaxHeight(Double.MAX_VALUE);
        VBox.setVgrow(columns, Priority.ALWAYS);
        shell.getChildren().add(columns);
        root.getChildren().add(shell);

        refreshSelection();
        Ui.playStaggered(listBox.getChildren(), 8, 70, 30, 200);
    }

    Node getRoot() {
        return root;
    }

    /** Synchronises card highlighting and detail content with the launcher's selected version. */
    void refreshSelection() {
        List<String> installed = app.orderedInstalledVersions();
        if (installed.isEmpty() || detailHost == null) {
            return;
        }
        if (!installed.contains(shownVersion) || installed.contains(app.selectedVersion())) {
            shownVersion = app.selectedVersion();
            if (!installed.contains(shownVersion)) {
                shownVersion = installed.get(0);
            }
        }
        for (Map.Entry<String, HBox> entry : cardsById.entrySet()) {
            entry.getValue().getStyleClass().remove("selected");
            if (entry.getKey().equals(shownVersion)) {
                entry.getValue().getStyleClass().add("selected");
            }
        }
        rebuildDetail();
        Platform.runLater(this::scrollSelectedIntoView);
    }

    /** Keeps the highlighted installation visible inside the scrollable list. */
    private void scrollSelectedIntoView() {
        if (listScroll == null || listBox == null || shownVersion == null) {
            return;
        }
        HBox card = cardsById.get(shownVersion);
        if (card == null) {
            return;
        }
        double viewport = listScroll.getViewportBounds().getHeight();
        double content = listBox.getLayoutBounds().getHeight();
        if (viewport <= 0 || content <= viewport + 0.5) {
            listScroll.setVvalue(0);
            return;
        }
        double cardTop = card.getBoundsInParent().getMinY();
        double cardHeight = card.getBoundsInParent().getHeight();
        double visibleTop = listScroll.getVvalue() * (content - viewport);
        if (cardTop >= visibleTop && cardTop + cardHeight <= visibleTop + viewport) {
            return;
        }
        double targetTop = cardTop - (viewport - cardHeight) / 2.0;
        double value = targetTop / (content - viewport);
        listScroll.setVvalue(Math.max(0.0, Math.min(1.0, value)));
    }

    /** Rebuilds only the detail panel, used when the required Java runtime finishes loading. */
    void refreshDetail() {
        if (shownVersion != null && !cardsById.isEmpty()) {
            rebuildDetail();
        }
    }

    private HBox buildInstallationCard(String id) {
        HBox card = new HBox(11);
        card.getStyleClass().addAll("list-card", "install-card");
        card.setAlignment(Pos.CENTER_LEFT);
        card.setMinHeight(62);
        card.setPrefHeight(62);
        card.setMaxWidth(Double.MAX_VALUE);

        Integer requirement = app.javaRequirement(id);
        String subtitle = "Vanilla" + (requirement == null ? "" : " · Java " + requirement);
        VBox text = new VBox(2);
        text.setMinWidth(0);
        HBox.setHgrow(text, Priority.ALWAYS);
        text.getChildren().addAll(Ui.label(id, "list-title"), Ui.label(subtitle, "list-sub"));

        card.getChildren().addAll(
                VersionArtwork.thumbnail(id, 68, 38, 9),
                text,
                Icons.icon("chevron-right", 16, "ic-dim")
        );
        Ui.makeClickable(card, "Seleccionar instalación de Minecraft " + id, () -> app.selectInstallation(id));
        Ui.addHoverLift(card, -1.5);
        return card;
    }

    private void rebuildDetail() {
        detailBody.getChildren().clear();
        String id = shownVersion;
        if (id == null || id.isBlank()) {
            return;
        }
        String previousDetail = animatedDetailVersion;
        animatedDetailVersion = id;
        boolean animateDetail = previousDetail != null && !previousDetail.equals(id);
        Integer requirement = app.javaRequirement(id);
        LauncherConfig config = app.config();
        boolean busy = app.isBusy();

        HBox layout = new HBox(22);
        layout.setAlignment(Pos.TOP_LEFT);
        layout.setFillHeight(false);
        layout.setMaxWidth(DETAIL_MAX_WIDTH);

        Image image = VersionArtwork.image(id);
        if (image == null) {
            image = Ui.loadImage("/images/banner-installations.png");
        }
        if (image != null) {
            CoverPane cover = new CoverPane(image, 0.5, 0.5);
            cover.setRadius(10);
            cover.setMinSize(0, 0);
            cover.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
            StackPane media = new StackPane(cover);
            media.getStyleClass().add("detail-media");
            media.setMinSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
            media.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
            media.prefWidthProperty().bind(Bindings.createDoubleBinding(() -> {
                double width = layout.getWidth() > 0
                        ? layout.getWidth()
                        : Math.max(420, detailHost.getWidth() - 32);
                double mediaWidth = Math.max(220, Math.min(440, width * 0.38));
                return mediaWidth + 8;
            }, layout.widthProperty(), detailHost.widthProperty()));
            media.prefHeightProperty().bind(Bindings.createDoubleBinding(() -> {
                double width = layout.getWidth() > 0
                        ? layout.getWidth()
                        : Math.max(420, detailHost.getWidth() - 32);
                double mediaWidth = Math.max(220, Math.min(440, width * 0.38));
                return mediaWidth * 9.0 / 16.0 + 8;
            }, layout.widthProperty(), detailHost.widthProperty()));
            layout.getChildren().add(media);
        }

        VBox info = new VBox(13);
        info.setMinWidth(0);
        HBox.setHgrow(info, Priority.ALWAYS);

        String update = VersionArtwork.updateName(id);
        String subtitle = update == null ? "Minecraft Java Edition" : "Minecraft Java Edition · " + update;
        HBox header = new HBox(12);
        header.setAlignment(Pos.CENTER_LEFT);
        VBox titles = new VBox(2);
        titles.setMinWidth(0);
        HBox.setHgrow(titles, Priority.ALWAYS);
        Label title = Ui.label("Minecraft " + id, "detail-title detail-title-sm");
        title.setWrapText(true);
        Label subtitleLabel = Ui.label(subtitle, "detail-subtitle");
        subtitleLabel.setWrapText(true);
        titles.getChildren().addAll(title, subtitleLabel);
        header.getChildren().addAll(
                Ui.iconTile("cube", 22, 46),
                titles,
                Ui.label("Vanilla", "badge badge-accent")
        );
        info.getChildren().add(header);

        VBox rows = new VBox();
        rows.getChildren().addAll(
                detailRow("tag", "Versión", id, false),
                detailRow("coffee", "Java", requirement == null ? "No especificado" : "Java " + requirement, false),
                detailRow("chip", "RAM", Ui.formatRam(config.getRamAllocation()) + " (máx.)", true)
        );
        info.getChildren().add(rows);

        VBox actions = new VBox(8);
        actions.setMaxWidth(ACTIONS_MAX_WIDTH);
        Button play = new Button(app.playActionText(id, false));
        play.getStyleClass().addAll("btn-primary", "btn-wide", "btn-tall");
        play.setGraphic(Icons.icon(app.playActionIcon(id), 18, "ic-on-accent"));
        play.setGraphicTextGap(9);
        play.setMaxWidth(Double.MAX_VALUE);
        play.setDisable(busy);
        play.setAccessibleText("Iniciar Minecraft " + id);
        play.setOnAction(event -> app.launchVersion(id));
        actions.getChildren().add(play);

        HBox secondary = new HBox(8);
        Button repair = new Button("Reparar archivos");
        repair.getStyleClass().addAll("btn-ghost", "btn-small");
        repair.setGraphic(Icons.icon("refresh", 14, "ic-muted"));
        repair.setGraphicTextGap(6);
        repair.setDisable(busy);
        repair.setOnAction(event -> app.prepareVersion(id));
        Button catalog = new Button("Ver en catálogo");
        catalog.getStyleClass().addAll("btn-ghost", "btn-small");
        catalog.setGraphic(Icons.icon("search", 14, "ic-muted"));
        catalog.setGraphicTextGap(6);
        catalog.setOnAction(event -> {
            app.selectVersion(id);
            app.openCatalog();
        });
        HBox.setHgrow(repair, Priority.ALWAYS);
        HBox.setHgrow(catalog, Priority.ALWAYS);
        repair.setMaxWidth(Double.MAX_VALUE);
        catalog.setMaxWidth(Double.MAX_VALUE);
        secondary.getChildren().addAll(repair, catalog);
        actions.getChildren().add(secondary);

        Label note = Ui.label(
                "Usa la configuración global de Java y RAM. Las instalaciones independientes aún no están disponibles.",
                "footnote");
        note.setWrapText(true);
        actions.getChildren().add(note);
        info.getChildren().add(actions);

        layout.getChildren().add(info);
        detailBody.getChildren().add(layout);

        if (animateDetail) {
            Ui.playEntrance(layout, 6, 0, 170);
        }
    }

    private HBox detailRow(String iconName, String key, String value, boolean last) {
        HBox row = new HBox(10);
        row.getStyleClass().add("detail-row");
        if (last) {
            row.getStyleClass().add("detail-row-last");
        }
        row.setAlignment(Pos.CENTER_LEFT);
        row.getChildren().addAll(
                Icons.icon(iconName, 17, "ic-muted"),
                Ui.label(key, "detail-key"),
                Ui.hSpacer(),
                Ui.label(value, "detail-value")
        );
        return row;
    }
}
