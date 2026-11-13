package gsu.cloudstorage.client.view;

import gsu.cloudstorage.api.dto.NodeDto;
import gsu.cloudstorage.api.dto.NodeType;
import gsu.cloudstorage.api.dto.NodeWithPathDto;
import gsu.cloudstorage.api.dto.UserDto;
import gsu.cloudstorage.client.app.AppContext;
import gsu.cloudstorage.client.transfer.TransferItem;
import gsu.cloudstorage.client.util.Dialogs;
import gsu.cloudstorage.client.util.FolderTree;
import gsu.cloudstorage.client.util.SizeFormat;
import gsu.cloudstorage.client.viewmodel.BrowserViewModel;
import gsu.cloudstorage.client.viewmodel.MainViewModel;
import javafx.beans.property.SimpleStringProperty;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.TreeCell;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseButton;
import javafx.scene.input.TransferMode;
import javafx.stage.FileChooser;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

public class MainController {

    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")
            .withZone(ZoneId.systemDefault());

    @FXML private Label userNameLabel;
    @FXML private Label userEmailLabel;
    @FXML private Label quotaLabel;
    @FXML private ProgressBar quotaProgressBar;

    @FXML private TreeView<NodeDto> folderTreeView;
    @FXML private TableView<NodeDto> fileTableView;
    @FXML private Label pathLabel;

    @FXML private Button uploadButton;
    @FXML private ListView<TransferItem> transfersListView;

    private final AppContext context;
    private final MainViewModel mainViewModel;
    private final BrowserViewModel browserViewModel;

    public MainController(AppContext context) {
        this.context = context;
        this.mainViewModel = new MainViewModel(context.api(), context.session(), context.background(), context.ui());
        this.browserViewModel = new BrowserViewModel(context.api(), context.background(), context.ui());
    }

    @FXML
    public void initialize() {
        userNameLabel.textProperty().bind(mainViewModel.userNameProperty());
        userEmailLabel.textProperty().bind(mainViewModel.userEmailProperty());
        quotaLabel.textProperty().bind(mainViewModel.quotaTextProperty());
        quotaProgressBar.progressProperty().bind(mainViewModel.quotaRatioProperty());

        setupTable();
        setupTree();
        setupContextMenu();
        setupTransfers();
        setupDragAndDrop();

        browserViewModel.errorMessageProperty().addListener((obs, oldMessage, message) -> {
            if (message != null && !message.isEmpty()) {
                Dialogs.showError("Ошибка", "Не удалось выполнить операцию", message);
            }
        });

        uploadButton.disableProperty().bind(browserViewModel.currentFolderProperty().isNull());

        browserViewModel.currentFolderProperty().addListener((obs, oldFolder, folder) -> {
            if (folder != null) {
                pathLabel.setText(formatPath(folder));
            }
        });

        // После любой операции над узлами — обновить дерево и квоту.
        browserViewModel.structureVersionProperty().addListener((obs, oldVersion, version) -> {
            refreshTree();
            mainViewModel.refreshProfile();
        });

        browserViewModel.loadRoot();
    }

    // ---------- Передачи (T-15) ----------

    private void setupTransfers() {
        transfersListView.setItems(context.transferManager().getTransfers());
        transfersListView.setCellFactory(list -> new TransferCell(context.transferManager()::removeItem));
    }

