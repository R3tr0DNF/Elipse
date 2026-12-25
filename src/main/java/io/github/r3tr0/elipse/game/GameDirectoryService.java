package io.github.r3tr0.elipse.game;

import io.github.r3tr0.elipse.config.AppPaths;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public class GameDirectoryService {

    public Path initialize() throws IOException {
        Path gameDirectory = AppPaths.getDefaultMinecraftDirectory();

        Files.createDirectories(gameDirectory);

        Files.createDirectories(gameDirectory.resolve("versions"));
        Files.createDirectories(gameDirectory.resolve("libraries"));
        Files.createDirectories(gameDirectory.resolve("assets"));
        Files.createDirectories(gameDirectory.resolve("logs"));

        return gameDirectory;
    }
}
