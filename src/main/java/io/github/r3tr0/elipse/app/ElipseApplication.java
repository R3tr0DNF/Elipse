
package io.github.r3tr0.elipse.app;

import io.github.r3tr0.elipse.auth.AuthenticationResult;
import io.github.r3tr0.elipse.auth.OfflineAuthenticationProvider;
import io.github.r3tr0.elipse.config.AppPaths;
import io.github.r3tr0.elipse.config.ConfigService;
import io.github.r3tr0.elipse.config.LauncherConfig;
import io.github.r3tr0.elipse.install.MinecraftInstallationService;
import io.github.r3tr0.elipse.launch.ClasspathBuilder;
import io.github.r3tr0.elipse.launch.MinecraftLaunchService;
import io.github.r3tr0.elipse.launch.MinecraftArgumentsBuilder;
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

    private String selectMinecraftVersion() throws IOException, InterruptedException {

        VersionManifestService versionService = new VersionManifestService();

        List<MinecraftVersion> versions = versionService.getReleaseVersions();

        System.out.println("\nMinecraft version catalog:");
        System.out.println("0. Latest release");

        int limit = Math.min(20, versions.size());

        for (int i = 0; i < limit; i++){
            MinecraftVersion version = versions.get(i);

            System.out.println((i + 1) + ". " + version.getId() + " | " + version.getType() + " | " + version.getReleaseTime());
        }

        System.out.println("\nEnter a number or a version ID:");
        System.out.println("Example: 1.20.1");
        System.out.print("> ");

        Scanner scanner = new Scanner(System.in);
        String selection = scanner.nextLine().trim();

        if (selection.equals("0")){
            return "latest";
        }

        if (selection.matches("\\d+")) {
            int index = Integer.parseInt(selection);

            if (index >= 1 && index <= limit){
                return versions.get(index - 1).getId();
            }

            throw new IOException("Invalid version selection");
        }

        versionService.getVersionById(selection);

        return selection;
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

        try {
            config = configService.load();

            System.out.println("Player: " + config.getProfile().getUsername());
            System.out.println("UUID: " + config.getProfile().getOfflineUuid());
            System.out.println("RAM: " + config.getRamAllocation() + "MB");
            System.out.println("Version: " + config.getMinecraftVersion());

        } catch (IOException e) {
            System.err.println("Failed to load launcher configuration:");
            e.printStackTrace();
            return;
        }

        // Install Minecraft
        MinecraftInstallationService installationService = new MinecraftInstallationService();

        try {
            String selectedVersion = selectMinecraftVersion();

            Path clientJar = installationService.installVersion(selectedVersion);

            System.out.println("Installed Minecraft Client:");
            System.out.println(clientJar);

            // Initialize game directory
            Path gameDirectory = AppPaths.getDefaultMinecraftDirectory();

            //obtain the installed Minecraft version ID

            String versionId = clientJar.getFileName().toString().replace(".jar", "");

            // Load Minecraft version metadata

            Path versionJson = gameDirectory.resolve("versions").resolve(versionId).resolve(versionId + ".json");

            ObjectMapper mapper = new ObjectMapper();

            JsonNode versionDetails = mapper.readTree(versionJson.toFile());

            System.out.println("Selected Minecraft version: " + versionId);


            // Initialize offline authentication
            OfflineAuthenticationProvider provider = new OfflineAuthenticationProvider();

            authenticationResult = provider.authenticate(config.getProfile().getUsername());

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

            List<String> gameArguments = argumentsBuilder.build(authenticationResult, versionDetails, gameDirectory, gameDirectory.resolve("assets"));

            System.out.println("Minecraft game arguments:");

            // Build launch command

            if (classpath == null || classpath.isBlank()){
                throw new IOException("Minecraft classpath is empty");
            }

            MinecraftLaunchService launchService = new MinecraftLaunchService();

            List<String> command = launchService.buildCommand(classpath, gameDirectory,versionId, config.getRamAllocation(), mainClass, gameArguments);

            //Print launch command

            launchService.printCommand(command);

            //Launch Minecraft (finally XDDDDDDDDDDD)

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
