package gsu.cloudstorage.server.node;

import gsu.cloudstorage.api.ApiPaths;
import gsu.cloudstorage.api.dto.*;
import gsu.cloudstorage.server.BaseIntegrationTest;
import gsu.cloudstorage.server.auth.RefreshTokenRepository;
import gsu.cloudstorage.server.storage.FileStorageService;
import gsu.cloudstorage.server.user.User;
import gsu.cloudstorage.server.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpRequest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@AutoConfigureMockMvc
public class FileIntegrationTest extends BaseIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private NodeRepository nodeRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RefreshTokenRepository refreshTokenRepository;

    @Autowired
    private FileStorageService fileStorageService;

    @Autowired
    private TransactionTemplate transactionTemplate;

    private String userToken;
    private UUID userRootId;
    private UUID userId;

    @BeforeEach
    void setUp() throws Exception {
        nodeRepository.deleteAll();
        refreshTokenRepository.deleteAll();
        userRepository.deleteAll();

        userToken = registerUserAndGetToken("alice@test.com", "Alice");
        NodeDto root = getRootFolder(userToken);
        userRootId = root.id();

        User user = userRepository.findByEmail("alice@test.com").orElseThrow();
        userId = user.getId();
    }

    @Test
    @DisplayName("Загрузка и скачивание файла: байты совпадают, файл создается на диске")
    void shouldUploadAndDownloadFileWithMatchingBytes() throws Exception {
        byte[] payload = "Hello, high-performance streaming storage!".getBytes(StandardCharsets.UTF_8);

        String responseBody = mockMvc.perform(put(ApiPaths.V1 + "/nodes/" + userRootId + "/files")
                        .param("name", "test-document.txt")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userToken)
                        .contentType(MediaType.TEXT_PLAIN_VALUE)
                        .content(payload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("test-document.txt"))
                .andExpect(jsonPath("$.type").value(NodeType.FILE.name()))
                .andExpect(jsonPath("$.sizeBytes").value(payload.length))
                .andReturn().getResponse().getContentAsString();

        NodeDto fileNode = objectMapper.readValue(responseBody, NodeDto.class);

        assertTrue(fileStorageService.exists(fileNode.id()), "Файл должен присутствовать на диске");

        MvcResult mvcResult = mockMvc.perform(get(ApiPaths.V1 + "/nodes/" + fileNode.id() + "/content")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userToken))
                .andExpect(request().asyncStarted())
                .andReturn();

        byte[] downloadedBytes = mockMvc.perform(asyncDispatch(mvcResult))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_LENGTH, String.valueOf(payload.length)))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, org.hamcrest.Matchers.containsString("test-document.txt")))
                .andReturn().getResponse().getContentAsByteArray();

        assertArrayEquals(payload, downloadedBytes, "Скачанные байты должны полностью совпадать с загруженными");
    }

    @Test
    @DisplayName("Учет квоты: used_bytes увеличивается при загрузке и сбрасывается при удалении")
    void shouldTrackUsedBytesCorrectlyOnUploadAndDelete() throws Exception {
        byte[] fileBytes = new byte[64 * 1024]; // 64 КБ

        long usedBefore = userRepository.findById(userId).orElseThrow().getUsedBytes();
        assertEquals(0, usedBefore, "Изначально занятое место должно быть 0");

        String responseBody = mockMvc.perform(put(ApiPaths.V1 + "/nodes/" + userRootId + "/files")
                        .param("name", "binary-data.bin")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userToken)
                        .contentType(MediaType.APPLICATION_OCTET_STREAM_VALUE)
                        .content(fileBytes))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        NodeDto fileNode = objectMapper.readValue(responseBody, NodeDto.class);

        long usedAfterUpload = userRepository.findById(userId).orElseThrow().getUsedBytes();
        assertEquals(fileBytes.length, usedAfterUpload, "used_bytes должен увеличиться на размер файла");

        mockMvc.perform(delete(ApiPaths.V1 + "/nodes/" + fileNode.id())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userToken))
                .andExpect(status().isNoContent());

        long usedAfterDelete = userRepository.findById(userId).orElseThrow().getUsedBytes();
        assertEquals(0, usedAfterDelete, "used_bytes должен уменьшиться после удаления файла");
        assertFalse(fileStorageService.exists(fileNode.id()), "Файл должен быть удален с диска");
    }

    @Test
    @DisplayName("Отказ с кодом 413, если размер файла превышает дисковую квоту")
    void shouldRejectUploadWhenQuotaExceeded() throws Exception {
        User user = userRepository.findById(userId).orElseThrow();
        user.setQuotaBytes(100L);
        userRepository.save(user);

        byte[] payloadExceedingQuota = new byte[101]; // 101 байт > 100 байт лимита

        mockMvc.perform(put(ApiPaths.V1 + "/nodes/" + userRootId + "/files")
                        .param("name", "large.dat")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userToken)
                        .contentType(MediaType.APPLICATION_OCTET_STREAM_VALUE)
                        .content(payloadExceedingQuota))
                .andExpect(status().isPayloadTooLarge())
                .andExpect(jsonPath("$.code").value(ErrorCode.QUOTA_EXCEEDED.name()));
    }

    @Test
    @DisplayName("Отказ с кодом 411, если отсутствует или пуст заголовок Content-Length")
    void shouldRejectUploadWithoutContentLength() throws Exception {
        mockMvc.perform(put(ApiPaths.V1 + "/nodes/" + userRootId + "/files")
                        .param("name", "empty-length.dat")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userToken)
                        .contentType(MediaType.APPLICATION_OCTET_STREAM_VALUE)
                        .header(HttpHeaders.CONTENT_LENGTH, "0"))
                .andExpect(status().isLengthRequired())
                .andExpect(jsonPath("$.code").value(ErrorCode.CONTENT_LENGTH_REQUIRED.name()));
    }

    @Test
    @DisplayName("Удаление папки удаляет все вложенные файлы поддерева с жесткого диска")
    void shouldDeleteSubtreeFilesFromDiskWhenFolderIsDeleted() throws Exception {
        String folderResp = mockMvc.perform(post(ApiPaths.V1 + "/nodes")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CreateFolderRequest(userRootId, "ParentDir"))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        NodeDto parentFolder = objectMapper.readValue(folderResp, NodeDto.class);

        String subFolderResp = mockMvc.perform(post(ApiPaths.V1 + "/nodes")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CreateFolderRequest(parentFolder.id(), "SubDir"))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        NodeDto subFolder = objectMapper.readValue(subFolderResp, NodeDto.class);

        NodeDto fileInParent = uploadFileToFolder(parentFolder.id(), "parent-file.txt", "Parent file data".getBytes(StandardCharsets.UTF_8));
        NodeDto fileInSub = uploadFileToFolder(subFolder.id(), "sub-file.txt", "Sub file data".getBytes(StandardCharsets.UTF_8));

        assertTrue(fileStorageService.exists(fileInParent.id()));
        assertTrue(fileStorageService.exists(fileInSub.id()));

        mockMvc.perform(delete(ApiPaths.V1 + "/nodes/" + parentFolder.id())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userToken))
                .andExpect(status().isNoContent());

        assertFalse(fileStorageService.exists(fileInParent.id()), "Файл из родительской папки должен быть удален с диска");
        assertFalse(fileStorageService.exists(fileInSub.id()), "Файл из подпапки должен быть удален с диска");

        long usedAfterDelete = userRepository.findById(userId).orElseThrow().getUsedBytes();
        assertEquals(0, usedAfterDelete, "Квота должна быть полностью возвращена");
    }

    @Test
    @DisplayName("Квота: условное увеличение used_bytes не позволяет выйти за лимит")
    void quotaGuardDoesNotAllowExceedingLimit() {
        User user = userRepository.findById(userId).orElseThrow();
        user.setQuotaBytes(100L);
        userRepository.save(user);

        Integer first = transactionTemplate.execute(status -> userRepository.addUsedBytesWithinQuota(userId, 60));
        Integer second = transactionTemplate.execute(status -> userRepository.addUsedBytesWithinQuota(userId, 60));

        assertEquals(1, first, "Первые 60 байт помещаются в квоту 100");
        assertEquals(0, second, "Вторые 60 байт не помещаются в квоту");
        assertEquals(60, userRepository.findById(userId).orElseThrow().getUsedBytes());
    }

    @Test
    @DisplayName("Пустой файл (0 байт) загружается и появляется на диске")
    void shouldUploadEmptyFile() throws Exception {
        String body = mockMvc.perform(put(ApiPaths.V1 + "/nodes/" + userRootId + "/files")
                    .param("name", "empty.txt")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + userToken)
                    .content(MediaType.APPLICATION_OCTET_STREAM_VALUE)
                    .content(new byte[0]))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.sizeBytes").value(0))
                .andReturn().getResponse().getContentAsString();

        NodeDto node = objectMapper.readValue(body, NodeDto.class);
        assertTrue(fileStorageService.exists(node.id()), "Пустой файл должен быть создан на диске");
    }

    @Test
    @DisplayName("MIME-тип определяется по расширению, если клиент прислал octet-stream")
    void mimeTypeIsGuessedFromFileName() throws Exception {
        mockMvc.perform(put(ApiPaths.V1 + "/nodes/" + userRootId + "/files")
                        .param("name", "photo.png")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userToken)
                        .contentType(MediaType.APPLICATION_OCTET_STREAM_VALUE)
                        .content(new byte[]{1, 2, 3}))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.mimeType").value("image/png"));
    }

    @Test
    @DisplayName("Пагинация: некорректные page и size не приводят к 500 ошибке")
    void childrenWithBadPagingParamsAreClamped() throws Exception {
        mockMvc.perform(get(ApiPaths.V1 + "/nodes/" + userRootId + "/children")
                        .param("page", "-1")
                        .param("size", "0")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(1));
    }


    private NodeDto uploadFileToFolder(UUID folderId, String name, byte[] data) throws Exception {
        String resp = mockMvc.perform(put(ApiPaths.V1 + "/nodes/" + folderId + "/files")
                        .param("name", name)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userToken)
                        .contentType(MediaType.APPLICATION_OCTET_STREAM_VALUE)
                        .content(data))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readValue(resp, NodeDto.class);
    }

    private String registerUserAndGetToken(String email, String displayName) throws Exception {
        String body = mockMvc.perform(post(ApiPaths.V1 + "/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RegisterRequest(email, "Password123!", displayName))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        TokenPair tokens = objectMapper.readValue(body, TokenPair.class);
        return tokens.accessToken();
    }

    private NodeDto getRootFolder(String token) throws Exception {
        String body = mockMvc.perform(get(ApiPaths.V1 + "/nodes/root")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readValue(body, NodeDto.class);
    }
}