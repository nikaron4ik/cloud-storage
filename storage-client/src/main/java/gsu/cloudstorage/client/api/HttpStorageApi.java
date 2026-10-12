package gsu.cloudstorage.client.api;

import gsu.cloudstorage.api.ApiPaths;
import gsu.cloudstorage.api.dto.*;
import gsu.cloudstorage.client.session.Session;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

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

public class HttpStorageApi implements StorageApi {

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(30);

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(CONNECT_TIMEOUT)
            .build();

    private final JsonMapper json = JsonMapper.builder()
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();

    private final String baseUrl;
    private final Session session;
    private final Runnable onSessionExpired;

    /**
     * @param serverUrl        адрес сервера, например http://localhost:8080
     * @param session          откуда брать и куда класть токены
     * @param onSessionExpired вызывается, если refresh не удался и нужно снова показать окно входа
     */
    public HttpStorageApi(String serverUrl, Session session, Runnable onSessionExpired) {
        this.baseUrl = serverUrl.endsWith("/") ? serverUrl.substring(0, serverUrl.length() - 1) : serverUrl;
        this.session = session;
        this.onSessionExpired = onSessionExpired;
    }

    // ---------- Аутентификация ----------

    @Override
    public TokenPair register(RegisterRequest request) throws ApiException, NetworkException {
        return postJson("/auth/register", request, TokenPair.class, false);
    }

    @Override
    public TokenPair login(LoginRequest request) throws ApiException, NetworkException {
        return postJson("/auth/login", request, TokenPair.class, false);
    }

    @Override
    public TokenPair refresh(RefreshRequest request) throws ApiException, NetworkException {
        return postJson("/auth/refresh", request, TokenPair.class, false);
    }

    @Override
    public void logout(RefreshRequest request) throws ApiException, NetworkException {
        postJson("/auth/logout", request, Void.class, false);
    }

    @Override
    public UserDto getMe() throws ApiException, NetworkException {
        return send(request("/me").GET(), UserDto.class, true);
    }

    @Override
    public NodeDto getRoot() throws ApiException, NetworkException {
        return send(request("/nodes/root").GET(), NodeDto.class, true);
    }

    @Override
    public NodeWithPathDto getNode(UUID id) throws ApiException, NetworkException {
        return send(request("/nodes/" + id).GET(), NodeWithPathDto.class, true);
    }

    @Override
    public PageDto<NodeDto> getChildren(UUID id, int page, int size) throws ApiException, NetworkException {
        String path = "/nodes/" + id + "/children?page=" + page + "&size=" + size;
        HttpRequest.Builder builder = request(path).GET();

        try {
            String usedAccessToken = attachAccessToken(builder);
            HttpResponse<String> response = httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofString());

            if (response.statusCode() == 401 && toApiException(response).getErrorCode() == ErrorCode.AUTH_TOKEN_EXPIRED) {
                if (!refreshAfterExpired(usedAccessToken)) {
                    throw new ApiException(ErrorCode.AUTH_TOKEN_EXPIRED, "Сессия истекла");
                }
                attachAccessToken(builder);
                response = httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofString());
            }

