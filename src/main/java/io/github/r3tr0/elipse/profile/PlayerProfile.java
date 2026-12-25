package io.github.r3tr0.elipse.profile;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import com.fasterxml.jackson.annotation.JsonIgnore;

public class PlayerProfile {

    private String username;

    public PlayerProfile() {
        this.username = "Player";
    }

    public PlayerProfile(String username) {
        this.username = username;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    @JsonIgnore
    public UUID getOfflineUuid() {
        String offlineId = "OfflinePlayer:" + username;

        return UUID.nameUUIDFromBytes(offlineId.getBytes(StandardCharsets.UTF_8));
    }
}

