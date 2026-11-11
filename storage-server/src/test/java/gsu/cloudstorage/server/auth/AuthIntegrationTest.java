package gsu.cloudstorage.server.auth;

import gsu.cloudstorage.api.ApiPaths;
import gsu.cloudstorage.api.dto.LoginRequest;
import gsu.cloudstorage.api.dto.RefreshRequest;
import gsu.cloudstorage.api.dto.RegisterRequest;
import gsu.cloudstorage.api.dto.TokenPair;
import gsu.cloudstorage.server.BaseIntegrationTest;
import gsu.cloudstorage.server.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.ObjectMapper;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
public class AuthIntegrationTest extends BaseIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RefreshTokenRepository refreshTokenRepository;

    @BeforeEach
    void cleanDatabase() {
        refreshTokenRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    void shouldRegisterSuccessfully() throws Exception {
        TokenPair tokens = register("new@test.com", "password123", "New User");

        assertFalse(tokens.accessToken().isBlank());
        assertFalse(tokens.refreshToken().isBlank());
    }

    @Test
    void shouldRejectDuplicateEmail() throws Exception {
        register("duplicate@test.com", "password123", "User");

        postJson("/auth/register", new RegisterRequest("Duplicate@Test.com", "password123", "User"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("USER_EMAIL_TAKEN"));
    }

    @Test
    void shouldRejectRegistrationWithoutPassword() throws Exception {
        mockMvc.perform(post(ApiPaths.V1 + "/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"nopass@test.com\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[0].field").value("password"));
    }

    @Test
    void shouldRejectMalformedJson() throws Exception {
        mockMvc.perform(post(ApiPaths.V1 + "/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    @Test
    void shouldLoginAndGetProfile() throws Exception {
        register("me@test.com", "password123", "Me");

        String body = postJson("/auth/login", new LoginRequest("ME@test.com ", "password123"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        TokenPair tokens = objectMapper.readValue(body, TokenPair.class);

        mockMvc.perform(get(ApiPaths.V1 + "/me")
                        .header("Authorization", "Bearer " + tokens.accessToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("me@test.com"))
                .andExpect(jsonPath("$.displayName").value("Me"))
                .andExpect(jsonPath("$.usedBytes").value(0));
    }

    @Test
    void shouldRejectInvalidPassword() throws Exception {
        register("login@test.com", "password123", "User");

        postJson("/auth/login", new LoginRequest("login@test.com", "wrongpassword"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTH_INVALID_CREDENTIALS"));
    }

    @Test
    void shouldReturn401ForMeWithoutToken() throws Exception {
        mockMvc.perform(get(ApiPaths.V1 + "/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTH_TOKEN_INVALID"));
    }

    @Test
    void shouldReturnCodeForInvalidToken() throws Exception {
        mockMvc.perform(get(ApiPaths.V1 + "/me").header("Authorization", "Bearer garbage"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTH_TOKEN_INVALID"));
    }

    @Test
    void shouldRotateRefreshTokenSuccessfully() throws Exception {
        TokenPair initialTokens = register("rotate@test.com", "password123", "User");

        String body = postJson("/auth/refresh", new RefreshRequest(initialTokens.refreshToken()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        TokenPair newTokens = objectMapper.readValue(body, TokenPair.class);

        assertNotEquals(initialTokens.refreshToken(), newTokens.refreshToken());
    }

    @Test
    void shouldRevokeAllTokensOnRefreshReuse() throws Exception {
        TokenPair initialTokens = register("hacker@test.com", "password123", "User");
        RefreshRequest refreshRequest = new RefreshRequest(initialTokens.refreshToken());

        postJson("/auth/refresh", refreshRequest)
                .andExpect(status().isOk());

        postJson("/auth/refresh", refreshRequest)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTH_TOKEN_INVALID"));

        boolean allRevoked = refreshTokenRepository.findAll().stream()
                .allMatch(token -> token.getRevokedAt() != null);
        assertTrue(allRevoked, "Все токены должны быть заблокированы");
    }

    @Test
    void shouldRejectRefreshAfterLogout() throws Exception {
        TokenPair tokens = register("logout@test.com", "password123", "User");
        RefreshRequest refreshRequest = new RefreshRequest(tokens.refreshToken());

        postJson("/auth/logout", refreshRequest)
                .andExpect(status().isNoContent());

        postJson("/auth/refresh", refreshRequest)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTH_TOKEN_INVALID"));
    }

    private TokenPair register(String email, String password, String displayName) throws Exception {
        String body = postJson("/auth/register", new RegisterRequest(email, password, displayName))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readValue(body, TokenPair.class);
    }

    private ResultActions postJson(String path, Object request) throws Exception {
        return mockMvc.perform(post(ApiPaths.V1 + path)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)));
    }
}
