package io.github.r3tr0.elipse.ui;

import io.github.r3tr0.elipse.profile.PlayerProfile;
import io.github.r3tr0.elipse.profile.ProfileAvatarService;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.OverrunStyle;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.util.List;

/** Perfiles locales offline: crear, activar, cambiar avatar y eliminar. */
final class ProfilesPage {

    private ProfilesPage() {
    }

    static Node build(ElipseFxApplication app) {
        List<PlayerProfile> profiles = app.backend().getProfileManager().getProfiles();
        PlayerProfile active = app.backend().getProfileManager().getActiveProfile();
        PlayerProfile selected = profiles.stream()
                .filter(profile -> profile.getId().equals(app.selectedProfileId()))
                .findFirst()
                .orElse(active);
        app.setSelectedProfileId(selected.getId());

        VBox page = new VBox(16);
        page.getStyleClass().add("page");
        page.setPadding(new Insets(20, 28, 18, 28));
        page.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);

        HBox header = new HBox(12);
        header.setAlignment(Pos.CENTER_LEFT);
        VBox titles = new VBox(3);
        titles.getChildren().addAll(
                Ui.label("Perfiles", "page-title"),
                Ui.label("Identidades locales para jugar sin conexión. No se autentican con Microsoft ni habilitan servidores premium.", "page-subtitle")
        );
        Button add = new Button("Nuevo perfil");
        add.getStyleClass().add("btn-ghost");
        add.setGraphic(Icons.icon("plus", 16, "ic-tile"));
        add.setGraphicTextGap(7);
        add.setOnAction(event -> app.promptCreateProfile());
        header.getChildren().addAll(titles, Ui.hSpacer(), add);
        page.getChildren().add(header);

        VBox left = new VBox();
        left.getStyleClass().add("panel-list");
        left.setPadding(new Insets(8));
        left.setPrefWidth(336);
        left.setMinWidth(292);
        left.setMaxWidth(356);
        left.setMaxHeight(Double.MAX_VALUE);
        VBox list = new VBox(8);
        list.setFillWidth(true);
        for (PlayerProfile profile : profiles) {
            list.getChildren().add(buildProfileCard(app, profile, profile.getId().equals(active.getId()), profile.getId().equals(selected.getId())));
        }
        ScrollPane listScroll = new ScrollPane(list);
        listScroll.setFitToWidth(true);
        listScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        listScroll.getStyleClass().add("clean-scroll");
        VBox.setVgrow(listScroll, Priority.ALWAYS);
        left.getChildren().add(listScroll);

