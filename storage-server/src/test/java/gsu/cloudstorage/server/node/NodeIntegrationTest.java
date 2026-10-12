package gsu.cloudstorage.server.node;

import gsu.cloudstorage.api.ApiPaths;
import gsu.cloudstorage.api.dto.*;
import gsu.cloudstorage.server.BaseIntegrationTest;
import gsu.cloudstorage.server.auth.RefreshTokenRepository;
import gsu.cloudstorage.server.user.User;
import gsu.cloudstorage.server.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.ObjectMapper;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;


@AutoConfigureMockMvc
public class NodeIntegrationTest extends BaseIntegrationTest {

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

    private String userToken;
    private UUID userRootId;

    @BeforeEach
    void setUp() throws Exception {
        nodeRepository.deleteAll();
        refreshTokenRepository.deleteAll();
        userRepository.deleteAll();

        userToken = registerAndGetToken("alice@test.com", "Alice");
        userRootId = getRootNode(userToken).id();
    }

    @Test
    void shouldCreateSubfoldersAndBuildBreadcrumbs() throws Exception {
        NodeDto folderA = createFolder(userToken, userRootId, "FolderA");
        NodeDto folderB = createFolder(userToken, folderA.id(), "FolderB");

        String body = mockMvc.perform(get(ApiPaths.V1 + "/nodes/" + folderB.id())
                    .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.node.name").value("FolderB"))
                .andExpect(jsonPath("$.path.length()").value(2))
                .andExpect(jsonPath("$.path[0].name").value("root"))
                .andExpect(jsonPath("$.path[1].name").value("FolderA"))
                .andReturn().getResponse().getContentAsString();

        NodeWithPathDto result = objectMapper.readValue(body, NodeWithPathDto.class);
        assertEquals(userRootId, result.path().getFirst().id());
        assertEquals(folderA.id(), result.path().get(1).id());
    }

    @Test
    void shouldRejectDuplicateNameInSameFolder() throws Exception {
        createFolder(userToken, userRootId, "Documents");

        postJson("/nodes/folders", new CreateFolderRequest(userRootId, "Documents"), userToken)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(ErrorCode.NODE_NAME_CONFLICT.name()));
    }

    @Test
    void shouldRejectInvalidNameWith422() throws Exception {
        postJson("/nodes/folders", new CreateFolderRequest(userRootId, "invalid/name"), userToken)
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value(ErrorCode.NODE_NAME_INVALID.name()));

        postJson("/nodes/folders", new CreateFolderRequest(userRootId, ".."), userToken)
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value(ErrorCode.NODE_NAME_INVALID.name()));

        postJson("/nodes/folders", new CreateFolderRequest(userRootId, "  "), userToken)
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value(ErrorCode.NODE_NAME_INVALID.name()));
    }

    @Test
    void shouldRejectMovingFolderIntoItsDescendantOrSelf() throws Exception {
        NodeDto folderA = createFolder(userToken, userRootId, "FolderA");
        NodeDto folderB = createFolder(userToken, folderA.id(), "FolderB");

        patchJson("/nodes/" + folderA.id(), new UpdateNodeRequest(null, folderA.id()), userToken)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(ErrorCode.NODE_CYCLE.name()));

        patchJson("/nodes/" + folderA.id(), new UpdateNodeRequest(null, folderB.id()), userToken)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(ErrorCode.NODE_CYCLE.name()));
    }

    @Test
    void shouldRejectMovingIntoAFile() throws Exception {
        NodeDto folder = createFolder(userToken, userRootId, "Folder");

        User owner = userRepository.findAll().getFirst();
        Node fileNode = new Node(owner, nodeRepository.findById(userRootId).orElseThrow(), "notes.txt", NodeType.FILE);
        fileNode = nodeRepository.save(fileNode);

        patchJson("/nodes/" + folder.id(), new UpdateNodeRequest(null, fileNode.getId()), userToken)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(ErrorCode.NODE_NOT_A_FOLDER.name()));
    }

    @Test
    void shouldReturn404WhenAccessingAnotherUsersNode() throws Exception {
        NodeDto aliceFolder = createFolder(userToken, userRootId, "AliceSecret");

        String bobToken = registerAndGetToken("bob@test.com", "Bob");

        mockMvc.perform(get(ApiPaths.V1 + "/nodes/" + aliceFolder.id())
                    .header("Authorization", "Bearer " + bobToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(ErrorCode.NODE_NOT_FOUND.name()));
    }

    @Test
    void shouldDeleteEmptyFolderSuccessfully() throws Exception {
        NodeDto folder = createFolder(userToken, userRootId, "ToTrash");

        mockMvc.perform(delete(ApiPaths.V1 + "/nodes/" + folder.id())
                    .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isNoContent());

        mockMvc.perform(get(ApiPaths.V1 + "/nodes/" + folder.id())
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isNotFound());
    }

    private String registerAndGetToken(String email, String displayName) throws Exception {
        String body = mockMvc.perform(post(ApiPaths.V1 + "/auth/register")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(new RegisterRequest(email, "password123", displayName))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        TokenPair tokens = objectMapper.readValue(body, TokenPair.class);
        return tokens.accessToken();
    }

    private NodeDto getRootNode(String token) throws Exception {
        String body = mockMvc.perform(get(ApiPaths.V1 + "/nodes/root")
                    .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readValue(body, NodeDto.class);
    }

    private NodeDto createFolder(String token, UUID parentId, String name) throws Exception {
        String body = postJson("/nodes/folders", new CreateFolderRequest(parentId, name), token)
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readValue(body, NodeDto.class);
    }

    private ResultActions postJson(String path, Object request, String token) throws Exception {
        return mockMvc.perform(post(ApiPaths.V1 + path)
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)));
    }

    private ResultActions patchJson(String path, Object request, String token) throws Exception {
        return mockMvc.perform(patch(ApiPaths.V1 + path)
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)));
    }
}
