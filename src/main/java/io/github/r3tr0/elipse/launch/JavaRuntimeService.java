package io.github.r3tr0.elipse.launch;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Discovers, validates and selects Java runtimes for launching Minecraft.
 *
 * <p>Packaged Elipse builds use a stripped jpackage runtime that does not contain a
 * {@code java} launcher, so the launcher must always resolve a real system/custom Java
 * executable before launching the game. Discovery combines environment variables, PATH,
 * the Windows registry, common vendor directories and the current runtime when its launcher
 * is present. Every candidate is validated by actually running {@code java -version}.</p>
 */
public class JavaRuntimeService {

    private static final long PROBE_TIMEOUT_SECONDS = 4;
    private static final long REGISTRY_TIMEOUT_SECONDS = 2;
    private static final Pattern JAVA_VERSION_PATTERN =
            Pattern.compile("(?i)(?:java|openjdk)\\s+version\\s+\"([^\"]+)\"");
    private static final Pattern ANY_VERSION_PATTERN =
            Pattern.compile("(?i)version\\s+\"([^\"]+)\"");
    private static final Pattern REGISTRY_VALUE_PATTERN =
            Pattern.compile("^\\s+(.+?)\\s+REG_(?:SZ|EXPAND_SZ)\\s+(.+?)\\s*$");

    private static final Comparator<JavaInstallation> NEWEST_FIRST =
            Comparator.comparingInt(JavaInstallation::majorVersion).reversed()
                    .thenComparing((JavaInstallation left, JavaInstallation right) ->
                            compareVersions(right.version(), left.version()))
                    .thenComparing(java -> java.executable().toString(), String.CASE_INSENSITIVE_ORDER);

    private final Map<String, String> environment;
    private final String osName;
    private final Path currentJavaHome;
    private final List<Path> extraRoots;
    private final boolean scanSystemLocations;
    private final JavaProbe probe;
    private final Map<String, Optional<JavaInstallation>> probeCache = new ConcurrentHashMap<>();

    @FunctionalInterface
    interface JavaProbe {
        JavaInstallation probe(Path executable);
    }

    public JavaRuntimeService() {
        this(
                System.getenv(),
                System.getProperty("os.name", ""),
                currentJavaHome(),
                List.of(),
                true,
                JavaRuntimeService::probeExecutable
        );
    }

    JavaRuntimeService(
            Map<String, String> environment,
            String osName,
            Path currentJavaHome,
            List<Path> extraRoots,
            boolean scanSystemLocations,
            JavaProbe probe
    ) {
        this.environment = environment == null ? Map.of() : new HashMap<>(environment);
        this.osName = osName == null ? "" : osName;
        this.currentJavaHome = currentJavaHome;
        this.extraRoots = extraRoots == null ? List.of() : List.copyOf(extraRoots);
        this.scanSystemLocations = scanSystemLocations;
        this.probe = probe == null ? JavaRuntimeService::probeExecutable : probe;
    }

    private static Path currentJavaHome() {
        String home = System.getProperty("java.home");
        if (home == null || home.isBlank()) {
            return null;
        }
        try {
            return Path.of(home);
        } catch (RuntimeException error) {
            return null;
        }
    }

    /** Detected Java runtimes, newest major version first and deduplicated by real path. */
    public List<JavaInstallation> detectInstallations() {
        LinkedHashSet<Path> candidates = new LinkedHashSet<>();
        collectCandidates(candidates);

        Map<String, JavaInstallation> unique = new LinkedHashMap<>();
        for (Path candidate : candidates) {
            probePath(candidate).ifPresent(java ->
                    unique.putIfAbsent(identity(java.executable()), java));
        }

        List<JavaInstallation> installations = new ArrayList<>(unique.values());
        installations.sort(NEWEST_FIRST);
        return List.copyOf(installations);
    }

    /** Backwards-compatible path-only view of {@link #detectInstallations()}. */
    public List<Path> detectJavaInstallations() {
        return detectInstallations().stream()
                .map(JavaInstallation::executable)
                .toList();
    }

