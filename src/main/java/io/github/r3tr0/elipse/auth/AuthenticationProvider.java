package io.github.r3tr0.elipse.auth;

public interface AuthenticationProvider {

    AuthenticationResult authenticate(String username);
}
