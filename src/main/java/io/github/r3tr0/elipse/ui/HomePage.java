package io.github.r3tr0.elipse.ui;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.effect.DropShadow;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;

import java.util.List;

/** Inicio: banner principal, acción de juego, selector rápido y versiones instaladas. */
final class HomePage {

    private HomePage() {
    }

    static Node build(ElipseFxApplication app) {
        VBox page = new VBox(14);
        page.getStyleClass().addAll("page", "home-page");
        page.setPadding(new Insets(18, 28, 16, 28));
        page.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);

        String version = app.selectedVersion();
        boolean installed = app.isInstalled(version);
        boolean busy = app.isBusy();

        page.getChildren().add(buildHero(app, version, installed, busy));

        HBox heading = new HBox(7);
        heading.setAlignment(Pos.CENTER_LEFT);
        heading.getChildren().addAll(
                Ui.label("Instaladas", "section-title"),
                Ui.label("(Vanilla)", "section-caption"),
                Ui.hSpacer()
        );
        if (!app.orderedInstalledVersions().isEmpty()) {
            Button seeAll = new Button("Ver instalaciones");
            seeAll.getStyleClass().add("link-button");
            seeAll.setGraphic(Icons.icon("chevron-right", 14, "ic-link"));
            seeAll.setContentDisplay(ContentDisplay.RIGHT);
            seeAll.setGraphicTextGap(3);
            seeAll.setOnAction(event -> app.showPage("instalaciones"));
            heading.getChildren().add(seeAll);
        }
        page.getChildren().add(heading);