    /**
     * Chooses the Java runtime that Elipse should use for a launch.
     *
     * <p>A valid configured path wins when it satisfies {@code requiredMajor}. If the configured
     * path is missing, invalid or too old, Elipse falls back to the best detected runtime and
     * reports the fallback in {@link JavaSelection#note()}. With a blank path, selection is
     * automatic: exact required major, otherwise the closest newer major, otherwise the newest
     * installed runtime when no requirement is known.</p>
     */
    public JavaSelection selectJava(String configuredPath, Integer requiredMajor) throws IOException {
        int required = requiredMajor != null && requiredMajor > 0 ? requiredMajor : 0;
        String configured = configuredPath == null ? "" : configuredPath.trim();

        Optional<JavaInstallation> explicitJava = Optional.empty();
        if (!configured.isEmpty()) {
            Optional<Path> executable = resolveExplicitExecutable(configured);
            if (executable.isPresent()) {
                explicitJava = probePath(executable.get());
            }
            if (explicitJava.isPresent()) {
                JavaInstallation java = explicitJava.get();
                if (isCompatible(java, required)) {
                    return new JavaSelection(java, true, false, null);
                }
            }
        }

        List<JavaInstallation> pool = new ArrayList<>(detectInstallations());
        if (explicitJava.isPresent()) {
            JavaInstallation java = explicitJava.get();
            String explicitId = identity(java.executable());
            if (pool.stream().noneMatch(item -> identity(item.executable()).equals(explicitId))) {
                pool.add(java);
            }
        }

        Optional<JavaInstallation> automatic = chooseBest(pool, required);
        if (automatic.isPresent()) {
            JavaInstallation chosen = automatic.get();
            if (!configured.isEmpty()) {
                String note;
                if (explicitJava.isPresent()) {
                    note = "El Java configurado (Java " + explicitJava.get().majorVersion()
                            + ") no es compatible con Java " + required
                            + "; se usará Java " + chosen.majorVersion() + " automáticamente.";
                } else {
                    note = "No se encontró un Java válido en la ruta configurada (" + configured
                            + "); se usará Java " + chosen.majorVersion() + " automáticamente.";
                }
                return new JavaSelection(chosen, false, true, note);
            }
            return new JavaSelection(chosen, false, false, null);
        }

        throw new IOException(noCompatibleMessage(configured, explicitJava.orElse(null), pool, required));
    }

    private static String noCompatibleMessage(
            String configured,
            JavaInstallation explicitJava,
            List<JavaInstallation> pool,
            int required
    ) {
        if (pool.isEmpty()) {
            StringBuilder message = new StringBuilder("No se encontró ningún Java instalado. Minecraft necesita ")
                    .append(requirementDescription(required))
                    .append(". Instala un JDK/JRE compatible y vuelve a intentarlo, o selecciona la ruta en Ajustes.");
            if (!configured.isEmpty()) {
                message.append(" La ruta configurada no es válida: ").append(configured).append('.');
            }
            return message.toString();
        }

        String available = pool.stream()
                .map(java -> "Java " + java.majorVersion())
                .distinct()
                .collect(Collectors.joining(", "));
        StringBuilder message = new StringBuilder("No hay un Java compatible instalado: Minecraft necesita ")
                .append(requirementDescription(required))
                .append(" y solo se detectó ")
                .append(available)
                .append('.');
        if (explicitJava != null) {
            message.append(" El Java configurado es Java ").append(explicitJava.majorVersion()).append('.');
        } else if (!configured.isEmpty()) {
            message.append(" La ruta configurada no es válida: ").append(configured).append('.');
        }
        message.append(" Instala un Java compatible o elige otro en Ajustes.");
        return message.toString();
    }

    private static boolean isCompatible(JavaInstallation java, int requiredMajor) {
        return requiredMajor <= 0 || java.majorVersion() >= requiredMajor;
    }

    private static String requirementDescription(int requiredMajor) {
        return requiredMajor <= 0 ? "un Java válido" : "Java " + requiredMajor + " o superior";
    }

    private static Optional<JavaInstallation> chooseBest(List<JavaInstallation> installations, int requiredMajor) {
        if (installations.isEmpty()) {
            return Optional.empty();
        }
        if (requiredMajor <= 0) {
            return installations.stream().sorted(NEWEST_FIRST).findFirst();
        }
        Optional<JavaInstallation> exact = installations.stream()
                .filter(java -> java.majorVersion() == requiredMajor)
                .sorted(NEWEST_FIRST)
                .findFirst();
        if (exact.isPresent()) {
            return exact;
        }
        return installations.stream()
                .filter(java -> java.majorVersion() > requiredMajor)
                .sorted(Comparator.<JavaInstallation>comparingInt(JavaInstallation::majorVersion)
                        .thenComparing(NEWEST_FIRST))
                .findFirst();
    }

