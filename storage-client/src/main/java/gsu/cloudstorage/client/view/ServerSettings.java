package gsu.cloudstorage.client.view;

import gsu.cloudstorage.client.app.AppContext;
import gsu.cloudstorage.client.session.ClientConfig;
import gsu.cloudstorage.client.util.Dialogs;

import java.util.Optional;

/**
 * Диалог «Адрес сервера». Возвращает новый проверенный адрес, если пользователь его изменил.
 */
final class ServerSettings {

    private ServerSettings() {
    }

    static Optional<String> ask(AppContext context) {
        String current = context.config().getServerUrl();

        Optional<String> input = Dialogs.showTextInput("Настройки", "Адрес сервера",
                "Например, http://localhost:8080 или http://100.64.0.5:8080", current);
        if (input.isEmpty()) {
            return Optional.empty();
        }

        String url = ClientConfig.normalize(input.get());
        String error = ClientConfig.validate(url);
        if (error != null) {
            Dialogs.showError("Настройки", "Некорректный адрес сервера", error);
            return Optional.empty();
        }
        return url.equals(current) ? Optional.empty() : Optional.of(url);
    }
}