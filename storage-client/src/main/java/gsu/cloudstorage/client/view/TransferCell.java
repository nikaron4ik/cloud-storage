package gsu.cloudstorage.client.view;

import gsu.cloudstorage.client.transfer.TransferItem;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ProgressBar;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;

import java.util.function.Consumer;

/**
 * Ячейка списка передач.
 * Привязки устанавливаются только к текущему элементу и снимаются при его смене.
 */
public class TransferCell extends ListCell<TransferItem> {

    private final Label nameLabel = new Label();
    private final Label statusLabel = new Label();
    private final ProgressBar progressBar = new ProgressBar();
    private final Button actionButton = new Button();
    private final HBox layout;

    private final Consumer<TransferItem> onRemove;

    public TransferCell(Consumer<TransferItem> onRemove) {
        this.onRemove = onRemove;

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        progressBar.setPrefWidth(150);

        layout = new HBox(10, nameLabel, spacer, progressBar, statusLabel, actionButton);
    }

    @Override
    protected void updateItem(TransferItem item, boolean empty) {
        super.updateItem(item, empty);

        progressBar.progressProperty().unbind();
        statusLabel.textProperty().unbind();
        actionButton.setOnAction(null);

        if (empty || item == null) {
            setGraphic(null);
        } else {
            nameLabel.setText(item.getDirection().getLabel() + " " + item.getFileName());
            progressBar.progressProperty().bind(item.progressProperty());
            statusLabel.textProperty().bind(item.statusTextProperty());

            updateButtonAndOpacity(item);

            item.finishedProperty().addListener((obs, oldVal, newVal) -> updateButtonAndOpacity(item));

            setGraphic(layout);
        }
    }

    private void updateButtonAndOpacity(TransferItem item) {
        boolean finished = item.isFinished();
        layout.setOpacity(finished ? 0.6 : 1.0);

        if (finished) {
            actionButton.setText("Очистить");
            actionButton.setStyle("-fx-background-color: transparent; -fx-text-fill: #8e8e93; -fx-cursor: hand;");
            actionButton.setOnAction(e -> onRemove.accept(item));
        } else {
            actionButton.setText("✕");
            actionButton.setStyle("-fx-background-color: transparent; -fx-text-fill: #ff3b30; -fx-cursor: hand;");
            actionButton.setOnAction(e -> item.cancel());
        }
    }
}