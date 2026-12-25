package io.github.r3tr0.elipse.config;

import io.github.r3tr0.elipse.profile.PlayerProfile;

public class LauncherConfig {

    private int ramAllocation = 4096;
    private String minecraftVersion = "latest";
    private PlayerProfile profile = new PlayerProfile();

    public int getRamAllocation() {
        return ramAllocation;
    }

    public void setRamAllocation(int ramAllocation) {
        this.ramAllocation = ramAllocation;
    }

    public String getMinecraftVersion(){
        return minecraftVersion;
    }

    public void setMinecraftVersion(String minecraftVersion) {
        this.minecraftVersion = minecraftVersion;
    }

    public PlayerProfile getProfile(){
        return profile;
    }

    public void setProfile(PlayerProfile profile){
        this.profile = profile;
    }
}
