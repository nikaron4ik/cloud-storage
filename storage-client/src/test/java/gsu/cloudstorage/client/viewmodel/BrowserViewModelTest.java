package gsu.cloudstorage.client.viewmodel;

import gsu.cloudstorage.api.dto.ErrorCode;
import gsu.cloudstorage.api.dto.NodeDto;
import gsu.cloudstorage.client.api.FakeStorageApi;
import gsu.cloudstorage.client.util.ErrorMessages;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class BrowserViewModelTest {

    private BrowserViewModel viewModel;

    @BeforeEach
    void setUp() {
        viewModel = new BrowserViewModel(new FakeStorageApi(), Runnable::run, Runnable::run);
        viewModel.loadRoot();
    }

    @Test
    void createFolderInRootStaysInRootAndShowsFolder() {
        UUID rootId = currentId();

        viewModel.createFolder("Новая");

        assertThat(viewModel.errorMessageProperty().get()).isEmpty();
        assertThat(currentId()).isEqualTo(rootId);
        assertThat(viewModel.getChildren()).extracting(NodeDto::name).contains("Новая");
    }

    @Test
    void folderCreatedInSubfolderStaysThere() {
        NodeDto docs = child("Документы");
        viewModel.openFolder(docs.id());

        viewModel.createFolder("Внутри");

        assertThat(currentId()).isEqualTo(docs.id());
        assertThat(viewModel.getChildren()).extracting(NodeDto::name).contains("Внутри");

        viewModel.goUp();
        assertThat(viewModel.getChildren()).extracting(NodeDto::name).doesNotContain("Внутри");
    }

    @Test
    void duplicateNameShowsConflictError() {
        viewModel.createFolder("Документы");

        assertThat(viewModel.errorMessageProperty().get())
                .isEqualTo(ErrorMessages.toUserMessage(ErrorCode.NODE_NAME_CONFLICT));
    }

    @Test
    void invalidNameIsRejectedBeforeRequest() {
        viewModel.createFolder("a/b");

        assertThat(viewModel.errorMessageProperty().get()).contains("/");
        assertThat(viewModel.getChildren()).extracting(NodeDto::name).doesNotContain("a/b");
    }

    @Test
    void cannotMoveFolderIntoItself() {
        NodeDto docs = child("Документы");
        viewModel.openFolder(docs.id());
        viewModel.createFolder("Вложенная");
        NodeDto nested = child("Вложенная");
        viewModel.goUp();

        viewModel.moveNode(docs.id(), nested.id());

        assertThat(viewModel.errorMessageProperty().get())
                .isEqualTo(ErrorMessages.toUserMessage(ErrorCode.NODE_CYCLE));
    }

    @Test
    void deleteFolderRemovesItFromList() {
        NodeDto src = child("Исходники");

        viewModel.deleteNode(src.id());

        assertThat(viewModel.getChildren()).extracting(NodeDto::name).doesNotContain("Исходники");
    }

    private UUID currentId() {
        return viewModel.currentFolderProperty().get().node().id();
    }

    private NodeDto child(String name) {
        return viewModel.getChildren().stream()
                .filter(node -> node.name().equals(name))
                .findFirst()
                .orElseThrow(() -> new AssertionError("В текущей папке нет «" + name + "»"));
    }
}