            int status = response.statusCode();
            if (status >= 200 && status < 300) {
                return json.readValue(response.body(), new tools.jackson.core.type.TypeReference<PageDto<NodeDto>>() {
                });
            }
            throw toApiException(response);
        } catch (tools.jackson.core.JacksonException e) {
            throw new ApiException(ErrorCode.INTERNAL_ERROR, "Некорректный ответ сервера");
        } catch (IOException e) {
            throw new NetworkException("Сервер недоступен", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new NetworkException("Запрос прерван", e);
        }
    }

    @Override
    public NodeDto createFolder(CreateFolderRequest request) throws ApiException, NetworkException {
        return postJson("/nodes", request, NodeDto.class, true);
    }

    @Override
    public NodeDto updateNode(UUID id, UpdateNodeRequest request) throws ApiException, NetworkException {
        HttpRequest.Builder builder = request("/nodes/" + id)
                .header("Content-Type", "application/json")
                .method("PATCH", HttpRequest.BodyPublishers.ofString(json.writeValueAsString(request)));

        return send(builder, NodeDto.class, true);
    }

    @Override
    public void deleteNode(UUID id) throws ApiException, NetworkException {
        HttpRequest.Builder builder = request("/nodes/" + id).DELETE();
        send(builder, Void.class, true);
    }

    @Override
    public NodeDto uploadFile(UUID folderId, String name, Path file, LongConsumer progressListener) {
        throw new UnsupportedOperationException("T-15");
    }

    @Override
    public InputStream downloadFile(UUID id) { throw new UnsupportedOperationException("T-15"); }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create(baseUrl + ApiPaths.V1 + path))
                .timeout(REQUEST_TIMEOUT)
                .header("Accept", "application/json");
    }

    private <T> T postJson(String path, Object body, Class<T> responseType, boolean authRequired)
            throws ApiException, NetworkException {
        HttpRequest.Builder builder = request(path)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)));
        return send(builder, responseType, authRequired);
    }

    private <T> T send(HttpRequest.Builder builder, Class<T> responseType, boolean authRequired)
            throws ApiException, NetworkException {
        try {
            String usedAccessToken = authRequired ? attachAccessToken(builder) : null;
            HttpResponse<String> response = httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofString());

            if (authRequired && response.statusCode() == 401
                    && toApiException(response).getErrorCode() == ErrorCode.AUTH_TOKEN_EXPIRED) {
                if (!refreshAfterExpired(usedAccessToken)) {
                    throw new ApiException(ErrorCode.AUTH_TOKEN_EXPIRED, "Сессия истекла");
                }
                attachAccessToken(builder);
                response = httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofString());
            }

            return handleResponse(response, responseType);
        } catch (IOException e) {
            throw new NetworkException("Сервер недоступен", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new NetworkException("Запрос прерван", e);
        }
    }

    private String attachAccessToken(HttpRequest.Builder builder) throws ApiException {
        TokenPair tokens = session.getTokens();
        if (tokens == null) {
            throw new ApiException(ErrorCode.AUTH_TOKEN_INVALID, "Требуется вход");
        }
        builder.setHeader("Authorization", "Bearer " + tokens.accessToken());
        return tokens.accessToken();
    }

    private synchronized boolean refreshAfterExpired(String expiredAccessToken) throws NetworkException {
        TokenPair current = session.getTokens();
        if (current == null) {
            return false;
        }
        if (!current.accessToken().equals(expiredAccessToken)) {
            return true;
        }

        try {
            session.setTokens(refresh(new RefreshRequest(current.refreshToken())));
            return true;
        } catch (ApiException e) {
            session.clear();
            onSessionExpired.run();
            return false;
        }
    }

    private <T> T handleResponse(HttpResponse<String> response, Class<T> responseType) throws ApiException {
        int status = response.statusCode();

        if (status >= 200 && status < 300) {
            String body = response.body();
            if (responseType == Void.class || body == null || body.isBlank()) {
                return null;
            }
            try {
                return json.readValue(body, responseType);
            } catch (JacksonException e) {
                throw new ApiException(ErrorCode.INTERNAL_ERROR, "Некорректный ответ сервера");
            }
        }

        throw toApiException(response);
    }

    record ProblemBody(String code, String detail) { }

    private ApiException toApiException(HttpResponse<String> response) {
        int status = response.statusCode();
        ErrorCode code = switch (status) {
            case 400 -> ErrorCode.VALIDATION_FAILED;
            case 401 -> ErrorCode.AUTH_TOKEN_INVALID;
            default -> ErrorCode.INTERNAL_ERROR;
        };
        String detail = "Ошибка сервера (" + status + ")";

        try {
            ProblemBody body = json.readValue(response.body(), ProblemBody.class);
            if (body.code() != null) {
                code = ErrorCode.valueOf(body.code());
            }
            if (body.detail() != null) {
                detail = body.detail();
            }
        } catch (RuntimeException ignored) {
        }
        return new ApiException(code, detail);
    }
}