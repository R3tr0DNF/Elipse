package io.github.r3tr0.elipse.app;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.r3tr0.elipse.auth.AuthenticationResult;
import io.github.r3tr0.elipse.auth.OfflineAuthenticationProvider;
import io.github.r3tr0.elipse.config.AppPaths;
import io.github.r3tr0.elipse.config.ConfigService;
import io.github.r3tr0.elipse.config.LauncherConfig;
import io.github.r3tr0.elipse.download.DownloadProgress;
import io.github.r3tr0.elipse.download.DownloadProgressListener;
import io.github.r3tr0.elipse.install.MinecraftInstallationService;
import io.github.r3tr0.elipse.launch.ClasspathBuilder;
import io.github.r3tr0.elipse.launch.JavaInstallation;
import io.github.r3tr0.elipse.launch.JavaRuntimeService;
import io.github.r3tr0.elipse.launch.JavaSelection;
import io.github.r3tr0.elipse.launch.MinecraftArgumentsBuilder;
import io.github.r3tr0.elipse.launch.MinecraftLaunchService;
import io.github.r3tr0.elipse.profile.PlayerProfile;
import io.github.r3tr0.elipse.profile.ProfileManager;
import io.github.r3tr0.elipse.version.MinecraftVersion;
import io.github.r3tr0.elipse.version.VersionManifestService;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.stream.Stream;

/** Application-facing adapter over the existing Elipse launcher services. */
public final class LauncherBackend {

    private final ConfigService configService = new ConfigService();
    private final LauncherConfig config;
    private final ProfileManager profileManager;
    private final VersionManifestService versionService = new VersionManifestService();
    private final MinecraftInstallationService installationService = new MinecraftInstallationService();
    private final JavaRuntimeService javaRuntimeService = new JavaRuntimeService();
    private final MinecraftLaunchService launchService = new MinecraftLaunchService();
    private final ObjectMapper mapper = new ObjectMapper();
    private final Map<String, Integer> javaRequirementCache = new ConcurrentHashMap<>();

    public LauncherBackend() throws IOException {
        this.config = configService.load();
        this.profileManager = new ProfileManager(config, configService);
    }

    public LauncherConfig getConfig() {
        return config;
    }

    public ConfigService getConfigService() {
        return configService;
    }

    public ProfileManager getProfileManager() {
        return profileManager;
    }

    public List<MinecraftVersion> getVersions(boolean snapshots) throws IOException, InterruptedException {
        return snapshots ? versionService.getSnapshotVersions() : versionService.getReleaseVersions();
    }

    public List<MinecraftVersion> getAllVersions() throws IOException, InterruptedException {
        return versionService.getVersions();
    }

    public List<JavaInstallation> detectJavaRuntimes() {
        return javaRuntimeService.detectInstallations();
    }

    public List<Path> detectJavaInstallations() {
        return javaRuntimeService.detectJavaInstallations();
    }

    public Path getGameDirectory() {
        return AppPaths.getDefaultMinecraftDirectory();
    }

    public List<String> getInstalledVersionIds() throws IOException {
        Path versionsDirectory = getGameDirectory().resolve("versions");
        if (!Files.isDirectory(versionsDirectory)) {
            return List.of();
        }

        List<String> ids = new ArrayList<>();
        try (Stream<Path> paths = Files.list(versionsDirectory)) {
            paths.filter(Files::isDirectory).forEach(directory -> {
                String id = directory.getFileName().toString();
                if (Files.isRegularFile(directory.resolve(id + ".jar"))
                        && Files.isRegularFile(directory.resolve(id + ".json"))) {
                    ids.add(id);
                }
            });
        }
        ids.sort(Comparator.reverseOrder());
        return ids;
    }

