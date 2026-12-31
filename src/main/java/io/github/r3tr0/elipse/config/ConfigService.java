package io.github.r3tr0.elipse.config;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.r3tr0.elipse.profile.PlayerProfile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public class ConfigService {
    /** Legacy profile key renamed to "avatarFileName"; read once and rewritten on load. */
    private static final String LEGACY_AVATAR_FIELD = "skinFileName";

    private final ObjectMapper mapper = new ObjectMapper()
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
    private final Path configFile;

    public ConfigService() {
        this.configFile = AppPaths.getConfigDirectory().resolve("config.json");
    }

    public LauncherConfig load() throws IOException {
        if (Files.exists(configFile)) {
            JsonNode stored = mapper.readTree(configFile.toFile());

            boolean legacySchema = !stored.has("profiles")
                    && (stored.has("profile") || stored.has("activeProfile"));
            if (legacySchema) {
                return migrateOldConfig(stored);
            }

            LauncherConfig config = mapper.treeToValue(stored, LauncherConfig.class);
            normalize(config);
            boolean needsSave = false;
            if (!stored.has("onboarded")) {
                config.setOnboarded(!isFreshInstall(config));
                needsSave = true;
            }
            if (hasLegacyAvatarField(stored)) {
                needsSave = true;
            }
            if (needsSave) {
                save(config);
            }
            return config;
        }

        LauncherConfig config = new LauncherConfig();
        save(config);
        return config;
    }

    private static void normalize(LauncherConfig config) {
        if (config.getCustomJvmArguments() == null) {
            config.setCustomJvmArguments(new ArrayList<>());
        }
        if (config.getProfiles() == null) {
            config.setProfiles(new ArrayList<>());
        }
        if (config.getProfiles().isEmpty()) {
            PlayerProfile defaultProfile = new PlayerProfile("Player");
            config.getProfiles().add(defaultProfile);
            config.setActiveProfileId(defaultProfile.getId());
        }
    }

    private static boolean isFreshInstall(LauncherConfig config) {
        List<PlayerProfile> profiles = config.getProfiles();
        if (profiles == null || profiles.isEmpty()) {
            return true;
        }
        return profiles.size() == 1 && profiles.get(0).isDefaultPlaceholder();
    }

    private static boolean hasLegacyAvatarField(JsonNode stored) {
        JsonNode profiles = stored.get("profiles");
        if (profiles == null || !profiles.isArray()) {
            return false;
        }
        for (JsonNode profile : profiles) {
            if (profile.has(LEGACY_AVATAR_FIELD)) {
                return true;
            }
        }
        return false;
    }

    private LauncherConfig migrateOldConfig(JsonNode oldConfig) throws IOException {
        LauncherConfig config = new LauncherConfig();

        if (oldConfig.has("ramAllocation")) config.setRamAllocation(oldConfig.get("ramAllocation").asInt());
        if (oldConfig.has("ramMinimum")) config.setRamMinimum(oldConfig.get("ramMinimum").asInt());
        if (oldConfig.has("minecraftVersion")) config.setMinecraftVersion(oldConfig.get("minecraftVersion").asText());
        if (oldConfig.has("javaPath") && oldConfig.get("javaPath").isTextual()) {
            config.setJavaPath(oldConfig.get("javaPath").asText());
        }
        if (oldConfig.has("customJvmArguments") && oldConfig.get("customJvmArguments").isArray()) {
            List<String> arguments = new ArrayList<>();
            for (JsonNode argument : oldConfig.get("customJvmArguments")) {
                if (argument.isTextual()) {
                    arguments.add(argument.asText());
                }
            }
            config.setCustomJvmArguments(arguments);
        }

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

        if (oldConfig.has("activeProfileId") && oldConfig.get("activeProfileId").isTextual()) {
            String storedId = oldConfig.get("activeProfileId").asText();
            for (PlayerProfile profile : profiles) {
                if (profile.getId().equals(storedId)) {
                    activeProfileId = profile.getId();
                    break;
                }
            }
        }

        if (activeProfileId == null && !profiles.isEmpty()) {
            activeProfileId = profiles.get(0).getId();
        }

        config.setActiveProfileId(activeProfileId);

        if (oldConfig.has("onboarded") && oldConfig.get("onboarded").isBoolean()) {
            config.setOnboarded(oldConfig.get("onboarded").asBoolean());
        } else {
            config.setOnboarded(!isFreshInstall(config));
        }

        save(config);

        System.out.println("Launcher configuration migrated successfully.");

        return config;
    }

    public void save(LauncherConfig config) throws IOException {
        Files.createDirectories(configFile.getParent());
        mapper.writerWithDefaultPrettyPrinter().writeValue(configFile.toFile(), config);
    }
}
