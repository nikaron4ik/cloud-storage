package gsu.cloudstorage.server.auth;

import gsu.cloudstorage.api.ApiPaths;
import gsu.cloudstorage.api.dto.LoginRequest;
import gsu.cloudstorage.api.dto.RefreshRequest;
import gsu.cloudstorage.api.dto.RegisterRequest;
import gsu.cloudstorage.api.dto.TokenPair;
import gsu.cloudstorage.server.BaseIntegrationTest;
import gsu.cloudstorage.server.common.ConflictException;
import gsu.cloudstorage.server.common.UnauthorizedException;
import gsu.cloudstorage.server.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
        RegisterRequest request = new RegisterRequest("new@test.com", "password123", "New User");

        mockMvc.perform(post(ApiPaths.V1 + "/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk());
    }

    @Test
    void shouldRejectDuplicateEmail() throws Exception {
        RegisterRequest request = new RegisterRequest("duplicate@test.com", "password123", "User");

        mockMvc.perform(post(ApiPaths.V1 + "/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk());
        Exception exception = assertThrows(Exception.class, () -> {
            mockMvc.perform(post(ApiPaths.V1 + "/auth/register")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)));
        });

        assertInstanceOf(ConflictException.class, exception.getCause());
    }

    @Test
    void shouldRejectInvalidPassword() throws Exception {
        RegisterRequest regReq = new RegisterRequest("login@test.com", "password123", "User");
        mockMvc.perform(post(ApiPaths.V1 + "/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(regReq)));

        LoginRequest loginReq = new LoginRequest("login@test.com", "wrongpassword");

        Exception exception = assertThrows(Exception.class, () -> {
            mockMvc.perform(post(ApiPaths.V1 + "/auth/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(loginReq)));
        });

        assertInstanceOf(UnauthorizedException.class, exception.getCause());
    }

    @Test
    void shouldReturn401ForMeWithoutToken() throws Exception {
        mockMvc.perform(get(ApiPaths.V1 + "/me"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void shouldRotateRefreshTokenSuccessfully() throws Exception {
        RegisterRequest regReq = new RegisterRequest("rotate@test.com", "password123", "User");
        String responseBody = mockMvc.perform(post(ApiPaths.V1 + "/auth/register")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(regReq)))
                .andReturn().getResponse().getContentAsString();

        TokenPair initialTokens = objectMapper.readValue(responseBody, TokenPair.class);

        RefreshRequest refreshReq = new RefreshRequest(initialTokens.refreshToken());

        String refreshResponseBody = mockMvc.perform(post(ApiPaths.V1 + "/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(refreshReq)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        TokenPair newTokens = objectMapper.readValue(refreshResponseBody, TokenPair.class);

        assertNotEquals(initialTokens.refreshToken(), newTokens.refreshToken());
    }

    @Test
    void shouldRevokeAllTokensOnRefreshReuse() throws Exception {
        RegisterRequest regReq = new RegisterRequest("hacker@test.com", "password123", "User");
        String responseBody = mockMvc.perform(post(ApiPaths.V1 + "/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(regReq)))
                .andReturn().getResponse().getContentAsString();

        TokenPair initialTokens = objectMapper.readValue(responseBody, TokenPair.class);

        RefreshRequest refreshReq = new RefreshRequest(initialTokens.refreshToken());
        mockMvc.perform(post(ApiPaths.V1 + "/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(refreshReq)));

        Exception exception = assertThrows(Exception.class, () -> {
            mockMvc.perform(post(ApiPaths.V1 + "/auth/refresh")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(refreshReq)));
        });

        assertInstanceOf(UnauthorizedException.class, exception.getCause());

        boolean allRevoked = refreshTokenRepository.findAll().stream()
                .allMatch(token -> token.getRevokedAt() != null);
        assertTrue(allRevoked, "Все токены должны быть заблокированы");
    }
}
