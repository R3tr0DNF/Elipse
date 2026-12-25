
package io.github.r3tr0.elipse.app;

import io.github.r3tr0.elipse.config.AppPaths;
import io.github.r3tr0.elipse.config.ConfigService;
import io.github.r3tr0.elipse.config.LauncherConfig;
import io.github.r3tr0.elipse.install.MinecraftInstallationService;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public class ElipseApplication {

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

        try {
            LauncherConfig config = configService.load();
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
            Path clientJar = installationService.installLatestRelease();

            System.out.println("Installed Minecraft Client:");
            System.out.println(clientJar);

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
