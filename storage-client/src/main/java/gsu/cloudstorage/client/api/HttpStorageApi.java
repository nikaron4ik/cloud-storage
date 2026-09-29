package gsu.cloudstorage.client.api;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import gsu.cloudstorage.api.dto.*;
import gsu.cloudstorage.client.session.ClientConfig;
import gsu.cloudstorage.client.session.Session;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.time.Duration;
import java.util.UUID;
import java.util.function.LongConsumer;

import java.io.InputStream;
import java.net.http.HttpClient;
import java.nio.file.Path;
import java.time.Duration;
import java.util.UUID;
import java.util.function.LongConsumer;

public class HttpStorageApi implements StorageApi {
    private final HttpClient httpClient;
    private final String baseUrl;
    private final ObjectMapper objectMapper;

    public HttpStorageApi() {
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build();
        this.baseUrl = ClientConfig.getServerUrl();
        this.objectMapper = new ObjectMapper()
                .registerModule(new JavaTimeModule())
                .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
    }

    @Override
    public TokenPair register(RegisterRequest request) throws ApiException, NetworkException {
        return post("/api/auth/register", request, TokenPair.class, false);
    }

    @Override
    public TokenPair login(LoginRequest request) throws ApiException, NetworkException {
        return post("/api/auth/login", request, TokenPair.class, false);
    }

    @Override
    public UserDto getMe() throws ApiException, NetworkException {
        return get("/api/users/me", UserDto.class, true);
    }

    private <T> T post(String path, Object body, Class<T> responseType, boolean authRequired)
            throws ApiException, NetworkException {
        try {
            String jsonBody = objectMapper.writeValueAsString(body);
            HttpRequest.Builder builder = HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl + path))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(jsonBody));

            if (authRequired) {
                attachAuthHeader(builder);
            }

            HttpResponse<String> response = httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofString());
            return handleResponse(response, responseType);
        } catch (IOException e) {
            throw new NetworkException("Сервер недоступен", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new NetworkException("Запрос был прерван", e);
        }
    }

    private <T> T get(String path, Class<T> responseType, boolean authRequired)
            throws ApiException, NetworkException {
        try {
            HttpRequest.Builder builder = HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl + path))
                    .GET();

            if (authRequired) {
                attachAuthHeader(builder);
            }

            HttpResponse<String> response = httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofString());
            return handleResponse(response, responseType);
        } catch (IOException e) {
            throw new NetworkException("Сервер недоступен", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new NetworkException("Запрос был прерван", e);
        }
    }

    private void attachAuthHeader(HttpRequest.Builder builder) throws ApiException {
        TokenPair tokens = Session.getInstance().getTokenPair();
        if (tokens == null || tokens.accessToken() == null) {
            throw new ApiException(ErrorCode.AUTH_TOKEN_INVALID, "Требуется авторизация");
        }
        builder.header("Authorization", "Bearer " + tokens.accessToken());
    }

    private <T> T handleResponse(HttpResponse<String> response, Class<T> responseType)
            throws ApiException, IOException {
        int status = response.statusCode();
        String body = response.body();

        if (status >= 200 && status < 300) {
            if (responseType == Void.class || body == null || body.isBlank()) {
                return null;
            }
            return objectMapper.readValue(body, responseType);
        }

        // Парсинг ошибки от сервера
        ErrorCode code = ErrorCode.INTERNAL_ERROR;
        String message = "Ошибка сервера (" + status + ")";
        try {
            JsonNode root = objectMapper.readTree(body);
            if (root.has("code")) {
                code = ErrorCode.valueOf(root.get("code").asText());
            } else if (root.has("errorCode")) {
                code = ErrorCode.valueOf(root.get("errorCode").asText());
            }
            if (root.has("message")) {
                message = root.get("message").asText();
            }
        } catch (Exception ignored) {
            // Если ответ не JSON, остаётся базовое сообщение
        }
        throw new ApiException(code, message);
    }

    @Override
    public TokenPair refresh(RefreshRequest request) throws ApiException, NetworkException {
        throw new UnsupportedOperationException("Будет реализовано при подключении реального сервера");
    }

    @Override
    public void logout(RefreshRequest request) throws ApiException, NetworkException {
        throw new UnsupportedOperationException("Будет реализовано при подключении реального сервера");
    }

    @Override
    public NodeDto getRoot() throws ApiException, NetworkException {
        throw new UnsupportedOperationException("Будет реализовано при подключении реального сервера");
    }

    @Override
    public NodeWithPathDto getNode(UUID id) throws ApiException, NetworkException {
        throw new UnsupportedOperationException("Будет реализовано при подключении реального сервера");
    }

    @Override
    public PageDto<NodeDto> getChildren(UUID id, int page, int size) throws ApiException, NetworkException {
        throw new UnsupportedOperationException("Будет реализовано при подключении реального сервера");
    }

    @Override
    public NodeDto createFolder(CreateFolderRequest request) throws ApiException, NetworkException {
        throw new UnsupportedOperationException("Будет реализовано при подключении реального сервера");
    }

    @Override
    public NodeDto updateNode(UUID id, UpdateNodeRequest request) throws ApiException, NetworkException {
        throw new UnsupportedOperationException("Будет реализовано при подключении реального сервера");
    }

    @Override
    public void deleteNode(UUID id) throws ApiException, NetworkException {
        throw new UnsupportedOperationException("Будет реализовано при подключении реального сервера");
    }

    @Override
    public NodeDto uploadFile(UUID folderId, String name, Path file, LongConsumer progressListener) throws ApiException, NetworkException {
        throw new UnsupportedOperationException("Будет реализовано при подключении реального сервера");
    }

    @Override
    public InputStream downloadFile(UUID id) throws ApiException, NetworkException {
        throw new UnsupportedOperationException("Будет реализовано при подключении реального сервера");
    }
}
