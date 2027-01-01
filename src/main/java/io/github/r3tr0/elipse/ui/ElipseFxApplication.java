package io.github.r3tr0.elipse.ui;

import io.github.r3tr0.elipse.app.LauncherBackend;
import io.github.r3tr0.elipse.config.AppPaths;
import io.github.r3tr0.elipse.config.LauncherConfig;
import io.github.r3tr0.elipse.download.DownloadProgress;
import io.github.r3tr0.elipse.launch.JavaInstallation;
import io.github.r3tr0.elipse.launch.JavaSelection;
import io.github.r3tr0.elipse.profile.PlayerProfile;
import io.github.r3tr0.elipse.profile.ProfileAvatarService;
import io.github.r3tr0.elipse.version.MinecraftVersion;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.geometry.Point2D;
import javafx.geometry.Pos;
import javafx.geometry.Rectangle2D;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.OverrunStyle;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.stage.StageStyle;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/**
 * JavaFX desktop shell of Elipse Launcher. It owns navigation, session state and background
 * work, while each page is composed by its own view class on top of {@link LauncherBackend}.
 */
public final class ElipseFxApplication extends Application {

    private final ExecutorService workers = Executors.newFixedThreadPool(3, runnable -> {
        Thread thread = new Thread(runnable, "elipse-ui-worker");
        thread.setDaemon(true);
        return thread;
    });
    private static final int MAX_CONSOLE_LINES = 5000;

    private final AtomicBoolean operationInProgress = new AtomicBoolean();
    private final List<String> consoleLines = new ArrayList<>();
    private final ConcurrentLinkedQueue<String> pendingLogLines = new ConcurrentLinkedQueue<>();
    private final AtomicBoolean logDrainScheduled = new AtomicBoolean();
    private final Map<String, Button> navButtons = new LinkedHashMap<>();
    private final Map<String, Integer> javaRequirements = new ConcurrentHashMap<>();
    private final Set<String> javaRequirementLoading = ConcurrentHashMap.newKeySet();
    private final Set<String> javaRequirementFailed = ConcurrentHashMap.newKeySet();
    private final Set<String> avatarRefreshKeys = ConcurrentHashMap.newKeySet();
    private final Map<String, MinecraftVersion> versionIndex = new HashMap<>();

    private LauncherBackend backend;
    private ProfileAvatarService avatarService;
    private Stage stage;
    private StackPane root;
    private BorderPane shell;
    private HBox navbar;
    private HBox footer;
    private VBox footerArea;
    private VBox progressPanel;
    private Label progressPhaseLabel;
    private Label progressDetailLabel;
    private Label progressPercentLabel;
    private ProgressBar progressBar;
    private ConsoleStreamCapture streamCapture;
    private StackPane pageHost;
    private StackPane overlay;
    private OnboardingView onboardingView;
    private boolean onboardingActive;
    private StackPane footerIconHolder;
    private Label footerStatusLabel;
    private Tooltip footerStatusTooltip;
    private Label footerMemoryLabel;
    private Button profileChip;
    private Button heroMediaToggle;
    private VideoCoverPane heroVideo;
    private Node overlayReturnFocus;
    private boolean overlayIsPicker;
    private ScrollPane pickerScroll;
    private TextArea consoleArea;
    private Label consoleCountLabel;
    private CatalogView catalogView;
    private InstallationsView installationsView;
    private Integer currentJavaMajor;
    private String currentJavaNote;
    private String javaResolvedKey;
    private String javaResolvingKey;
    private long javaResolveGeneration;

    private String currentPage = "inicio";
    private String renderedPage;
    private String selectedVersion = "";
    private String selectedProfileId = "";
    private String transientStatus;
    private String operationStatus;
    private String runningVersion;
    private Process activeProcess;
    private List<MinecraftVersion> knownVersions = List.of();
    private List<String> installedVersions = List.of();
    private boolean versionsLoading;
    private String catalogError;
    private boolean catalogShowSnapshots;
    private String catalogQuery = "";

    private String resizeEdge;
    private double resizeStartX;
    private double resizeStartY;
    private double resizeStartWidth;
    private double resizeStartHeight;
    private double resizeStartStageX;
    private double resizeStartStageY;
    private double windowDragOffsetX;
    private double windowDragOffsetY;

    public ElipseFxApplication() {
    }

    // ----------------------------------------------------------------------------- lifecycle

