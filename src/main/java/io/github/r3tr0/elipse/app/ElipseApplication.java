
package io.github.r3tr0.elipse.app;

import io.github.r3tr0.elipse.auth.AuthenticationResult;
import io.github.r3tr0.elipse.auth.OfflineAuthenticationProvider;
import io.github.r3tr0.elipse.config.AppPaths;
import io.github.r3tr0.elipse.config.ConfigService;
import io.github.r3tr0.elipse.config.LauncherConfig;
import io.github.r3tr0.elipse.install.MinecraftInstallationService;
import io.github.r3tr0.elipse.launch.ClasspathBuilder;
import io.github.r3tr0.elipse.launch.JavaInstallation;
import io.github.r3tr0.elipse.launch.JavaRuntimeService;
import io.github.r3tr0.elipse.launch.JavaSelection;
import io.github.r3tr0.elipse.launch.MinecraftLaunchService;
import io.github.r3tr0.elipse.launch.MinecraftArgumentsBuilder;
import io.github.r3tr0.elipse.profile.ProfileManager;
import io.github.r3tr0.elipse.profile.PlayerProfile;
import io.github.r3tr0.elipse.version.MinecraftVersion;
import io.github.r3tr0.elipse.version.VersionManifestService;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Scanner;

public class ElipseApplication {

    private AuthenticationResult authenticationResult;

    public void start() {
        System.out.println("Elipse Launcher");
        System.out.println("Minecraft Java Edition");
        System.out.println("Starting...");

        initialize();
    }

    private String selectMinecraftVersion(Scanner scanner) throws IOException, InterruptedException {

        VersionManifestService versionService = new VersionManifestService();

        List<MinecraftVersion> versions = versionService.getReleaseVersions();

        System.out.println("\nMinecraft version catalog:");
        System.out.println("0. Latest release");

        int limit = Math.min(20, versions.size());

        for (int i = 0; i < limit; i++) {
            MinecraftVersion version = versions.get(i);

            System.out.println((i + 1) + ". " + version.getId() + " | " + version.getType() + " | " + version.getReleaseTime());
        }

        System.out.println("\nEnter a number or a version ID:");
        System.out.println("Example: 1.20.1");
        System.out.print("> ");

        String selection = scanner.nextLine().trim();

        if (selection.equals("0")) {
            return "latest";
        }

        if (selection.matches("\\d+")) {
            int index = Integer.parseInt(selection);

            if (index >= 1 && index <= limit) {
                return versions.get(index - 1).getId();
            }

            throw new IOException("Invalid version selection");
        }

        versionService.getVersionById(selection);

        return selection;
    }

