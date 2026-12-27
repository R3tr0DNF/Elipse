package io.github.r3tr0.elipse.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.exc.UnrecognizedPropertyException;
import com.fasterxml.jackson.databind.JsonNode;

import io.github.r3tr0.elipse.profile.PlayerProfile;

import java.util.ArrayList;
import java.util.List;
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
            try{
                return mapper.readValue(configFile.toFile(), LauncherConfig.class);
            } catch (UnrecognizedPropertyException e){
                if ("profile".equals(e.getPropertyName())) {
                    return migrateOldConfig();
                }
                throw e;
            }
        }
        LauncherConfig config = new LauncherConfig();
        save(config);

        return config;
    }

    private LauncherConfig migrateOldConfig() throws IOException {
        JsonNode oldConfig = mapper.readTree(configFile.toFile());
        LauncherConfig config = new LauncherConfig();

        if (oldConfig.has("ramAllocation")) config.setRamAllocation(oldConfig.get("ramAllocation").asInt());
        if (oldConfig.has("minecraftVersion")) config.setMinecraftVersion(oldConfig.get("minecraftVersion").asText());

        if (oldConfig.has("profile")) {
            JsonNode oldProfile = oldConfig.get("profile");
            PlayerProfile profile = new PlayerProfile(oldProfile.get("username").asText());
            if (oldProfile.has("accountType")) profile.setAccountType(oldProfile.get("accountType").asText());

            config.setProfiles(new ArrayList<>(List.of(profile)));
            config.setActiveProfileId(profile.getId());
        }

        save(config);
        System.out.println("Old launcher configuration migrated successfully.");
        return config;
    }

    public void save(LauncherConfig config) throws IOException {
        Files.createDirectories(configFile.getParent());

        mapper.writerWithDefaultPrettyPrinter().writeValue(configFile.toFile(), config);
    }
}
