package gsu.cloudstorage.server;

import gsu.cloudstorage.api.ApiPaths;
import gsu.cloudstorage.api.dto.*;
import gsu.cloudstorage.server.auth.RefreshTokenRepository;
import gsu.cloudstorage.server.node.NodeRepository;
import gsu.cloudstorage.server.storage.FileStorageService;
import gsu.cloudstorage.server.user.User;
import gsu.cloudstorage.server.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@AutoConfigureMockMvc
public class EndToEndIntegrationTest extends BaseIntegrationTest {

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

    @BeforeEach
    void setUp() {
        nodeRepository.deleteAll();
        refreshTokenRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    @DisplayName("Полный сквозной сценарий работы с хранилищем")
    void fullEndToEndScenario() throws Exception {
        String email = "e2e-user@test.com";
        String password = "StrongPassword123";

        // Регистрация
        mockMvc.perform(post(ApiPaths.V1 + "/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(
                        new RegisterRequest(email, password, "E2E User"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.refreshToken").isNotEmpty());

        // Вход и получение токена
        String loginResponse = mockMvc.perform(post(ApiPaths.V1 + "/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new LoginRequest(email, password))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        TokenPair tokens = objectMapper.readValue(loginResponse, TokenPair.class);
        String token = tokens.accessToken();

        // Проверка /me
        mockMvc.perform(get(ApiPaths.V1 + "/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.displayName").value("E2E User"));

        // Получение корневой папки (ленивое создание root)
        String rootResponse = mockMvc.perform(get(ApiPaths.V1 + "/nodes/root")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("root"))
                .andExpect(jsonPath("$.type").value(NodeType.FOLDER.name()))
                .andReturn().getResponse().getContentAsString();

        NodeDto rootFolder = objectMapper.readValue(rootResponse, NodeDto.class);

        // Создание вложенной папки (+ проверка нормализации " Docs " в "Docs")
        String createFolderResponse = mockMvc.perform(post(ApiPaths.V1 + "/nodes")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreateFolderRequest(rootFolder.id(), " Docs "))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Docs"))
                .andExpect(jsonPath("$.parentId").value(rootFolder.id().toString()))
                .andReturn().getResponse().getContentAsString();

        NodeDto docsFolder = objectMapper.readValue(createFolderResponse, NodeDto.class);

        // Загрузка файла
        byte[] fileContent = "Курсовой проект: проверка сквозного сценария".getBytes(StandardCharsets.UTF_8);

        String uploadResponse = mockMvc.perform(put(ApiPaths.V1 + "/nodes/" + docsFolder.id() + "/files")
                        .param("name", "file.txt")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.TEXT_PLAIN_VALUE)
                        .content(fileContent))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("file.txt"))
                .andExpect(jsonPath("$.sizeBytes").value(fileContent.length))
                .andReturn().getResponse().getContentAsString();

        NodeDto uploadedFile = objectMapper.readValue(uploadResponse, NodeDto.class);
        assertTrue(fileStorageService.exists(uploadedFile.id()), "Физический файл должен быть создан на диске");

        // Проверка увеличения квоты пользователя после загрузки
        User userAfterUpload = userRepository.findByEmail(email).orElseThrow();
        assertEquals(fileContent.length, userAfterUpload.getUsedBytes(), "used_bytes должен равняться размеру файла");

        // Просмотр содержимого папки "Docs"
        mockMvc.perform(get(ApiPaths.V1 + "/nodes/" + docsFolder.id() + "/children")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].id").value(uploadedFile.id().toString()));

        // Проверка метаданных файла и пути root -> Docs
        mockMvc.perform(get(ApiPaths.V1 + "/nodes/" + uploadedFile.id())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.node.name").value("file.txt"))
                .andExpect(jsonPath("$.path.length()").value(2))
                .andExpect(jsonPath("$.path[0].name").value("root"))
                .andExpect(jsonPath("$.path[1].name").value("Docs"));

        // Переименование файла file.txt -> test.txt
        mockMvc.perform(patch(ApiPaths.V1 + "/nodes/" + uploadedFile.id())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new UpdateNodeRequest("test.txt", null))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("test.txt"));

        // Потоковое скачивание переименованного файла и сверка байт
        MvcResult downloadAsync = mockMvc.perform(get(ApiPaths.V1 + "/nodes/" + uploadedFile.id() + "/content")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(request().asyncStarted())
                .andReturn();

        byte[] downloadedBytes = mockMvc.perform(asyncDispatch(downloadAsync))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_LENGTH, String.valueOf(fileContent.length)))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION,
                        org.hamcrest.Matchers.containsString("test.txt")))
                .andReturn().getResponse().getContentAsByteArray();

        assertArrayEquals(fileContent, downloadedBytes, "Скачанные байты должны совпадать с исходными");

        // Рекурсивное удаление папки Docs вместе с вложенным файлом
        mockMvc.perform(delete(ApiPaths.V1 + "/nodes/" + docsFolder.id())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isNoContent());

        // Проверка, что файл стёрт с диска, папка не находится, а кворта вернулась к 0
        assertFalse(fileStorageService.exists(uploadedFile.id()), "Файл должен быть удалён с диска");

        mockMvc.perform(get(ApiPaths.V1 + "/nodes/" + docsFolder.id())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isNotFound());

        User userAfterDelete = userRepository.findByEmail(email).orElseThrow();
        assertEquals(0L, userAfterDelete.getUsedBytes(), "После удаления папки квота должна сброситься в 0");
    }
}
