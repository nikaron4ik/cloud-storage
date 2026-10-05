package gsu.cloudstorage.client.session;

import gsu.cloudstorage.api.dto.TokenPair;
import gsu.cloudstorage.api.dto.UserDto;

public class Session {

    private volatile TokenPair tokens;
    private volatile UserDto user;

    public TokenPair getTokens() { return tokens; }
    public void setTokens(TokenPair tokens) { this.tokens = tokens; }

    public UserDto getUser() { return user; }
    public void setUser(UserDto user) { this.user = user; }

    public boolean isLoggedIn() { return tokens != null; }

    public void clear() {
        tokens = null;
        user = null;
    }
}