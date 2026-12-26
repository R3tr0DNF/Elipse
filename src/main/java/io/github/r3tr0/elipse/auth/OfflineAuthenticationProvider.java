package io.github.r3tr0.elipse.auth;

import io.github.r3tr0.elipse.profile.PlayerProfile;

public class OfflineAuthenticationProvider implements AuthenticationProvider {

    @Override
    public AuthenticationResult authenticate(String username){

        PlayerProfile profile = new PlayerProfile(username);

        return new AuthenticationResult(profile.getUsername(), profile.getOfflineUuid(), "0", "legacy", false);
    }

}
