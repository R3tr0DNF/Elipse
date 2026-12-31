package io.github.r3tr0.elipse.ui;

import io.github.r3tr0.elipse.profile.PlayerProfile;
import io.github.r3tr0.elipse.profile.ProfileAvatarService;
import io.github.r3tr0.elipse.version.MinecraftVersion;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.image.Image;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.TextAlignment;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * First-run setup shown when Elipse has no real user profile yet. Asks for the local
 * username and the preferred Minecraft version, then hands over to the main menu.
 */
final class OnboardingView {

    private static final int MAX_OFFERED_VERSIONS = 8;

    private record VersionOption(String id, String meta, boolean installed) {
    }

    private final ElipseFxApplication app;
    private final PlayerProfile previewProfile = new PlayerProfile("Player");
    private final StackPane root = new StackPane();
    private final TextField usernameField = new TextField();
    private final Label usernameError = Ui.label("", "field-error");
    private final ProfileAvatar previewAvatar;
    private final StackPane versionPanel = new StackPane();
    private final VBox versionList = new VBox(5);
    private final Map<String, HBox> versionRows = new LinkedHashMap<>();
    private final Button submitButton = new Button("Empezar");

    private List<VersionOption> offeredVersions = List.of();
    private String selectedVersion = "";
    private String previewAvatarKey = "";
    private boolean submitting;

    OnboardingView(ElipseFxApplication app) {
        this.app = app;
        this.previewAvatar = new ProfileAvatar(previewProfile, 54, 13, app.avatarService());
        build();
        previewAvatarKey = avatarKey(previewProfile);
        onCatalogUpdated();
    }

    Node root() {
        return root;
    }

    // ----------------------------------------------------------------------------- layout

    private void build() {
        root.getStyleClass().add("onboarding-root");

        HBox card = new HBox();
        card.getStyleClass().add("onboarding-card");
        card.setPrefWidth(944);
        card.setMaxWidth(944);
        card.setMinHeight(Region.USE_PREF_SIZE);
        card.setMaxHeight(Region.USE_PREF_SIZE);
        card.setFillHeight(true);
        card.getChildren().addAll(buildVisual(), buildForm());

        StackPane.setAlignment(card, Pos.CENTER);
        StackPane.setMargin(card, new Insets(16, 20, 18, 20));
        root.getChildren().add(card);
    }

    private StackPane buildVisual() {
        StackPane visual = new StackPane();
        visual.getStyleClass().add("onboarding-visual");
        visual.setMinWidth(336);
        visual.setPrefWidth(336);
        visual.setMaxWidth(336);
        visual.setMinHeight(480);

        Image background = Ui.loadImage("/images/banner-home.png");
        if (background != null) {
            CoverPane cover = new CoverPane(background, 0.42, 0.34);
            cover.enableDrift();
            cover.setMouseTransparent(true);
            visual.getChildren().add(cover);
        }
        Region shade = new Region();
        shade.getStyleClass().add("onboarding-visual-shade");
        shade.setMouseTransparent(true);
        visual.getChildren().add(shade);

        HBox brand = new HBox(9);
        brand.setAlignment(Pos.CENTER_LEFT);
        brand.getChildren().addAll(Icons.logo(26), Ui.label("Elipse", "onboarding-brand"));

        Label eyebrow = Ui.label("MINECRAFT JAVA · PRIMER INICIO", "onboarding-eyebrow");
        Label title = Ui.label("Tu Minecraft,\nlisto para empezar.", "onboarding-visual-title");
        Label subtitle = Ui.label(
                "Elige tu nombre y la versión con la que quieres arrancar. Elipse prepara el resto.",
                "onboarding-visual-sub");
        subtitle.setWrapText(true);
        subtitle.setMaxWidth(284);
        VBox texts = new VBox(8, eyebrow, title, subtitle);

        VBox features = new VBox(9,
                feature("user", "Perfil local listo para jugar"),
                feature("layers", "Versiones oficiales de Minecraft"),
                feature("check-circle", "Podrás cambiar todo cuando quieras"));
        VBox.setMargin(features, new Insets(20, 0, 0, 0));

        VBox copy = new VBox();
        copy.setPadding(new Insets(26, 26, 24, 26));
        copy.getChildren().addAll(brand, Ui.vSpacer(), texts, features);
        visual.getChildren().add(copy);

        Rectangle clip = new Rectangle();
        clip.setArcWidth(36);
        clip.setArcHeight(36);
        clip.widthProperty().bind(visual.widthProperty());
        clip.heightProperty().bind(visual.heightProperty());
        visual.setClip(clip);
        return visual;
    }

