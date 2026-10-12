package gsu.cloudstorage.client.viewmodel;

import gsu.cloudstorage.api.dto.NodeDto;
import gsu.cloudstorage.api.dto.NodeWithPathDto;
import gsu.cloudstorage.api.dto.PageDto;
import gsu.cloudstorage.client.api.ApiException;
import gsu.cloudstorage.client.api.NetworkException;
import gsu.cloudstorage.client.api.StorageApi;
import gsu.cloudstorage.client.util.ErrorMessages;
import javafx.beans.property.*;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;

import java.util.UUID;
import java.util.concurrent.Executor;

public class BrowserViewModel {
    private final StorageApi api;
    private final Executor background;
    private final Executor ui;

    private final ObjectProperty<NodeWithPathDto> currentFolder = new SimpleObjectProperty<>();
    private final ObservableList<NodeDto> children = FXCollections.observableArrayList();
    private final BooleanProperty loading = new SimpleBooleanProperty(false);
    private final StringProperty errorMessage = new SimpleStringProperty("");

    public BrowserViewModel(StorageApi api, Executor background, Executor ui) {
        this.api = api;
        this.background = background;
        this.ui = ui;
    }

    public void loadRoot() {
        loading.set(true);
        errorMessage.set("");

        background.execute(() -> {
            try {
                NodeDto root = api.getRoot();
                ui.execute(() -> openFolder(root.id()));
            } catch (ApiException e) {
                fail(ErrorMessages.toUserMessage(e.getErrorCode()));
            } catch (NetworkException e) {
                fail(e.getMessage());
            } catch (RuntimeException e) {
                fail("Непредвиденная ошибка" + e.getMessage());
            }
        });
    }

    public void openFolder(UUID folderId) {
        loading.set(true);
        errorMessage.set("");

        background.execute(() -> {
            try {
                NodeWithPathDto folderWithPath = api.getNode(folderId);
                PageDto<NodeDto> page = api.getChildren(folderId, 0, 1000);

                ui.execute(() -> {
                    currentFolder.set(folderWithPath);
                    children.setAll(page.items());
                    loading.set(false);
                });
            } catch (ApiException e) {
                fail(ErrorMessages.toUserMessage(e.getErrorCode()));
            } catch (NetworkException e) {
                fail(e.getMessage());
            } catch (RuntimeException e) {
                fail("Ошибка открытия папки: " + e.getMessage());
            }
        });
    }

    public void refresh() {
        NodeWithPathDto current = currentFolder.get();
        if (current != null) {
            openFolder(current.node().parentId());
        }
    }

    public void goUp() {
        NodeWithPathDto current = currentFolder.get();
        if (current != null && current.node().parentId() != null) {
            openFolder(current.node().parentId());
        }
    }

    private void fail(String message) {
        ui.execute(() -> {
            loading.set(false);
            errorMessage.set(message);
        });
    }

    public ObjectProperty<NodeWithPathDto> currentFolderProperty() {
        return currentFolder;
    }

    public ObservableList<NodeDto> getChildren() {
        return children;
    }

    public BooleanProperty loadingProperty() {
        return loading;
    }

    public StringProperty errorMessageProperty() {
        return errorMessage;
    }
}
