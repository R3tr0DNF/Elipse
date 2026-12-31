package io.github.r3tr0.elipse.ui;

import io.github.r3tr0.elipse.version.MinecraftVersion;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Catálogo oficial en filas compactas con panel de detalle. Se abre desde "Nueva instalación"
 * o desde el selector de Inicio, y conserva la navegación activa de Instalaciones.
 */
final class CatalogView {

    private static final int MAX_ROWS = 120;

    private final ElipseFxApplication app;
    private final VBox root = new VBox(14);
    private final VBox rowsBox = new VBox();
    private final VBox detailBox = new VBox(9);
    private final VBox detailFooter = new VBox();
    private final VBox detailPanel = new VBox();
    private final Map<String, HBox> rowNodes = new LinkedHashMap<>();
    private final Label countLabel = Ui.label("", "muted-small");
    private final ToggleButton releasesToggle = new ToggleButton("Releases");
    private final ToggleButton snapshotsToggle = new ToggleButton("Snapshots");
    private final TextField searchField = new TextField();
    private ScrollPane listScroll;
    private ScrollPane detailScroll;
    private boolean rowsEntrancePlayed;
    private String animatedDetailVersion;

    CatalogView(ElipseFxApplication app) {
        this.app = app;
        root.getStyleClass().add("page");
        root.setPadding(new Insets(20, 28, 16, 28));
        root.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
        root.setAlignment(Pos.TOP_CENTER);

        VBox shell = new VBox(14);
        shell.setFillWidth(true);
        shell.setMaxWidth(1440);
        shell.setMaxHeight(Double.MAX_VALUE);
        VBox.setVgrow(shell, Priority.ALWAYS);
        shell.getChildren().addAll(buildHeader(), buildToolbar(), buildColumns());
        root.getChildren().add(shell);
        refreshRows();
        refreshDetail();
    }

    Node getRoot() {
        return root;
    }

    private Node buildHeader() {
        HBox header = new HBox(12);
        header.setAlignment(Pos.CENTER_LEFT);

        Button back = new Button();
        back.getStyleClass().addAll("icon-button", "icon-button-bordered");
        back.setGraphic(Icons.icon("arrow-left", 18, "ic-text"));
        back.setTooltip(new Tooltip("Volver a instalaciones"));
        back.setAccessibleText("Volver a instalaciones");
        back.setOnAction(event -> app.showPage("instalaciones"));

        VBox titles = new VBox(3);
        titles.getChildren().addAll(
                Ui.label("Catálogo de versiones", "page-title"),
                Ui.label("Elige una versión oficial de Minecraft Java para instalar, reparar o jugar.", "page-subtitle")
        );
        int installedCount = app.installedVersions().size();
        Label installedBadge = Ui.label(
                installedCount + (installedCount == 1 ? " instalada" : " instaladas"),
                "badge badge-neutral");
        header.getChildren().addAll(back, titles, Ui.hSpacer(), installedBadge);
        return header;
    }

    private Node buildToolbar() {
        HBox toolbar = new HBox(10);
        toolbar.setAlignment(Pos.CENTER_LEFT);

        releasesToggle.getStyleClass().add("segment");
        snapshotsToggle.getStyleClass().add("segment");
        releasesToggle.setAccessibleText("Mostrar versiones release");
        snapshotsToggle.setAccessibleText("Mostrar snapshots");
        releasesToggle.setSelected(!app.catalogShowSnapshots());
        snapshotsToggle.setSelected(app.catalogShowSnapshots());
        releasesToggle.setOnAction(event -> {
            if (!releasesToggle.isSelected()) {
                releasesToggle.setSelected(true);
                return;
            }
            snapshotsToggle.setSelected(false);
            if (app.catalogShowSnapshots()) {
                app.setCatalogShowSnapshots(false);
                refreshRows();
            }
        });
        snapshotsToggle.setOnAction(event -> {
            if (!snapshotsToggle.isSelected()) {
                snapshotsToggle.setSelected(true);
                return;
            }
            releasesToggle.setSelected(false);
            if (!app.catalogShowSnapshots()) {
                app.setCatalogShowSnapshots(true);
                refreshRows();
            }
        });
        HBox segments = new HBox(releasesToggle, snapshotsToggle);
        segments.getStyleClass().add("segmented");
        toolbar.getChildren().addAll(segments, buildSearchBox(), Ui.hSpacer(), countLabel);
        return toolbar;
    }