    private static HBox feature(String iconName, String text) {
        HBox row = new HBox(9);
        row.setAlignment(Pos.CENTER_LEFT);
        row.getChildren().addAll(Icons.icon(iconName, 15, "ic-success"), Ui.label(text, "onboarding-feature"));
        return row;
    }

    private VBox buildForm() {
        VBox form = new VBox(11);
        form.getStyleClass().add("onboarding-form");
        form.setPadding(new Insets(24, 28, 24, 28));
        form.setMinWidth(0);
        form.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(form, Priority.ALWAYS);

        HBox badgeRow = new HBox(Ui.label("PRIMER INICIO", "badge", "badge-accent"));
        badgeRow.setAlignment(Pos.CENTER_LEFT);
        Label title = Ui.label("Crea tu perfil", "onboarding-title");
        Label subtitle = Ui.label(
                "Este nombre se usará para jugar sin conexión. Podrás añadir más perfiles y cambiar la versión después.",
                "onboarding-subtitle");
        subtitle.setWrapText(true);
        VBox heading = new VBox(5, badgeRow, title, subtitle);

        Label nameLabel = Ui.label("NOMBRE DE USUARIO", "field-label");
        usernameField.getStyleClass().add("onboarding-field");
        usernameField.setPromptText("Por ejemplo: Steve");
        usernameField.setAccessibleText("Nombre de usuario");
        usernameField.setAccessibleHelp("De 3 a 16 letras, números o guiones bajos, sin espacios.");
        usernameField.setMaxWidth(Double.MAX_VALUE);
        nameLabel.setLabelFor(usernameField);
        VBox fieldBox = new VBox(5, nameLabel, usernameField);
        fieldBox.setMinWidth(0);
        HBox.setHgrow(fieldBox, Priority.ALWAYS);
        HBox identity = new HBox(13, previewAvatar, fieldBox);
        identity.setAlignment(Pos.CENTER_LEFT);

        usernameError.setMinHeight(15);
        usernameError.setMaxWidth(Double.MAX_VALUE);
        usernameError.setWrapText(true);

        HBox versionHeader = new HBox(8,
                Ui.label("VERSIÓN INICIAL", "field-label"),
                Ui.hSpacer(),
                Ui.label("Podrás cambiarla después", "form-hint"));
        versionHeader.setAlignment(Pos.CENTER_LEFT);

        versionPanel.getStyleClass().add("onboarding-versions-panel");
        versionPanel.setMinHeight(190);
        versionPanel.setPrefHeight(190);
        versionPanel.setMaxHeight(190);
        versionPanel.setAlignment(Pos.CENTER);

        HBox footer = new HBox(12);
        footer.setAlignment(Pos.CENTER_LEFT);
        Label note = Ui.label("Se guarda en tu equipo.", "footnote");
        HBox.setHgrow(note, Priority.ALWAYS);
        submitButton.getStyleClass().addAll("btn-primary", "btn-tall");
        submitButton.setGraphic(Icons.icon("arrow-right", 17, "ic-on-accent"));
        submitButton.setGraphicTextGap(9);
        submitButton.setDefaultButton(true);
        submitButton.setOnAction(event -> submit());
        footer.getChildren().addAll(note, submitButton);

        usernameField.textProperty().addListener((observable, oldValue, newValue) -> {
            clearUsernameError();
            String trimmed = newValue == null ? "" : newValue.trim();
            previewProfile.setUsername(trimmed.isEmpty() ? "Player" : trimmed);
            refreshPreviewIfNeeded();
        });
        usernameField.setOnAction(event -> submit());

        form.getChildren().addAll(heading, identity, usernameError, versionHeader, versionPanel, footer);
        return form;
    }