    private boolean manageProfiles(ProfileManager profileManager, LauncherConfig config, ConfigService configService, Scanner scanner) throws IOException {

        while (true) {
            PlayerProfile activeProfile = profileManager.getActiveProfile();

            System.out.println("\n========== ELIPSE PROFILES ==========");
            System.out.println("Active profile: " + activeProfile.getUsername());
            System.out.println();
            System.out.println("1. List profiles");
            System.out.println("2. Create profile");
            System.out.println("3. Select profile");
            System.out.println("4. Delete profile");
            System.out.println("5. Play Minecraft");
            System.out.println("6. Configure Java path");
            System.out.println("7. Detect Java installations");
            System.out.println("8. Configure RAM");
            System.out.println("9. Configure custom JVM arguments");
            System.out.println("0. Exit");
            System.out.print("> ");

            if (!scanner.hasNextLine()) {
                return false;
            }

            String option = scanner.nextLine().trim();

            switch (option) {

                case "1":
                    List<PlayerProfile> profiles = profileManager.getProfiles();

                    System.out.println("\nAvailable profiles:");

                    for (int i = 0; i < profiles.size(); i++) {
                        PlayerProfile profile = profiles.get(i);

                        String active = profile.getId().equals(profileManager.getActiveProfile().getId()) ? " [ACTIVE]" : "";

                        System.out.println((i + 1) + ". " + profile.getUsername() + active);
                    }

                    break;

                case "2":
                    System.out.print("Enter username: ");

                    String username = scanner.nextLine().trim();

                    try {
                        PlayerProfile newProfile = profileManager.createProfile(username);
                        System.out.println("Profile created: " + newProfile.getUsername());
                    } catch (IllegalArgumentException e) {
                        System.out.println("Error: " + e.getMessage());
                    }

                    break;

                case "3":
                    profiles = profileManager.getProfiles();

                    System.out.println("\nSelect a profile:");

                    for (int i = 0; i < profiles.size(); i++) {
                        System.out.println((i + 1) + ". " + profiles.get(i).getUsername());
                    }

                    System.out.print("> ");

                    String selection = scanner.nextLine().trim();

                    try {
                        int index = Integer.parseInt(selection);

                        if (index < 1 || index > profiles.size()) {
                            System.out.println("Invalid selection.");
                            break;
                        }

                        profileManager.selectProfile(profiles.get(index - 1).getId());

                        System.out.println("Active profile changed to: " + profileManager.getActiveProfile().getUsername());
                    } catch (NumberFormatException e) {
                        System.out.println("Enter a valid number.");
                    }

                    break;

                case "4":
                    profiles = profileManager.getProfiles();

                    System.out.println("\nSelect a profile to delete:");

                    for (int i = 0; i < profiles.size(); i++) {
                        System.out.println((i + 1) + ". " + profiles.get(i).getUsername());
                    }

                    System.out.print("> ");

                    selection = scanner.nextLine().trim();

                    try {
                        int index = Integer.parseInt(selection);

                        if (index < 1 || index > profiles.size()) {
                            System.out.println("Invalid selection.");
                            break;
                        }

                        PlayerProfile selectedProfile = profiles.get(index - 1);

                        profileManager.deleteProfile(selectedProfile.getId());

                        System.out.println("Profile deleted: " + selectedProfile.getUsername());
                    } catch (NumberFormatException e) {
                        System.out.println("Enter a valid number.");
                    } catch (IllegalStateException e) {
                        System.out.println("Error: " + e.getMessage());
                    }

                    break;

                case "5":
                    return true;

                case "6":
                    System.out.println("\nCurrent Java path: " + (config.getJavaPath().isBlank() ? "System default" : config.getJavaPath()));

                    System.out.println("Enter Java executable path (empty for system default):");
                    System.out.print("> ");

                    String javaPath = scanner.nextLine().trim();

                    if (javaPath.isBlank()) {
                        config.setJavaPath("");
                        configService.save(config);

                        System.out.println("System default Java selected.");
                        break;
                    }

                    try {
                        Path javaExecutable = Path.of(javaPath);

                        if (!javaExecutable.isAbsolute() || !Files.exists(javaExecutable) || !Files.isRegularFile(javaExecutable)) {

                            System.out.println("Invalid Java executable path.");
                            break;
                        }

                        config.setJavaPath(javaExecutable.toString());
                        configService.save(config);

                        System.out.println("Java path saved successfully.");

                    } catch (java.nio.file.InvalidPathException e) {
                        System.out.println("Invalid path format.");
                    } catch (IOException e) {
                        System.out.println("Failed to save Java path: " + e.getMessage());
                    }

                    break;

                case "7":

                    JavaRuntimeService javaRuntimeService = new JavaRuntimeService();

                    List<JavaInstallation> javaInstallations = javaRuntimeService.detectInstallations();

                    if (javaInstallations.isEmpty()) {
                        System.out.println("No Java installations detected.");
                        break;
                    }

                    System.out.println("\nDetected Java installations:");

                    for (int i = 0; i < javaInstallations.size(); i++) {
                        System.out.println((i + 1) + ". " + javaInstallations.get(i).displayName()
                                + " - " + javaInstallations.get(i).executable());
                    }

                    System.out.println("0. Cancel");
                    System.out.print("> ");

                    String javaSelection = scanner.nextLine().trim();

                    try {
                        int index = Integer.parseInt(javaSelection);

                        if (index == 0) {
                            break;
                        }

                        if (index < 1 || index > javaInstallations.size()) {
                            System.out.println("Invalid selection.");
                            break;
                        }

                        Path selectedJava = javaInstallations.get(index - 1).executable();

                        config.setJavaPath(selectedJava.toString());
                        configService.save(config);

                        System.out.println("Java selected: " + selectedJava);

                    } catch (NumberFormatException e) {
                        System.out.println("Enter a valid number.");
                    } catch (IOException e) {
                        System.out.println("Failed to save Java path: " + e.getMessage());
                    }

                    break;

                case "8":

                    System.out.println("\nCurrent RAM configuration:");
                    System.out.println("Minimum: " + config.getRamMinimum() + " MB");
                    System.out.println("Maximum: " + config.getRamAllocation() + " MB");

                    System.out.print("Enter minimum RAM in MB: ");
                    String minimumInput = scanner.nextLine().trim();

                    System.out.print("Enter maximum RAM in MB: ");
                    String maximumInput = scanner.nextLine().trim();

                    try {
                        int ramMinimum = Integer.parseInt(minimumInput);
                        int ramMaximum = Integer.parseInt(maximumInput);

                        if (ramMinimum < 256 || ramMaximum < 512) {
                            System.out.println("RAM values are too low.");
                            break;
                        }

                        if (ramMinimum > ramMaximum) {
                            System.out.println("Minimum RAM cannot exceed maximum RAM.");
                            break;
                        }

                        config.setRamMinimum(ramMinimum);
                        config.setRamAllocation(ramMaximum);

                        configService.save(config);

                        System.out.println("RAM configuration saved successfully.");

                    } catch (NumberFormatException e) {
                        System.out.println("Enter valid integer values.");
                    } catch (IOException e) {
                        System.out.println("Failed to save RAM configuration: " + e.getMessage());
                    }

                    break;

                case "9":

                    System.out.println("\nCurrent custom JVM arguments:");

                    List<String> customArguments = config.getCustomJvmArguments();

                    if (customArguments.isEmpty()) {
                        System.out.println("(No custom arguments configured)");
                    } else {
                        for (int i = 0; i < customArguments.size(); i++) {
                            System.out.println((i + 1) + ". " + customArguments.get(i));
                        }
                    }

                    System.out.println("\nEnter a JVM argument to add.");
                    System.out.println("Enter 'remove' to remove an argument.");
                    System.out.println("Enter 'clear' to remove all arguments.");
                    System.out.println("Enter 'back' to return.");
                    System.out.print("> ");

                    String argumentInput = scanner.nextLine().trim();

                    if (argumentInput.equalsIgnoreCase("back")) {
                        break;
                    }

                    if (argumentInput.equalsIgnoreCase("clear")) {
                        config.getCustomJvmArguments().clear();
                        configService.save(config);
                        System.out.println("Custom JVM arguments cleared.");
                        break;
                    }

                    if (argumentInput.equalsIgnoreCase("remove")) {
                        System.out.print("Enter argument number to remove: ");
                        String removeInput = scanner.nextLine().trim();

                        try {
                            int index = Integer.parseInt(removeInput);

                            if (index < 1 || index > config.getCustomJvmArguments().size()) {
                                System.out.println("Invalid selection.");
                                break;
                            }

                            config.getCustomJvmArguments().remove(index - 1);
                            configService.save(config);

                            System.out.println("JVM argument removed.");

                        } catch (NumberFormatException e) {
                            System.out.println("Enter a valid number.");
                        }

                        break;
                    }

                    if (argumentInput.isBlank()) {
                        System.out.println("Argument cannot be empty.");
                        break;
                    }

                    config.getCustomJvmArguments().add(argumentInput);
                    configService.save(config);

                    System.out.println("JVM argument added successfully.");

                    break;

                case "0":
                    return false;

                default:
                    System.out.println("Invalid option.");
            }
        }
    }

