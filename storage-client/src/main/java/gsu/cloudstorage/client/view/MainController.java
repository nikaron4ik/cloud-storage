package gsu.cloudstorage.client.view;

import gsu.cloudstorage.api.dto.NodeDto;
import gsu.cloudstorage.api.dto.NodeType;
import gsu.cloudstorage.api.dto.NodeWithPathDto;
import gsu.cloudstorage.client.app.AppContext;
import gsu.cloudstorage.client.util.Dialogs;
import gsu.cloudstorage.client.util.FolderTree;
import gsu.cloudstorage.client.util.SizeFormat;
import gsu.cloudstorage.client.viewmodel.BrowserViewModel;
import gsu.cloudstorage.client.viewmodel.MainViewModel;
import javafx.beans.property.SimpleStringProperty;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.TreeCell;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseButton;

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

    private final AppContext context;
    private final MainViewModel mainViewModel;
    private final BrowserViewModel browserViewModel;

    public MainController(AppContext context) {
        this.context = context;
        this.mainViewModel = new MainViewModel(context.api(), context.session(), context.background());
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

        browserViewModel.errorMessageProperty().addListener((obs, oldMessage, message) -> {
            if (message != null && !message.isEmpty()) {
                Dialogs.showError("Ошибка", "Не удалось выполнить операцию", message);
            }
        });

        browserViewModel.currentFolderProperty().addListener((obs, oldFolder, folder) -> {
            if (folder != null) {
                pathLabel.setText(formatPath(folder));
            }
        });

        browserViewModel.structureVersionProperty().addListener((obs, oldVersion, version) -> refreshTree());

        browserViewModel.loadRoot();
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
                if (!row.isEmpty() && event.getButton() == MouseButton.PRIMARY && event.getClickCount() == 2
                        && row.getItem().type() == NodeType.FOLDER) {
                    browserViewModel.openFolder(row.getItem().id());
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
                rootItem.setExpanded(true); // подгрузит подпапки корня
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
        MenuItem createFolderItem = new MenuItem("Новая папка");
        createFolderItem.setOnAction(e -> createFolder());

        MenuItem renameItem = new MenuItem("Переименовать");
        renameItem.setOnAction(e -> renameSelected());

        MenuItem moveItem = new MenuItem("Переместить");
        moveItem.setOnAction(e -> moveSelected());

        MenuItem deleteItem = new MenuItem("Удалить");
        deleteItem.setOnAction(e -> deleteSelected());

        ContextMenu contextMenu = new ContextMenu(createFolderItem, renameItem, moveItem, deleteItem);
        contextMenu.setOnShowing(e -> {
            boolean nothingSelected = fileTableView.getSelectionModel().isEmpty();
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
    public void onLogoutClick(ActionEvent event) {
        mainViewModel.logout();
        context.router().showLogin();
    }
}