    /**
     * Reads the Java major version required by an already installed version from its local
     * metadata file. Returns {@code null} when the data is not available.
     */
    public Integer getInstalledJavaRequirement(String versionId) {
        if (versionId == null || versionId.isBlank()) {
            return null;
        }
        Integer cached = javaRequirementCache.get(versionId);
        if (cached != null) {
            return cached;
        }
        try {
            Path versionDir = getGameDirectory().resolve("versions").resolve(versionId);
            Path versionJson = versionDir.resolve(versionId + ".json");
            if (!Files.isRegularFile(versionJson)) {
                return null;
            }
            JsonNode major = mapper.readTree(versionJson.toFile()).path("javaVersion").path("majorVersion");
            if (!major.isIntegralNumber() || major.asInt() <= 0) {
                return null;
            }
            int value = major.asInt();
            javaRequirementCache.put(versionId, value);
            return value;
        } catch (IOException error) {
            return null;
        }
    }

    /**
     * Resolves the Java runtime Elipse would use for Minecraft. Blank paths use automatic
     * detection, invalid or incompatible configured paths fall back to the best detected runtime.
     */
    public JavaSelection resolveCurrentJava(Integer requiredMajor) throws IOException {
        return javaRuntimeService.selectJava(config.getJavaPath(), requiredMajor);
    }

    /**
     * Major version of the Java runtime Elipse would use to launch Minecraft: automatically
     * detected when no custom path is configured.
     */
    public int getCurrentJavaMajorVersion() throws IOException, InterruptedException {
        return resolveCurrentJava(null).installation().majorVersion();
    }

    /**
     * Resolves (and caches) the Java major version required by a catalog version. This performs
     * network I/O and must be called from a worker thread.
     */
    public Integer fetchJavaRequirement(MinecraftVersion version) throws IOException, InterruptedException {
        if (version == null) {
            return null;
        }
        Integer installed = getInstalledJavaRequirement(version.getId());
        if (installed != null) {
            return installed;
        }
        Integer cached = javaRequirementCache.get(version.getId());
        if (cached != null) {
            return cached;
        }
        JsonNode major = versionService.getVersionDetails(version).path("javaVersion").path("majorVersion");
        if (!major.isIntegralNumber() || major.asInt() <= 0) {
            return null;
        }
        int value = major.asInt();
        javaRequirementCache.put(version.getId(), value);
        return value;
    }

    public Path installVersion(String versionId) throws IOException, InterruptedException {
        return installVersion(versionId, DownloadProgressListener.NOOP);
    }

    public Path installVersion(String versionId, DownloadProgressListener progressListener)
            throws IOException, InterruptedException {
        return installationService.installVersion(versionId, progressListener);
    }

    public void saveConfig() throws IOException {
        configService.save(config);
    }

    public Process launchVersion(String requestedVersionId, Consumer<String> output) throws IOException, InterruptedException {
        return launchVersion(requestedVersionId, output, DownloadProgressListener.NOOP);
    }