    // ----------------------------------------------------------------------------- versions

    void onCatalogUpdated() {
        if (submitting) {
            return;
        }
        List<VersionOption> options = buildVersionOptions();
        if (!options.isEmpty()) {
            offeredVersions = options;
            boolean stillOffered = options.stream().anyMatch(option -> option.id().equals(selectedVersion));
            if (!stillOffered) {
                String preferred = app.selectedVersion();
                selectedVersion = options.stream()
                        .map(VersionOption::id)
                        .filter(id -> id.equals(preferred))
                        .findFirst()
                        .orElse(options.get(0).id());
            }
            renderVersionRows();
        } else if (app.versionsLoading()) {
            offeredVersions = List.of();
            selectedVersion = "";
            showVersionState("Cargando versiones disponibles…", "refresh", false);
        } else {
            offeredVersions = List.of();
            selectedVersion = "";
            showVersionState(
                    "No se pudo consultar el catálogo oficial. Podrás elegir la versión cuando recuperes la conexión.",
                    "alert",
                    true);
        }
        updateSubmitState();
    }

    private List<VersionOption> buildVersionOptions() {
        List<VersionOption> options = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (MinecraftVersion version : app.knownVersions()) {
            if (!"release".equals(version.getType())) {
                continue;
            }
            String id = version.getId();
            if (id == null || id.isBlank() || !seen.add(id)) {
                continue;
            }
            options.add(new VersionOption(id, "Release · " + Ui.prettyDate(version.getReleaseTime()), app.isInstalled(id)));
            if (options.size() >= MAX_OFFERED_VERSIONS) {
                break;
            }
        }
        if (options.isEmpty()) {
            for (String id : app.installedVersions()) {
                if (id == null || id.isBlank() || !seen.add(id)) {
                    continue;
                }
                options.add(new VersionOption(id, "Instalada en tu equipo", true));
                if (options.size() >= MAX_OFFERED_VERSIONS) {
                    break;
                }
            }
        }
        return options;
    }

    private void renderVersionRows() {
        versionRows.clear();
        versionList.getChildren().clear();
        for (VersionOption option : offeredVersions) {
            HBox row = buildVersionRow(option);
            versionRows.put(option.id(), row);
            versionList.getChildren().add(row);
        }
        ScrollPane scroll = new ScrollPane(versionList);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        scroll.getStyleClass().add("clean-scroll");
        scroll.setPrefViewportHeight(176);
        scroll.setMinHeight(0);
        scroll.setMaxHeight(176);
        versionPanel.getChildren().setAll(scroll);
        updateVersionSelection();
    }

    private HBox buildVersionRow(VersionOption option) {
        HBox row = new HBox(10);
        row.getStyleClass().add("onboarding-version-row");
        row.setAlignment(Pos.CENTER_LEFT);
        row.setMinHeight(47);
        row.setPrefHeight(47);
        row.setMaxWidth(Double.MAX_VALUE);

        VBox text = new VBox(1);
        text.setMinWidth(0);
        HBox.setHgrow(text, Priority.ALWAYS);
        HBox titleRow = new HBox(6);
        titleRow.setAlignment(Pos.CENTER_LEFT);
        titleRow.getChildren().add(Ui.label("Minecraft " + option.id(), "version-id"));
        if (option.installed()) {
            titleRow.getChildren().add(Ui.label("Instalada", "badge badge-accent badge-xs"));
        }
        text.getChildren().addAll(titleRow, Ui.label(option.meta(), "version-meta"));

        StackPane indicator = new StackPane(Icons.icon("check-circle", 17, "ic-success"));
        indicator.setMinSize(20, 20);
        indicator.setPrefSize(20, 20);
        indicator.setMaxSize(20, 20);
        indicator.setVisible(false);
        row.getProperties().put("indicator", indicator);

        row.getChildren().addAll(VersionArtwork.thumbnail(option.id(), 62, 35, 8), text, indicator);
        Ui.makeClickable(row, "Elegir Minecraft " + option.id(), () -> selectVersion(option.id()));
        return row;
    }

