package gsu.cloudstorage.client.viewmodel;

import gsu.cloudstorage.api.dto.*;
import gsu.cloudstorage.client.api.ApiException;
import gsu.cloudstorage.client.api.NetworkException;
import gsu.cloudstorage.client.api.StorageApi;
import gsu.cloudstorage.client.util.ErrorMessages;
import gsu.cloudstorage.client.util.NodeNameRules;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.IntegerProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyIntegerProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.function.Consumer;

/**
 * Состояние проводника: текущая папка, её содержимое, операции над узлами.
 * Все публичные методы вызываются из FX-потока; сеть — только через background.
 */
public class BrowserViewModel {

    private static final int PAGE_SIZE = 1000;

    private final StorageApi api;
    private final Executor background;
    private final Executor ui;

    private final ObjectProperty<NodeWithPathDto> currentFolder = new SimpleObjectProperty<>();
    private final ObservableList<NodeDto> children = FXCollections.observableArrayList();
    private final BooleanProperty loading = new SimpleBooleanProperty(false);
    private final StringProperty errorMessage = new SimpleStringProperty("");

    /** Увеличивается после каждого создания, переименования, перемещения или удаления — сигнал обновить дерево. */
    private final IntegerProperty structureVersion = new SimpleIntegerProperty(0);

    /**
     * Номер последнего запроса openFolder. Если пользователь быстро открыл две папки,
     * ответ на первую может прийти позже второй — такой ответ отбрасываем.
     * Читается и пишется только в FX-потоке.
     */
    private long openRequestSeq = 0;

    public BrowserViewModel(StorageApi api, Executor background, Executor ui) {
        this.api = api;
        this.background = background;
        this.ui = ui;
    }

    // ---------- Навигация ----------

    public void loadRoot() {
        startOperation();
        background.execute(() -> {
            try {
                NodeDto root = api.getRoot();
                ui.execute(() -> openFolder(root.id()));
            } catch (ApiException e) {
                fail(ErrorMessages.toUserMessage(e.getErrorCode()));
            } catch (NetworkException e) {
                fail(e.getMessage());
            } catch (RuntimeException e) {
                fail("Непредвиденная ошибка: " + e.getMessage());
            }
        });
    }

    public void openFolder(UUID folderId) {
        if (folderId == null) {
            return;
        }
        startOperation();
        long requestId = ++openRequestSeq;

        background.execute(() -> {
            try {
                NodeWithPathDto folder = api.getNode(folderId);
                PageDto<NodeDto> page = api.getChildren(folderId, 0, PAGE_SIZE);

                ui.execute(() -> {
                    if (requestId != openRequestSeq) {
                        return;
                    }
                    currentFolder.set(folder);
                    children.setAll(page.items());
                    loading.set(false);
                });
            } catch (ApiException e) {
                fail(ErrorMessages.toUserMessage(e.getErrorCode()));
                if (e.getErrorCode() == ErrorCode.NODE_NOT_FOUND) {
                    ui.execute(() -> {
                        structureVersion.set(structureVersion.get() + 1);
                        loadRoot();
                    });
                }
            } catch (NetworkException e) {
                fail(e.getMessage());
            } catch (RuntimeException e) {
                fail("Ошибка открытия папки: " + e.getMessage());
            }
        });
    }

    /** Перечитать ТЕКУЩУЮ папку. */
    public void refresh() {
        NodeWithPathDto current = currentFolder.get();
        if (current != null) {
            openFolder(current.node().id());
        }
    }

    public void goUp() {
        NodeWithPathDto current = currentFolder.get();
        if (current != null && current.node().parentId() != null) {
            openFolder(current.node().parentId());
        }
    }

    /** Подпапки для дерева слева и диалога перемещения. Файлы отфильтровываются. */
    public void loadSubfolders(UUID folderId, Consumer<List<NodeDto>> onLoaded) {
        background.execute(() -> {
            try {
                List<NodeDto> folders = api.getChildren(folderId, 0, PAGE_SIZE).items().stream()
                        .filter(node -> node.type() == NodeType.FOLDER)
                        .toList();
                ui.execute(() -> onLoaded.accept(folders));
            } catch (ApiException e) {
                showError(ErrorMessages.toUserMessage(e.getErrorCode()));
            } catch (NetworkException e) {
                showError(e.getMessage());
            } catch (RuntimeException e) {
                showError("Ошибка загрузки дерева папок: " + e.getMessage());
            }
        });
    }

    // ---------- Операции ----------

    public void createFolder(String name) {
        NodeWithPathDto current = currentFolder.get();
        if (current == null || !isValidName(name)) {
            return;
        }
        UUID parentId = current.node().id();
        String trimmed = name.trim();
        mutate("Ошибка создания папки", () -> api.createFolder(new CreateFolderRequest(parentId, trimmed)));
    }

    public void renameNode(UUID id, String newName) {
        if (!isValidName(newName)) {
            return;
        }
        String trimmed = newName.trim();
        mutate("Ошибка переименования", () -> api.updateNode(id, new UpdateNodeRequest(trimmed, null)));
    }

    public void moveNode(UUID id, UUID newParentId) {
        mutate("Ошибка перемещения", () -> api.updateNode(id, new UpdateNodeRequest(null, newParentId)));
    }

    public void deleteNode(UUID id) {
        mutate("Ошибка удаления", () -> api.deleteNode(id));
    }

    // ---------- Внутреннее ----------

    @FunctionalInterface
    private interface ApiCall {
        void run() throws ApiException, NetworkException;
    }

    /** Общая схема изменения: вызов в фоне → сигнал дереву → перечитать текущую папку. */
    private void mutate(String errorPrefix, ApiCall call) {
        startOperation();
        background.execute(() -> {
            try {
                call.run();
                ui.execute(() -> {
                    structureVersion.set(structureVersion.get() + 1);
                    refresh();
                });
            } catch (ApiException e) {
                fail(ErrorMessages.toUserMessage(e.getErrorCode()));
            } catch (NetworkException e) {
                fail(e.getMessage());
            } catch (RuntimeException e) {
                fail(errorPrefix + ": " + e.getMessage());
            }
        });
    }

    private boolean isValidName(String name) {
        String error = NodeNameRules.check(name);
        if (error != null) {
            setError(error);
            return false;
        }
        return true;
    }

    private void startOperation() {
        loading.set(true);
        errorMessage.set("");
    }

    /** Ошибка операции: снять индикатор загрузки и показать текст. Вызывается из фонового потока. */
    private void fail(String message) {
        ui.execute(() -> {
            loading.set(false);
            setError(message);
        });
    }

    /** Ошибка без влияния на индикатор загрузки (например, при подгрузке дерева). */
    private void showError(String message) {
        ui.execute(() -> setError(message));
    }

    /** Сначала очищаем: иначе одинаковое сообщение подряд не вызовет слушателя и окно ошибки не покажется. */
    private void setError(String message) {
        errorMessage.set("");
        errorMessage.set(message);
    }

    // ---------- Свойства ----------

    public ObjectProperty<NodeWithPathDto> currentFolderProperty() { return currentFolder; }
    public ObservableList<NodeDto> getChildren() { return children; }
    public BooleanProperty loadingProperty() { return loading; }
    public StringProperty errorMessageProperty() { return errorMessage; }
    public ReadOnlyIntegerProperty structureVersionProperty() { return structureVersion; }
}