    public Process launchVersion(
            String requestedVersionId,
            Consumer<String> output,
            DownloadProgressListener progressListener
    ) throws IOException, InterruptedException {
        DownloadProgressListener progress = progressListener == null
                ? DownloadProgressListener.NOOP
                : progressListener;

        // Fail before downloading if there is no usable Java at all.
        JavaSelection availableJava = javaRuntimeService.selectJava(
                config.getJavaPath(), getInstalledJavaRequirement(requestedVersionId));
        System.out.println("Java available: " + availableJava.installation().displayName()
                + " (" + availableJava.installation().executable() + ")");
        if (availableJava.fallback() && availableJava.note() != null) {
            System.out.println("Java note: " + availableJava.note());
        }

        Path clientJar = installationService.installVersion(requestedVersionId, progress);
        String versionId = clientJar.getFileName().toString().replaceFirst("\\.jar$", "");

        progress.onProgress(DownloadProgress.preparing("Preparando inicio de Minecraft " + versionId + "…"));

        System.out.println("Selected Minecraft version: " + versionId);

        Path gameDirectory = getGameDirectory();
        Path versionJson = gameDirectory.resolve("versions").resolve(versionId).resolve(versionId + ".json");
        JsonNode versionDetails = mapper.readTree(versionJson.toFile());

        PlayerProfile profile = profileManager.getActiveProfile();
        AuthenticationResult authentication = new OfflineAuthenticationProvider().authenticate(profile.getUsername());

        System.out.println("Offline authentication:");
        System.out.println("Username: " + authentication.getUsername());
        System.out.println("UUID: " + authentication.getUuid());
        System.out.println("Authenticated: " + authentication.isAuthenticated());

        String classpath = new ClasspathBuilder().build(versionDetails, gameDirectory);
        if (classpath.isBlank()) {
            throw new IOException("El classpath de Minecraft está vacío.");
        }

        System.out.println("Classpath generated successfully");
        String[] classpathEntries = classpath.split(java.util.regex.Pattern.quote(System.getProperty("path.separator")));
        System.out.println("Classpath entries: " + classpathEntries.length);
        if (classpath.contains(clientJar.toAbsolutePath().toString())) {
            System.out.println("Minecraft client is present in classpath");
        } else {
            System.err.println("Minecraft client is missing from classpath");
        }

        String mainClass = versionDetails.path("mainClass").asText();
        if (mainClass.isBlank()) {
            throw new IOException("Los metadatos de la versión no incluyen mainClass.");
        }

        MinecraftArgumentsBuilder argumentsBuilder = new MinecraftArgumentsBuilder();
        List<String> jvmArguments = argumentsBuilder.buildJvmArguments(versionDetails, gameDirectory, classpath);
        for (String argument : config.getCustomJvmArguments()) {
            if (argument == null || argument.isBlank()) {
                continue;
            }
            if (argument.equals("-cp") || argument.equals("-classpath") || argument.equals("--class-path")
                    || argument.startsWith("-Xms") || argument.startsWith("-Xmx")
                    || argument.startsWith("-Djava.library.path=")) {
                throw new IOException("El argumento JVM entra en conflicto con una opción controlada por Elipse: " + argument);
            }
            jvmArguments.add(argument);
        }

        List<String> gameArguments = argumentsBuilder.build(
                authentication, versionDetails, gameDirectory, gameDirectory.resolve("assets"));

        JsonNode requiredJavaNode = versionDetails.path("javaVersion").path("majorVersion");
        Integer requiredJava = null;
        if (requiredJavaNode.isIntegralNumber() && requiredJavaNode.asInt() > 0) {
            requiredJava = requiredJavaNode.asInt();
        }

        JavaSelection javaSelection = javaRuntimeService.selectJava(config.getJavaPath(), requiredJava);
        JavaInstallation selectedJava = javaSelection.installation();
        String configuredJava = config.getJavaPath() == null || config.getJavaPath().isBlank()
                ? "automático"
                : config.getJavaPath().trim();
        System.out.println("Java configured: " + configuredJava);
        if (javaSelection.fallback() && javaSelection.note() != null) {
            System.out.println("Java fallback: " + javaSelection.note());
        } else {
            System.out.println("Java source: " + (javaSelection.configured() ? "ruta configurada" : "detección automática"));
        }
        System.out.println("Java selected: " + selectedJava.majorVersion()
                + " (" + selectedJava.executable() + ")");
        if (requiredJava != null) {
            System.out.println("Java required: " + requiredJava);
            if (selectedJava.majorVersion() < requiredJava) {
                throw new IOException("Minecraft " + versionId + " requiere Java " + requiredJava
                        + " o superior; se detectó Java " + selectedJava.majorVersion() + ".");
            }
        } else {
            System.out.println("No explicit Java requirement found in version metadata.");
        }

        List<String> command = launchService.buildCommand(
                selectedJava.executable().toString(), classpath, gameDirectory, versionId,
                config.getRamMinimum(), config.getRamAllocation(), mainClass, jvmArguments, gameArguments);

        launchService.printCommand(command);

        System.out.println();
        System.out.println("Launching Minecraft...");

        output.accept("[ELIPSE] Iniciando Minecraft " + versionId + " con el perfil " + profile.getUsername());
        Process process = launchService.launchCaptured(command, gameDirectory, output);
        System.out.println("Minecraft process started.");
        System.out.println("Process ID: " + process.pid());
        return process;
    }
}
