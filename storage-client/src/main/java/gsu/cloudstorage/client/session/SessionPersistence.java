package gsu.cloudstorage.client.session;

import gsu.cloudstorage.api.dto.TokenPair;
import gsu.cloudstorage.api.dto.UserDto;

import java.util.function.Supplier;

/**
 * Держит session.json в соответствии с текущей сессией:
 *   - есть токены и включено «Запомнить меня» → записать актуальный refresh-токен;
 *   - иначе (выход, ошибка, вход без галочки) → удалить файл.
 *
 * Важно: сервер выдаёт НОВЫЙ refresh-токен при каждом обновлении и отзывает старый.
 * Обновление случается и посреди работы (раз в 15 минут, в HttpStorageApi).
 * Поэтому записываем при каждом изменении токенов, а не только при входе —
 * иначе в файле окажется отозванный токен, и при следующем запуске сервер
 * сочтёт это кражей и отзовёт все токены пользователя.
 */
public final class SessionPersistence {

    private SessionPersistence() {
    }

    public static void attach(Session session, SessionStore store, Supplier<String> serverUrl) {
        session.setOnChange(current -> {
            TokenPair tokens = current.getTokens();
            if (tokens == null || !current.isRememberMe()) {
                store.clear();
                return;
            }
            UserDto user = current.getUser();
            store.save(new SessionStore.SavedSession(
                    serverUrl.get(),
                    user != null ? user.email() : null,
                    tokens.refreshToken()));
        });
    }
}