    @Override
    public void start(Stage primaryStage) {
        stage = primaryStage;
        stage.initStyle(StageStyle.UNDECORATED);
        streamCapture = new ConsoleStreamCapture(this::appendLog);
        streamCapture.install();
        var iconUrl = getClass().getResource("/images/elipse.png");
        if (iconUrl != null) {
            stage.getIcons().add(new Image(iconUrl.toExternalForm()));
        }
        try {
            backend = new LauncherBackend();
            avatarService = new ProfileAvatarService(backend.getConfigService());
        } catch (IOException error) {
            showFatalError(error);
            return;
        }
        Ui.loadFonts();
        selectedVersion = sanitizeVersion(backend.getConfig().getMinecraftVersion());
        selectedProfileId = backend.getProfileManager().getActiveProfile().getId();

        buildRoot();
        Scene scene = new Scene(root, 1154, 712);
        var stylesheet = getClass().getResource("/css/elipse.css");
        if (stylesheet != null) {
            scene.getStylesheets().add(stylesheet.toExternalForm());
        }
        scene.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (!overlay.isVisible()) {
                return;
            }
            if (event.getCode() == KeyCode.ESCAPE) {
                hideOverlay();
                event.consume();
                return;
            }
            if (event.getCode() == KeyCode.TAB) {
                if (moveOverlayFocus(event.isShiftDown() ? -1 : 1)) {
                    event.consume();
                }
                return;
            }
            if (overlayIsPicker && (event.getCode() == KeyCode.DOWN || event.getCode() == KeyCode.UP)) {
                if (moveOverlayFocus(event.getCode() == KeyCode.DOWN ? 1 : -1)) {
                    event.consume();
                }
            }
        });

        stage.setTitle("Elipse Launcher");
        stage.setMinWidth(1000);
        stage.setMinHeight(640);
        stage.setScene(scene);
        fitStageToScreen();
        stage.setOnCloseRequest(event -> {
            hideOverlay();
            workers.shutdownNow();
        });

        if (backend.getConfig().isOnboarded()) {
            showPage("inicio");
        } else {
            enterOnboarding();
        }
        stage.show();
        if (onboardingActive && onboardingView != null) {
            onboardingView.requestInitialFocus();
        } else {
            root.setFocusTraversable(true);
            root.requestFocus();
            Platform.runLater(() -> {
                if (!overlay.isVisible()) {
                    root.requestFocus();
                }
            });
        }
        appendLog("Elipse Launcher iniciado.");
        appendLog("Directorio de configuración: " + AppPaths.getConfigDirectory());
        PlayerProfile startupProfile = backend.getProfileManager().getActiveProfile();
        appendLog("Perfil: " + startupProfile.getUsername() + " · UUID " + startupProfile.getOfflineUuid()
                + " · RAM " + backend.getConfig().getRamAllocation() + " MB · Versión "
                + (selectedVersion.isBlank() ? "sin seleccionar" : selectedVersion) + ".");
        ensureCurrentJava();
        refreshLocalState();
        if (!onboardingActive) {
            renderCurrentPage();
            updateHeaderState();
        }
        refreshFooter();
        loadVersions();
        ensureProfileAvatars();
    }

    @Override
    public void stop() {
        if (heroVideo != null) {
            heroVideo.dispose();
        }
        workers.shutdownNow();
        if (streamCapture != null) {
            streamCapture.close();
        }
    }

    private void fitStageToScreen() {
        Rectangle2D bounds = Screen.getPrimary().getVisualBounds();
        double width = Math.min(1180, bounds.getWidth() - 24);
        double height = Math.min(740, bounds.getHeight() - 24);
        width = Math.max(1000, width);
        height = Math.max(640, height);
        stage.setWidth(width);
        stage.setHeight(height);
        stage.setX(bounds.getMinX() + (bounds.getWidth() - width) / 2);
        stage.setY(bounds.getMinY() + (bounds.getHeight() - height) / 2);
    }

    // ----------------------------------------------------------------------------- onboarding

    private void enterOnboarding() {
        onboardingActive = true;
        currentPage = "onboarding";
        renderedPage = "onboarding";
        setChromeVisible(false);
        onboardingView = new OnboardingView(this);
        pageHost.getChildren().setAll(onboardingView.root());
        Ui.playEntrance(onboardingView.root(), 8, 0, 220);
        if (heroVideo != null) {
            heroVideo.pause();
        }
    }

    PlayerProfile completeOnboarding(String username, String versionId) throws IOException {
        PlayerProfile profile = backend.getProfileManager().completeOnboarding(username, versionId);
        selectedVersion = sanitizeVersion(backend.getConfig().getMinecraftVersion());
        selectedProfileId = profile.getId();
        onboardingActive = false;
        onboardingView = null;
        setChromeVisible(true);
        appendLog("Primer inicio completado: perfil " + profile.getUsername()
                + (selectedVersion.isBlank() ? "" : " · Minecraft " + selectedVersion) + ".");
        refreshHeaderProfile();
        showPage("inicio");
        refreshLocalState();
        if (!selectedVersion.isBlank()) {
            ensureJavaRequirement(selectedVersion);
        }
        refreshHeaderProfile();
        renderCurrentPage();
        updateHeaderState();
        refreshFooter();
        ensureProfileAvatars();
        return profile;
    }

    private void setChromeVisible(boolean visible) {
        if (navbar != null) {
            navbar.setVisible(visible);
            navbar.setManaged(visible);
        }
        if (footerArea != null) {
            footerArea.setVisible(visible);
            footerArea.setManaged(visible);
        }
    }

    /** Resolves the user's current avatars in the background; cached/default avatars stay usable offline. */
    private void ensureProfileAvatars() {
        if (avatarService == null || backend == null) {
            return;
        }
        if (avatarRefreshKeys.add("microsoft")) {
            workers.submit(() -> {
                boolean changed = false;
                try {
                    changed = avatarService.refreshMicrosoftAccountAvatar();
                } catch (Exception ignored) {
                    // Offline or no Microsoft account: cached avatars and the default remain.
                }
                if (changed) {
                    Platform.runLater(this::onAvatarUpdated);
                }
            });
        }
        for (PlayerProfile profile : backend.getProfileManager().getProfiles()) {
            if (profile == null || profile.isDefaultPlaceholder() || avatarService.resolveCustomAvatar(profile) != null) {
                continue;
            }
            String rawName = profile.getUsername() == null ? "" : profile.getUsername().trim();
            if (rawName.isBlank()) {
                continue;
            }
            String key = "mojang:" + rawName.toLowerCase(Locale.ROOT);
            if (!avatarRefreshKeys.add(key)) {
                continue;
            }
            workers.submit(() -> {
                boolean changed = false;
                try {
                    changed = avatarService.refreshMojangAvatar(profile);
                } catch (Exception ignored) {
                    // Non-premium or offline: the Microsoft account avatar or default is used.
                }
                if (changed) {
                    Platform.runLater(this::onAvatarUpdated);
                }
            });
        }
    }

    private void onAvatarUpdated() {
        refreshHeaderProfile();
        if (onboardingActive && onboardingView != null) {
            onboardingView.onAvatarUpdated();
        } else if ("perfiles".equals(currentPage)) {
            renderCurrentPage();
        }
    }

    // ----------------------------------------------------------------------------- shell

    private void buildRoot() {
        root = new StackPane();
        root.getStyleClass().add("app-root");
        shell = new BorderPane();
        shell.getStyleClass().add("shell");

        pageHost = new StackPane();
        pageHost.getStyleClass().add("page-body");
        pageHost.setAlignment(Pos.TOP_LEFT);
        pageHost.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);

        shell.setTop(buildHeader());
        shell.setCenter(pageHost);
        footer = buildFooter();
        footerArea = new VBox();
        footerArea.getChildren().addAll(buildProgressPanel(), footer);
        shell.setBottom(footerArea);

        overlay = new StackPane();
        overlay.getStyleClass().add("overlay-layer");
        overlay.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
        overlay.setVisible(false);

        root.getChildren().addAll(shell, overlay);
        installWindowResizing();
    }

    private VBox buildHeader() {
        VBox header = new VBox();
        header.getStyleClass().add("app-header");
        header.setMaxWidth(Double.MAX_VALUE);

        HBox windowbar = new HBox(8);
        windowbar.getStyleClass().add("windowbar");
        windowbar.setAlignment(Pos.CENTER_LEFT);
        windowbar.setPadding(new Insets(0, 8, 0, 16));
        windowbar.setMinHeight(32);
        windowbar.setPrefHeight(32);
        windowbar.setMaxWidth(Double.MAX_VALUE);

        Label windowTitle = Ui.label("Elipse Launcher", "window-title");
        Label edition = Ui.label("JAVA EDITION  ·  OFFLINE", "window-edition");

        Button minimize = windowButton("minus", "Minimizar", false);
        minimize.setOnAction(event -> stage.setIconified(true));
        Button maximize = windowButton("square", "Maximizar", false);
        maximize.setOnAction(event -> toggleMaximize());
        Button close = windowButton("x", "Cerrar", true);
        close.setOnAction(event -> stage.close());

        windowbar.getChildren().addAll(
                Icons.logo(14),
                windowTitle,
                edition,
                Ui.hSpacer(),
                minimize,
                maximize,
                close
        );
        makeWindowDraggable(windowbar);
        header.getChildren().add(windowbar);

        navbar = new HBox(10);
        navbar.getStyleClass().add("navbar");
        navbar.setAlignment(Pos.CENTER_LEFT);
        navbar.setPadding(new Insets(0, 24, 0, 24));
        navbar.setMinHeight(58);
        navbar.setPrefHeight(58);
        navbar.setMaxWidth(Double.MAX_VALUE);

        HBox brand = new HBox(9);
        brand.getStyleClass().add("brand");
        brand.setAlignment(Pos.CENTER_LEFT);
        brand.getChildren().addAll(Icons.logo(28), Ui.label("Elipse", "brand-name"));
        Ui.makeClickable(brand, "Elipse, ir a Inicio", () -> showPage("inicio"));

        Region brandGap = new Region();
        brandGap.setMinWidth(22);

        HBox nav = new HBox(4);
        nav.setAlignment(Pos.CENTER_LEFT);
        navButtons.put("inicio", navButton("inicio", "home", navLabel("inicio")));
        navButtons.put("instalaciones", navButton("instalaciones", "cube", navLabel("instalaciones")));
        navButtons.put("catalogo", navButton("catalogo", "layers", navLabel("catalogo")));
        navButtons.put("consola", navButton("consola", "console", navLabel("consola")));
        navButtons.put("ajustes", navButton("ajustes", "settings", navLabel("ajustes")));
        nav.getChildren().addAll(navButtons.values());

        profileChip = new Button();
        profileChip.getStyleClass().add("profile-chip");
        profileChip.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
        profileChip.setFocusTraversable(true);
        profileChip.setOnAction(event -> showPage("perfiles"));
        refreshHeaderProfile();

        navbar.getChildren().addAll(brand, brandGap, nav, Ui.hSpacer(), profileChip);
        header.getChildren().add(navbar);
        return header;
    }

    private static String navLabel(String page) {
        return switch (page) {
            case "inicio" -> "Inicio";
            case "instalaciones" -> "Instalaciones";
            case "catalogo" -> "Catálogo";
            case "consola" -> "Consola";
            case "ajustes" -> "Ajustes";
            default -> page;
        };
    }

    private Button navButton(String page, String iconName, String text) {
        HBox content = new HBox(8);
        content.setAlignment(Pos.CENTER_LEFT);
        content.getChildren().addAll(Icons.icon(iconName, 17, "ic-nav"), Ui.label(text, "nav-label"));
        Button button = new Button();
        button.getStyleClass().add("nav-item");
        button.setGraphic(content);
        button.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
        button.setFocusTraversable(true);
        button.setAccessibleText(text);
        button.setOnAction(event -> showPage(page));
        return button;
    }

    private Button windowButton(String iconName, String description, boolean closeVariant) {
        Button button = new Button();
        button.getStyleClass().add("window-control");
        if (closeVariant) {
            button.getStyleClass().add("window-control-close");
        }
        button.setGraphic(Icons.icon(iconName, iconName.equals("square") ? 12 : 14, "ic-window"));
        button.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
        button.setFocusTraversable(false);
        button.setAccessibleText(description);
        button.setTooltip(new Tooltip(description));
        return button;
    }

    private void refreshHeaderProfile() {
        if (profileChip == null || backend == null) {
            return;
        }
        PlayerProfile profile = backend.getProfileManager().getActiveProfile();
        HBox content = new HBox(8);
        content.setAlignment(Pos.CENTER_LEFT);
        Region dot = new Region();
        dot.getStyleClass().add("profile-chip-dot");
        content.getChildren().addAll(
                new ProfileAvatar(profile, 26, 7, avatarService),
                Ui.label(profile.getUsername(), "profile-chip-name"),
                dot,
                Ui.label("LOCAL", "profile-chip-local"),
                Icons.icon("chevron-down", 14, "ic-dim")
        );
        profileChip.setGraphic(content);
        profileChip.setAccessibleText("Perfil activo: " + profile.getUsername() + ", local. Abrir perfiles");
    }

    private HBox buildFooter() {
        HBox footer = new HBox(9);
        footer.getStyleClass().add("statusbar");
        footer.setAlignment(Pos.CENTER_LEFT);
        footer.setPadding(new Insets(0, 24, 0, 24));
        footer.setMinHeight(44);
        footer.setPrefHeight(44);
        footer.setMaxWidth(Double.MAX_VALUE);

        footerIconHolder = new StackPane();
        footerIconHolder.setMinSize(18, 18);
        footerIconHolder.setPrefSize(18, 18);
        footerIconHolder.setMaxSize(18, 18);
        footerIconHolder.setMouseTransparent(true);

        footerStatusLabel = Ui.label("", "status-text");
        footerMemoryLabel = Ui.label("", "status-memory");
        footerMemoryLabel.setGraphic(Icons.icon("chip", 14, "ic-muted"));
        footerMemoryLabel.setGraphicTextGap(6);

        Button consoleButton = new Button("Ver consola");
        consoleButton.getStyleClass().add("footer-console");
        consoleButton.setGraphic(Icons.icon("terminal", 14, "ic-console"));
        consoleButton.setGraphicTextGap(7);
        consoleButton.setOnAction(event -> showPage("consola"));

        footer.getChildren().addAll(
                footerIconHolder,
                footerStatusLabel,
                Ui.hSpacer(),
                footerMemoryLabel,
                consoleButton
        );
        return footer;
    }

    private VBox buildProgressPanel() {
        progressPanel = new VBox(6);
        progressPanel.getStyleClass().add("progress-panel");
        progressPanel.setPadding(new Insets(9, 24, 10, 24));
        progressPanel.setVisible(false);
        progressPanel.setManaged(false);

        progressPhaseLabel = Ui.label("", "progress-phase");
        progressDetailLabel = Ui.label("", "progress-detail");
        progressDetailLabel.setMaxWidth(Double.MAX_VALUE);
        progressDetailLabel.setTextOverrun(OverrunStyle.ELLIPSIS);
        HBox.setHgrow(progressDetailLabel, Priority.ALWAYS);
        progressPercentLabel = Ui.label("0%", "progress-percent");

        HBox labels = new HBox(9,
                Icons.icon("download", 15, "ic-tile"),
                progressPhaseLabel,
                progressDetailLabel,
                progressPercentLabel);
        labels.setAlignment(Pos.CENTER_LEFT);

        progressBar = new ProgressBar(0);
        progressBar.getStyleClass().add("progress-bar");
        progressBar.setMaxWidth(Double.MAX_VALUE);
        progressBar.setFocusTraversable(false);
        progressBar.setAccessibleText("Progreso de descarga: 0%");

        progressPanel.getChildren().addAll(labels, progressBar);
        return progressPanel;
    }

    private void onDownloadProgress(DownloadProgress progress) {
        if (progress == null) {
            return;
        }
        if (Platform.isFxApplicationThread()) {
            updateDownloadProgress(progress);
        } else {
            Platform.runLater(() -> updateDownloadProgress(progress));
        }
    }

    private void updateDownloadProgress(DownloadProgress progress) {
        if (progressPanel == null) {
            return;
        }
        progressPhaseLabel.setText(progressPhaseText(progress.phase()));
        progressDetailLabel.setText(progressDetailText(progress));
        String percentText = progress.percent() + "%";
        progressPercentLabel.setText(percentText);
        progressBar.setProgress(progress.fraction());
        progressBar.setAccessibleText("Progreso de descarga: " + percentText);
        if (!progressPanel.isVisible()) {
            progressPanel.setVisible(true);
            progressPanel.setManaged(true);
        }
        if (operationInProgress.get() && footerStatusLabel != null) {
            operationStatus = switch (progress.phase()) {
                case METADATA -> progress.detail().isBlank() ? "Preparando descarga…" : progress.detail();
                case CLIENT, LIBRARIES, ASSETS -> progressStatusText(progress.phase()) + " · " + percentText;
                case PREPARING -> "Preparando inicio de Minecraft…";
                case COMPLETE -> "Descarga completada";
            };
            refreshFooter();
        }
    }

    private void resetDownloadProgress(String detail) {
        updateDownloadProgress(DownloadProgress.metadata(detail));
    }

    private void hideDownloadProgress() {
        if (progressPanel != null) {
            progressPanel.setVisible(false);
            progressPanel.setManaged(false);
        }
    }

    private static String progressDetailText(DownloadProgress progress) {
        String base = progress.detail().isBlank()
                ? progressPhaseText(progress.phase())
                : progress.detail();
        if (progress.phase() == DownloadProgress.Phase.CLIENT
                || progress.phase() == DownloadProgress.Phase.LIBRARIES
                || progress.phase() == DownloadProgress.Phase.ASSETS) {
            if (progress.bytesTotal() > 0) {
                return base + " · " + formatBytes(progress.bytesDone())
                        + " de " + formatBytes(progress.bytesTotal());
            }
            if (progress.filesTotal() > 0) {
                return base + " · " + progress.filesDone() + " de " + progress.filesTotal() + " archivos";
            }
        }
        return base;
    }

    private static String formatBytes(long bytes) {
        if (bytes < 1024) {
            return bytes + " B";
        }
        double value = bytes;
        String[] units = {"KB", "MB", "GB"};
        int unit = -1;
        do {
            value /= 1024.0;
            unit++;
        } while (value >= 1024.0 && unit < units.length - 1);
        return String.format(Locale.ROOT, "%.1f %s", value, units[unit]);
    }

    private static String progressPhaseText(DownloadProgress.Phase phase) {
        return switch (phase) {
            case METADATA -> "Preparando descarga";
            case CLIENT -> "Descargando cliente de Minecraft";
            case LIBRARIES -> "Descargando librerías";
            case ASSETS -> "Descargando recursos";
            case PREPARING -> "Preparando inicio de Minecraft";
            case COMPLETE -> "Descarga completada";
        };
    }

    private static String progressStatusText(DownloadProgress.Phase phase) {
        return switch (phase) {
            case METADATA -> "Preparando descarga";
            case CLIENT -> "Descargando cliente";
            case LIBRARIES -> "Descargando librerías";
            case ASSETS -> "Descargando recursos";
            case PREPARING -> "Preparando inicio";
            case COMPLETE -> "Descarga completada";
        };
    }

    private void updateHeaderState() {
        String activeNav = switch (currentPage) {
            case "inicio" -> "inicio";
            case "instalaciones" -> "instalaciones";
            case "catalogo" -> "catalogo";
            case "consola" -> "consola";
            case "ajustes" -> "ajustes";
            default -> null;
        };
        for (Map.Entry<String, Button> entry : navButtons.entrySet()) {
            boolean active = entry.getKey().equals(activeNav);
            entry.getValue().getStyleClass().remove("active");
            if (active) {
                entry.getValue().getStyleClass().add("active");
            }
            entry.getValue().setAccessibleText(navLabel(entry.getKey()) + (active ? ", página actual" : ""));
        }
        if (profileChip != null) {
            profileChip.getStyleClass().remove("active");
            if ("perfiles".equals(currentPage)) {
                profileChip.getStyleClass().add("active");
            }
        }
    }

    private void refreshFooter() {
        if (footerStatusLabel == null || backend == null) {
            return;
        }
        boolean processAlive = activeProcess != null && activeProcess.isAlive();
        boolean busy = isBusy() || operationStatus != null;
        String text;
        String iconName;
        String iconColor;
        String statusTip = null;
        boolean ready = false;
        if (processAlive) {
            text = "Minecraft en ejecución" + (runningVersion == null ? "" : " · " + runningVersion);
            iconName = "refresh";
            iconColor = "ic-tile";
        } else if (operationStatus != null) {
            text = operationStatus;
            iconName = "refresh";
            iconColor = "ic-tile";
        } else if (transientStatus != null) {
            text = transientStatus;
            iconName = "info";
            iconColor = "ic-muted";
        } else if (selectedVersion.isBlank()) {
            text = versionsLoading ? "Cargando catálogo…" : "Elige una versión para empezar";
            iconName = versionsLoading ? "refresh" : "info";
            iconColor = versionsLoading ? "ic-tile" : "ic-muted";
        } else {
            ensureCurrentJava();
            ensureJavaRequirement(selectedVersion);
            Integer required = javaRequirement(selectedVersion);
            boolean resolvingJava = currentJavaMajor == null && javaResolvingKey != null;
            String current = currentJavaMajor == null ? "Java —" : "Java " + currentJavaMajor;
            if (resolvingJava) {
                text = required == null
                        ? current + " · consultando requisito…"
                        : current + " · buscando Java " + required + "…";
                iconName = "refresh";
                iconColor = "ic-tile";
            } else if (required == null) {
                boolean loading = isJavaRequirementLoading(selectedVersion);
                if (loading) {
                    text = current + " · consultando requisito…";
                    iconName = "refresh";
                    iconColor = "ic-tile";
                } else if (currentJavaMajor == null) {
                    text = current + " · sin Java disponible";
                    iconName = "exclamation";
                    iconColor = "ic-warning";
                    statusTip = currentJavaNote == null || currentJavaNote.isBlank()
                            ? "No se detectó un Java válido. Instálalo o selecciona su ruta en Ajustes."
                            : currentJavaNote;
                } else {
                    text = current + " · requisito no disponible";
                    iconName = "info";
                    iconColor = "ic-muted";
                }
            } else {
                text = current + " · requiere Java " + required;
                boolean matches = currentJavaMajor != null && currentJavaMajor >= required;
                if (matches) {
                    ready = true;
                    iconName = "check-circle";
                    iconColor = "ic-success";
                    statusTip = "Java " + currentJavaMajor + " detectado. Es compatible con Minecraft "
                            + selectedVersion + "."
                            + (currentJavaNote == null || currentJavaNote.isBlank() ? "" : " " + currentJavaNote);
                } else {
                    iconName = "exclamation";
                    iconColor = "ic-warning";
                    if (currentJavaMajor == null) {
                        statusTip = currentJavaNote == null || currentJavaNote.isBlank()
                                ? "No se encontró un Java válido para Minecraft " + selectedVersion
                                + ". Requiere Java " + required
                                + " o superior. Instálalo o selecciona su ruta en Ajustes."
                                : currentJavaNote;
                    } else {
                        statusTip = "Java " + currentJavaMajor + " no es compatible con Minecraft "
                                + selectedVersion + " (requiere Java " + required + " o superior).";
                    }
                }
            }
        }
        boolean warning = "exclamation".equals(iconName);
        footerStatusLabel.setText(text);
        footerStatusLabel.getStyleClass().removeAll("status-ready", "status-warning");
        if (ready) {
            footerStatusLabel.getStyleClass().add("status-ready");
        } else if (warning) {
            footerStatusLabel.getStyleClass().add("status-warning");
        }
        if (statusTip == null || statusTip.isBlank()) {
            footerStatusLabel.setTooltip(null);
        } else {
            if (footerStatusTooltip == null) {
                footerStatusTooltip = new Tooltip();
                footerStatusTooltip.setWrapText(true);
                footerStatusTooltip.setMaxWidth(420);
            }
            footerStatusTooltip.setText(statusTip);
            footerStatusLabel.setTooltip(footerStatusTooltip);
        }
        footerIconHolder.getChildren().setAll(Icons.icon(
                iconName,
                warning ? 18 : 16,
                iconColor));
        footerMemoryLabel.setText("RAM (máx.): " + Ui.formatRam(backend.getConfig().getRamAllocation()));
    }

    void setStatus(String text) {
        transientStatus = text;
        refreshFooter();
    }

    // ----------------------------------------------------------------------------- window behaviour

    private void makeWindowDraggable(Node handle) {
        handle.setOnMousePressed(event -> {
            if (isInsideButton(event.getTarget())) {
                return;
            }
            if (event.getClickCount() == 2) {
                toggleMaximize();
                return;
            }
            windowDragOffsetX = event.getScreenX() - stage.getX();
            windowDragOffsetY = event.getScreenY() - stage.getY();
        });
        handle.setOnMouseDragged(event -> {
            if (isInsideButton(event.getTarget()) || stage.isMaximized() || resizeEdge != null) {
                return;
            }
            stage.setX(event.getScreenX() - windowDragOffsetX);
            stage.setY(event.getScreenY() - windowDragOffsetY);
        });
    }

    private void toggleMaximize() {
        stage.setMaximized(!stage.isMaximized());
    }

    private boolean isInsideButton(Object target) {
        if (!(target instanceof Node node)) {
            return false;
        }
        Node current = node;
        while (current != null) {
            if (current instanceof ButtonBase) {
                return true;
            }
            current = current.getParent();
        }
        return false;
    }

    private void installWindowResizing() {
        root.setOnMouseMoved(event -> {
            String edge = stage.isMaximized() || overlay.isVisible() ? null : edgeAt(event.getX(), event.getY());
            root.setCursor(cursorFor(edge));
        });
        root.setOnMousePressed(event -> {
            if (stage.isMaximized() || overlay.isVisible()) {
                return;
            }
            resizeEdge = edgeAt(event.getX(), event.getY());
            if (resizeEdge == null) {
                return;
            }
            resizeStartX = event.getScreenX();
            resizeStartY = event.getScreenY();
            resizeStartWidth = stage.getWidth();
            resizeStartHeight = stage.getHeight();
            resizeStartStageX = stage.getX();
            resizeStartStageY = stage.getY();
            event.consume();
        });
        root.setOnMouseDragged(event -> {
            if (resizeEdge == null || stage.isMaximized()) {
                return;
            }
            double dx = event.getScreenX() - resizeStartX;
            double dy = event.getScreenY() - resizeStartY;
            boolean west = resizeEdge.contains("W");
            boolean east = resizeEdge.contains("E");
            boolean north = resizeEdge.contains("N");
            boolean south = resizeEdge.contains("S");
            if (west) {
                double width = resizeStartWidth - dx;
                if (width >= stage.getMinWidth()) {
                    stage.setX(resizeStartStageX + dx);
                    stage.setWidth(width);
                }
            } else if (east) {
                stage.setWidth(Math.max(stage.getMinWidth(), resizeStartWidth + dx));
            }
            if (north) {
                double height = resizeStartHeight - dy;
                if (height >= stage.getMinHeight()) {
                    stage.setY(resizeStartStageY + dy);
                    stage.setHeight(height);
                }
            } else if (south) {
                stage.setHeight(Math.max(stage.getMinHeight(), resizeStartHeight + dy));
            }
            event.consume();
        });
        root.setOnMouseReleased(event -> resizeEdge = null);
    }

    private String edgeAt(double x, double y) {
        double margin = 6;
        boolean west = x <= margin;
        boolean east = x >= root.getWidth() - margin;
        boolean north = y <= margin;
        boolean south = y >= root.getHeight() - margin;
        if (north && west) return "NW";
        if (north && east) return "NE";
        if (south && west) return "SW";
        if (south && east) return "SE";
        if (west) return "W";
        if (east) return "E";
        if (north) return "N";
        if (south) return "S";
        return null;
    }

    private Cursor cursorFor(String edge) {
        if (edge == null) {
            return Cursor.DEFAULT;
        }
        return switch (edge) {
            case "N", "S" -> Cursor.V_RESIZE;
            case "E", "W" -> Cursor.H_RESIZE;
            case "NW", "SE" -> Cursor.NW_RESIZE;
            case "NE", "SW" -> Cursor.NE_RESIZE;
            default -> Cursor.DEFAULT;
        };
    }

    // ----------------------------------------------------------------------------- navigation & rendering

    void showPage(String page) {
        if (onboardingActive) {
            return;
        }
        if (page == null || page.isBlank()) {
            page = "inicio";
        }
        if (!Set.of("inicio", "instalaciones", "catalogo", "perfiles", "consola", "ajustes").contains(page)) {
            page = "inicio";
        }
        hideOverlay();
        currentPage = page;
        transientStatus = null;
        if ("instalaciones".equals(page)) {
            ensureSelectedInstalled();
        }
        renderCurrentPage();
        updateHeaderState();
        refreshFooter();
    }

    private void ensureSelectedInstalled() {
        List<String> installed = orderedInstalledVersions();
        if (!installed.isEmpty() && !installed.contains(selectedVersion)) {
            setSelectedVersionInternal(installed.get(0), true);
            ensureJavaRequirement(selectedVersion);
        }
    }

    void renderCurrentPage() {
        if (onboardingActive) {
            return;
        }
        consoleArea = null;
        consoleCountLabel = null;
        catalogView = null;
        installationsView = null;
        Node content;
        switch (currentPage) {
            case "instalaciones" -> {
                InstallationsView view = new InstallationsView(this);
                installationsView = view;
                content = view.getRoot();
            }
            case "catalogo" -> {
                CatalogView view = new CatalogView(this);
                catalogView = view;
                content = view.getRoot();
            }
            case "perfiles" -> content = ProfilesPage.build(this);
            case "consola" -> content = ConsolePage.build(this);
            case "ajustes" -> content = SettingsPage.build(this);
            default -> content = HomePage.build(this);
        }
        boolean pageChanged = renderedPage == null || !renderedPage.equals(currentPage);
        renderedPage = currentPage;
        pageHost.getChildren().setAll(content);
        if (pageChanged) {
            Ui.playEntrance(content, 8, 0, 180);
        }
        if (heroVideo != null) {
            if ("inicio".equals(currentPage)) {
                heroVideo.play();
            } else {
                heroVideo.pause();
            }
        }
    }

    /** Persistent hero wallpaper so re-renders of Inicio keep the video playing seamlessly. */
    VideoCoverPane heroBackground() {
        if (heroVideo == null) {
            heroVideo = new VideoCoverPane("/images/banner-home.png", 0.58, 0.42, "/images/hero-wallpaper.mp4");
            heroVideo.setRadius(16);
        }
        if (heroVideo.getParent() instanceof Pane parent) {
            parent.getChildren().remove(heroVideo);
        }
        return heroVideo;
    }

    /** Pause/play control for the looping hero video, shown only while the video is playing. */
    Button heroMediaToggle() {
        if (heroVideo == null) {
            return null;
        }
        if (heroMediaToggle == null) {
            Button toggle = new Button();
            toggle.getStyleClass().add("hero-media-toggle");
            toggle.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
            toggle.setFocusTraversable(true);
            toggle.visibleProperty().bind(heroVideo.availableProperty());
            toggle.managedProperty().bind(heroVideo.availableProperty());
            toggle.graphicProperty().bind(Bindings.createObjectBinding(
                    () -> Icons.icon(heroVideo.isUserPaused() ? "play" : "pause", 15, "ic-text"),
                    heroVideo.userPausedProperty()));
            toggle.accessibleTextProperty().bind(Bindings.createStringBinding(
                    () -> heroVideo.isUserPaused() ? "Reanudar video de fondo" : "Pausar video de fondo",
                    heroVideo.userPausedProperty()));
            Tooltip tip = new Tooltip();
            tip.textProperty().bind(toggle.accessibleTextProperty());
            toggle.setTooltip(tip);
            toggle.setOnAction(event -> heroVideo.toggleUserPaused());
            heroMediaToggle = toggle;
        }
        if (heroMediaToggle.getParent() instanceof Pane parent) {
            parent.getChildren().remove(heroMediaToggle);
        }
        return heroMediaToggle;
    }

    // ----------------------------------------------------------------------------- version state

    String selectedVersion() {
        return selectedVersion;
    }

    boolean isInstalled(String versionId) {
        return versionId != null && installedVersions.contains(versionId);
    }

    List<String> installedVersions() {
        return installedVersions;
    }

    List<String> orderedInstalledVersions() {
        if (installedVersions.isEmpty()) {
            return List.of();
        }
        if (knownVersions.isEmpty()) {
            return installedVersions;
        }
        Set<String> remaining = new HashSet<>(installedVersions);
        List<String> ordered = new ArrayList<>();
        for (MinecraftVersion version : knownVersions) {
            if (remaining.remove(version.getId())) {
                ordered.add(version.getId());
            }
        }
        for (String id : installedVersions) {
            if (remaining.remove(id)) {
                ordered.add(id);
            }
        }
        return ordered;
    }

    List<MinecraftVersion> knownVersions() {
        return knownVersions;
    }

    MinecraftVersion findKnownVersion(String id) {
        return id == null ? null : versionIndex.get(id);
    }

    Integer javaRequirement(String id) {
        if (id == null || id.isBlank()) {
            return null;
        }
        Integer cached = javaRequirements.get(id);
        if (cached != null) {
            return cached;
        }
        if (backend == null) {
            return null;
        }
        Integer local = backend.getInstalledJavaRequirement(id);
        if (local != null) {
            javaRequirements.put(id, local);
        }
        return local;
    }

    boolean isJavaRequirementLoading(String id) {
        return id != null && javaRequirementLoading.contains(id);
    }

    String selectedVersionLabel() {
        if (selectedVersion == null || selectedVersion.isBlank()) {
            return "Elegir versión";
        }
        Integer requirement = javaRequirement(selectedVersion);
        return "Vanilla · " + selectedVersion + (requirement == null ? "" : " · Java " + requirement);
    }

    void ensureJavaRequirement(String id) {
        if (id == null || id.isBlank() || backend == null) {
            return;
        }
        if (javaRequirements.containsKey(id)) {
            return;
        }
        Integer local = backend.getInstalledJavaRequirement(id);
        if (local != null) {
            javaRequirements.put(id, local);
            return;
        }
        if (javaRequirementFailed.contains(id) || javaRequirementLoading.contains(id)) {
            return;
        }
        MinecraftVersion version = findKnownVersion(id);
        if (version == null) {
            return;
        }
        if (!javaRequirementLoading.add(id)) {
            return;
        }
        workers.submit(() -> {
            try {
                Integer requirement = backend.fetchJavaRequirement(version);
                Platform.runLater(() -> {
                    javaRequirementLoading.remove(id);
                    if (requirement != null) {
                        javaRequirements.put(id, requirement);
                    } else {
                        javaRequirementFailed.add(id);
                    }
                    onJavaRequirementUpdated(id);
                });
            } catch (Exception error) {
                Platform.runLater(() -> {
                    javaRequirementLoading.remove(id);
                    javaRequirementFailed.add(id);
                    onJavaRequirementUpdated(id);
                });
            }
        });
    }

    private void onJavaRequirementUpdated(String id) {
        if (id == null || !id.equals(selectedVersion)) {
            return;
        }
        if ("inicio".equals(currentPage)) {
            renderCurrentPage();
        } else if ("instalaciones".equals(currentPage) && installationsView != null) {
            installationsView.refreshDetail();
        } else if ("catalogo".equals(currentPage) && catalogView != null) {
            catalogView.refreshDetail();
        }
        refreshFooter();
    }

    /** Resolves and caches the Java runtime Elipse will use to launch Minecraft. */
    private void ensureCurrentJava() {
        if (backend == null) {
            return;
        }
        String configured = backend.getConfig().getJavaPath();
        String path = configured == null ? "" : configured.trim();
        Integer required = javaRequirement(selectedVersion);
        String key = path + "|" + (required == null ? "" : required);
        if (key.equals(javaResolvedKey) || key.equals(javaResolvingKey)) {
            return;
        }
        final long generation = ++javaResolveGeneration;
        javaResolvingKey = key;
        currentJavaMajor = null;
        currentJavaNote = null;
        workers.submit(() -> {
            Integer major = null;
            String note = null;
            try {
                JavaSelection selection = backend.resolveCurrentJava(required);
                major = selection.installation().majorVersion();
                if (selection.fallback() && selection.note() != null && !selection.note().isBlank()) {
                    note = selection.note();
                }
            } catch (Exception error) {
                note = safeMessage(error);
            }
            final Integer detected = major;
            final String detectedNote = note;
            Platform.runLater(() -> {
                if (generation == javaResolveGeneration && key.equals(javaResolvingKey)) {
                    javaResolvingKey = null;
                }
                if (generation != javaResolveGeneration) {
                    ensureCurrentJava();
                    refreshFooter();
                    return;
                }
                String latest = backend.getConfig().getJavaPath();
                latest = latest == null ? "" : latest.trim();
                Integer latestRequired = javaRequirement(selectedVersion);
                String latestKey = latest + "|" + (latestRequired == null ? "" : latestRequired);
                if (!key.equals(latestKey)) {
                    ensureCurrentJava();
                    refreshFooter();
                    return;
                }
                javaResolvedKey = key;
                currentJavaMajor = detected;
                currentJavaNote = detectedNote;
                if (detected == null) {
                    appendLog("No se pudo resolver Java: "
                            + (detectedNote == null || detectedNote.isBlank() ? "no disponible." : detectedNote));
                } else if (detectedNote != null && !detectedNote.isBlank()) {
                    appendLog("Java: " + detectedNote);
                } else {
                    appendLog("Java detectado: " + detected + ".");
                }
                refreshFooter();
            });
        });
    }

    /** Forces Java detection again, e.g. after saving settings or installing a runtime. */
    private void refreshCurrentJava() {
        javaResolveGeneration++;
        javaResolvedKey = null;
        javaResolvingKey = null;
        currentJavaMajor = null;
        currentJavaNote = null;
        ensureCurrentJava();
    }

    void selectVersion(String id) {
        if (id == null || id.isBlank()) {
            return;
        }
        if (isBusy()) {
            return;
        }
        if (id.equals(selectedVersion)) {
            ensureJavaRequirement(id);
            return;
        }
        setSelectedVersionInternal(id, true);
        ensureJavaRequirement(id);
        if ("catalogo".equals(currentPage) && catalogView != null) {
            catalogView.refreshSelection();
        } else if ("instalaciones".equals(currentPage) && installationsView != null) {
            installationsView.refreshSelection();
        } else if ("inicio".equals(currentPage)) {
            renderCurrentPage();
        }
        refreshFooter();
    }

    void selectInstallation(String id) {
        selectVersion(id);
    }

    void openInstallation(String id) {
        if (id == null || id.isBlank()) {
            return;
        }
        if (!id.equals(selectedVersion)) {
            if (isBusy()) {
                return;
            }
            setSelectedVersionInternal(id, true);
            ensureJavaRequirement(id);
        }
        showPage("instalaciones");
    }

    void openCatalog() {
        showPage("catalogo");
    }

    private void setSelectedVersionInternal(String id, boolean save) {
        selectedVersion = id;
        backend.getConfig().setMinecraftVersion(id);
        if (save) {
            try {
                backend.saveConfig();
            } catch (IOException error) {
                appendLog("ERROR al guardar la versión seleccionada: " + safeMessage(error));
            }
        }
    }

    private static String sanitizeVersion(String value) {
        if (value == null || value.isBlank() || value.equalsIgnoreCase("latest")) {
            return "";
        }
        return value.trim();
    }

    // ----------------------------------------------------------------------------- backend data loading

    private void refreshLocalState() {
        try {
            installedVersions = List.copyOf(backend.getInstalledVersionIds());
        } catch (IOException error) {
            appendLog("No se pudo leer el directorio de versiones: " + safeMessage(error));
        }
        for (String id : installedVersions) {
            Integer requirement = backend.getInstalledJavaRequirement(id);
            if (requirement != null) {
                javaRequirements.put(id, requirement);
            }
        }
        ensureJavaRequirement(selectedVersion);
    }

    private void loadVersions() {
        versionsLoading = true;
        catalogError = null;
        appendLog("Consultando el catálogo oficial de versiones…");
        if (onboardingActive && onboardingView != null) {
            onboardingView.onCatalogUpdated();
        } else if ("catalogo".equals(currentPage)) {
            renderCurrentPage();
        }
        refreshFooter();
        workers.submit(() -> {
            try {
                List<MinecraftVersion> versions = backend.getAllVersions();
                Platform.runLater(() -> onVersionsLoaded(versions));
            } catch (Exception error) {
                Platform.runLater(() -> onVersionsFailed(safeMessage(error)));
            }
        });
    }

    void reloadVersions() {
        if (versionsLoading) {
            return;
        }
        versionsLoading = true;
        catalogError = null;
        if (onboardingActive && onboardingView != null) {
            onboardingView.onCatalogUpdated();
        } else if ("catalogo".equals(currentPage)) {
            renderCurrentPage();
        }
        refreshFooter();
        appendLog("Reintentando consulta del catálogo oficial…");
        workers.submit(() -> {
            try {
                List<MinecraftVersion> versions = backend.getAllVersions();
                Platform.runLater(() -> onVersionsLoaded(versions));
            } catch (Exception error) {
                Platform.runLater(() -> onVersionsFailed(safeMessage(error)));
            }
        });
    }

    private void onVersionsLoaded(List<MinecraftVersion> versions) {
        knownVersions = List.copyOf(versions);
        versionIndex.clear();
        for (MinecraftVersion version : knownVersions) {
            if (version.getId() != null) {
                versionIndex.put(version.getId(), version);
            }
        }
        versionsLoading = false;
        catalogError = null;
        appendLog("Catálogo oficial cargado: " + knownVersions.size() + " versiones.");

        if (selectedVersion.isBlank()) {
            String defaultRelease = knownVersions.stream()
                    .filter(version -> "release".equals(version.getType()))
                    .map(MinecraftVersion::getId)
                    .findFirst()
                    .orElseGet(() -> knownVersions.stream().findFirst().map(MinecraftVersion::getId).orElse(""));
            if (!defaultRelease.isBlank()) {
                setSelectedVersionInternal(defaultRelease, true);
                appendLog("Versión inicial seleccionada: " + defaultRelease + ".");
            }
        }
        ensureJavaRequirement(selectedVersion);

        if (onboardingActive && onboardingView != null) {
            onboardingView.onCatalogUpdated();
        } else if ("inicio".equals(currentPage) || "catalogo".equals(currentPage) || "instalaciones".equals(currentPage)) {
            renderCurrentPage();
        }
        refreshFooter();
    }

    private void onVersionsFailed(String message) {
        versionsLoading = false;
        catalogError = message;
        appendLog("ERROR catálogo: " + message);
        if (selectedVersion.isBlank() && !orderedInstalledVersions().isEmpty()) {
            setSelectedVersionInternal(orderedInstalledVersions().get(0), true);
        }
        ensureJavaRequirement(selectedVersion);
        if (onboardingActive && onboardingView != null) {
            onboardingView.onCatalogUpdated();
        } else if ("inicio".equals(currentPage) || "catalogo".equals(currentPage) || "instalaciones".equals(currentPage)) {
            renderCurrentPage();
        }
        refreshFooter();
    }

    boolean versionsLoading() {
        return versionsLoading;
    }

    String catalogError() {
        return catalogError;
    }

    boolean catalogShowSnapshots() {
        return catalogShowSnapshots;
    }

    void setCatalogShowSnapshots(boolean value) {
        catalogShowSnapshots = value;
    }

    String catalogQuery() {
        return catalogQuery;
    }

    void setCatalogQuery(String value) {
        catalogQuery = value == null ? "" : value;
    }

    // ----------------------------------------------------------------------------- play / install actions

    boolean isBusy() {
        return operationInProgress.get() || (activeProcess != null && activeProcess.isAlive());
    }

    boolean isOperationInProgress() {
        return operationInProgress.get();
    }

    boolean hasActiveProcess() {
        return activeProcess != null && activeProcess.isAlive();
    }

    boolean isRunningVersion(String id) {
        return activeProcess != null && activeProcess.isAlive() && id != null && id.equals(runningVersion);
    }

    String playActionText(String versionId, boolean uppercase) {
        String base;
        if (activeProcess != null && activeProcess.isAlive()) {
            base = versionId != null && versionId.equals(runningVersion) ? "En ejecución" : "Minecraft abierto";
        } else if (operationInProgress.get()) {
            base = isInstalled(versionId) ? "Preparando…" : "Instalando…";
        } else {
            base = isInstalled(versionId) ? "Jugar" : "Instalar y jugar";
        }
        return uppercase ? base.toUpperCase(Locale.ROOT) : base;
    }

    String playActionIcon(String versionId) {
        if (activeProcess != null && activeProcess.isAlive()) {
            return "play";
        }
        if (operationInProgress.get() && !isInstalled(versionId)) {
            return "download";
        }
        return isInstalled(versionId) ? "play" : "download";
    }

    void launchVersion(String id) {
        if (id == null || id.isBlank()) {
            return;
        }
        if (!id.equals(selectedVersion)) {
            if (isBusy()) {
                return;
            }
            setSelectedVersionInternal(id, true);
            ensureJavaRequirement(id);
        }
        launchSelectedVersion();
    }

    void launchSelectedVersion() {
        String version = selectedVersion;
        if (version == null || version.isBlank()) {
            showPage("catalogo");
            setStatus("Elige una versión primero");
            return;
        }
        if (activeProcess != null && activeProcess.isAlive()) {
            setStatus("Minecraft ya está ejecutándose");
            return;
        }
        if (!operationInProgress.compareAndSet(false, true)) {
            setStatus("Ya hay una operación en curso");
            return;
        }
        transientStatus = null;
        operationStatus = "Preparando Minecraft " + version + "…";
        PlayerProfile profile = backend.getProfileManager().getActiveProfile();
        appendLog("Iniciando preparación de Minecraft " + version + " con el perfil " + profile.getUsername() + " (offline).");
        resetDownloadProgress("Preparando Minecraft " + version + "…");
        renderCurrentPage();
        refreshFooter();

        workers.submit(() -> {
            try {
                Process process = backend.launchVersion(version, this::appendLog, this::onDownloadProgress);
                Platform.runLater(() -> {
                    operationInProgress.set(false);
                    operationStatus = null;
                    hideDownloadProgress();
                    activeProcess = process;
                    runningVersion = version;
                    appendLog("Proceso de Minecraft iniciado (PID " + process.pid() + "). El launcher puede cerrarse sin detenerlo.");
                    refreshLocalState();
                    renderCurrentPage();
                    refreshFooter();
                    process.onExit().thenAccept(done -> Platform.runLater(() -> {
                        if (activeProcess == process) {
                            activeProcess = null;
                            runningVersion = null;
                        }
                        appendLog("Proceso de Minecraft finalizado con código " + done.exitValue() + ".");
                        renderCurrentPage();
                        refreshFooter();
                    }));
                });
            } catch (Exception error) {
                error.printStackTrace(System.err);
                Platform.runLater(() -> {
                    operationInProgress.set(false);
                    operationStatus = null;
                    hideDownloadProgress();
                    appendLog("ERROR al iniciar Minecraft: " + safeMessage(error));
                    refreshLocalState();
                    renderCurrentPage();
                    refreshFooter();
                    showError("No se pudo iniciar Minecraft", error);
                });
            }
        });
    }

    void prepareVersion(String versionId) {
        if (versionId == null || versionId.isBlank()) {
            return;
        }
        boolean repair = isInstalled(versionId);
        if (activeProcess != null && activeProcess.isAlive()) {
            setStatus("Minecraft ya está ejecutándose");
            return;
        }
        if (!operationInProgress.compareAndSet(false, true)) {
            setStatus("Ya hay una operación en curso");
            return;
        }
        transientStatus = null;
        operationStatus = (repair ? "Reparando Minecraft " : "Instalando Minecraft ") + versionId + "…";
        appendLog((repair ? "Reparando archivos de Minecraft " : "Instalando Minecraft ") + versionId + "…");
        resetDownloadProgress((repair ? "Comprobando archivos de Minecraft " : "Preparando descarga de Minecraft ") + versionId + "…");
        renderCurrentPage();
        refreshFooter();

        workers.submit(() -> {
            try {
                Path path = backend.installVersion(versionId, this::onDownloadProgress);
                Platform.runLater(() -> {
                    operationInProgress.set(false);
                    operationStatus = null;
                    hideDownloadProgress();
                    appendLog("Instalación completada: " + path);
                    transientStatus = "Minecraft " + versionId + (repair ? " reparada" : " instalada");
                    refreshLocalState();
                    ensureJavaRequirement(versionId);
                    renderCurrentPage();
                    refreshFooter();
                });
            } catch (Exception error) {
                error.printStackTrace(System.err);
                Platform.runLater(() -> {
                    operationInProgress.set(false);
                    operationStatus = null;
                    hideDownloadProgress();
                    appendLog("ERROR de instalación: " + safeMessage(error));
                    refreshLocalState();
                    renderCurrentPage();
                    refreshFooter();
                    showError("No se pudo preparar Minecraft", error);
                });
            }
        });
    }

    void detectJavaInstallations(Consumer<List<JavaInstallation>> onSuccess, Consumer<Exception> onFailure) {
        setStatus("Buscando instalaciones de Java…");
        workers.submit(() -> {
            try {
                List<JavaInstallation> results = backend.detectJavaRuntimes();
                Platform.runLater(() -> onSuccess.accept(results));
            } catch (Exception error) {
                Platform.runLater(() -> onFailure.accept(error));
            }
        });
    }

    // ----------------------------------------------------------------------------- profiles & settings

    LauncherBackend backend() {
        return backend;
    }

    LauncherConfig config() {
        return backend.getConfig();
    }

    ProfileAvatarService avatarService() {
        return avatarService;
    }

    Stage stage() {
        return stage;
    }

    String selectedProfileId() {
        return selectedProfileId;
    }

    void setSelectedProfileId(String id) {
        if (id != null && !id.isBlank()) {
            selectedProfileId = id;
        }
    }

    void activateProfile(String id) {
        try {
            backend.getProfileManager().selectProfile(id);
            selectedProfileId = id;
            PlayerProfile profile = backend.getProfileManager().getActiveProfile();
            appendLog("Perfil activo: " + profile.getUsername() + " (offline).");
            refreshHeaderProfile();
            refreshFooter();
            transientStatus = "Perfil activo: " + profile.getUsername();
            renderCurrentPage();
            refreshFooter();
        } catch (Exception error) {
            showError("No se pudo activar el perfil", error);
        }
    }

    void assignAvatar(PlayerProfile profile) {
        if (profile == null) {
            return;
        }
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Seleccionar imagen para el avatar de " + profile.getUsername());
        chooser.getExtensionFilters().addAll(
                new FileChooser.ExtensionFilter("Imágenes", "*.png", "*.jpg", "*.jpeg", "*.gif", "*.bmp"),
                new FileChooser.ExtensionFilter("Todos los archivos", "*.*"));
        var file = chooser.showOpenDialog(stage);
        if (file == null) {
            return;
        }
        try {
            avatarService.assignAvatar(backend.getConfig(), profile, file.toPath());
            appendLog("Avatar actualizado para " + profile.getUsername() + ".");
            selectedProfileId = profile.getId();
            refreshHeaderProfile();
            transientStatus = "Avatar actualizado para " + profile.getUsername();
            renderCurrentPage();
            refreshFooter();
        } catch (Exception error) {
            showError("Imagen no válida", error);
        }
    }

    void confirmDeleteProfile(PlayerProfile profile) {
        if (profile == null) {
            return;
        }
        showConfirm(
                "Eliminar perfil",
                "¿Eliminar el perfil local " + profile.getUsername() + "? Esta acción no se puede deshacer.",
                "Eliminar",
                true,
                () -> {
                    try {
                        backend.getProfileManager().deleteProfile(profile.getId());
                        appendLog("Perfil local eliminado: " + profile.getUsername() + ".");
                        PlayerProfile active = backend.getProfileManager().getActiveProfile();
                        selectedProfileId = active.getId();
                        refreshHeaderProfile();
                        transientStatus = "Perfil eliminado";
                        renderCurrentPage();
                        refreshFooter();
                    } catch (Exception error) {
                        showError("No se pudo eliminar el perfil", error);
                    }
                });
    }

    void applySettings(String rawJavaPath, int minimum, int maximum, List<String> customArguments) throws IOException {
        if (minimum < 256) {
            throw new IllegalArgumentException("La memoria mínima debe ser de al menos 256 MB.");
        }
        if (maximum < 512) {
            throw new IllegalArgumentException("La memoria máxima debe ser de al menos 512 MB.");
        }
        if (minimum > maximum) {
            throw new IllegalArgumentException("La memoria mínima no puede ser mayor que la memoria máxima.");
        }
        String javaPath = rawJavaPath == null ? "" : rawJavaPath.trim();
        if (!javaPath.isBlank()) {
            Path path = Path.of(javaPath);
            if (!path.isAbsolute() || !Files.isRegularFile(path)) {
                throw new IllegalArgumentException("La ruta de Java debe ser absoluta y apuntar a un archivo ejecutable existente.");
            }
        }
        LauncherConfig config = backend.getConfig();
        String previousJavaPath = config.getJavaPath();
        int previousMinimum = config.getRamMinimum();
        int previousMaximum = config.getRamAllocation();
        List<String> previousArguments = config.getCustomJvmArguments() == null
                ? new ArrayList<>()
                : new ArrayList<>(config.getCustomJvmArguments());
        config.setJavaPath(javaPath);
        config.setRamMinimum(minimum);
        config.setRamAllocation(maximum);
        config.setCustomJvmArguments(new ArrayList<>(customArguments == null ? List.of() : customArguments));
        try {
            backend.saveConfig();
        } catch (IOException error) {
            config.setJavaPath(previousJavaPath);
            config.setRamMinimum(previousMinimum);
            config.setRamAllocation(previousMaximum);
            config.setCustomJvmArguments(previousArguments);
            throw error;
        }
        appendLog("Ajustes guardados: RAM " + minimum + "-" + maximum + " MB, Java "
                + (javaPath.isBlank() ? "automático" : javaPath) + ".");
        refreshCurrentJava();
        refreshFooter();
        setStatus("Ajustes guardados");
    }

    // ----------------------------------------------------------------------------- console

    void attachConsole(TextArea area, Label countLabel) {
        consoleArea = area;
        consoleCountLabel = countLabel;
        flushPendingLogs();
        area.setText(consoleText());
        area.positionCaret(area.getLength());
        updateConsoleCount();
    }

    private String consoleText() {
        return String.join(System.lineSeparator(), consoleLines);
    }

    private void updateConsoleCount() {
        if (consoleCountLabel != null) {
            consoleCountLabel.setText(consoleLines.size() + (consoleLines.size() == 1 ? " línea" : " líneas"));
        }
    }

    void appendLog(String message) {
        if (message == null) {
            return;
        }
        String timestamp = "[" + LocalTime.now().withNano(0) + "] ";
        String[] parts = message.split("\\R", -1);
        boolean queued = false;
        for (String part : parts) {
            if (part == null) {
                continue;
            }
            String trimmed = part.stripTrailing();
            if (trimmed.isEmpty()) {
                continue;
            }
            pendingLogLines.add(timestamp + trimmed);
            queued = true;
        }
        if (queued) {
            scheduleLogDrain();
        }
    }

    private void scheduleLogDrain() {
        if (logDrainScheduled.compareAndSet(false, true)) {
            Platform.runLater(this::drainPendingLogs);
        }
    }

    private void drainPendingLogs() {
        logDrainScheduled.set(false);
        appendPendingBatch(600);
        if (!pendingLogLines.isEmpty()) {
            scheduleLogDrain();
        }
    }

    /** Drains queued log lines immediately on the FX thread (used by console actions). */
    private void flushPendingLogs() {
        while (!pendingLogLines.isEmpty()) {
            appendPendingBatch(1000);
        }
    }

    private void appendPendingBatch(int limit) {
        List<String> batch = new ArrayList<>();
        for (int index = 0; index < limit; index++) {
            String line = pendingLogLines.poll();
            if (line == null) {
                break;
            }
            batch.add(line);
        }
        if (batch.isEmpty()) {
            return;
        }
        consoleLines.addAll(batch);
        boolean trimmed = false;
        if (consoleLines.size() > MAX_CONSOLE_LINES) {
            int excess = consoleLines.size() - MAX_CONSOLE_LINES;
            consoleLines.subList(0, excess).clear();
            trimmed = true;
        }
        if (consoleArea != null) {
            if (trimmed) {
                consoleArea.setText(consoleText());
            } else {
                consoleArea.appendText(String.join(System.lineSeparator(), batch) + System.lineSeparator());
            }
            consoleArea.positionCaret(consoleArea.getLength());
        }
        updateConsoleCount();
    }

    void copyConsoleLogs() {
        flushPendingLogs();
        Ui.copyToClipboard(consoleText());
        setStatus("Logs copiados al portapapeles");
    }

    void clearConsole() {
        pendingLogLines.clear();
        consoleLines.clear();
        if (consoleArea != null) {
            consoleArea.clear();
        }
        updateConsoleCount();
        setStatus("Consola limpiada");
    }

    void exportConsoleLogs() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Exportar consola de Elipse");
        chooser.setInitialFileName("elipse-log.txt");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Archivo de texto", "*.txt"));
        var file = chooser.showSaveDialog(stage);
        if (file == null) {
            return;
        }
        try {
            flushPendingLogs();
            Files.writeString(file.toPath(), consoleText());
            setStatus("Logs exportados");
        } catch (IOException error) {
            showError("No se pudieron exportar los logs", error);
        }
    }

    // ----------------------------------------------------------------------------- dropdown & dialogs

    void showVersionPicker(Node anchor) {
        if (isBusy() || selectedVersion.isBlank()) {
            return;
        }
        final double panelWidth = 342;
        VBox panel = new VBox(1);
        panel.getStyleClass().add("dropdown-panel");
        panel.setPrefWidth(panelWidth);
        panel.setMinWidth(panelWidth);
        panel.setMaxWidth(panelWidth);
        panel.setMaxHeight(Region.USE_PREF_SIZE);

        VBox options = new VBox(1);
        Set<String> listed = new LinkedHashSet<>();
        addDropdownHeader(options, "SELECCIÓN ACTUAL");
        HBox selectedRow = addVersionOption(options, selectedVersion, true, true);
        listed.add(selectedVersion);

        List<String> installedOthers = new ArrayList<>();
        for (String id : orderedInstalledVersions()) {
            if (!listed.contains(id) && installedOthers.size() < 2) {
                installedOthers.add(id);
            }
        }
        if (!installedOthers.isEmpty()) {
            addDropdownHeader(options, "INSTALADAS");
            for (String id : installedOthers) {
                addVersionOption(options, id, false, false);
                listed.add(id);
            }
        }

        List<MinecraftVersion> latest = new ArrayList<>();
        for (MinecraftVersion version : knownVersions) {
            if ("release".equals(version.getType()) && !listed.contains(version.getId()) && latest.size() < 3) {
                latest.add(version);
            }
        }
        if (!latest.isEmpty()) {
            addDropdownHeader(options, "ÚLTIMAS VERSIONES");
            for (MinecraftVersion version : latest) {
                addVersionOption(options, version.getId(), false, false);
                listed.add(version.getId());
            }
        }

        ScrollPane optionsScroll = new ScrollPane(options);
        optionsScroll.setFitToWidth(true);
        optionsScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        optionsScroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        optionsScroll.getStyleClass().addAll("clean-scroll", "dropdown-scroll");
        optionsScroll.setFocusTraversable(false);
        optionsScroll.setMinHeight(0);
        optionsScroll.setMaxHeight(Double.MAX_VALUE);
        VBox.setVgrow(optionsScroll, Priority.ALWAYS);
        pickerScroll = optionsScroll;
        panel.getChildren().add(optionsScroll);

        Region separator = new Region();
        separator.getStyleClass().add("dropdown-separator");
        panel.getChildren().add(separator);

        HBox action = new HBox(9);
        action.getStyleClass().add("dropdown-action");
        action.setAlignment(Pos.CENTER_LEFT);
        action.setMinHeight(Region.USE_PREF_SIZE);
        action.getChildren().addAll(
                Icons.icon("search", 15, "ic-tile"),
                Ui.label("Explorar catálogo completo", "dropdown-action-text"),
                Ui.hSpacer(),
                Icons.icon("arrow-right", 15, "ic-tile")
        );
        Ui.makeClickable(action, "Explorar catálogo completo", () -> {
            hideOverlay();
            showPage("catalogo");
        });
        panel.getChildren().add(action);

        if (!overlay.isVisible() && root.getScene() != null) {
            overlayReturnFocus = root.getScene().getFocusOwner();
        }
        overlayIsPicker = true;

        Region scrim = new Region();
        scrim.getStyleClass().add("dropdown-scrim");
        scrim.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
        scrim.setOnMouseClicked(event -> {
            hideOverlay();
            event.consume();
        });

        overlay.getChildren().setAll(scrim, panel);
        StackPane.setAlignment(panel, Pos.TOP_LEFT);
        overlay.setVisible(true);
        root.applyCss();
        panel.applyCss();

        double innerWidth = panelWidth - 16;
        double contentHeight = Math.ceil(options.prefHeight(innerWidth));
        double maxPanelHeight = Math.max(220, root.getHeight() - 24);
        double chromeHeight = Math.ceil(action.prefHeight(innerWidth)) + 1 + 16 + 2;
        double viewportHeight = Math.max(120, Math.min(contentHeight, maxPanelHeight - chromeHeight));
        optionsScroll.setPrefViewportHeight(viewportHeight);
        panel.applyCss();
        double panelHeight = Math.min(maxPanelHeight, Math.ceil(panel.prefHeight(panelWidth)));

        Bounds anchorScene = anchor.localToScene(anchor.getBoundsInLocal());
        Point2D topLeft = root.sceneToLocal(anchorScene.getMinX(), anchorScene.getMinY());
        Point2D bottomRight = root.sceneToLocal(anchorScene.getMaxX(), anchorScene.getMaxY());
        double x = Math.max(12, Math.min(topLeft.getX(), root.getWidth() - panelWidth - 12));
        double below = bottomRight.getY() + 8;
        double above = topLeft.getY() - 8 - panelHeight;
        double y;
        if (below + panelHeight <= root.getHeight() - 12) {
            y = below;
        } else if (above >= 12) {
            y = above;
        } else {
            y = Math.max(12, root.getHeight() - panelHeight - 12);
        }
        panel.setTranslateX(x);
        panel.setTranslateY(y);
        Ui.playFadeIn(scrim, 0, 120);
        Ui.playPopIn(panel, 0, 0, 150);
        if (selectedRow != null) {
            Node initialFocus = selectedRow;
            Platform.runLater(initialFocus::requestFocus);
        }
    }

    private void addDropdownHeader(VBox panel, String text) {
        Label header = Ui.label(text, "dropdown-header");
        panel.getChildren().add(header);
    }

    private HBox addVersionOption(VBox panel, String id, boolean current, boolean isSelected) {
        boolean installed = isInstalled(id);
        Integer requirement = javaRequirement(id);
        String subtitle;
        if (current && !installed) {
            subtitle = "No instalada · se instalará al jugar";
        } else if (installed) {
            subtitle = "Instalada" + (requirement == null ? "" : " · Java " + requirement);
        } else {
            MinecraftVersion version = findKnownVersion(id);
            subtitle = "Disponible" + (version == null ? "" : " · " + Ui.prettyDate(version.getReleaseTime()));
        }

        HBox row = new HBox(10);
        row.getStyleClass().add("dropdown-item");
        if (isSelected) {
            row.getStyleClass().add("selected");
        }
        row.setAlignment(Pos.CENTER_LEFT);
        VBox text = new VBox(1);
        text.setMinWidth(0);
        HBox.setHgrow(text, Priority.ALWAYS);
        text.getChildren().addAll(
                Ui.label("Vanilla · " + id, "dropdown-title"),
                Ui.label(subtitle, "dropdown-sub")
        );
        row.getChildren().addAll(
                VersionArtwork.thumbnail(id, 46, 28, 7),
                text,
                isSelected ? Icons.icon("check", 16, "ic-success") : new Region()
        );
        Ui.makeClickable(row, "Elegir Minecraft " + id
                + (isSelected ? ", selección actual" : installed ? ", instalada" : ""), () -> {
            hideOverlay();
            selectVersion(id);
        });
        panel.getChildren().add(row);
        return row;
    }

    private Region buildDialogScrim() {
        Region scrim = new Region();
        scrim.getStyleClass().add("dialog-scrim");
        scrim.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
        scrim.setOnMouseClicked(event -> event.consume());
        scrim.setOnMousePressed(event -> event.consume());
        return scrim;
    }

    private VBox buildDialogCard(String iconName, String iconColorClass, String tileClass, String title, String message) {
        VBox card = new VBox(18);
        card.getStyleClass().add("dialog-card");
        card.setPrefWidth(446);
        card.setMaxWidth(446);
        card.setMaxHeight(Region.USE_PREF_SIZE);

        StackPane tile = Ui.iconTileColored(iconName, iconColorClass, 20, 42, tileClass);
        Label titleLabel = Ui.label(title, "dialog-title");
        Label messageLabel = Ui.label(message, "dialog-message");
        messageLabel.setWrapText(true);
        messageLabel.setMaxWidth(336);
        VBox text = new VBox(4, titleLabel, messageLabel);
        text.setMinWidth(0);
        HBox.setHgrow(text, Priority.ALWAYS);

        HBox header = new HBox(12, tile, text);
        header.setAlignment(Pos.TOP_LEFT);
        card.getChildren().add(header);
        return card;
    }

    private HBox dialogButtons(Node... buttons) {
        HBox row = new HBox(8);
        row.setAlignment(Pos.CENTER_RIGHT);
        row.getChildren().addAll(buttons);
        return row;
    }

    private void showModal(Node card) {
        if (!overlay.isVisible() && root.getScene() != null) {
            overlayReturnFocus = root.getScene().getFocusOwner();
        }
        overlayIsPicker = false;
        Region scrim = buildDialogScrim();
        overlay.getChildren().setAll(scrim, card);
        StackPane.setAlignment(card, Pos.CENTER);
        overlay.setVisible(true);
        Ui.playFadeIn(scrim, 0, 130);
        Ui.playPopIn(card, -6, 0, 170);
    }

    private void hideOverlay() {
        if (overlay == null) {
            return;
        }
        boolean wasVisible = overlay.isVisible();
        overlay.setVisible(false);
        overlay.getChildren().clear();
        overlayIsPicker = false;
        pickerScroll = null;
        Node returnFocus = overlayReturnFocus;
        overlayReturnFocus = null;
        if (wasVisible && returnFocus != null) {
            Platform.runLater(() -> {
                if (returnFocus.getScene() != null && returnFocus.isVisible() && !returnFocus.isDisabled()) {
                    returnFocus.requestFocus();
                } else if (root.getScene() != null) {
                    root.requestFocus();
                }
            });
        }
    }

    private boolean moveOverlayFocus(int delta) {
        List<Node> focusable = new ArrayList<>();
        collectFocusable(overlay, focusable);
        if (focusable.isEmpty()) {
            return false;
        }
        Scene currentScene = overlay.getScene();
        Node owner = currentScene == null ? null : currentScene.getFocusOwner();
        int index = focusable.indexOf(owner);
        int next;
        if (index < 0) {
            next = delta >= 0 ? 0 : focusable.size() - 1;
        } else {
            next = Math.floorMod(index + delta, focusable.size());
        }
        Node target = focusable.get(next);
        target.requestFocus();
        if (overlayIsPicker) {
            ensurePickerFocusVisible(target);
        }
        return true;
    }

    private void ensurePickerFocusVisible(Node target) {
        if (pickerScroll == null || target == null) {
            return;
        }
        Node content = pickerScroll.getContent();
        if (content == null) {
            return;
        }
        Bounds viewport = pickerScroll.getViewportBounds();
        double scrollable = content.getBoundsInLocal().getHeight() - viewport.getHeight();
        if (scrollable <= 1) {
            return;
        }
        Bounds targetBounds = content.sceneToLocal(target.localToScene(target.getBoundsInLocal()));
        double currentTop = pickerScroll.getVvalue() * scrollable;
        double currentBottom = currentTop + viewport.getHeight();
        double desiredTop = currentTop;
        if (targetBounds.getMinY() < currentTop) {
            desiredTop = targetBounds.getMinY();
        } else if (targetBounds.getMaxY() > currentBottom) {
            desiredTop = targetBounds.getMaxY() - viewport.getHeight();
        }
        pickerScroll.setVvalue(Math.max(0, Math.min(1, desiredTop / scrollable)));
    }

    private void collectFocusable(Node node, List<Node> out) {
        if (node == null || !node.isVisible() || node.isDisabled() || node.isMouseTransparent()) {
            return;
        }
        if (node != overlay && node.isFocusTraversable()) {
            out.add(node);
        }
        if (node instanceof Parent parent) {
            for (Node child : parent.getChildrenUnmodifiable()) {
                collectFocusable(child, out);
            }
        }
    }

    void showMessage(String title, String message, boolean error, Runnable onClose) {
        VBox card = buildDialogCard(
                error ? "alert" : "info",
                error ? "ic-danger" : "ic-tile",
                error ? "tile-danger" : "",
                title,
                message == null || message.isBlank() ? "Ocurrió un error inesperado." : message);
        Button ok = new Button("Entendido");
        ok.getStyleClass().add("btn-primary");
        ok.setDefaultButton(true);
        ok.setOnAction(event -> {
            hideOverlay();
            if (onClose != null) {
                onClose.run();
            }
        });
        card.getChildren().add(dialogButtons(ok));
        showModal(card);
        Platform.runLater(ok::requestFocus);
    }

    void showError(String title, Throwable error) {
        showMessage(title, safeMessage(error), true, null);
    }

    void showError(String title, String message) {
        showMessage(title, message, true, null);
    }

    void showConfirm(String title, String message, String confirmLabel, boolean danger, Runnable onConfirm) {
        VBox card = buildDialogCard(
                danger ? "alert" : "info",
                danger ? "ic-danger" : "ic-tile",
                danger ? "tile-danger" : "",
                title,
                message);
        Button cancel = new Button("Cancelar");
        cancel.getStyleClass().add("btn-ghost");
        cancel.setCancelButton(true);
        cancel.setOnAction(event -> hideOverlay());
        Button confirm = new Button(confirmLabel);
        confirm.getStyleClass().add(danger ? "btn-danger-solid" : "btn-primary");
        confirm.setDefaultButton(true);
        confirm.setOnAction(event -> {
            hideOverlay();
            if (onConfirm != null) {
                onConfirm.run();
            }
        });
        card.getChildren().add(dialogButtons(cancel, confirm));
        showModal(card);
        Platform.runLater(cancel::requestFocus);
    }

    void promptCreateProfile() {
        VBox card = buildDialogCard(
                "user",
                "ic-tile",
                "",
                "Nuevo perfil offline",
                "Crea una identidad local para jugar sin conexión. No se autentica con Microsoft ni habilita servidores premium.");

        Label fieldLabel = Ui.label("NOMBRE DE USUARIO", "field-label");
        TextField username = new TextField();
        username.setPromptText("De 3 a 16 letras, números o _");
        username.setAccessibleText("Nombre de usuario");
        username.setAccessibleHelp("De 3 a 16 letras, números o guiones bajos, sin espacios.");
        fieldLabel.setLabelFor(username);
        Label errorLabel = Ui.label("", "field-error");
        errorLabel.setWrapText(true);
        errorLabel.setVisible(false);
        errorLabel.setManaged(false);
        VBox field = new VBox(5, fieldLabel, username, errorLabel);

        Runnable clearError = () -> {
            errorLabel.setVisible(false);
            errorLabel.setManaged(false);
            username.getStyleClass().remove("field-invalid");
        };
        Consumer<String> showUsernameError = message -> {
            errorLabel.setText(message);
            errorLabel.setVisible(true);
            errorLabel.setManaged(true);
            if (!username.getStyleClass().contains("field-invalid")) {
                username.getStyleClass().add("field-invalid");
            }
            username.requestFocus();
        };
        username.textProperty().addListener((observable, oldValue, newValue) -> clearError.run());

        Button cancel = new Button("Cancelar");
        cancel.getStyleClass().add("btn-ghost");
        cancel.setCancelButton(true);
        cancel.setOnAction(event -> hideOverlay());

        Button create = new Button("Crear perfil");
        create.getStyleClass().add("btn-primary");
        create.setDefaultButton(true);

        Runnable submit = () -> {
            String value = username.getText() == null ? "" : username.getText().trim();
            if (!value.matches("[a-zA-Z0-9_]{3,16}")) {
                showUsernameError.accept("Usa de 3 a 16 letras, números o guiones bajos, sin espacios.");
                return;
            }
            try {
                PlayerProfile profile = backend.getProfileManager().createProfile(value);
                backend.getProfileManager().selectProfile(profile.getId());
                selectedProfileId = profile.getId();
                hideOverlay();
                appendLog("Perfil local creado: " + profile.getUsername() + " (offline).");
                refreshHeaderProfile();
                transientStatus = "Perfil creado: " + profile.getUsername();
                renderCurrentPage();
                refreshFooter();
            } catch (IllegalArgumentException error) {
                String raw = error.getMessage() == null ? "" : error.getMessage().toLowerCase(Locale.ROOT);
                showUsernameError.accept(raw.contains("exists")
                        ? "Ya existe un perfil con ese nombre."
                        : "No se pudo crear el perfil: " + safeMessage(error));
            } catch (Exception error) {
                showUsernameError.accept(safeMessage(error));
            }
        };
        username.setOnAction(event -> submit.run());
        create.setOnAction(event -> submit.run());

        card.getChildren().addAll(field, dialogButtons(cancel, create));
        showModal(card);
        Platform.runLater(username::requestFocus);
    }

    // ----------------------------------------------------------------------------- misc

    private void showFatalError(Exception error) {
        Alert alert = new Alert(Alert.AlertType.ERROR, "No se pudo abrir la configuración de Elipse.\n\n" + safeMessage(error));
        alert.setTitle("Elipse Launcher");
        alert.setHeaderText("No se pudo iniciar");
        alert.showAndWait();
        Platform.exit();
    }

    String safeMessage(Throwable error) {
        if (error == null) {
            return "Error desconocido.";
        }
        String message = error.getMessage();
        return message == null || message.isBlank() ? error.getClass().getSimpleName() : message;
    }
}