        VBox cards = new VBox(9);
        cards.setFillWidth(true);
        List<String> installedIds = new java.util.ArrayList<>(app.orderedInstalledVersions());
        if (installedIds.isEmpty()) {
            cards.getChildren().add(buildEmptyRow(app));
        } else {
            if (installedIds.remove(version)) {
                installedIds.add(0, version);
            }
            int count = Math.min(2, installedIds.size());
            for (int index = 0; index < count; index++) {
                String id = installedIds.get(index);
                cards.getChildren().add(buildInstalledCard(app, id, id.equals(version)));
            }
        }
        page.getChildren().add(cards);
        Ui.playStaggered(cards.getChildren(), 8, 80, 35, 200);
        return page;
    }

    private static Node buildHero(ElipseFxApplication app, String version, boolean installed, boolean busy) {
        StackPane hero = new StackPane();
        hero.getStyleClass().add("hero");
        hero.setMinHeight(238);
        hero.setPrefHeight(318);
        hero.setMaxHeight(Double.MAX_VALUE);
        hero.setMaxWidth(Double.MAX_VALUE);
        VBox.setVgrow(hero, Priority.ALWAYS);

        Node background = app.heroBackground();
        if (background != null) {
            hero.getChildren().add(background);
        }

        Region shade = new Region();
        shade.getStyleClass().add("hero-shade");
        shade.setMouseTransparent(true);
        hero.getChildren().add(shade);

        Node title = buildTitle();
        Label subtitle = Ui.label(
                installed
                        ? "Tu versión Vanilla está lista para jugar"
                        : version.isBlank()
                                ? "Elige una versión para empezar a jugar"
                                : "Instala Minecraft " + version + " y empieza a jugar",
                "hero-subtitle"
        );

        HBox actions = new HBox(11);
        actions.setAlignment(Pos.CENTER_LEFT);

        Button play = new Button(app.playActionText(version, true));
        play.getStyleClass().addAll("btn-primary", "btn-play");
        play.setGraphic(Icons.icon(app.playActionIcon(version), 18, "ic-on-accent"));
        play.setGraphicTextGap(9);
        play.setDisable(busy || version.isBlank());
        play.setAccessibleText("Iniciar Minecraft " + version);
        play.setOnAction(event -> app.launchVersion(version));
        actions.getChildren().add(play);

        Button picker = new Button();
        picker.getStyleClass().add("hero-version-button");
        picker.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
        picker.setDisable(busy);
        picker.setAccessibleText("Elegir versión. Actual: " + app.selectedVersionLabel());
        HBox pickerContent = new HBox(9);
        pickerContent.setAlignment(Pos.CENTER_LEFT);
        pickerContent.getChildren().addAll(
                Icons.icon("cube", 18, "ic-tile"),
                Ui.label(app.selectedVersionLabel(), "version-pill-text"),
                Icons.icon("chevron-down", 15, "ic-muted")
        );
        picker.setGraphic(pickerContent);
        picker.setOnAction(event -> app.showVersionPicker(picker));
        actions.getChildren().add(picker);

        VBox copy = new VBox(11);
        copy.setAlignment(Pos.CENTER_LEFT);
        copy.setMaxWidth(720);
        copy.setMaxHeight(Region.USE_PREF_SIZE);
        copy.setPadding(new Insets(0, 36, 0, 40));
        copy.getChildren().addAll(title, subtitle, actions);
        StackPane.setAlignment(copy, Pos.CENTER_LEFT);
        hero.getChildren().add(copy);
        Ui.playEntrance(copy, 8, 20, 200);

        Button mediaToggle = app.heroMediaToggle();
        if (mediaToggle != null) {
            hero.getChildren().add(mediaToggle);
            StackPane.setAlignment(mediaToggle, Pos.BOTTOM_RIGHT);
            StackPane.setMargin(mediaToggle, new Insets(0, 14, 14, 0));
        }
        return hero;
    }

    /** Uses the official Minecraft logo from the game files, with a text fallback. */
    private static Node buildTitle() {
        Image logo = Ui.loadImage("/images/minecraft-logo.png");
        if (logo == null) {
            return Ui.label("Minecraft", "hero-title");
        }
        ImageView view = new ImageView(logo);
        view.setPreserveRatio(true);
        view.setSmooth(true);
        view.setFitHeight(54);
        DropShadow shadow = new DropShadow();
        shadow.setRadius(16);
        shadow.setSpread(0.10);
        shadow.setOffsetY(4);
        shadow.setColor(Color.rgb(0, 0, 0, 0.45));
        view.setEffect(shadow);
        view.setAccessibleText("Minecraft");
        return view;
    }

    private static Node buildInstalledCard(ElipseFxApplication app, String id, boolean selected) {
        HBox card = new HBox(12);
        card.getStyleClass().addAll("list-card", "home-card");
        if (selected) {
            card.getStyleClass().add("selected");
        }
        card.setAlignment(Pos.CENTER_LEFT);
        card.setMinHeight(64);
        card.setPrefHeight(64);
        card.setMaxWidth(Double.MAX_VALUE);

        Integer requirement = app.javaRequirement(id);
        String subtitle = "Vanilla" + (requirement == null ? "" : " · Java " + requirement);

        VBox text = new VBox(2);
        text.setMinWidth(0);
        HBox.setHgrow(text, Priority.ALWAYS);
        text.getChildren().addAll(
                Ui.label(id, "list-title"),
                Ui.label(subtitle, "list-sub")
        );
        card.getChildren().addAll(
                VersionArtwork.thumbnail(id, 68, 38, 9),
                text,
                Icons.icon("chevron-right", 17, "ic-dim")
        );

        Ui.makeClickable(card, "Abrir instalación de Minecraft " + id + (selected ? ", seleccionada" : ""),
                () -> app.openInstallation(id));
        Ui.addHoverLift(card, -2);
        return card;
    }

    private static Node buildEmptyRow(ElipseFxApplication app) {
        HBox card = new HBox(12);
        card.getStyleClass().addAll("list-card", "home-card", "home-card-empty");
        card.setAlignment(Pos.CENTER_LEFT);
        card.setMinHeight(68);
        card.setPrefHeight(68);
        card.setMaxWidth(Double.MAX_VALUE);

        VBox text = new VBox(2);
        HBox.setHgrow(text, Priority.ALWAYS);
        text.getChildren().addAll(
                Ui.label("Todavía no hay versiones instaladas", "list-title"),
                Ui.label("Elige una versión en el catálogo y Elipse la descargará al jugar.", "list-sub")
        );

        Button explore = new Button("Explorar catálogo");
        explore.getStyleClass().addAll("btn-ghost", "btn-small");
        explore.setGraphic(Icons.icon("download", 14, "ic-tile"));
        explore.setGraphicTextGap(6);
        explore.setOnAction(event -> app.openCatalog());

        card.getChildren().addAll(Ui.iconTile("cube", 21, 42), text, explore);
        return card;
    }
}
