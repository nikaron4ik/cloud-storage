package gsu.cloudstorage.client.api;

import gsu.cloudstorage.api.dto.*;
import gsu.cloudstorage.client.session.ClientConfig;

import java.io.InputStream;
import java.net.http.HttpClient;
import java.nio.file.Path;
import java.time.Duration;
import java.util.UUID;
import java.util.function.LongConsumer;

public class HttpStorageApi implements StorageApi {
    private final HttpClient httpClient;
    private final String baseUrl;

    public HttpStorageApi() {
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
        this.baseUrl = ClientConfig.getServerUrl();
    }

    @Override
    public TokenPair register(RegisterRequest request) throws ApiException, NetworkException {
        throw new UnsupportedOperationException("Будет реализовано при подключении реального сервера");
    }

    @Override
    public TokenPair login(LoginRequest request) throws ApiException, NetworkException {
        throw new UnsupportedOperationException("Будет реализовано при подключении реального сервера");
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
    public UserDto getMe() throws ApiException, NetworkException {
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