    // ----------------------------------------------------------------------------- discovery

    private void collectCandidates(LinkedHashSet<Path> candidates) {
        addHomeCandidate(env("JAVA_HOME"), candidates);
        addHomeCandidate(env("JDK_HOME"), candidates);
        addHomeCandidate(env("JRE_HOME"), candidates);
        addPathCandidates(env("PATH"), candidates);
        if (currentJavaHome != null) {
            addHomeExecutables(currentJavaHome, candidates);
            addCandidate(currentJavaHome.resolve(javaExecutableName()), candidates);
        }
        for (Path root : extraRoots) {
            scanRoot(root, 3, candidates);
        }

        if (!scanSystemLocations) {
            return;
        }
        if (isWindows()) {
            collectWindowsRegistryHomes(candidates);
            collectWindowsRoots(candidates);
        } else if (isMac()) {
            collectMacRoots(candidates);
        } else {
            collectLinuxRoots(candidates);
        }
    }

    private void addPathCandidates(String rawPath, LinkedHashSet<Path> candidates) {
        if (rawPath == null || rawPath.isBlank()) {
            return;
        }
        for (String entry : rawPath.split(Pattern.quote(File.pathSeparator))) {
            String value = stripQuotes(entry);
            if (value.isEmpty()) {
                continue;
            }
            try {
                Path directory = Path.of(value);
                if (Files.isDirectory(directory)) {
                    addCandidate(directory.resolve(javaExecutableName()), candidates);
                }
            } catch (InvalidPathException ignored) {
                // Ignore malformed PATH entries.
            }
        }
    }

    private void addHomeCandidate(String rawHome, LinkedHashSet<Path> candidates) {
        String value = stripQuotes(rawHome);
        if (value.isEmpty()) {
            return;
        }
        final Path path;
        try {
            path = Path.of(value);
        } catch (InvalidPathException error) {
            return;
        }
        if (Files.isRegularFile(path)) {
            addCandidate(path, candidates);
            return;
        }
        if (Files.isDirectory(path)) {
            addHomeExecutables(path, candidates);
            // The value may point directly to a bin directory.
            addCandidate(path.resolve(javaExecutableName()), candidates);
        }
    }

    private void addHomeExecutables(Path home, LinkedHashSet<Path> candidates) {
        if (home == null || !Files.isDirectory(home)) {
            return;
        }
        addCandidate(home.resolve("bin").resolve(javaExecutableName()), candidates);
        addCandidate(home.resolve("jre").resolve("bin").resolve(javaExecutableName()), candidates);
        if (!isWindows()) {
            addCandidate(home.resolve("Contents").resolve("Home").resolve("bin").resolve(javaExecutableName()), candidates);
        }
    }

    private void addCandidate(Path executable, LinkedHashSet<Path> candidates) {
        if (executable == null) {
            return;
        }
        final Path normalized;
        try {
            normalized = executable.toAbsolutePath().normalize();
        } catch (RuntimeException error) {
            return;
        }
        Path preferred = preferJavaExecutable(normalized);
        if (Files.isRegularFile(preferred)) {
            candidates.add(preferred);
        }
    }

    private static Path preferJavaExecutable(Path executable) {
        Path fileName = executable.getFileName();
        if (fileName != null && fileName.toString().equalsIgnoreCase("javaw.exe")) {
            Path java = executable.resolveSibling("java.exe");
            if (Files.isRegularFile(java)) {
                return java;
            }
        }
        return executable;
    }

    private void scanRoot(Path root, int maxDepth, LinkedHashSet<Path> candidates) {
        if (root == null) {
            return;
        }
        final Path normalized;
        try {
            normalized = root.toAbsolutePath().normalize();
        } catch (RuntimeException error) {
            return;
        }
        if (!Files.isDirectory(normalized)) {
            return;
        }
        scanDirectory(normalized, 0, maxDepth, new HashSet<>(), candidates);
    }

