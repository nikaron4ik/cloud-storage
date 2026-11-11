package gsu.cloudstorage.client.transfer;

public enum TransferDirection {
    UPLOAD("↑ Загрузка"),
    DOWNLOAD("↓ Скачивание");

    private final String label;

    TransferDirection(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
