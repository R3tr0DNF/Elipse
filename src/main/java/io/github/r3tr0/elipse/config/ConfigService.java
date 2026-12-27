package io.github.r3tr0.elipse.config;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import io.github.r3tr0.elipse.profile.PlayerProfile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public class ConfigService {
    private final ObjectMapper mapper = new ObjectMapper();
    private final Path configFile;

    public ConfigService() {
        this.configFile = AppPaths.getConfigDirectory().resolve("config.json");
    }

    public LauncherConfig load() throws IOException {
        if (Files.exists(configFile)) {
            JsonNode oldConfig = mapper.readTree(configFile.toFile());

            if (oldConfig.has("profile") || oldConfig.has("activeProfile")) {
                return migrateOldConfig(oldConfig);
            }

            return mapper.treeToValue(oldConfig, LauncherConfig.class);
        }

        LauncherConfig config = new LauncherConfig();
        save(config);
        return config;
    }

    private LauncherConfig migrateOldConfig(JsonNode oldConfig) throws IOException {
        LauncherConfig config = new LauncherConfig();

        if (oldConfig.has("ramAllocation")) config.setRamAllocation(oldConfig.get("ramAllocation").asInt());
        if (oldConfig.has("minecraftVersion")) config.setMinecraftVersion(oldConfig.get("minecraftVersion").asText());

        List<PlayerProfile> profiles = new ArrayList<>();

        if (oldConfig.has("profiles") && oldConfig.get("profiles").isArray()) {
            for (JsonNode profileNode : oldConfig.get("profiles")) {
                profiles.add(mapper.treeToValue(profileNode, PlayerProfile.class));
            }
        }

        if (profiles.isEmpty()) {
            JsonNode profileNode = oldConfig.has("profile") ? oldConfig.get("profile") : oldConfig.get("activeProfile");

            if (profileNode != null && profileNode.isObject() && profileNode.has("username")) {
                profiles.add(mapper.treeToValue(profileNode, PlayerProfile.class));
            }
        }

        if (profiles.isEmpty()) {
            profiles.add(new PlayerProfile("Player"));
        }

        config.setProfiles(profiles);

        JsonNode activeProfileNode = oldConfig.get("activeProfile");
        String activeProfileId = null;

        if (activeProfileNode != null) {
            if (activeProfileNode.isObject() && activeProfileNode.has("id")) {
                activeProfileId = activeProfileNode.get("id").asText();
            } else if (activeProfileNode.isTextual()) {
                String activeProfileValue = activeProfileNode.asText();

                for (PlayerProfile profile : profiles) {
                    if (profile.getId().equals(activeProfileValue) || profile.getUsername().equalsIgnoreCase(activeProfileValue)) {
                        activeProfileId = profile.getId();
                        break;
                    }
                }
            }
        }

        if (activeProfileId == null && !profiles.isEmpty()) {
            activeProfileId = profiles.get(0).getId();
        }

        config.setActiveProfileId(activeProfileId);

        save(config);

        System.out.println("Launcher configuration migrated successfully.");

        return config;
    }

    public void save(LauncherConfig config) throws IOException {
        Files.createDirectories(configFile.getParent());
        mapper.writerWithDefaultPrettyPrinter().writeValue(configFile.toFile(), config);
    }
}