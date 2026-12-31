package io.github.r3tr0.elipse.profile;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonIgnore;

import java.nio.charset.StandardCharsets;
import java.util.UUID;


public class PlayerProfile {

    private String id;
    private String username;
    private String accountType;
    /** Legacy configs stored this as "skinFileName"; it is always serialized as "avatarFileName". */
    @JsonAlias("skinFileName")
    private String avatarFileName;

    public PlayerProfile() {
        this.id = UUID.randomUUID().toString();
        this.username = "Player";
        this.accountType = "offline";
        this.avatarFileName = "";
    }

    public PlayerProfile(String username) {
        this.id = UUID.randomUUID().toString();
        this.username = username;
        this.accountType = "offline";
        this.avatarFileName = "";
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

    public String getAvatarFileName() {
        return avatarFileName == null ? "" : avatarFileName;
    }

    public void setAvatarFileName(String avatarFileName) {
        this.avatarFileName = avatarFileName == null ? "" : avatarFileName;
    }

    @JsonIgnore
    public UUID getOfflineUuid() {
        String offlineId = "OfflinePlayer:" + username;

        return UUID.nameUUIDFromBytes(offlineId.getBytes(StandardCharsets.UTF_8));
    }

    /** True for the untouched "Player" profile created on a fresh installation. */
    @JsonIgnore
    public boolean isDefaultPlaceholder() {
        return "Player".equalsIgnoreCase(username)
                && getAvatarFileName().isBlank()
                && (accountType == null || "offline".equalsIgnoreCase(accountType));
    }

    @Override
    public String toString(){
        return username + " (" + accountType + ")";
    }


}
