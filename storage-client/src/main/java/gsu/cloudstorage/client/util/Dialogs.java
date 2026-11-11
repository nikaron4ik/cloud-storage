package gsu.cloudstorage.client.util;

import gsu.cloudstorage.api.dto.NodeDto;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.TextInputDialog;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import javafx.scene.layout.Region;

import java.util.Optional;
import java.util.UUID;

public final class Dialogs {

    private Dialogs() {
    }

    public static Optional<String> showTextInput(String title, String header, String prompt, String initialValue) {
        TextInputDialog dialog = new TextInputDialog(initialValue == null ? "" : initialValue);
        dialog.setTitle(title);
        dialog.setHeaderText(header);
        dialog.setContentText(prompt);
        return dialog.showAndWait();
    }

    public static boolean showConfirmation(String title, String header, String content) {
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
        alert.setTitle(title);
        alert.setHeaderText(header);
        alert.setContentText(content);
        alert.getDialogPane().setMinHeight(Region.USE_PREF_SIZE);

        Optional<ButtonType> result = alert.showAndWait();
        return result.isPresent() && result.get() == ButtonType.OK;
    }

    public static void showError(String title, String header, String content) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle(title);
        alert.setHeaderText(header);
        alert.setContentText(content);
        alert.getDialogPane().setMinHeight(Region.USE_PREF_SIZE);
        alert.showAndWait();
    }

    /**
     * Выбор папки назначения.
     *
     * @param rootFolder корневая папка пользователя
     * @param loader     откуда брать подпапки (BrowserViewModel::loadSubfolders)
     * @param excludedId перемещаемый узел: он и всё внутри него в дереве не показываются
     */
    public static Optional<UUID> showFolderSelection(String title, String header, NodeDto rootFolder,
                                                     FolderTree.Loader loader, UUID excludedId) {
        Dialog<UUID> dialog = new Dialog<>();
        dialog.setTitle(title);
        dialog.setHeaderText(header);

        ButtonType moveButtonType = new ButtonType("Переместить", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(moveButtonType, ButtonType.CANCEL);

        TreeItem<NodeDto> rootItem = FolderTree.createItem(rootFolder, loader, excludedId);
        TreeView<NodeDto> treeView = new TreeView<>(rootItem);
        treeView.setShowRoot(true);
        treeView.setPrefSize(300, 300);
        treeView.setCellFactory(tv -> FolderTree.createCell());
        rootItem.setExpanded(true);

        dialog.getDialogPane().setContent(treeView);

        Node moveButton = dialog.getDialogPane().lookupButton(moveButtonType);
        moveButton.setDisable(true);
        treeView.getSelectionModel().selectedItemProperty().addListener((obs, oldItem, newItem) ->
                moveButton.setDisable(newItem == null || newItem.getValue() == null));

        dialog.setResultConverter(button -> {
            if (button == moveButtonType) {
                TreeItem<NodeDto> selected = treeView.getSelectionModel().getSelectedItem();
                if (selected != null && selected.getValue() != null) {
                    return selected.getValue().id();
                }
            }
            return null;
        });

        return dialog.showAndWait();
    }
}