    private void scanDirectory(
            Path directory,
            int depth,
            int maxDepth,
            Set<String> visited,
            LinkedHashSet<Path> candidates
    ) {
        if (directory == null || !Files.isDirectory(directory)) {
            return;
        }
        if (!visited.add(identity(directory))) {
            return;
        }
        addHomeExecutables(directory, candidates);
        if (depth >= maxDepth) {
            return;
        }

        List<Path> children = new ArrayList<>();
        try (Stream<Path> stream = Files.list(directory)) {
            stream.filter(Files::isDirectory).forEach(children::add);
        } catch (Exception ignored) {
            return;
        }
        children.sort(Comparator.comparing(
                path -> path.getFileName() == null ? "" : path.getFileName().toString(),
                String.CASE_INSENSITIVE_ORDER
        ));
        for (Path child : children) {
            scanDirectory(child, depth + 1, maxDepth, visited, candidates);
        }
    }

    private void collectWindowsRegistryHomes(LinkedHashSet<Path> candidates) {
        String[] keys = {
                "HKLM\\SOFTWARE\\JavaSoft",
                "HKLM\\SOFTWARE\\WOW6432Node\\JavaSoft",
                "HKCU\\SOFTWARE\\JavaSoft",
                "HKLM\\SOFTWARE\\Eclipse Adoptium",
                "HKLM\\SOFTWARE\\WOW6432Node\\Eclipse Adoptium",
                "HKLM\\SOFTWARE\\Eclipse Foundation",
                "HKLM\\SOFTWARE\\WOW6432Node\\Eclipse Foundation",
                "HKLM\\SOFTWARE\\Microsoft\\JDK",
                "HKLM\\SOFTWARE\\WOW6432Node\\Microsoft\\JDK",
                "HKLM\\SOFTWARE\\Azul Systems\\Zulu",
                "HKLM\\SOFTWARE\\WOW6432Node\\Azul Systems\\Zulu",
                "HKLM\\SOFTWARE\\BellSoft",
                "HKLM\\SOFTWARE\\WOW6432Node\\BellSoft",
                "HKLM\\SOFTWARE\\Amazon\\Corretto",
                "HKLM\\SOFTWARE\\WOW6432Node\\Amazon\\Corretto",
                "HKLM\\SOFTWARE\\AdoptOpenJDK",
                "HKLM\\SOFTWARE\\WOW6432Node\\AdoptOpenJDK"
        };
        for (String key : keys) {
            String output = runCommand(List.of("reg.exe", "query", key, "/s"), REGISTRY_TIMEOUT_SECONDS);
            if (output == null || output.isBlank()) {
                continue;
            }
            for (String line : output.split("\\R")) {
                Matcher matcher = REGISTRY_VALUE_PATTERN.matcher(line);
                if (!matcher.matches()) {
                    continue;
                }
                String name = matcher.group(1).trim();
                if (name.equalsIgnoreCase("JavaHome")
                        || name.equalsIgnoreCase("InstallationPath")
                        || name.equalsIgnoreCase("Path")) {
                    addHomeCandidate(matcher.group(2), candidates);
                }
            }
        }
    }

    private void collectWindowsRoots(LinkedHashSet<Path> candidates) {
        List<Path> roots = new ArrayList<>();
        List<Path> deepRoots = new ArrayList<>();
        for (String variable : List.of("ProgramFiles", "ProgramW6432", "ProgramFiles(x86)")) {
            String base = env(variable);
            addWindowsRoots(roots, base);
            addRoot(deepRoots, base, "Minecraft Launcher", "runtime");
        }
        String localAppData = env("LOCALAPPDATA");
        if (hasText(localAppData)) {
            addRoot(roots, localAppData, "Programs", "Java");
            addRoot(roots, localAppData, "Programs", "Eclipse Adoptium");
            addRoot(roots, localAppData, "Programs", "Eclipse Foundation");
            addRoot(roots, localAppData, "Programs", "Microsoft");
            addRoot(roots, localAppData, "Programs", "AdoptOpenJDK");
            addRoot(roots, localAppData, "Programs", "Azul Systems", "Zulu");
            addRoot(roots, localAppData, "Programs", "BellSoft");
            addRoot(roots, localAppData, "Programs", "Amazon Corretto");
            addRoot(roots, localAppData, "Java");
            addRoot(roots, localAppData, "JetBrains", "Runtime");
            addRoot(deepRoots, localAppData,
                    "Packages", "Microsoft.4297127D64EC6_8wekyb3d8bbwe", "LocalCache", "Local", "runtime");
        }
        String userHome = env("USERPROFILE");
        if (hasText(userHome)) {
            addRoot(roots, userHome, ".jdks");
            addRoot(roots, userHome, ".gradle", "jdks");
            addRoot(roots, userHome, ".sdkman", "candidates", "java");
            addRoot(roots, userHome, "scoop", "apps", "openjdk");
            addRoot(roots, userHome, "scoop", "apps", "temurin");
            addRoot(roots, userHome, "scoop", "apps", "zulu");
            addRoot(deepRoots, userHome, ".minecraft", "runtime");
        }
        String appData = env("APPDATA");
        if (hasText(appData)) {
            addRoot(deepRoots, appData, ".minecraft", "runtime");
        }
        for (Path root : roots) {
            scanRoot(root, 2, candidates);
        }
        for (Path root : deepRoots) {
            scanRoot(root, 4, candidates);
        }
    }

