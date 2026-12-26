package io.github.r3tr0.elipse.auth;

import java.util.UUID;

public class AuthenticationResult {

    private final String username;
    private final UUID uuid;
    private final String accessToken;
    private final String userType;
    private final boolean authenticated;

    public AuthenticationResult(String username, UUID uuid, String accessToken, String userType, boolean authenticated){
        this.username = username;
        this.uuid = uuid;
        this.accessToken = accessToken;
        this.userType = userType;
        this.authenticated = authenticated;
    }

    public String getUsername() {
        return username;
    }

    public UUID getUuid() {
        return uuid;
    }

    public String getAccessToken() {
        return accessToken;
    }

    public String getUserType() {
        return userType;
    }

    public boolean isAuthenticated(){
        return authenticated;
    }
}
