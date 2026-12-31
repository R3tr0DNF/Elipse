package io.github.r3tr0.elipse.config;

import com.fasterxml.jackson.annotation.JsonIgnore;
import io.github.r3tr0.elipse.profile.PlayerProfile;

import java.util.ArrayList;
import java.util.List;

public class LauncherConfig {

    private int ramAllocation;
    private int ramMinimum;

    private String minecraftVersion;
    private String javaPath;
    private List<String> customJvmArguments;

    private List<PlayerProfile> profiles;
    private String activeProfileId;
    private boolean onboarded;

    public LauncherConfig() {
        this.ramAllocation = 4096;
        this.ramMinimum = 1024;
        this.minecraftVersion = "latest";

        this.javaPath = "";
        this.customJvmArguments = new ArrayList<>();

        this.profiles = new ArrayList<>();

        PlayerProfile defaultProfile = new PlayerProfile("Player");

        this.profiles.add(defaultProfile);
        this.activeProfileId = defaultProfile.getId();
        this.onboarded = false;
    }

    public int getRamAllocation() {
        return ramAllocation;
    }

    public void setRamAllocation(int ramAllocation) {
        this.ramAllocation = ramAllocation;
    }

    public int getRamMinimum() {
        return ramMinimum;
    }

    public void setRamMinimum(int ramMinimum) {
        this.ramMinimum = ramMinimum;
    }

    public String getMinecraftVersion(){
        return minecraftVersion;
    }

    public void setMinecraftVersion(String minecraftVersion) {
        this.minecraftVersion = minecraftVersion;
    }

    public String getJavaPath() {
        return javaPath;
    }

    public void setJavaPath(String javaPath) {
        this.javaPath = javaPath;
    }

    public List<String> getCustomJvmArguments() {
        return customJvmArguments;
    }

    public void setCustomJvmArguments(List<String> customJvmArguments) {
        this.customJvmArguments = customJvmArguments;
    }

    public List<PlayerProfile> getProfiles(){
        return profiles;
    }

    public  void setProfiles(List<PlayerProfile> profiles){
        this.profiles = profiles;
    }

    public String getActiveProfileId() {
        return activeProfileId;
    }

    public void setActiveProfileId(String activeProfileId) {
        this.activeProfileId = activeProfileId;
    }

    public boolean isOnboarded() {
        return onboarded;
    }

    public void setOnboarded(boolean onboarded) {
        this.onboarded = onboarded;
    }

    @JsonIgnore
    public PlayerProfile getActiveProfile() {
        if (profiles == null || profiles.isEmpty()) {
            profiles = new ArrayList<>();

            PlayerProfile defaultProfile = new PlayerProfile("Player");
            profiles.add(defaultProfile);
            activeProfileId = defaultProfile.getId();
        }

        for (int i = 0; i < profiles.size(); i++){

            PlayerProfile profile = profiles.get(i);

            if (profile.getId().equals(activeProfileId)) {
                return profile;
            }
        }

        activeProfileId = profiles.get(0).getId();
        return profiles.get(0);
    }
}
