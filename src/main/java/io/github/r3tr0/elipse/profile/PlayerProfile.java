package io.github.r3tr0.elipse.profile;

import com.fasterxml.jackson.annotation.JsonIgnore;

import java.nio.charset.StandardCharsets;
import java.util.UUID;


public class PlayerProfile {

    private String id;
    private String username;
    private String accountType;

    public PlayerProfile() {
        this.id = UUID.randomUUID().toString();
        this.username = "Player";
        this.accountType = "offline";
    }

    public PlayerProfile(String username) {
        this.id = UUID.randomUUID().toString();
        this.username = username;
        this.accountType = "offline";
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getAccountType() {
        return accountType;
    }

    public void setAccountType(String accountType) {
        this.accountType = accountType;
    }

    @JsonIgnore
    public UUID getOfflineUuid() {
        String offlineId = "OfflinePlayer:" + username;

        return UUID.nameUUIDFromBytes(offlineId.getBytes(StandardCharsets.UTF_8));
    }

    @Override
    public String toString(){
        return username + " (" + accountType + ")";
    }


}

