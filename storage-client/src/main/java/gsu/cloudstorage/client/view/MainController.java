package gsu.cloudstorage.client.view;

import gsu.cloudstorage.api.dto.NodeDto;
import gsu.cloudstorage.api.dto.NodeType;
import gsu.cloudstorage.client.app.AppContext;
import gsu.cloudstorage.client.util.SizeFormat;
import gsu.cloudstorage.client.viewmodel.BrowserViewModel;
import gsu.cloudstorage.client.viewmodel.MainViewModel;
import javafx.beans.property.SimpleStringProperty;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseButton;

import java.time.DateTimeException;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

public class MainController {

    @FXML private Label userNameLabel;
    @FXML private Label userEmailLabel;
    @FXML private Label quotaLabel;
    @FXML private ProgressBar quotaProgressBar;

    @FXML private TreeView<NodeDto> folderTreeView;
    @FXML private TableView<NodeDto> fileTableView;
    @FXML private Label pathLabel;

    private final AppContext context;
    private final MainViewModel viewModel;
    private final BrowserViewModel browserViewModel;

    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")
            .withZone(ZoneId.systemDefault());

    public MainController(AppContext context) {
        this.context = context;
        this.viewModel = new MainViewModel(context.api(), context.session(), context.background());
        this.browserViewModel = new BrowserViewModel(context.api(), context.background(), context.ui());
    }

    @FXML
    public void initialize() {
        userNameLabel.textProperty().bind(viewModel.userNameProperty());
        userEmailLabel.textProperty().bind(viewModel.userEmailProperty());
        quotaLabel.textProperty().bind(viewModel.quotaTextProperty());
        quotaProgressBar.progressProperty().bind(viewModel.quotaRatioProperty());

        setupTableColumns();
        fileTableView.setItems(browserViewModel.getChildren());

        fileTableView.setRowFactory(tv -> {
            TableRow<NodeDto> row = new TableRow<>();
            row.setOnMouseClicked(event -> {
                if (!row.isEmpty() && event.getButton() == MouseButton.PRIMARY && event.getClickCount() == 2) {
                    NodeDto clickNode = row.getItem();
                    if (clickNode.type() == NodeType.FOLDER) {
                        browserViewModel.openFolder(clickNode.id());
                    }
                }
            });
            return row;
        });

        fileTableView.setOnKeyPressed(event -> {
            if (event.getCode() == KeyCode.F5) browserViewModel.refresh();
            if (event.getCode() == KeyCode.BACK_SPACE) browserViewModel.goUp();
        });

        setupTreeView();

        browserViewModel.currentFolderProperty().addListener((obs, oldVal, newVal) -> {
            if (newVal != null) {
                StringBuilder pathStr = new StringBuilder();
                for (NodeDto node : newVal.path()) {
                    pathStr.append(node.name().equals("root") ? "☁ CloudDrive" : node.name()).append(" / ");
                }
                pathStr.append(newVal.node().name().equals("root") ? "☁ CloudDrive" : newVal.node().name());
                if (pathLabel != null) {
                    pathLabel.setText(pathStr.toString());
                }
            }
        });

        browserViewModel.loadRoot();
    }

    @SuppressWarnings("unchecked")
    private void setupTableColumns() {
        TableColumn<NodeDto, String> nameCol = (TableColumn<NodeDto, String>) fileTableView.getColumns().get(0);
        nameCol.setCellValueFactory(cellData -> {
            NodeDto node = cellData.getValue();
            String prefix = node.type() == NodeType.FOLDER ? "📁 " : "📄 ";
            return new SimpleStringProperty(prefix + node.name());
        });

        TableColumn<NodeDto, String> dateCol = (TableColumn<NodeDto, String>) fileTableView.getColumns().get(1);
        dateCol.setCellValueFactory(cellData ->
                new SimpleStringProperty(DATE_FORMATTER.format(cellData.getValue().updatedAt())));

        TableColumn<NodeDto, String> sizeCol = (TableColumn<NodeDto, String>) fileTableView.getColumns().get(2);
        sizeCol.setCellValueFactory(cellData -> {
            NodeDto node = cellData.getValue();
            return new SimpleStringProperty(node.type() == NodeType.FOLDER ? "" : SizeFormat.format(node.sizeBytes()));
        });

        TableColumn<NodeDto, String> typeCol = (TableColumn<NodeDto, String>) fileTableView.getColumns().get(3);
        typeCol.setCellValueFactory(cellData -> {
            NodeDto node = cellData.getValue();
            return new SimpleStringProperty(node.type() == NodeType.FOLDER ? "Папка" : "Файл");
        });
    }

    private void setupTreeView() {
        folderTreeView.setShowRoot(true);
        folderTreeView.setCellFactory(tv -> new TreeCell<>() {
            @Override
            protected void updateItem(NodeDto item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setGraphic(null);
                } else {
                    setText("📁 " + (item.name().equals("root") ? "CloudDrive" : item.name()));
                }
            }
        });

        browserViewModel.currentFolderProperty().addListener((obs, oldVal, newVal) -> {
            if (newVal != null && folderTreeView.getRoot() == null) {
                NodeDto rootNode = newVal.path().isEmpty() ? newVal.node() : newVal.path().get(0);
                TreeItem<NodeDto> rootItem = new TreeItem<>(rootNode);
                rootItem.setExpanded(true);
                folderTreeView.setRoot(rootItem);

                // Простая реализация T-13: при выборе узла в дереве - открывать его в таблице
                folderTreeView.setOnMouseClicked(event -> {
                    TreeItem<NodeDto> selected = folderTreeView.getSelectionModel().getSelectedItem();
                    if (selected != null) {
                        browserViewModel.openFolder(selected.getValue().id());
                    }
                });
            }
        });
    }

    @FXML
    public void onLogoutClick(ActionEvent event) {
        viewModel.logout();
        context.router().showLogin();
    }
}