    private void initialize() {
        System.out.println("Starting Elipse...");

        // Initialize launcher configuration directory
        try {
            Path configDirectory = AppPaths.getConfigDirectory();

            Files.createDirectories(configDirectory);

            System.out.println("Config Directory:");
            System.out.println(configDirectory);
            System.out.println("Config directory initialized successfully.");

        } catch (IOException e) {
            System.err.println("Failed to initialize config directory:");
            e.printStackTrace();
            return;
        }

        // Load launcher configuration
        ConfigService configService = new ConfigService();
        LauncherConfig config;
        ProfileManager profileManager;

        try {
            config = configService.load();
            profileManager = new ProfileManager(config, configService);

            System.out.println("Player: " + config.getActiveProfile().getUsername());
            System.out.println("UUID: " + config.getActiveProfile().getOfflineUuid());
            System.out.println("RAM: " + config.getRamAllocation() + "MB");
            System.out.println("Version: " + config.getMinecraftVersion());

        } catch (IOException e) {
            System.err.println("Failed to load launcher configuration:");
            e.printStackTrace();
            return;
        }

        Scanner scanner = new Scanner(System.in);

        try {
            boolean shouldLaunch = manageProfiles(profileManager, config, configService, scanner);

            if (!shouldLaunch) {
                System.out.println("Elipse closed.");
                return;
            }

        } catch (IOException e) {
            System.err.println("Failed to save profile changes:");
            e.printStackTrace();
            return;
        }

        // Install Minecraft
        MinecraftInstallationService installationService = new MinecraftInstallationService();

        try {
            String selectedVersion = selectMinecraftVersion(scanner);

            Path clientJar = installationService.installVersion(selectedVersion);

            System.out.println("Installed Minecraft Client:");
            System.out.println(clientJar);

            // Initialize game directory
            Path gameDirectory = AppPaths.getDefaultMinecraftDirectory();

            // Obtain the installed Minecraft version ID
            String versionId = clientJar.getFileName().toString().replace(".jar", "");

            // Load Minecraft version metadata
            Path versionJson = gameDirectory.resolve("versions").resolve(versionId).resolve(versionId + ".json");

            ObjectMapper mapper = new ObjectMapper();

            JsonNode versionDetails = mapper.readTree(versionJson.toFile());

            System.out.println("Selected Minecraft version: " + versionId);

            // Initialize offline authentication
            OfflineAuthenticationProvider provider = new OfflineAuthenticationProvider();

            authenticationResult = provider.authenticate(config.getActiveProfile().getUsername());

            System.out.println("Offline authentication:");
            System.out.println("Username: " + authenticationResult.getUsername());
            System.out.println("UUID: " + authenticationResult.getUuid());
            System.out.println("Authenticated: " + authenticationResult.isAuthenticated());

            // Build classpath
            ClasspathBuilder classpathBuilder = new ClasspathBuilder();

            String classpath = classpathBuilder.build(versionDetails, gameDirectory);

            // Verify classpath
            String separator = System.getProperty("path.separator");

            String[] entries = classpath.split(java.util.regex.Pattern.quote(separator));

            System.out.println("Classpath generated successfully");
            System.out.println("Classpath entries: " + entries.length);

            if (classpath.contains(clientJar.toAbsolutePath().toString())) {
                System.out.println("Minecraft client is present in classpath");
            } else {
                System.err.println("Minecraft client is missing from classpath");
            }

            // Get Minecraft main class
            String mainClass = versionDetails.get("mainClass").asText();

            // Build Minecraft game arguments
            MinecraftArgumentsBuilder argumentsBuilder = new MinecraftArgumentsBuilder();

            List<String> jvmArguments = argumentsBuilder.buildJvmArguments(versionDetails, gameDirectory, classpath);

            for (String argument : config.getCustomJvmArguments()) {

                if (argument == null || argument.isBlank()) {
                    continue;
                }

                if (argument.equals("-cp") || argument.equals("-classpath") || argument.equals("--class-path") || argument.startsWith("-Xms") || argument.startsWith("-Xmx") || argument.startsWith("-Djava.library.path=")) {

                    throw new IOException("Custom JVM argument conflicts with launcher-managed arguments: " + argument);
                }

                jvmArguments.add(argument);
            }

            List<String> gameArguments = argumentsBuilder.build(authenticationResult, versionDetails, gameDirectory, gameDirectory.resolve("assets"));

            System.out.println("Minecraft game arguments:");

            // Build launch command
            if (classpath == null || classpath.isBlank()) {
                throw new IOException("Minecraft classpath is empty");
            }

            MinecraftLaunchService launchService = new MinecraftLaunchService();

            JsonNode requiredJavaVersion = versionDetails.path("javaVersion").path("majorVersion");
            Integer requiredJavaMajor = null;
            if (requiredJavaVersion.isIntegralNumber() && requiredJavaVersion.asInt() > 0) {
                requiredJavaMajor = requiredJavaVersion.asInt();
            }

            JavaSelection javaSelection = new JavaRuntimeService().selectJava(config.getJavaPath(), requiredJavaMajor);
            JavaInstallation selectedJava = javaSelection.installation();
            System.out.println("Java configured: "
                    + (config.getJavaPath() == null || config.getJavaPath().isBlank() ? "automático" : config.getJavaPath()));
            if (javaSelection.fallback() && javaSelection.note() != null) {
                System.out.println("Java note: " + javaSelection.note());
            }
            System.out.println("Java selected: " + selectedJava.majorVersion()
                    + " (" + selectedJava.executable() + ")");

            if (requiredJavaMajor != null) {
                System.out.println("Java required: " + requiredJavaMajor);
                if (selectedJava.majorVersion() < requiredJavaMajor) {
                    throw new IOException(
                            "Incompatible Java version. Minecraft requires Java " + requiredJavaMajor + " or newer, but Java " + selectedJava.majorVersion() + " is selected.");
                }
            } else {
                System.out.println("No explicit Java requirement found in version metadata.");
            }

            List<String> command = launchService.buildCommand(selectedJava.executable().toString(), classpath, gameDirectory, versionId,config.getRamMinimum(), config.getRamAllocation(), mainClass, jvmArguments, gameArguments);


            // Print launch command
            launchService.printCommand(command);

            // Launch Minecraft (finally XDDDDDDDDDDD)
            System.out.println("\nLaunching Minecraft...");

            Process minecraftProcess = launchService.launch(command, gameDirectory);

            System.out.println("Minecraft process started.");
            System.out.println("Process ID: " + minecraftProcess.pid());

            int exitCode = minecraftProcess.waitFor();

            System.out.println("Minecraft exited with code: " + exitCode);

        } catch (IOException | InterruptedException e) {
            System.err.println("Error during Minecraft installation:");
            e.printStackTrace();

            if (e instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
        }

        System.out.println("Elipse initialization finished.");
    }
}