        VBox detail = buildDetail(app, selected, active, profiles.size());
        HBox columns = new HBox(18, left, detail);
        columns.setMaxWidth(Double.MAX_VALUE);
        columns.setMaxHeight(Double.MAX_VALUE);
        VBox.setVgrow(columns, Priority.ALWAYS);
        page.getChildren().add(columns);
        return page;
    }

    private static Node buildProfileCard(ElipseFxApplication app, PlayerProfile profile, boolean active, boolean selected) {
        HBox card = new HBox(11);
        card.getStyleClass().addAll("list-card", "profile-card");
        if (selected) {
            card.getStyleClass().add("selected");
        }
        card.setAlignment(Pos.CENTER_LEFT);
        card.setMinHeight(64);
        card.setPrefHeight(64);
        card.setMaxWidth(Double.MAX_VALUE);

        VBox text = new VBox(2);
        text.setMinWidth(0);
        HBox.setHgrow(text, Priority.ALWAYS);
        HBox nameRow = new HBox(7);
        nameRow.setAlignment(Pos.CENTER_LEFT);
        nameRow.getChildren().add(Ui.label(profile.getUsername(), "list-title"));
        if (active) {
            nameRow.getChildren().add(Ui.label("Activo", "badge badge-accent badge-xs"));
        }
        text.getChildren().addAll(
                nameRow,
                Ui.label(active ? "Perfil activo · Offline" : "Perfil local · Offline", "list-sub")
        );

        card.getChildren().addAll(
                new ProfileAvatar(profile, 42, 10, app.avatarService()),
                text,
                Icons.icon("chevron-right", 16, "ic-dim")
        );
        Ui.makeClickable(card, "Seleccionar perfil " + profile.getUsername() + (active ? ", activo" : ""), () -> {
            app.setSelectedProfileId(profile.getId());
            app.renderCurrentPage();
        });
        return card;
    }

    private static VBox buildDetail(ElipseFxApplication app, PlayerProfile profile, PlayerProfile active, int profileCount) {
        boolean isActive = profile.getId().equals(active.getId());
        ProfileAvatarService.ResolvedAvatar displayAvatar = app.avatarService().resolveDisplayAvatar(profile);

        VBox detail = new VBox(12);
        detail.getStyleClass().add("detail-panel");
        detail.setPadding(new Insets(16));
        detail.setMaxWidth(Double.MAX_VALUE);
        detail.setMaxHeight(Double.MAX_VALUE);
        HBox.setHgrow(detail, Priority.ALWAYS);

        VBox body = new VBox(14);
        body.setFillWidth(true);
        ScrollPane scroll = new ScrollPane(body);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        scroll.getStyleClass().add("clean-scroll");
        scroll.setMinHeight(0);
        VBox.setVgrow(scroll, Priority.ALWAYS);

        HBox top = new HBox(16);
        top.setAlignment(Pos.CENTER_LEFT);
        VBox identity = new VBox(5);
        identity.setMinWidth(0);
        HBox.setHgrow(identity, Priority.ALWAYS);
        HBox nameLine = new HBox(8);
        nameLine.setAlignment(Pos.CENTER_LEFT);
        nameLine.getChildren().addAll(
                Ui.label(profile.getUsername(), "detail-title"),
                Ui.label(isActive ? "Perfil activo" : "Perfil local", isActive ? "badge badge-accent" : "badge badge-neutral")
        );
        identity.getChildren().addAll(
                nameLine,
                Ui.label("Cuenta offline · Sin autenticación premium", "detail-subtitle")
        );
        top.getChildren().addAll(new ProfileAvatar(profile, 82, 18, app.avatarService()), identity);
        body.getChildren().addAll(top, divider());

        String uuid = profile.getOfflineUuid().toString();
        Label uuidLabel = Ui.label(uuid, "detail-value detail-mono");
        uuidLabel.setMaxWidth(230);
        uuidLabel.setMinWidth(0);
        uuidLabel.setTextOverrun(OverrunStyle.CENTER_ELLIPSIS);
        Tooltip.install(uuidLabel, new Tooltip(uuid));
        Button copyUuid = new Button();
        copyUuid.getStyleClass().addAll("icon-button", "icon-button-small");
        copyUuid.setGraphic(Icons.icon("copy", 14, "ic-muted"));
        copyUuid.setTooltip(new Tooltip("Copiar UUID offline"));
        copyUuid.setAccessibleText("Copiar UUID offline de " + profile.getUsername());
        copyUuid.setOnAction(event -> {
            Ui.copyToClipboard(uuid);
            app.setStatus("UUID copiado al portapapeles");
        });

        String avatarText = displayAvatar.isPresent() ? displayAvatar.label() : "Avatar por defecto";
        Label avatarLabel = Ui.label(avatarText, "detail-value");
        avatarLabel.setMaxWidth(230);
        avatarLabel.setMinWidth(0);
        avatarLabel.setTextOverrun(OverrunStyle.CENTER_ELLIPSIS);
        Tooltip.install(avatarLabel, new Tooltip(avatarText));

        VBox rows = new VBox();
        rows.getChildren().addAll(
                detailRow("user", "Nombre", Ui.label(profile.getUsername(), "detail-value"), false),
                detailRow("info", "Tipo de cuenta", Ui.label("Offline", "detail-value"), false),
                detailRow("tag", "UUID offline", new HBox(6, uuidLabel, copyUuid), false),
                detailRow("image", "Avatar", avatarLabel, true)
        );
        body.getChildren().add(rows);

        VBox footer = new VBox(10);
        footer.getStyleClass().add("detail-footer");
        footer.setFillWidth(true);
        footer.setMinHeight(Region.USE_PREF_SIZE);

        HBox actions = new HBox(8);
        actions.setAlignment(Pos.CENTER_LEFT);
        Button use = new Button(isActive ? "Perfil activo" : "Usar este perfil");
        use.getStyleClass().add(isActive ? "btn-secondary" : "btn-primary");
        use.setGraphic(Icons.icon(isActive ? "check" : "user", 15, isActive ? "ic-muted" : "ic-on-accent"));
        use.setGraphicTextGap(7);
        use.setDisable(isActive);
        use.setOnAction(event -> app.activateProfile(profile.getId()));

        Button avatar = new Button("Cambiar avatar del perfil");
        avatar.getStyleClass().add("btn-ghost");
        avatar.setGraphic(Icons.icon("image", 15, "ic-muted"));
        avatar.setGraphicTextGap(7);
        avatar.setOnAction(event -> app.assignAvatar(profile));

        Button delete = new Button("Eliminar");
        delete.getStyleClass().add("btn-danger");
        delete.setGraphic(Icons.icon("trash", 15, "ic-danger"));
        delete.setGraphicTextGap(7);
        delete.setDisable(profileCount <= 1);
        if (profileCount <= 1) {
            delete.setTooltip(new Tooltip("Debe existir al menos un perfil local."));
        }
        delete.setOnAction(event -> app.confirmDeleteProfile(profile));

        actions.getChildren().addAll(use, avatar, Ui.hSpacer(), delete);
        footer.getChildren().add(actions);

        Label note = Ui.label(
                "Puedes usar cualquier imagen (PNG, JPG, GIF o BMP). Se guarda localmente en Elipse y solo cambia el avatar del perfil; no modifica tu personaje dentro del juego.",
                "footnote");
        note.setWrapText(true);
        footer.getChildren().add(note);
        detail.getChildren().addAll(scroll, footer);
        return detail;
    }

    private static Region divider() {
        Region divider = new Region();
        divider.getStyleClass().add("divider");
        divider.setMinHeight(1);
        divider.setPrefHeight(1);
        divider.setMaxHeight(1);
        return divider;
    }

    private static HBox detailRow(String iconName, String key, Node valueNode, boolean last) {
        HBox row = new HBox(9);
        row.getStyleClass().add("detail-row");
        if (last) {
            row.getStyleClass().add("detail-row-last");
        }
        row.setAlignment(Pos.CENTER_LEFT);
        row.getChildren().addAll(
                Icons.icon(iconName, 16, "ic-muted"),
                Ui.label(key, "detail-key"),
                Ui.hSpacer(),
                valueNode
        );
        return row;
    }
}
