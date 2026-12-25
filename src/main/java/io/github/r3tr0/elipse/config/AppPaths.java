package io.github.r3tr0.elipse.config;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Locale;

public class AppPaths {

    private static final String APP_NAME = "Elipse";

    public static Path getConfigDirectory() {
        String os = System.getProperty("os.name").toLowerCase();

        if (os.contains("win")){
            String appData = System.getenv("APPDATA");

            if (appData != null){
                return Paths.get(appData, APP_NAME);
            }
        }

        String configHome = System.getenv("XDG_CONFIG_HOME");

        if (configHome != null && !configHome.isBlank()) {
            return Paths.get(configHome, APP_NAME);
        }

        return Paths.get(System.getProperty("user.home"),".config",APP_NAME);
    }

    public static Path getDefaultMinecraftDirectory() {
        String os = System.getProperty("os.name").toLowerCase();

        if (os.contains("win")) {
            String appData = System.getenv("APPDATA");

            if (appData != null && !appData.isBlank()) {
                return Paths.get(appData, ".minecraft");
            }

            return Paths.get(
                    System.getProperty("user.home"), "AppData", "Roaming", ".minecraft");
        }

        if (os.contains("mac")) {
            return Paths.get(System.getProperty("user.home"), "Library", "Application Support", "minecraft");
        }

        return Paths.get(System.getProperty("user.home"), ".minecraft");
    }

}


