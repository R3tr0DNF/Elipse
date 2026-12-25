package io.github.r3tr0.elipse.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public class ConfigService {
    private final ObjectMapper mapper = new ObjectMapper();
    private final Path configFile;

    public ConfigService(){
        this.configFile = AppPaths.getConfigDirectory().resolve("config.json");
    }

    public LauncherConfig load() throws IOException {
        if (Files.exists(configFile)) {
            return mapper.readValue(configFile.toFile(), LauncherConfig.class);
        }
        LauncherConfig config = new LauncherConfig();
        save(config);

        return config;
    }

    public void save(LauncherConfig config) throws IOException {
        Files.createDirectories(configFile.getParent());

        mapper.writerWithDefaultPrettyPrinter().writeValue(configFile.toFile(), config);
    }
}
