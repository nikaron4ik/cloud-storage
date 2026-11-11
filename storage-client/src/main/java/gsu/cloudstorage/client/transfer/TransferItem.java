package gsu.cloudstorage.client.transfer;

import gsu.cloudstorage.client.api.ApiException;
import gsu.cloudstorage.client.util.ErrorMessages;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.BooleanBinding;
import javafx.beans.binding.StringBinding;
import javafx.beans.property.ReadOnlyDoubleProperty;
import javafx.concurrent.Task;
import javafx.concurrent.Worker;

public class TransferItem {

    private final String fileName;
    private final TransferDirection direction;
    private final Task<?> task;
    private final StringBinding statusText;
    private final BooleanBinding finished;

    public TransferItem(String fileName, TransferDirection direction, Task<?> task) {
        this.fileName = fileName;
        this.direction = direction;
        this.task = task;

        this.statusText = Bindings.createStringBinding(this::describeState,
                task.stateProperty(), task.messageProperty());

        this.finished = Bindings.createBooleanBinding(() -> {
            Worker.State state = task.getState();
            return state == Worker.State.SUCCEEDED
                    || state == Worker.State.FAILED
                    || state == Worker.State.CANCELLED;
        }, task.stateProperty());
    }

    private String describeState() {
        return switch (task.getState()) {
            case READY, SCHEDULED -> "В очереди";
            case RUNNING -> {
                String message = task.getMessage();
                yield message == null || message.isBlank() ? "Выполняется" : message;
            }
            case SUCCEEDED -> "Готово";
            case CANCELLED -> "Отменено";
            case FAILED -> "Ошибка: " + describeError(task.getException());
        };
    }

    private static String describeError(Throwable error) {
        if (error instanceof ApiException apiError) {
            return ErrorMessages.toUserMessage(apiError.getErrorCode());
        }
        return error == null || error.getMessage() == null ? "неизвестная ошибка" : error.getMessage();
    }

    public String getFileName() { return fileName; }
    public TransferDirection getDirection() { return direction; }
    public Task<?> getTask() { return task; }

    public ReadOnlyDoubleProperty progressProperty() { return task.progressProperty(); }
    public StringBinding statusTextProperty() { return statusText; }
    public BooleanBinding finishedProperty() { return finished; }
    public boolean isFinished() { return finished.get(); }

    public void cancel() {
        if (!isFinished()) {
            task.cancel(true);
        }
    }
}