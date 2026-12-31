package io.github.r3tr0.elipse.profile;

import io.github.r3tr0.elipse.config.ConfigService;
import io.github.r3tr0.elipse.config.LauncherConfig;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public class ProfileManager {

    private final LauncherConfig config;
    private final ConfigService configService;

    public ProfileManager(LauncherConfig config, ConfigService configService) {
        this.config = config;
        this.configService = configService;
    }

    public PlayerProfile createProfile(String username) throws IOException {

        validateUsername(username);

        if (findByUsername(username) != null) {
            throw new IllegalArgumentException("A profile with this username already exists ");
        }

        PlayerProfile profile = new PlayerProfile(username);

        config.getProfiles().add(profile);

        configService.save(config);

        return profile;
    }

    public List<PlayerProfile> getProfiles(){
        return new ArrayList<>(config.getProfiles());
    }

    public PlayerProfile findById(String id) {

        for (int i = 0; i < config.getProfiles().size(); i++) {
            PlayerProfile profile = config.getProfiles().get(i);

            if (Objects.equals(profile.getId(), id)) {
                return profile;
            }
        }

        return null;
    }

    public PlayerProfile findByUsername(String username) {

        if (username == null) {
            return null;
        }

        for (int i = 0; i < config.getProfiles().size(); i++){
            PlayerProfile profile = config.getProfiles().get(i);

            if (profile.getUsername().equalsIgnoreCase(username)){
                return profile;
            }
        }

        return null;
    }

    public PlayerProfile getActiveProfile() {
        return config.getActiveProfile();
    }

    /**
     * Finishes the first-run setup: keeps the chosen username, replaces the untouched default
     * profile when present, stores the preferred Minecraft version and marks onboarding as done.
     */
    public PlayerProfile completeOnboarding(String username, String versionId) throws IOException {
        String name = username == null ? "" : username.trim();
        validateUsername(name);

        PlayerProfile placeholder = config.getProfiles().size() == 1
                && config.getProfiles().get(0).isDefaultPlaceholder()
                ? config.getProfiles().get(0)
                : null;

        PlayerProfile profile = findByUsername(name);
        if (profile == null) {
            profile = new PlayerProfile(name);
            if (placeholder != null) {
                config.getProfiles().set(0, profile);
            } else {
                config.getProfiles().add(profile);
            }
        } else if (profile == placeholder) {
            profile.setUsername(name);
        }

        config.setActiveProfileId(profile.getId());
        if (versionId != null && !versionId.isBlank()) {
            config.setMinecraftVersion(versionId.trim());
        }
        config.setOnboarded(true);
        configService.save(config);
        return profile;
    }

    public void selectProfile(String id) throws IOException {

        PlayerProfile profile = findById(id);

        if (profile == null) {
            throw new IllegalArgumentException("Profile nor found: " + id);
        }

        config.setActiveProfileId(profile.getId());
        configService.save(config);
    }

    public void deleteProfile(String id) throws  IOException{
        if (config.getProfiles().size() <= 1) {
            throw  new IllegalStateException("Cannot delete the last profile");
        }

        PlayerProfile profile = findById(id);

        if (profile == null) {
            throw new IllegalArgumentException("Profile not found: " + id);
        }

        config.getProfiles().remove(profile);

        if (Objects.equals(config.getActiveProfileId(), profile.getId())){
            config.setActiveProfileId(config.getProfiles().get(0).getId());
        }

        configService.save(config);
    }

    private void validateUsername(String username) {

        if (username == null || username.isBlank()) {
            throw new IllegalArgumentException("Username cannot be empty");
        }

        if (!username.matches("[a-zA-Z0-9_]{3,16}")) {
            throw new IllegalArgumentException("Username must contain 3 - 16 characters" + "using letters, numbers or underscores");
        }
    }
}
