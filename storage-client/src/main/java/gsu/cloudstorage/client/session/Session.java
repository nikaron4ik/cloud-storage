package gsu.cloudstorage.client.session;

import gsu.cloudstorage.api.dto.TokenPair;
import gsu.cloudstorage.api.dto.UserDto;

public class Session {
    private static Session instance;
    private TokenPair tokenPair;
    private UserDto user;

    private Session() {}

    public static Session getInstance() {
        if (instance == null) {
            instance = new Session();
        }
        return instance;
    }

    public void login(TokenPair tokenPair, UserDto user) {
        this.tokenPair = tokenPair;
        this.user = user;
    }

    public void logout() {
        this.tokenPair = null;
        this.user = null;
    }

    public boolean isLoggedIn() {
        return tokenPair != null;
    }

    public TokenPair getTokenPair() {
        return tokenPair;
    }

    public UserDto getUser() {
        return user;
    }
}
