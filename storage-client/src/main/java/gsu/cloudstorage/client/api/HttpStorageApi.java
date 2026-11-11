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
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.Flow;
import java.util.function.LongConsumer;
import java.util.function.Supplier;

public class HttpStorageApi implements StorageApi {

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(30);

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(CONNECT_TIMEOUT)
            .version(HttpClient.Version.HTTP_1_1)
            .build();

    private final JsonMapper json = JsonMapper.builder()
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();

    private final Supplier<String> serverUrl;
    private final Session session;
    private final Runnable onSessionExpired;

    /**
     * @param serverUrl        откуда брать адрес сервера; читается при каждом запросе,
     *                         поэтому смена адреса в настройках применяется сразу
     * @param session          откуда брать и куда класть токены
     * @param onSessionExpired вызывается, если refresh не удался и нужно снова показать окно входа
     */
    public HttpStorageApi(Supplier<String> serverUrl, Session session, Runnable onSessionExpired) {
        this.serverUrl = serverUrl;
        this.session = session;
        this.onSessionExpired = onSessionExpired;
    }

    private String baseUrl() {
        String url = serverUrl.get();
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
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

    // ---------- Узлы и файлы ----------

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

            if (response.statusCode() == 401 && toApiException(response.statusCode(), response.body()).getErrorCode() == ErrorCode.AUTH_TOKEN_EXPIRED) {
                if (!refreshAfterExpired(usedAccessToken)) {
                    throw new ApiException(ErrorCode.AUTH_TOKEN_EXPIRED, "Сессия истекла");
                }
                attachAccessToken(builder);
                response = httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofString());
            }

            int status = response.statusCode();
            if (status >= 200 && status < 300) {
                return json.readValue(response.body(), new tools.jackson.core.type.TypeReference<PageDto<NodeDto>>() {});
            }
            throw toApiException(response.statusCode(), response.body());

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
    public NodeDto uploadFile(UUID folderId, String name, Path file, LongConsumer progressListener) throws ApiException, NetworkException {
        String encodedName = URLEncoder.encode(name, StandardCharsets.UTF_8).replace("+", "%20");

        HttpRequest.BodyPublisher filePublisher;
        try {
            filePublisher = HttpRequest.BodyPublishers.ofFile(file);
        } catch (Exception e) {
            throw new NetworkException("Не удалось открыть файл для чтения", e);
        }

        HttpRequest.BodyPublisher trackingPublisher = new ProgressBodyPublisher(filePublisher, progressListener);

        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(baseUrl() + ApiPaths.V1 + "/nodes/" + folderId + "/files?name=" + encodedName))
                .header("Accept", "application/json")
                .header("Content-Type", "application/octet-stream")
                .PUT(trackingPublisher);

        return send(builder, NodeDto.class, true);
    }

    @Override
    public InputStream downloadFile(UUID id) throws ApiException, NetworkException {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(baseUrl() + ApiPaths.V1 + "/nodes/" + id + "/content"))
                .header("Accept", "*/*")
                .GET();

        try {
            String usedAccessToken = attachAccessToken(builder);
            HttpResponse<InputStream> response = httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofInputStream());

            if (response.statusCode() == 401) {
                byte[] errorBytes = response.body().readAllBytes();
                String errorBody = new String(errorBytes, StandardCharsets.UTF_8);

                if (toApiException(response.statusCode(), errorBody).getErrorCode() == ErrorCode.AUTH_TOKEN_EXPIRED) {
                    if (!refreshAfterExpired(usedAccessToken)) {
                        throw new ApiException(ErrorCode.AUTH_TOKEN_EXPIRED, "Сессия истекла");
                    }
                    attachAccessToken(builder);
                    response = httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofInputStream());
                } else {
                    throw toApiException(response.statusCode(), errorBody);
                }
            }

            int status = response.statusCode();
            if (status >= 200 && status < 300) {
                return response.body();
            }

            byte[] errorBytes = response.body().readAllBytes();
            String errorBody = new String(errorBytes, StandardCharsets.UTF_8);
            throw toApiException(status, errorBody);

        } catch (IOException e) {
            throw new NetworkException("Сервер недоступен", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new NetworkException("Запрос прерван", e);
        }
    }

    // ---------- Общая механика ----------

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create(baseUrl() + ApiPaths.V1 + path))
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
                    && toApiException(response.statusCode(), response.body()).getErrorCode() == ErrorCode.AUTH_TOKEN_EXPIRED) {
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

        throw toApiException(status, response.body());
    }

    record ProblemBody(String code, String detail) { }

    private ApiException toApiException(int status, String body) {
        ErrorCode code = switch (status) {
            case 400 -> ErrorCode.VALIDATION_FAILED;
            case 401 -> ErrorCode.AUTH_TOKEN_INVALID;
            default -> ErrorCode.INTERNAL_ERROR;
        };
        String detail = "Ошибка сервера (" + status + ")";

        try {
            if (body != null && !body.isBlank()) {
                ProblemBody pb = json.readValue(body, ProblemBody.class);
                if (pb.code() != null) {
                    code = ErrorCode.valueOf(pb.code());
                }
                if (pb.detail() != null) {
                    detail = pb.detail();
                }
            }
        } catch (RuntimeException ignored) {
            // Тело не JSON или код, которого клиент не знает, — остаются значения по статусу
        }
        return new ApiException(code, detail);
    }

    // ---------- Вспомогательный класс для отслеживания прогресса загрузки ----------

    private static class ProgressBodyPublisher implements HttpRequest.BodyPublisher {
        private final HttpRequest.BodyPublisher delegate;
        private final LongConsumer progressListener;

        public ProgressBodyPublisher(HttpRequest.BodyPublisher delegate, LongConsumer progressListener) {
            this.delegate = delegate;
            this.progressListener = progressListener;
        }

        @Override
        public long contentLength() {
            return delegate.contentLength();
        }

        @Override
        public void subscribe(Flow.Subscriber<? super ByteBuffer> subscriber) {
            delegate.subscribe(new Flow.Subscriber<ByteBuffer>() {
                private long sent = 0;

                @Override
                public void onSubscribe(Flow.Subscription subscription) {
                    subscriber.onSubscribe(subscription);
                }

                @Override
                public void onNext(ByteBuffer item) {
                    sent += item.remaining();
                    if (progressListener != null) {
                        progressListener.accept(sent);
                    }
                    subscriber.onNext(item);
                }

                @Override
                public void onError(Throwable throwable) {
                    subscriber.onError(throwable);
                }

                @Override
                public void onComplete() {
                    subscriber.onComplete();
                }
            });
        }
    }
}