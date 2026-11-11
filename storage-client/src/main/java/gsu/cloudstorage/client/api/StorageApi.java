package gsu.cloudstorage.client.api;

import gsu.cloudstorage.api.dto.*;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.UUID;
import java.util.function.LongConsumer;

public interface StorageApi {
    TokenPair register(RegisterRequest request) throws ApiException, NetworkException;
    TokenPair login(LoginRequest request) throws ApiException, NetworkException;
    TokenPair refresh(RefreshRequest request) throws ApiException, NetworkException;
    void logout(RefreshRequest request) throws ApiException, NetworkException;

    UserDto getMe() throws ApiException, NetworkException;

    NodeDto getRoot() throws ApiException, NetworkException;
    NodeWithPathDto getNode(UUID id) throws ApiException, NetworkException;
    PageDto<NodeDto> getChildren(UUID id, int page, int size) throws ApiException, NetworkException;
    NodeDto createFolder(CreateFolderRequest request) throws ApiException, NetworkException;
    NodeDto updateNode(UUID id, UpdateNodeRequest request) throws ApiException, NetworkException;
    void deleteNode(UUID id) throws ApiException, NetworkException;

    NodeDto uploadFile(UUID folderId, String name, Path file, LongConsumer progressListener) throws ApiException, NetworkException;
    InputStream downloadFile(UUID id) throws ApiException, NetworkException;
}