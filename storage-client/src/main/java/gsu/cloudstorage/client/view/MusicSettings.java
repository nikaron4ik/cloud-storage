package gsu.cloudstorage.client.view;

import gsu.cloudstorage.client.session.ClientConfig;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.Spinner;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

import java.util.Optional;

/**
 * Диалог «Музыка во время загрузки»: включить/выключить и с какого размера файла играть.
 */
final class MusicSettings {

    record Result(boolean enabled, int thresholdMb) { }

    private MusicSettings() {
    }

    static Optional<Result> ask(ClientConfig config) {
        Dialog<Result> dialog = new Dialog<>();
        dialog.setTitle("Настройки");
        dialog.setHeaderText("Музыка из лифта во время загрузки");

        CheckBox enabledBox = new CheckBox("Включать музыку");
        enabledBox.setSelected(config.isElevatorMusicEnabled());

        Spinner<Integer> thresholdSpinner = new Spinner<>(
                ClientConfig.MIN_MUSIC_THRESHOLD_MB,
                ClientConfig.MAX_MUSIC_THRESHOLD_MB,
                config.getElevatorMusicThresholdMb(),
                10); // шаг стрелок — 10 МБ
        thresholdSpinner.setEditable(true);
        thresholdSpinner.setPrefWidth(110);

        Label thresholdLabel = new Label("Для файлов от (МБ):");
        HBox thresholdRow = new HBox(10, thresholdLabel, thresholdSpinner);
        // Порог не имеет смысла, если музыка выключена.
        thresholdRow.disableProperty().bind(enabledBox.selectedProperty().not());

        dialog.getDialogPane().setContent(new VBox(12, enabledBox, thresholdRow));
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);

        dialog.setResultConverter(button -> button == ButtonType.OK
                ? new Result(enabledBox.isSelected(), commitTypedValue(thresholdSpinner))
                : null);

        return dialog.showAndWait();
    }

    /**
     * Особенность Spinner: число, набранное с клавиатуры, попадает в value только после Enter
     * или потери фокуса. Если сразу нажать OK, введённое пропадёт — поэтому разбираем текст сами.
     * Значение вне границ фабрика спиннера приведёт к ближайшей границе; мусор — игнорируем.
     */
    private static int commitTypedValue(Spinner<Integer> spinner) {
        try {
            Integer typed = spinner.getValueFactory().getConverter().fromString(spinner.getEditor().getText());
            if (typed != null) {
                spinner.getValueFactory().setValue(typed);
            }
        } catch (RuntimeException ignored) {
            // не число — остаётся прежнее значение
        }
        return spinner.getValue();
    }
}