    @FXML
    public void onUploadClick(ActionEvent event) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Выберите файлы для загрузки");
        List<File> files = chooser.showOpenMultipleDialog(uploadButton.getScene().getWindow());
        if (files != null && !files.isEmpty()) {
            upload(files);
        }
    }

    private void setupDragAndDrop() {
        fileTableView.setOnDragOver(event -> {
            if (event.getDragboard().hasFiles() && browserViewModel.currentFolderProperty().get() != null) {
                event.acceptTransferModes(TransferMode.COPY);
            }
            event.consume();
        });

        fileTableView.setOnDragDropped(event -> {
            boolean accepted = event.getDragboard().hasFiles() && upload(event.getDragboard().getFiles());
            event.setDropCompleted(accepted);
            event.consume();
        });
    }

    /**
     * Предварительная проверка по последним известным цифрам квоты — чтобы не начинать заведомо
     * обречённую загрузку. Окончательно решает сервер: параллельные загрузки здесь не учтены.
     */
    private boolean fitsInQuota(List<Path> paths) {
        UserDto user = context.session().getUser();
        if (user == null) {
            return true; // не знаем — пусть решает сервер
        }
        long free = Math.max(user.quotaBytes() - user.usedBytes(), 0);
        long total = 0;
        for (Path path : paths) {
            try {
                total += Files.size(path);
            } catch (IOException ignored) {
                // файл недоступен — его ошибку покажет сама задача загрузки
            }
        }
        if (total <= free) {
            return true;
        }
        Dialogs.showError("Загрузка", "Недостаточно места в хранилище",
                "Выбрано " + SizeFormat.format(total) + ", свободно " + SizeFormat.format(free) + ".");
        return false;
    }

    /** Поставить файлы в очередь загрузки в ТЕКУЩУЮ папку (папка фиксируется сейчас). */
    private boolean upload(List<File> files) {
        NodeWithPathDto current = browserViewModel.currentFolderProperty().get();
        if (current == null) {
            return false;
        }

        // Каталоги перетаскиванием не загружаем — только файлы.
        List<Path> paths = files.stream()
                .filter(File::isFile)
                .map(File::toPath)
                .toList();
        if (paths.isEmpty()) {
            return false;
        }

        if (!fitsInQuota(paths)) {
            return false;
        }

        context.transferManager().enqueueUpload(current.node().id(), paths, () -> {
            browserViewModel.refresh();
            mainViewModel.refreshProfile();
        });
        return true;
    }

    private void downloadSelected() {
        NodeDto selected = fileTableView.getSelectionModel().getSelectedItem();
        if (selected == null || selected.type() != NodeType.FILE) {
            return;
        }

        FileChooser chooser = new FileChooser();
        chooser.setTitle("Сохранить файл");
        chooser.setInitialFileName(selected.name());

        // Диалог сам спросит подтверждение, если файл с выбранным именем уже есть.
        File target = chooser.showSaveDialog(fileTableView.getScene().getWindow());
        if (target != null) {
            // Передаём ПОЛНЫЙ путь целевого файла, а не только его родительскую папку
            context.transferManager().enqueueDownload(selected, target.toPath());
        }
    }

    @FXML
    public void onClearTransfersClick(ActionEvent event) {
        context.transferManager().clearCompleted();
    }

    // ---------- Таблица ----------

    @SuppressWarnings("unchecked")
    private void setupTable() {
        TableColumn<NodeDto, String> nameCol = (TableColumn<NodeDto, String>) fileTableView.getColumns().get(0);
        nameCol.setCellValueFactory(cell -> {
            NodeDto node = cell.getValue();
            String icon = node.type() == NodeType.FOLDER ? "📁 " : "📄 ";
            return new SimpleStringProperty(icon + node.name());
        });

        TableColumn<NodeDto, String> dateCol = (TableColumn<NodeDto, String>) fileTableView.getColumns().get(1);
        dateCol.setCellValueFactory(cell ->
                new SimpleStringProperty(DATE_FORMATTER.format(cell.getValue().updatedAt())));

        TableColumn<NodeDto, String> sizeCol = (TableColumn<NodeDto, String>) fileTableView.getColumns().get(2);
        sizeCol.setCellValueFactory(cell -> {
            NodeDto node = cell.getValue();
            return new SimpleStringProperty(node.type() == NodeType.FOLDER ? "" : SizeFormat.format(node.sizeBytes()));
        });

        TableColumn<NodeDto, String> typeCol = (TableColumn<NodeDto, String>) fileTableView.getColumns().get(3);
        typeCol.setCellValueFactory(cell ->
                new SimpleStringProperty(cell.getValue().type() == NodeType.FOLDER ? "Папка" : "Файл"));

        fileTableView.setItems(browserViewModel.getChildren());

        fileTableView.setRowFactory(table -> {
            TableRow<NodeDto> row = new TableRow<>();
            row.setOnMouseClicked(event -> {
                if (row.isEmpty() || event.getButton() != MouseButton.PRIMARY || event.getClickCount() != 2) {
                    return;
                }
                if (row.getItem().type() == NodeType.FOLDER) {
                    browserViewModel.openFolder(row.getItem().id());
                } else {
                    fileTableView.getSelectionModel().select(row.getItem());
                    downloadSelected();
                }
            });
            return row;
        });

        fileTableView.setOnKeyPressed(event -> {
            if (event.getCode() == KeyCode.F5) {
                browserViewModel.refresh();
            } else if (event.getCode() == KeyCode.BACK_SPACE) {
                browserViewModel.goUp();
            } else if (event.getCode() == KeyCode.DELETE) {
                deleteSelected();
            }
        });
    }

    // ---------- Дерево ----------

    private void setupTree() {
        folderTreeView.setShowRoot(true);
        folderTreeView.setCellFactory(tree -> {
            TreeCell<NodeDto> cell = FolderTree.createCell();
            cell.setOnMouseClicked(event -> {
                if (cell.isEmpty() || cell.getItem() == null || event.getButton() != MouseButton.PRIMARY) {
                    return;
                }
                // Клик по стрелке — только раскрыть/свернуть, папку не открываем.
                Node arrow = cell.getDisclosureNode();
                if (arrow != null && arrow.getBoundsInParent().contains(event.getX(), event.getY())) {
                    return;
                }
                browserViewModel.openFolder(cell.getItem().id());
            });
            return cell;
        });

        browserViewModel.currentFolderProperty().addListener((obs, oldFolder, folder) -> {
            if (folder != null && folderTreeView.getRoot() == null) {
                NodeDto rootFolder = folder.path().isEmpty() ? folder.node() : folder.path().get(0);
                TreeItem<NodeDto> rootItem = FolderTree.createItem(rootFolder, browserViewModel::loadSubfolders, null);
                folderTreeView.setRoot(rootItem);
                rootItem.setExpanded(true);
            }
        });
    }

    private void refreshTree() {
        TreeItem<NodeDto> root = folderTreeView.getRoot();
        if (root != null && root.isExpanded()) {
            FolderTree.reloadChildren(root, browserViewModel::loadSubfolders, null);
        }
    }

    private static String formatPath(NodeWithPathDto folder) {
        List<String> parts = new ArrayList<>();
        folder.path().forEach(node -> parts.add(FolderTree.displayName(node)));
        parts.add(FolderTree.displayName(folder.node()));
        return String.join(" / ", parts);
    }

    // ---------- Контекстное меню ----------

    private void setupContextMenu() {
        MenuItem downloadItem = new MenuItem("Скачать");
        downloadItem.setOnAction(e -> downloadSelected());

        MenuItem createFolderItem = new MenuItem("Новая папка");
        createFolderItem.setOnAction(e -> createFolder());

        MenuItem renameItem = new MenuItem("Переименовать");
        renameItem.setOnAction(e -> renameSelected());

        MenuItem moveItem = new MenuItem("Переместить");
        moveItem.setOnAction(e -> moveSelected());

        MenuItem deleteItem = new MenuItem("Удалить");
        deleteItem.setOnAction(e -> deleteSelected());

        ContextMenu contextMenu = new ContextMenu(downloadItem, new SeparatorMenuItem(),
                createFolderItem, renameItem, moveItem, deleteItem);
        contextMenu.setOnShowing(e -> {
            NodeDto selected = fileTableView.getSelectionModel().getSelectedItem();
            boolean nothingSelected = selected == null;
            downloadItem.setDisable(nothingSelected || selected.type() != NodeType.FILE);
            renameItem.setDisable(nothingSelected);
            moveItem.setDisable(nothingSelected);
            deleteItem.setDisable(nothingSelected);
        });
        fileTableView.setContextMenu(contextMenu);
    }

    private void createFolder() {
        Dialogs.showTextInput("Новая папка", "Создание папки", "Введите имя:", "Новая папка")
                .ifPresent(browserViewModel::createFolder);
    }

    private void renameSelected() {
        NodeDto selected = fileTableView.getSelectionModel().getSelectedItem();
        if (selected == null) {
            return;
        }
        Dialogs.showTextInput("Переименование", "Изменение имени", "Новое имя:", selected.name())
                .filter(newName -> !newName.trim().equals(selected.name()))
                .ifPresent(newName -> browserViewModel.renameNode(selected.id(), newName));
    }

    private void moveSelected() {
        NodeDto selected = fileTableView.getSelectionModel().getSelectedItem();
        TreeItem<NodeDto> treeRoot = folderTreeView.getRoot();
        if (selected == null || treeRoot == null) {
            return;
        }
        Dialogs.showFolderSelection("Перемещение", "Куда переместить «" + selected.name() + "»?",
                        treeRoot.getValue(), browserViewModel::loadSubfolders, selected.id())
                .filter(targetId -> !targetId.equals(selected.parentId())) // уже лежит там
                .ifPresent(targetId -> browserViewModel.moveNode(selected.id(), targetId));
    }

    private void deleteSelected() {
        NodeDto selected = fileTableView.getSelectionModel().getSelectedItem();
        if (selected == null) {
            return;
        }
        String text = selected.type() == NodeType.FOLDER
                ? "Удалить папку «" + selected.name() + "» вместе со всем содержимым?\nБудет удалено безвозвратно."
                : "Удалить файл «" + selected.name() + "»?\nБудет удалено безвозвратно.";

        if (Dialogs.showConfirmation("Подтверждение", "Удаление", text)) {
            browserViewModel.deleteNode(selected.id());
        }
    }

    // ---------- Прочее ----------

    @FXML
    public void onSettingsClick(ActionEvent event) {
        ServerSettings.ask(context).ifPresent(newUrl -> {
            boolean confirmed = Dialogs.showConfirmation("Смена сервера",
                    "Подключиться к " + newUrl + "?",
                    "Текущая сессия будет завершена, незавершённые передачи отменены, потребуется войти заново.");
            if (confirmed) {
                context.transferManager().cancelAll();
                mainViewModel.logout();
                context.changeServerUrl(newUrl);
                context.router().showLogin();
            }
        });
    }

    @FXML
    public void onLogoutClick(ActionEvent event) {
        if (context.transferManager().hasActive()
                && !Dialogs.showConfirmation("Выход", "Есть незавершённые передачи",
                "Они будут отменены. Выйти?")) {
            return;
        }
        context.transferManager().cancelAll();
        mainViewModel.logout();
        context.router().showLogin();
    }

    @FXML
    public void onMusicSettingsClick(ActionEvent event) {
        MusicSettings.ask(context.config()).ifPresent(result -> {
            context.config().setElevatorMusic(result.enabled(), result.thresholdMb());
            context.transferManager().musicSettingsChanged();
        });
    }
}