    private void addWindowsRoots(List<Path> roots, String base) {
        if (!hasText(base)) {
            return;
        }
        addRoot(roots, base, "Java");
        addRoot(roots, base, "Eclipse Adoptium");
        addRoot(roots, base, "Eclipse Foundation");
        addRoot(roots, base, "AdoptOpenJDK");
        addRoot(roots, base, "Microsoft");
        addRoot(roots, base, "Azul Systems", "Zulu");
        addRoot(roots, base, "Zulu");
        addRoot(roots, base, "BellSoft");
        addRoot(roots, base, "Amazon Corretto");
        addRoot(roots, base, "Semeru");
        addRoot(roots, base, "OpenJDK");
        addRoot(roots, base, "Temurin");
        addRoot(roots, base, "JetBrains", "Runtime");
        addRoot(roots, base, "Android", "Android Studio", "jbr");
        addRoot(roots, base, "Eclipse", "jre");
    }

    private void collectLinuxRoots(LinkedHashSet<Path> candidates) {
        List<Path> roots = new ArrayList<>();
        for (String path : List.of(
                "/usr/lib/jvm",
                "/usr/lib64/jvm",
                "/usr/java",
                "/opt/java",
                "/opt/jdk",
                "/opt/jdks",
                "/usr/local/java",
                "/usr/local/lib/jvm",
                "/opt/android-studio/jbr"
        )) {
            roots.add(Path.of(path));
        }
        List<Path> deepRoots = new ArrayList<>();
        String userHome = env("HOME");
        if (hasText(userHome)) {
            addRoot(roots, userHome, ".sdkman", "candidates", "java");
            addRoot(roots, userHome, ".jdks");
            addRoot(roots, userHome, ".gradle", "jdks");
            addRoot(deepRoots, userHome, ".minecraft", "runtime");
        }
        for (String direct : List.of("/usr/bin/java", "/usr/local/bin/java")) {
            addHomeCandidate(direct, candidates);
        }
        for (Path root : roots) {
            scanRoot(root, 3, candidates);
        }
        for (Path root : deepRoots) {
            scanRoot(root, 4, candidates);
        }
    }

    private void collectMacRoots(LinkedHashSet<Path> candidates) {
        List<Path> roots = new ArrayList<>();
        for (String path : List.of(
                "/Library/Java/JavaVirtualMachines",
                "/System/Library/Java/JavaVirtualMachines",
                "/opt/homebrew/opt/openjdk/libexec/openjdk.jdk/Contents/Home",
                "/usr/local/opt/openjdk/libexec/openjdk.jdk/Contents/Home"
        )) {
            roots.add(Path.of(path));
        }
        List<Path> deepRoots = new ArrayList<>();
        String userHome = env("HOME");
        if (hasText(userHome)) {
            addRoot(roots, userHome, "Library", "Java", "JavaVirtualMachines");
            addRoot(roots, userHome, ".sdkman", "candidates", "java");
            addRoot(roots, userHome, ".jdks");
            addRoot(deepRoots, userHome, "Library", "Application Support", "minecraft", "runtime");
        }
        for (Path root : roots) {
            scanRoot(root, 3, candidates);
        }
        for (Path root : deepRoots) {
            scanRoot(root, 4, candidates);
        }
    }

