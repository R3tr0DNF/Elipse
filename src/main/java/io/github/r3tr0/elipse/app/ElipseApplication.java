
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

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

public class ElipseApplication {

    private AuthenticationResult authenticationResult;

    public void start() {
        System.out.println("Elipse Launcher");
        System.out.println("Minecraft Java Edition");
        System.out.println("Starting...");

        initialize();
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
            Path clientJar = installationService.installVersion(config.getMinecraftVersion());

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

            // Build launch command
            MinecraftLaunchService launchService = new MinecraftLaunchService();

            List<String> command = launchService.buildCommand(classpath, gameDirectory, config.getRamAllocation(), mainClass);

            // Print launch command
            launchService.printCommand(command);

            // Build Minecraft game arguments
            MinecraftArgumentsBuilder argumentsBuilder = new MinecraftArgumentsBuilder();

            List<String> gameArguments = argumentsBuilder.build(authenticationResult, versionDetails, gameDirectory, gameDirectory.resolve("assets"));

            System.out.println("Minecraft game arguments:");

            for (int i = 0; i < gameArguments.size(); i++) {
                System.out.println(gameArguments.get(i));
            }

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