    private Node buildSearchBox() {
        searchField.setPromptText("Buscar versión…");
        searchField.setAccessibleText("Buscar versión de Minecraft");
        searchField.getStyleClass().add("search-field");
        searchField.setText(app.catalogQuery());
        searchField.setPrefWidth(280);
        searchField.setMaxWidth(320);
        searchField.textProperty().addListener((observable, oldValue, newValue) -> {
            app.setCatalogQuery(newValue == null ? "" : newValue);
            refreshRows();
        });

        StackPane icon = new StackPane(Icons.icon("search", 16, "ic-muted"));
        icon.setAlignment(Pos.CENTER_LEFT);
        icon.setTranslateX(12);
        icon.setMouseTransparent(true);
        icon.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);

        StackPane box = new StackPane(searchField, icon);
        StackPane.setAlignment(icon, Pos.CENTER_LEFT);
        return box;
    }

    private Node buildColumns() {
        VBox listPanel = new VBox();
        listPanel.getStyleClass().addAll("panel-list", "catalog-list-panel");
        listPanel.setPadding(new Insets(6));
        listPanel.setMinWidth(0);
        listPanel.setMaxHeight(Double.MAX_VALUE);
        HBox.setHgrow(listPanel, Priority.ALWAYS);

        rowsBox.setFillWidth(true);
        listScroll = new ScrollPane(rowsBox);
        listScroll.setFitToWidth(true);
        listScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        listScroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        listScroll.getStyleClass().add("clean-scroll");
        listScroll.setMinHeight(0);
        VBox.setVgrow(listScroll, Priority.ALWAYS);
        listScroll.viewportBoundsProperty().addListener((observable, oldBounds, newBounds) -> {
            if (newBounds.getHeight() > 0) {
                Platform.runLater(this::scrollSelectedIntoView);
            }
        });
        listPanel.getChildren().add(listScroll);

        detailPanel.getStyleClass().add("detail-panel");
        detailPanel.setPadding(new Insets(16));
        detailPanel.setPrefWidth(386);
        detailPanel.setMinWidth(340);
        detailPanel.setMaxWidth(404);
        detailPanel.setMaxHeight(Double.MAX_VALUE);
        detailPanel.setSpacing(12);

        detailBox.setFillWidth(true);
        detailBox.setAlignment(Pos.CENTER);
        detailScroll = new ScrollPane(detailBox);
        detailScroll.setFitToWidth(true);
        detailScroll.setFitToHeight(true);
        detailScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        detailScroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        detailScroll.getStyleClass().add("clean-scroll");
        detailScroll.setMinHeight(0);
        VBox.setVgrow(detailScroll, Priority.ALWAYS);

        detailFooter.getStyleClass().add("detail-footer");
        detailFooter.setFillWidth(true);
        detailFooter.setMinHeight(Region.USE_PREF_SIZE);
        detailPanel.getChildren().addAll(detailScroll, detailFooter);

        HBox columns = new HBox(16, listPanel, detailPanel);
        columns.setMaxWidth(Double.MAX_VALUE);
        columns.setMaxHeight(Double.MAX_VALUE);
        VBox.setVgrow(columns, Priority.ALWAYS);
        return columns;
    }

    void refreshRows() {
        rowsBox.getChildren().clear();
        rowNodes.clear();
        if (app.versionsLoading() && app.knownVersions().isEmpty()) {
            countLabel.setText("Cargando catálogo…");
            rowsBox.getChildren().add(messageBlock("refresh", "Cargando el catálogo oficial…",
                    "Consultando el manifiesto de versiones de Minecraft."));
            return;
        }
        if (app.catalogError() != null && app.knownVersions().isEmpty()) {
            countLabel.setText("");
            Button retry = new Button("Reintentar");
            retry.getStyleClass().add("btn-ghost");
            retry.setGraphic(Icons.icon("refresh", 14, "ic-tile"));
            retry.setGraphicTextGap(6);
            retry.setOnAction(event -> app.reloadVersions());
            rowsBox.getChildren().add(messageBlock("alert", "No se pudo cargar el catálogo",
                    app.catalogError() + "\nRevisa tu conexión e inténtalo de nuevo.", retry));
            return;
        }

        boolean snapshots = app.catalogShowSnapshots();
        String query = app.catalogQuery().trim().toLowerCase(Locale.ROOT);
        List<MinecraftVersion> matching = new ArrayList<>();
        for (MinecraftVersion version : app.knownVersions()) {
            if (snapshots ? !"snapshot".equals(version.getType()) : !"release".equals(version.getType())) {
                continue;
            }
            if (!query.isEmpty() && !version.getId().toLowerCase(Locale.ROOT).contains(query)) {
                continue;
            }
            matching.add(version);
        }
        int total = matching.size();
        List<MinecraftVersion> visible = matching.size() > MAX_ROWS ? matching.subList(0, MAX_ROWS) : matching;
        countLabel.setText(total > visible.size()
                ? "Mostrando " + visible.size() + " de " + total
                : visible.size() + (snapshots ? " snapshots" : " releases"));

        if (visible.isEmpty()) {
            rowsBox.getChildren().add(messageBlock("search", "Sin resultados",
                    app.knownVersions().isEmpty()
                            ? "El catálogo aún no está disponible."
                            : "No hay versiones que coincidan con esa búsqueda."));
            return;
        }
        for (MinecraftVersion version : visible) {
            HBox row = buildVersionRow(version);
            rowNodes.put(version.getId(), row);
            rowsBox.getChildren().add(row);
        }
        if (!rowsEntrancePlayed) {
            rowsEntrancePlayed = true;
            List<Node> firstRows = new ArrayList<>(
                    rowsBox.getChildren().subList(0, Math.min(10, rowsBox.getChildren().size())));
            Ui.playStaggered(firstRows, 7, 70, 24, 190);
        }
        Platform.runLater(this::scrollSelectedIntoView);
    }

    private HBox buildVersionRow(MinecraftVersion version) {
        String id = version.getId();
        boolean installed = app.isInstalled(id);
        HBox row = new HBox(10);
        row.getStyleClass().add("version-row");
        if (id.equals(app.selectedVersion())) {
            row.getStyleClass().add("selected");
        }
        row.setAlignment(Pos.CENTER_LEFT);
        row.setMinHeight(52);
        row.setPrefHeight(52);

        VBox text = new VBox(2);
        text.setMinWidth(0);
        HBox.setHgrow(text, Priority.ALWAYS);
        text.getChildren().addAll(
                Ui.label(id, "version-id"),
                Ui.label(Ui.prettyDate(version.getReleaseTime()) + "  ·  " + Ui.typeLabel(version.getType()), "version-meta")
        );

        Label state = installed
                ? Ui.label("Instalada", "badge badge-accent badge-xs")
                : Ui.label("Disponible", "version-state-muted");
        row.getChildren().addAll(VersionArtwork.thumbnail(id, 68, 38, 8), text, Ui.hSpacer(), state);
        Ui.makeClickable(row, "Seleccionar Minecraft " + id + (installed ? ", instalada" : ", disponible"),
                () -> app.selectVersion(id));
        return row;
    }

    void refreshSelection() {
        String selected = app.selectedVersion();
        for (Map.Entry<String, HBox> entry : rowNodes.entrySet()) {
            entry.getValue().getStyleClass().remove("selected");
            if (entry.getKey().equals(selected)) {
                entry.getValue().getStyleClass().add("selected");
            }
        }
        if (detailScroll != null) {
            detailScroll.setVvalue(0);
        }
        refreshDetail();
        Platform.runLater(this::scrollSelectedIntoView);
    }

    /** Keeps the selected row visible when the catalog opens or the selection changes. */
    private void scrollSelectedIntoView() {
        if (listScroll == null) {
            return;
        }
        HBox row = rowNodes.get(app.selectedVersion());
        if (row == null) {
            return;
        }
        double viewport = listScroll.getViewportBounds().getHeight();
        double content = rowsBox.getLayoutBounds().getHeight();
        if (viewport <= 0 || content <= viewport + 0.5) {
            listScroll.setVvalue(0);
            return;
        }
        double rowTop = row.getBoundsInParent().getMinY();
        double rowHeight = row.getBoundsInParent().getHeight();
        double visibleTop = listScroll.getVvalue() * (content - viewport);
        if (rowTop >= visibleTop && rowTop + rowHeight <= visibleTop + viewport) {
            return;
        }
        double targetTop = rowTop - (viewport - rowHeight) / 2.0;
        double value = targetTop / (content - viewport);
        listScroll.setVvalue(Math.max(0.0, Math.min(1.0, value)));
    }

    void refreshDetail() {
        detailBox.getChildren().clear();
        detailFooter.getChildren().clear();
        detailFooter.setVisible(false);
        detailFooter.setManaged(false);
        String id = app.selectedVersion();
        if (id == null || id.isBlank()) {
            detailBox.getChildren().add(messageBlock("cube", "Elige una versión",
                    "Selecciona una versión del catálogo para ver sus detalles."));
            return;
        }
        if (app.versionsLoading() && app.knownVersions().isEmpty()) {
            detailBox.getChildren().add(messageBlock("cube", "Cargando catálogo…",
                    "Los detalles estarán disponibles en unos segundos."));
            return;
        }

        String previousDetail = animatedDetailVersion;
        animatedDetailVersion = id;
        boolean animateDetail = previousDetail != null && !previousDetail.equals(id);
        MinecraftVersion version = app.findKnownVersion(id);
        boolean installed = app.isInstalled(id);
        Integer requirement = app.javaRequirement(id);
        boolean busy = app.isBusy();

        HBox hero = new HBox(12);
        hero.setAlignment(Pos.CENTER_LEFT);
        hero.getChildren().add(VersionArtwork.thumbnail(id, 132, 74, 10));

        HBox titleRow = new HBox(8);
        titleRow.setAlignment(Pos.CENTER_LEFT);
        Label title = Ui.label(id, "detail-title detail-title-sm");
        title.setMinWidth(0);
        HBox.setHgrow(title, Priority.ALWAYS);
        titleRow.getChildren().addAll(title, Ui.label(
                installed ? "Instalada" : "Disponible",
                installed ? "badge badge-accent" : "badge badge-neutral"));
        String update = VersionArtwork.updateName(id);
        Label subtitle = Ui.label(
                update == null ? "Minecraft Java Edition" : "Minecraft Java Edition · " + update,
                "detail-subtitle");
        subtitle.setWrapText(true);
        VBox heading = new VBox(3, titleRow, subtitle);
        heading.setMinWidth(0);
        HBox.setHgrow(heading, Priority.ALWAYS);
        hero.getChildren().add(heading);
        detailBox.getChildren().add(hero);

        String type = version == null ? "Versión" : Ui.typeLabel(version.getType());
        String date = version == null ? "No disponible" : Ui.prettyDate(version.getReleaseTime());
        String javaText;
        if (requirement != null) {
            javaText = "Java " + requirement;
        } else if (app.isJavaRequirementLoading(id)) {
            javaText = "Consultando…";
        } else if (app.knownVersions().isEmpty() && !installed) {
            javaText = "No disponible sin conexión";
        } else {
            javaText = "No especificado";
        }

        VBox meta = new VBox();
        meta.getChildren().addAll(
                metaRow("tag", "Tipo", type + "  ·  " + date, false),
                metaRow("coffee", "Java", javaText, false),
                metaRow("download", "Estado", installed ? "Archivos listos" : "Se verifica al instalar", false),
                directoryRow()
        );
        detailBox.getChildren().add(meta);

        VBox actions = new VBox(8);
        Button primary = new Button(app.playActionText(id, false));
        primary.getStyleClass().addAll("btn-primary", "btn-wide");
        primary.setGraphic(Icons.icon(app.playActionIcon(id), 17, "ic-on-accent"));
        primary.setGraphicTextGap(8);
        primary.setMaxWidth(Double.MAX_VALUE);
        primary.setDisable(busy);
        primary.setOnAction(event -> app.launchVersion(id));

        Button secondary = new Button(installed ? "Reparar archivos" : "Solo instalar");
        secondary.getStyleClass().addAll("btn-ghost", "btn-wide");
        secondary.setGraphic(Icons.icon(installed ? "refresh" : "download", 16, "ic-muted"));
        secondary.setGraphicTextGap(8);
        secondary.setMaxWidth(Double.MAX_VALUE);
        secondary.setDisable(busy);
        secondary.setOnAction(event -> app.prepareVersion(id));
        actions.getChildren().addAll(primary, secondary);
        detailFooter.getChildren().add(actions);
        detailFooter.setVisible(true);
        detailFooter.setManaged(true);
        if (animateDetail) {
            Ui.playEntrance(detailBox, 5, 0, 160);
            Ui.playEntrance(detailFooter, 4, 20, 160);
        }
    }

    private HBox metaRow(String iconName, String key, String value, boolean last) {
        HBox row = new HBox(9);
        row.getStyleClass().add("detail-row");
        if (last) {
            row.getStyleClass().add("detail-row-last");
        }
        row.setAlignment(Pos.CENTER_LEFT);
        Label valueLabel = Ui.label(value, "detail-value");
        valueLabel.setWrapText(false);
        row.getChildren().addAll(
                Icons.icon(iconName, 16, "ic-muted"),
                Ui.label(key, "detail-key"),
                Ui.hSpacer(),
                valueLabel
        );
        return row;
    }

    private HBox directoryRow() {
        String directory = app.backend().getGameDirectory().toString();
        HBox row = new HBox(9);
        row.getStyleClass().addAll("detail-row", "detail-row-last");
        row.setAlignment(Pos.CENTER_LEFT);

        Label path = Ui.label(directory, "detail-value detail-path");
        path.setMaxWidth(150);
        path.setMinWidth(0);
        Tooltip.install(path, new Tooltip(directory));

        Button copy = new Button();
        copy.getStyleClass().addAll("icon-button", "icon-button-small");
        copy.setGraphic(Icons.icon("copy", 14, "ic-muted"));
        copy.setTooltip(new Tooltip("Copiar ruta completa"));
        copy.setAccessibleText("Copiar directorio de Minecraft");
        copy.setOnAction(event -> {
            Ui.copyToClipboard(directory);
            app.setStatus("Ruta copiada al portapapeles");
        });
        row.getChildren().addAll(
                Icons.icon("folder", 16, "ic-muted"),
                Ui.label("Directorio", "detail-key"),
                Ui.hSpacer(),
                path,
                copy
        );
        return row;
    }

    private VBox messageBlock(String iconName, String title, String detail) {
        return messageBlock(iconName, title, detail, null);
    }

    private VBox messageBlock(String iconName, String title, String detail, Button action) {
        VBox box = new VBox(10);
        box.setAlignment(Pos.CENTER);
        box.setPadding(new Insets(36, 20, 36, 20));
        Label heading = Ui.label(title, "list-title");
        Label text = Ui.label(detail, "list-sub");
        text.setWrapText(true);
        text.setAlignment(Pos.CENTER);
        text.setMaxWidth(330);
        box.getChildren().addAll(Ui.iconTileColored(iconName, "ic-muted", 22, 46), heading, text);
        if (action != null) {
            box.getChildren().add(action);
        }
        return box;
    }
}