    private static void addRoot(List<Path> roots, String base, String... children) {
        if (!hasText(base)) {
            return;
        }
        try {
            Path path = Path.of(base.trim());
            for (String child : children) {
                path = path.resolve(child);
            }
            roots.add(path);
        } catch (RuntimeException ignored) {
            // Ignore malformed environment paths.
        }
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private String env(String key) {
        String direct = environment.get(key);
        if (direct != null) {
            return direct;
        }
        for (Map.Entry<String, String> entry : environment.entrySet()) {
            if (entry.getKey() != null && entry.getKey().equalsIgnoreCase(key)) {
                return entry.getValue();
            }
        }
        return null;
    }

    private static String stripQuotes(String value) {
        if (value == null) {
            return "";
        }
        String trimmed = value.trim();
        if (trimmed.length() >= 2 && trimmed.startsWith("\"") && trimmed.endsWith("\"")) {
            trimmed = trimmed.substring(1, trimmed.length() - 1).trim();
        }
        return trimmed;
    }

    private Optional<Path> resolveExplicitExecutable(String configured) {
        final Path path;
        try {
            path = Path.of(configured);
        } catch (InvalidPathException error) {
            return Optional.empty();
        }
        if (!path.isAbsolute()) {
            return Optional.empty();
        }
        Path resolved = path;
        if (Files.isDirectory(resolved)) {
            Path candidate = resolved.resolve("bin").resolve(javaExecutableName());
            if (!Files.isRegularFile(candidate)) {
                candidate = resolved.resolve("jre").resolve("bin").resolve(javaExecutableName());
            }
            if (!Files.isRegularFile(candidate) && !isWindows()) {
                candidate = resolved.resolve("Contents").resolve("Home").resolve("bin").resolve(javaExecutableName());
            }
            if (!Files.isRegularFile(candidate)) {
                candidate = resolved.resolve(javaExecutableName());
            }
            if (!Files.isRegularFile(candidate)) {
                return Optional.empty();
            }
            resolved = candidate;
        }
        if (!Files.isRegularFile(resolved)) {
            return Optional.empty();
        }
        resolved = preferJavaExecutable(resolved);
        return Files.isRegularFile(resolved) ? Optional.of(resolved) : Optional.empty();
    }

    // ----------------------------------------------------------------------------- probing

    private Optional<JavaInstallation> probePath(Path executable) {
        if (executable == null) {
            return Optional.empty();
        }
        final Path normalized;
        try {
            normalized = executable.toAbsolutePath().normalize();
        } catch (RuntimeException error) {
            return Optional.empty();
        }
        if (!Files.isRegularFile(normalized)) {
            return Optional.empty();
        }

        final Path real;
        final long modified;
        final long size;
        try {
            real = normalized.toRealPath();
            modified = Files.getLastModifiedTime(real).toMillis();
            size = Files.size(real);
        } catch (IOException error) {
            return Optional.empty();
        }

        String cacheKey = identity(real) + "|" + modified + "|" + size;
        Optional<JavaInstallation> cached = probeCache.get(cacheKey);
        if (cached != null) {
            return cached;
        }

        JavaInstallation probed;
        try {
            probed = probe.probe(real);
        } catch (RuntimeException error) {
            probed = null;
        }
        if (probed == null || probed.majorVersion() <= 0) {
            // Do not cache failures so a transient lock or timeout can recover on the next scan.
            return Optional.empty();
        }
        Optional<JavaInstallation> result = Optional.of(new JavaInstallation(
                real,
                probed.majorVersion(),
                probed.version() == null ? "" : probed.version(),
                probed.vendor() == null ? "" : probed.vendor()
        ));
        probeCache.put(cacheKey, result);
        return result;
    }

    private static JavaInstallation probeExecutable(Path executable) {
        String output = runCommand(List.of(executable.toString(), "-version"), PROBE_TIMEOUT_SECONDS);
        if (output == null || output.isBlank()) {
            return null;
        }
        return parseInstallation(executable, output);
    }

    static JavaInstallation parseInstallation(Path executable, String output) {
        if (output == null || output.isBlank()) {
            return null;
        }
        Matcher matcher = JAVA_VERSION_PATTERN.matcher(output);
        if (!matcher.find()) {
            matcher = ANY_VERSION_PATTERN.matcher(output);
            if (!matcher.find()) {
                return null;
            }
        }
        String version = matcher.group(1).trim();
        int major = parseMajorVersion(version);
        if (major <= 0) {
            return null;
        }
        return new JavaInstallation(
                executable.toAbsolutePath().normalize(),
                major,
                version,
                detectVendor(output)
        );
    }

    /** Parses a Java version string such as 21.0.5, 1.8.0_381 or 25-ea into its major. */
    public static int parseMajorVersion(String version) {
        if (version == null) {
            return -1;
        }
        Matcher matcher = Pattern.compile("^\\s*(\\d+)(?:\\.(\\d+))?").matcher(version);
        if (!matcher.find()) {
            return -1;
        }
        try {
            int first = Integer.parseInt(matcher.group(1));
            if (first == 1 && matcher.group(2) != null) {
                return Integer.parseInt(matcher.group(2));
            }
            return first;
        } catch (NumberFormatException error) {
            return -1;
        }
    }

    static String detectVendor(String output) {
        String lower = output.toLowerCase(Locale.ROOT);
        if (lower.contains("temurin") || lower.contains("adoptium")) {
            return "Eclipse Temurin";
        }
        if (lower.contains("microsoft")) {
            return "Microsoft OpenJDK";
        }
        if (lower.contains("corretto") || lower.contains("amazon")) {
            return "Amazon Corretto";
        }
        if (lower.contains("zulu") || lower.contains("azul")) {
            return "Azul Zulu";
        }
        if (lower.contains("liberica") || lower.contains("bellsoft")) {
            return "BellSoft Liberica";
        }
        if (lower.contains("graalvm")) {
            return "GraalVM";
        }
        if (lower.contains("semeru") || lower.contains("ibm")) {
            return "IBM Semeru";
        }
        if (lower.contains("oracle") || lower.contains("java(tm)")) {
            return "Oracle";
        }
        if (lower.contains("openjdk")) {
            return "OpenJDK";
        }
        return "";
    }

    private static String runCommand(List<String> command, long timeoutSeconds) {
        final Process process;
        try {
            process = new ProcessBuilder(command).redirectErrorStream(true).start();
        } catch (IOException error) {
            return null;
        }
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        Thread reader = new Thread(() -> {
            try (var input = process.getInputStream()) {
                input.transferTo(output);
            } catch (IOException ignored) {
                // Process output may disappear when the process is forcibly terminated.
            }
        }, "elipse-java-probe");
        reader.setDaemon(true);
        reader.start();

        boolean finished;
        try {
            finished = process.waitFor(timeoutSeconds, TimeUnit.SECONDS);
            if (!finished) {
                process.destroyForcibly();
            }
            reader.join(1000);
        } catch (InterruptedException error) {
            process.destroyForcibly();
            Thread.currentThread().interrupt();
            return null;
        }
        if (!finished) {
            return null;
        }
        return output.toString(StandardCharsets.UTF_8);
    }

    private String javaExecutableName() {
        return isWindows() ? "java.exe" : "java";
    }

    private boolean isWindows() {
        return osName.toLowerCase(Locale.ROOT).contains("win");
    }

    private boolean isMac() {
        String lower = osName.toLowerCase(Locale.ROOT);
        return lower.contains("mac") || lower.contains("darwin");
    }

    private String identity(Path path) {
        Path normalized;
        try {
            normalized = path.toRealPath();
        } catch (IOException | RuntimeException error) {
            try {
                normalized = path.toAbsolutePath().normalize();
            } catch (RuntimeException ignored) {
                normalized = path;
            }
        }
        String value = normalized.toString();
        return isWindows() ? value.toLowerCase(Locale.ROOT) : value;
    }

    private static int compareVersions(String left, String right) {
        String safeLeft = left == null ? "" : left;
        String safeRight = right == null ? "" : right;
        String[] leftParts = safeLeft.split("[^0-9]+");
        String[] rightParts = safeRight.split("[^0-9]+");
        int length = Math.max(leftParts.length, rightParts.length);
        for (int i = 0; i < length; i++) {
            int leftValue = i < leftParts.length ? parseVersionPart(leftParts[i]) : 0;
            int rightValue = i < rightParts.length ? parseVersionPart(rightParts[i]) : 0;
            if (leftValue != rightValue) {
                return Integer.compare(leftValue, rightValue);
            }
        }
        return safeLeft.compareToIgnoreCase(safeRight);
    }

    private static int parseVersionPart(String value) {
        if (value == null || value.isBlank()) {
            return 0;
        }
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException error) {
            return 0;
        }
    }
}