    private void selectVersion(String id) {
        if (id == null || id.isBlank() || id.equals(selectedVersion)) {
            return;
        }
        selectedVersion = id;
        updateVersionSelection();
    }

    private void updateVersionSelection() {
        for (Map.Entry<String, HBox> entry : versionRows.entrySet()) {
            boolean selected = entry.getKey().equals(selectedVersion);
            HBox row = entry.getValue();
            row.getStyleClass().remove("selected");
            if (selected) {
                row.getStyleClass().add("selected");
            }
            if (row.getProperties().get("indicator") instanceof Node indicator) {
                indicator.setVisible(selected);
            }
            row.setAccessibleText("Elegir Minecraft " + entry.getKey() + (selected ? ", seleccionada" : ""));
        }
    }

    private void showVersionState(String message, String iconName, boolean withRetry) {
        VBox state = new VBox(9);
        state.getStyleClass().add("onboarding-state");
        state.setAlignment(Pos.CENTER);
        state.setPadding(new Insets(18));
        state.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);

        Label text = Ui.label(message, "onboarding-state-text");
        text.setWrapText(true);
        text.setMaxWidth(360);
        text.setTextAlignment(TextAlignment.CENTER);
        state.getChildren().addAll(Ui.iconTile(iconName, 18, 38), text);

        if (withRetry) {
            Button retry = new Button("Reintentar");
            retry.getStyleClass().addAll("btn-ghost", "btn-small");
            retry.setGraphic(Icons.icon("refresh", 14, "ic-tile"));
            retry.setGraphicTextGap(6);
            retry.setOnAction(event -> app.reloadVersions());
            state.getChildren().add(retry);
        }
        StackPane.setAlignment(state, Pos.CENTER);
        versionPanel.getChildren().setAll(state);
    }

    // ----------------------------------------------------------------------------- profile & preview

    private void refreshPreviewIfNeeded() {
        String key = avatarKey(previewProfile);
        if (!key.equals(previewAvatarKey)) {
            previewAvatarKey = key;
            previewAvatar.refresh(previewProfile);
        }
    }

    private String avatarKey(PlayerProfile profile) {
        if (app.avatarService() == null) {
            return "";
        }
        ProfileAvatarService.ResolvedAvatar avatar = app.avatarService().resolveDisplayAvatar(profile);
        return avatar.isPresent() ? avatar.path().toString() : "";
    }

    void onAvatarUpdated() {
        previewAvatarKey = avatarKey(previewProfile);
        previewAvatar.refresh(previewProfile);
    }

    private void clearUsernameError() {
        if (!usernameError.getText().isEmpty()) {
            usernameError.setText("");
        }
        usernameField.getStyleClass().remove("field-invalid");
    }

    private void showUsernameError(String message) {
        usernameError.setText(message);
        if (!usernameField.getStyleClass().contains("field-invalid")) {
            usernameField.getStyleClass().add("field-invalid");
        }
        usernameField.requestFocus();
    }

    private void updateSubmitState() {
        submitButton.setDisable(submitting);
        submitButton.setText(submitting ? "Guardando…" : "Empezar");
        submitButton.setAccessibleText(submitting ? "Guardando configuración" : "Empezar a usar Elipse");
    }

    private void submit() {
        if (submitting) {
            return;
        }
        String value = usernameField.getText() == null ? "" : usernameField.getText().trim();
        if (!value.matches("[a-zA-Z0-9_]{3,16}")) {
            showUsernameError("Usa de 3 a 16 letras, números o guiones bajos, sin espacios.");
            return;
        }
        submitting = true;
        updateSubmitState();
        try {
            app.completeOnboarding(value, selectedVersion);
        } catch (IllegalArgumentException error) {
            submitting = false;
            updateSubmitState();
            showUsernameError("No se pudo crear el perfil: " + app.safeMessage(error));
        } catch (Exception error) {
            submitting = false;
            updateSubmitState();
            showUsernameError("No se pudo guardar la configuración: " + app.safeMessage(error));
        }
    }

    void requestInitialFocus() {
        Platform.runLater(() -> {
            if (usernameField.getScene() != null) {
                usernameField.requestFocus();
            }
        });
    }
}
