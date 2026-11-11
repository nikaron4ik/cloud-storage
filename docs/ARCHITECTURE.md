# Облачное файловое хранилище на Java — архитектура

**Версия:** 0.3 (решения утверждены, документ рабочий)

Этот файл — единственный источник правды по архитектуре проекта. Он лежит в репозитории в `docs/ARCHITECTURE.md`, его читают оба участника, его же (нужный раздел плюс код нужного пакета) отправляют нейросети, когда просят помощи. Любое изменение архитектурного решения делается правкой этого файла и строкой в разделе 15 «История версий». Если код и документ разошлись — прав документ, код исправляется.

---

## 1. Что строим и в каких границах

Клиент-серверная система из трёх частей:

- **Десктопный клиент** на JavaFX — окно входа, проводник по папкам и файлам, очередь загрузок и скачиваний с прогрессом.
- **Сервер** на Spring Boot — REST API, аутентификация, права доступа, дерево папок, квоты.
- **Хранение**: метаданные (пользователи, дерево папок и файлов, ссылки) — в PostgreSQL; содержимое файлов — в обычном каталоге на диске сервера.

Сервер вместе с базой поднимается одной командой `docker compose up -d`. На первом этапе всё (сервер, база, клиент) работает на одном компьютере. Целевая схема — старый ноутбук, подключённый к домашней сети, к которому клиент подключается из любой точки мира (раздел 8).

### 1.1. Функциональные границы

**MVP — обязательно к защите:**
- регистрация, вход, выход; JWT (access + refresh);
- дерево папок: создать, переименовать, переместить;
- загрузка и скачивание файлов потоком — любого размера, файл никогда не загружается в память целиком;
- удаление файла или папки — сразу и безвозвратно (папка — вместе со всем содержимым);
- квота на пользователя, отображение занятого места;
- клиент: вход, проводник с деревом папок и списком файлов, загрузка/скачивание с прогрессом, контекстные операции, «запомнить меня».

**v1 — делаем, если MVP готов в срок:**
- публичные ссылки на файл (срок действия, необязательный пароль);
- поиск по имени в пределах пользователя;
- сервер на отдельном ноутбуке, доступ извне через Tailscale;
- сборка клиента в нативный инсталлятор (`jpackage`).

**Возможные расширения после v1** (заложены точки расширения, см. раздел 13; в текущем коде и модели данных их нет):
- загрузка по чанкам с возобновлением;
- локальная папка синхронизации;
- другой бэкенд хранения (S3/MinIO);
- контрольные суммы, дедупликация, версии файлов;
- корзина;
- TLS при публичном доступе без VPN (раздел 9).

**Не делаем (сознательно):** совместное редактирование, шифрование на стороне клиента, веб- и мобильный клиент, распределённое хранение на нескольких узлах.

---

## 2. Общая схема

```mermaid
flowchart LR
  subgraph Client["Компьютер пользователя"]
    UI["JavaFX UI<br/>View + ViewModel"] --> API["HttpStorageApi<br/>java.net.http.HttpClient"]
  end

  API -- "HTTP: REST + JSON (метаданные)<br/>octet-stream (содержимое файлов)" --> App

  subgraph Server["docker compose — сейчас тот же компьютер, потом отдельный ноутбук"]
    App["storage-server<br/>Spring Boot"] --> PG[("PostgreSQL<br/>метаданные")]
    App --> FS["каталог /data/files<br/>содержимое файлов"]
  end
```

Путь запроса «загрузить файл»: клиент открывает файл и отправляет его тело потоком → сервер проверяет JWT, имя и квоту → байты пишутся во временный файл → по окончании файл атомарно переносится в `/data/files/<владелец>/<id-узла>` → в одной транзакции создаётся запись в `nodes` и увеличивается `used_bytes` → клиенту возвращаются метаданные нового узла.

---

## 3. Технологический стек (утверждено)

| Компонент | Выбор | Зачем / замечания |
|---|---|---|
| JDK | **21 LTS** — одна версия во всех модулях, в CI и в Docker-образе | |
| Сборка | **Maven, multi-module** | версии всех зависимостей — только в родительском `pom.xml` |
| Сервер | **Spring Boot 4.1.x** (Spring Framework 7): Web MVC, Security, Data JPA, Validation, Actuator; **springdoc-openapi** для Swagger UI; **Flyway** для миграций | большинство туториалов написаны под Spring Boot 3.x: имена стартеров и пакет Jackson в 4.x отличаются. Сверяться с `start.spring.io` и `docs.spring.io`, а не с блогами 2023 года |
| БД | **PostgreSQL 17** в Docker | рекурсивные CTE для дерева папок |
| Хранение содержимого | **каталог на диске сервера**, один класс `FileStorageService` | никаких интерфейсов и абстракций хранилища в текущей версии |
| Аутентификация | **JWT** через библиотеку `jjwt`: access 15 мин + refresh 30 дней (в БД хэшем, с ротацией); пароли — bcrypt | |
| JSON | **Jackson 3** (пакет `tools.jackson`) — версия из BOM Spring Boot и на сервере, и на клиенте | одна версия Jackson в проекте, DTO — `record` без аннотаций |
| Клиент | **JavaFX 21** (OpenJFX), **FXML + SceneBuilder**, паттерн **MVVM**, HTTP — `java.net.http.HttpClient` из JDK | нулевые лишние зависимости для HTTP |
| Общий код | модуль **`storage-api`** — DTO как Java `record` и перечисление `ErrorCode` | контракт проверяется компилятором и у клиента, и у сервера |
| Тесты | JUnit 5, Spring Boot Test + MockMvc, **Testcontainers** (Postgres); клиент — тесты ViewModel на `FakeStorageApi` | |
| CI | **GitHub Actions**: `mvn -B verify` + сборка Docker-образа сервера | |
| IDE | IntelliJ IDEA у обоих | отдельного форматтера не вводим |

---

## 4. Структура репозитория

```
cloud-storage/
├── pom.xml                      # родительский POM: версии зависимостей, список модулей
├── README.md                    # как собрать и запустить, ссылка на docs/ARCHITECTURE.md
├── .gitignore                   # target/, .idea/, *.iml, deploy/.env, deploy/data/
├── storage-api/                 # общие DTO и ErrorCode — без Spring и JavaFX; из зависимостей только jakarta.validation-api
├── storage-server/              # Spring Boot
├── storage-client/              # JavaFX
├── deploy/
│   ├── docker-compose.yml
│   ├── Dockerfile.server
│   ├── .env.example             # шаблон секретов; сам .env — в .gitignore
│   ├── data/                    # создаётся при первом запуске: files/, tmp/ (в .gitignore)
│   └── README.md                # v1: установка сервера на отдельный ноутбук (T-22)
├── docs/
│   ├── ARCHITECTURE.md          # этот файл
│   └── openapi.yaml             # экспорт из springdoc, обновляется при изменении API
└── .github/workflows/ci.yml
```

Зависимости между модулями: `storage-server → storage-api`, `storage-client → storage-api`. Клиент и сервер друг о друге не знают.

---

## 5. Сервер

### 5.1. Слои и правила

```
controller  → принимает HTTP, валидирует DTO, вызывает service. Бизнес-логики нет.
service     → бизнес-правила: владелец, квота, дерево, транзакции.
repository  → Spring Data JPA, только доступ к данным.
storage     → FileStorageService: запись, чтение и удаление файлов на диске.
security    → JWT-фильтр, извлечение текущего пользователя.
```

Жёсткие правила:
- контроллер никогда не обращается к репозиторию или к `FileStorageService` напрямую — только к service;
- проверка «узел принадлежит текущему пользователю» делается в service для каждой операции; чужой узел — `404 NODE_NOT_FOUND`, а не `403`;
- все операции с диском — только внутри `FileStorageService`. Нигде больше в сервере нет `Files.write`, `FileOutputStream` и подобного. Это и есть единственная «точка расширения» хранилища: когда понадобится другой бэкенд, меняется один класс;
- имя файла пользователя никогда не участвует в пути на диске (см. 5.4).

### 5.2. Пакеты — по фичам

```
edu.cloudstorage.server            # префикс произвольный, главное — единый
├── config/      SecurityConfig, StorageProperties, OpenApiConfig
├── auth/        AuthController, AuthService, JwtService, JwtAuthFilter, RefreshToken, RefreshTokenRepository
├── user/        User, UserRepository, UserService, MeController
├── node/        Node, NodeType, NodeRepository, NodeService, NodeController, NameValidator
├── storage/     FileStorageService
├── share/       ShareLink, ShareLinkRepository, ShareService, ShareController, PublicController   (v1)
└── common/      ApiExceptionHandler, NotFoundException, ConflictException, QuotaExceededException, ...
```

### 5.3. Модель данных

```sql
users           id uuid PK, email varchar(255) UNIQUE, password_hash varchar(72),
                display_name varchar(100), quota_bytes bigint, used_bytes bigint,
                created_at timestamptz

refresh_tokens  id uuid PK, user_id uuid → users, token_hash varchar(64) UNIQUE,
                expires_at timestamptz, revoked_at timestamptz NULL

nodes           id uuid PK, owner_id uuid → users, parent_id uuid → nodes NULL (у корня),
                name varchar(255), type varchar(6) ('FILE' | 'FOLDER'),
                size_bytes bigint (0 у папок), mime_type varchar(100) NULL (у папок),
                created_at timestamptz, updated_at timestamptz
                UNIQUE (owner_id, parent_id, name)
                INDEX (owner_id, parent_id)

share_links     id uuid PK, node_id uuid → nodes ON DELETE CASCADE, created_by uuid → users,   (v1)
                token varchar(43) UNIQUE, expires_at timestamptz NULL,
                password_hash varchar(72) NULL, download_count bigint, created_at timestamptz
```

Миграции Flyway: `V1__users_and_tokens.sql` (T-03), `V2__nodes.sql` (T-10), `V3__share_links.sql` (T-18).

Пояснения:
- **Дерево — adjacency list** (`parent_id`). Содержимое папки — `WHERE owner_id = ? AND parent_id = ?`. Путь до корня и всё поддерево — рекурсивный CTE (`WITH RECURSIVE`). Ничего не денормализуем.
- **Корневая папка** создаётся лениво: при первом вызове `GET /nodes/root`, если у пользователя нет узла с `parent_id IS NULL`. Так регистрация (T-04) не зависит от таблицы `nodes` (T-10).
- **Перемещение** — смена `parent_id` плюс проверка, что целевая папка не находится внутри перемещаемой (иначе получится цикл), и что цель — папка.
- **Удаление — физическое и необратимое.** Файл: удаляется строка и файл на диске. Папка: рекурсивным CTE собираются id всего поддерева, удаляются строки, затем файлы. Никакого `deleted_at`.
- Одна таблица `nodes` для файлов и папок: у папок `size_bytes = 0` и `mime_type IS NULL`.

### 5.4. Файлы на диске

Корень хранилища задаётся настройкой `storage.root` (переменная окружения `STORAGE_ROOT`, в Docker — `/data`). Внутри:

```
/data/files/<owner_id>/<node_id>     содержимое файла; имя файла на диске = uuid узла
/data/tmp/<node_id>.part             недописанный файл во время загрузки
```

Почему файл на диске называется uuid-ом, а не именем пользователя:
- переименование и перемещение — операции только в базе, диск не трогается;
- невозможен path traversal: имя вида `../../etc/passwd` никогда не попадает в путь;
- нет проблем с символами, недопустимыми в именах файлов ОС, и с регистром букв.

Путь вычисляется из `owner_id` и `node_id`, поэтому отдельная колонка с путём в `nodes` не нужна. `tmp` и `files` лежат на одном разделе — иначе атомарный перенос `Files.move(..., ATOMIC_MOVE)` невозможен.

`FileStorageService` (единственный класс, работающий с диском):

```java
@Service
public class FileStorageService {
    /** Читает поток до конца во временный файл, затем атомарно переносит в постоянное место.
        Возвращает фактически записанное число байт. При любой ошибке временный файл удаляется. */
    public long store(UUID ownerId, UUID nodeId, InputStream in) throws IOException { ... }

    public InputStream open(UUID ownerId, UUID nodeId) throws IOException { ... }

    public void delete(UUID ownerId, UUID nodeId) throws IOException { ... }

    public void deleteAll(UUID ownerId, Collection<UUID> nodeIds) { ... }   // ошибки логирует, не бросает
}
```

### 5.5. Загрузка, скачивание, удаление

**Загрузка:** `PUT /api/v1/nodes/{folderId}/files?name=report.pdf`, тело запроса — байты файла, `Content-Type: application/octet-stream`, заголовок `Content-Length` обязателен.

Порядок действий в `NodeService.uploadFile`:
1. Нет `Content-Length` → `411 CONTENT_LENGTH_REQUIRED`.
2. Проверить, что `folderId` — папка текущего пользователя, имя валидно и не занято в этой папке.
3. `used_bytes + Content-Length > quota_bytes` → `413 QUOTA_EXCEEDED` — ещё до чтения тела.
4. Сгенерировать `nodeId`, вызвать `FileStorageService.store(ownerId, nodeId, requestInputStream)`.
5. Если записано не столько байт, сколько объявлено, — удалить файл, `400 UPLOAD_INCOMPLETE`.
6. В одной транзакции: вставить строку `nodes` (size = фактический размер), `used_bytes += size`.
7. Если транзакция не прошла (например, кто-то параллельно создал файл с тем же именем) — удалить файл с диска, вернуть ошибку.

Почему сырой поток, а не multipart: квота проверяется до записи первого байта; на сервере поток идёт напрямую на диск без буферизации; на клиенте прогресс считается тривиально обёрткой над `BodyPublishers.ofFile`. `mime_type` определяется по расширению имени (`Files.probeContentType`), при неудаче — `application/octet-stream`.

**Скачивание:** `GET /api/v1/nodes/{id}/content` → `StreamingResponseBody`, заголовки `Content-Length`, `Content-Type`, `Content-Disposition: attachment; filename*=UTF-8''<url-encoded name>`.

**Удаление:** `DELETE /api/v1/nodes/{id}`. В транзакции: собрать поддерево, удалить строки, уменьшить `used_bytes`. После успешного коммита — `FileStorageService.deleteAll`. Если файл на диске удалить не удалось, это логируется, но операция считается успешной: запись в базе важнее, осиротевший файл — только потерянное место. Ответ `204`.

### 5.6. Ошибки

Все ошибки — в формате Problem Details (RFC 9457, в Spring это класс `ProblemDetail`) с дополнительным полем `code` из перечисления `ErrorCode` (в `storage-api`):

| Код | HTTP | Когда |
|---|---|---|
| `VALIDATION_FAILED` | 400 | не прошла валидация DTO; в `errors` — список полей |
| `UPLOAD_INCOMPLETE` | 400 | получено меньше байт, чем в `Content-Length` |
| `AUTH_INVALID_CREDENTIALS` | 401 | неверный email или пароль |
| `AUTH_TOKEN_INVALID` | 401 | JWT не проходит проверку подписи или отозван |
| `AUTH_TOKEN_EXPIRED` | 401 | JWT истёк — клиент делает refresh |
| `NODE_NOT_FOUND` | 404 | узла нет или он принадлежит другому пользователю |
| `SHARE_NOT_FOUND` | 404 | ссылки нет или она истекла (v1) |
| `NODE_NAME_CONFLICT` | 409 | в этой папке уже есть узел с таким именем |
| `USER_EMAIL_TAKEN` | 409 | email уже зарегистрирован |
| `NODE_CYCLE` | 409 | попытка переместить папку в саму себя или в своего потомка |
| `NODE_NOT_A_FOLDER` | 409 | родитель или цель перемещения — файл |
| `NODE_NAME_INVALID` | 422 | имя пустое, длиннее 255 символов, содержит `/`, `\`, управляющие символы, равно `.` или `..` |
| `CONTENT_LENGTH_REQUIRED` | 411 | загрузка без `Content-Length` |
| `QUOTA_EXCEEDED` | 413 | файл не помещается в квоту |
| `SHARE_PASSWORD_REQUIRED` | 401 | ссылка защищена паролем (v1) |
| `INTERNAL_ERROR` | 500 | всё остальное; stacktrace — только в лог сервера |

Клиент реагирует на `code`, а не на текст сообщения.

---

## 6. Контракт API v1

Правило: сначала эндпоинт появляется в этой таблице, потом реализуется на сервере, потом `docs/openapi.yaml` перегенерируется и коммитится. Клиент пишется по таблице и по `openapi.yaml`, не дожидаясь готовности сервера.

| Метод и путь | Назначение | Тело / ответ | Auth |
|---|---|---|---|
| `POST /api/v1/auth/register` | регистрация | `RegisterRequest` → `TokenPair` | — |
| `POST /api/v1/auth/login` | вход | `LoginRequest` → `TokenPair` | — |
| `POST /api/v1/auth/refresh` | новая пара токенов; старый refresh отзывается | `RefreshRequest` → `TokenPair` | — |
| `POST /api/v1/auth/logout` | отзыв refresh-токена (работает и с истёкшим access-токеном) | `RefreshRequest` → `204` | — |
| `GET /api/v1/me` | профиль, квота, занято | → `UserDto` | JWT |
| `GET /api/v1/nodes/root` | корневая папка (создаётся при первом вызове) | → `NodeDto` | JWT |
| `GET /api/v1/nodes/{id}` | узел и путь до корня | → `NodeWithPathDto` | JWT |
| `GET /api/v1/nodes/{id}/children?page=&size=` | содержимое папки: сначала папки, потом файлы, по имени | → `PageDto<NodeDto>` | JWT |
| `POST /api/v1/nodes` | создать папку | `CreateFolderRequest` → `NodeDto` (201) | JWT |
| `PUT /api/v1/nodes/{folderId}/files?name=` | загрузить файл | octet-stream → `NodeDto` (201) | JWT |
| `GET /api/v1/nodes/{id}/content` | скачать файл | → octet-stream | JWT |
| `PATCH /api/v1/nodes/{id}` | переименовать и/или переместить | `UpdateNodeRequest` → `NodeDto` | JWT |
| `DELETE /api/v1/nodes/{id}` | удалить безвозвратно (папку — с содержимым) | → `204` | JWT |
| `GET /api/v1/search?q=&page=&size=` | поиск по имени (v1) | → `PageDto<NodeDto>` | JWT |
| `POST /api/v1/shares` | создать ссылку (v1) | `CreateShareRequest` → `ShareLinkDto` (201) | JWT |
| `GET /api/v1/shares` | мои ссылки (v1) | → `List<ShareLinkDto>` | JWT |
| `DELETE /api/v1/shares/{id}` | отозвать ссылку (v1) | → `204` | JWT |
| `GET /public/{token}` | метаданные файла по ссылке (v1) | → `NodeDto` | — |
| `GET /public/{token}/content?password=` | скачать по ссылке (v1) | → octet-stream | — |
| `GET /actuator/health` | healthcheck | | — |

DTO в `storage-api` (все — `record`, поля именно такие):

```java
record RegisterRequest(String email, String password, String displayName)
record LoginRequest(String email, String password)
record RefreshRequest(String refreshToken)
record TokenPair(String accessToken, String refreshToken)
record UserDto(UUID id, String email, String displayName, long quotaBytes, long usedBytes)

enum NodeType { FILE, FOLDER }
record NodeDto(UUID id, UUID parentId, String name, NodeType type,
               long sizeBytes, String mimeType, Instant createdAt, Instant updatedAt)
record NodeWithPathDto(NodeDto node, List<NodeDto> path)      // path — от корня до родителя включительно
record CreateFolderRequest(UUID parentId, String name)
record UpdateNodeRequest(String name, UUID parentId)           // любое из полей может быть null — «не менять»
record PageDto<T>(List<T> items, int page, int size, long total)

record CreateShareRequest(UUID nodeId, Instant expiresAt, String password)   // v1
record ShareLinkDto(UUID id, UUID nodeId, String token, Instant expiresAt,
                    boolean passwordProtected, long downloadCount, Instant createdAt)   // v1

enum ErrorCode { ... таблица из 5.6 ... }
```

---

## 7. Клиент (JavaFX)

### 7.1. Пакеты

```
edu.cloudstorage.client
├── app/         Main, AppContext (держит StorageApi, Session, ExecutorService), SceneRouter
├── api/         StorageApi (интерфейс), HttpStorageApi, FakeStorageApi, ApiException, NetworkException
├── session/     Session (текущий пользователь и токены), SessionStore (~/.cloudstorage/), ClientConfig
├── viewmodel/   LoginViewModel, BrowserViewModel, TransfersViewModel, ShareViewModel (v1)
├── view/        FXML-файлы и контроллеры: LoginController, MainController, ...
├── transfer/    TransferManager, UploadTask, DownloadTask, TransferItem
└── util/        ErrorMessages (ErrorCode → текст), SizeFormat, Dialogs
```

### 7.2. Правила, которые нельзя нарушать

- `StorageApi` — интерфейс с методом на каждый эндпоинт из раздела 6. `HttpStorageApi` — реальная реализация, `FakeStorageApi` — in-memory реализация для разработки UI до готовности сервера и для тестов ViewModel.
- Любой вызов `StorageApi` — только в фоновом потоке. ViewModel получает через конструктор два `Executor`: фоновый (пул из `AppContext`) и UI (`Platform::runLater`). В тестах оба — `Runnable::run`, поэтому ViewModel тестируется без запуска JavaFX. Передачи файлов (T-15) — на `javafx.concurrent.Task`.
- UI обновляется только из FX-потока: через свойства `Task` (`progress`, `message`, `value`, `onSucceeded`, `onFailed`) либо `Platform.runLater`.
- `ViewModel` не импортирует `javafx.scene.*` — только `javafx.beans.property.*` и `javafx.collections.*`. Поэтому ViewModel тестируется обычным JUnit без окон.
- Контроллер FXML не вызывает `StorageApi` — только ViewModel. Контроллер = биндинги и обработчики событий.
- `HttpStorageApi` превращает Problem Details в `ApiException(ErrorCode, detail)`, ошибки соединения — в `NetworkException`. На `401 AUTH_TOKEN_EXPIRED` один раз вызывает refresh и повторяет запрос; если refresh не удался — очищает сессию и через `SceneRouter` показывает окно входа.

### 7.3. Сессия и настройки

Access-токен живёт только в памяти. Refresh-токен — в `~/.cloudstorage/session.json`, адрес сервера — в `~/.cloudstorage/config.properties` (права на файлы 600, там, где ОС это поддерживает). При старте клиент пробует refresh; если удачно — сразу главное окно, иначе — окно входа.

### 7.4. Передачи

`TransferManager` держит очередь, одновременно выполняется не более 2 задач. `UploadTask extends Task<NodeDto>`: `BodyPublisher`-обёртка над `BodyPublishers.ofFile`, считающая отправленные байты и вызывающая `updateProgress`. `DownloadTask extends Task<Path>`: `HttpResponse<InputStream>`, копирование блоками по 64 КБ во временный файл рядом с целевым, по завершении — переименование; прогресс по `Content-Length`. Отмена — `Task.cancel()` закрывает поток.

### 7.5. Сборка

`javafx-maven-plugin`: `mvn -pl storage-client javafx:run`. Инсталлятор — `jpackage` (v1, T-23).

---

## 8. Развёртывание

### 8.1. Этап 1 (сейчас): всё на одном компьютере

`docker compose up -d` в каталоге `deploy/` поднимает Postgres и сервер; клиент подключается к `http://localhost:8080`. Во время работы над сервером его удобнее запускать из IDEA (`spring-boot:run`), а в compose оставить только Postgres: `docker compose up -d postgres`. Оба участника делают это у себя независимо — общий сервер для разработки не нужен.

### 8.2. Этап 2 (v1, T-22): отдельный ноутбук как сервер

- ОС — Ubuntu Server 24.04 LTS (без графики, ставится за 15 минут). Docker Engine из официального репозитория Docker.
- `git clone` репозитория, `deploy/.env` с настоящими секретами, `docker compose up -d`. `restart: unless-stopped` в compose — контейнеры сами поднимаются после перезагрузки.
- Чтобы ноутбук не засыпал при закрытой крышке: в `/etc/systemd/logind.conf` строка `HandleLidSwitch=ignore`, затем `sudo systemctl restart systemd-logind`.
- Файлы пользователей физически лежат в `deploy/data/files/` на этом ноутбуке (bind mount, см. compose ниже). Резервная копия = копия этого каталога плюс `pg_dump`.

### 8.3. Доступ из любой точки мира

**Вариант А — Tailscale (рекомендуется, делаем в T-22).** Tailscale — это VPN, который ставится на сервер и на компьютеры клиентов; после входа в одну учётную запись все устройства видят друг друга по приватным адресам `100.x.y.z`, из любой сети, без настройки роутера и без белого IP. Трафик внутри зашифрован самим VPN. Бесплатный тариф — до 100 устройств. Клиент подключается к `http://100.x.y.z:8080` (или по имени `http://имя-ноутбука:8080` через MagicDNS). Порт 8080 наружу в интернет не открыт вообще.

Ограничение: подключиться может только тот, у кого установлен Tailscale и кто добавлен в вашу сеть. Для двух разработчиков и защиты — это ровно то, что нужно.

**Вариант Б — публичный доступ.** Проброс порта на домашнем роутере, домен (бесплатный динамический DNS вроде DuckDNS), reverse proxy Caddy с сертификатом Let's Encrypt. Нужен белый IP от провайдера (у домашних тарифов часто его нет или он платный) и обязателен TLS (раздел 9). Делаем только если понадобится доступ людям без Tailscale — например, публичные ссылки на файлы для посторонних. Пока не в плане.

### 8.4. `deploy/docker-compose.yml`

```yaml
services:
  postgres:
    image: postgres:17
    environment:
      POSTGRES_DB: storage
      POSTGRES_USER: storage
      POSTGRES_PASSWORD: ${POSTGRES_PASSWORD}
    volumes:
      - pgdata:/var/lib/postgresql/data
    ports:
      - "127.0.0.1:5432:5432"        # для IDEA и psql с этого же компьютера; наружу не публикуется
    healthcheck:
      test: [ "CMD-SHELL", "pg_isready -U storage -d storage" ]
      interval: 5s
      timeout: 3s
      retries: 10
    restart: unless-stopped

  server:
    build:
      context: ../../../../..
      dockerfile: deploy/Dockerfile.server
    image: cloud-storage/server:dev
    environment:
      SPRING_DATASOURCE_URL: jdbc:postgresql://postgres:5432/storage
      SPRING_DATASOURCE_USERNAME: storage
      SPRING_DATASOURCE_PASSWORD: ${POSTGRES_PASSWORD}
      STORAGE_ROOT: /data
      STORAGE_JWT_SECRET: ${JWT_SECRET}           # не короче 32 байт
      STORAGE_DEFAULT_QUOTA_BYTES: "5368709120"   # 5 GiB на нового пользователя
    volumes:
      - ./data:/data                # файлы пользователей видны прямо на сервере в deploy/data/files/
    ports:
      - "8080:8080"
    depends_on:
      postgres:
        condition: service_healthy
    restart: unless-stopped

volumes:
  pgdata:
```

`deploy/.env.example`:

```
POSTGRES_PASSWORD=change-me
JWT_SECRET=change-me-to-a-random-string-of-at-least-32-bytes
```

Контейнер сервера работает от root, поэтому файлы в `deploy/data/` на хосте будут принадлежать root — для курсового это допустимо, для просмотра использовать `sudo ls`.

### 8.5. `deploy/Dockerfile.server`

```dockerfile
# Стадия 1: сборка. Сначала копируем только POM-ы, чтобы слой с зависимостями кешировался.
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /src
COPY pom.xml .
COPY storage-api/pom.xml storage-api/
COPY storage-server/pom.xml storage-server/
COPY storage-client/pom.xml storage-client/
RUN mvn -B -q -pl storage-server -am dependency:go-offline
COPY storage-api storage-api
COPY storage-server storage-server
RUN mvn -B -q -pl storage-server -am -DskipTests package

# Стадия 2: только JRE и готовый jar.
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /src/storage-server/target/storage-server-*.jar app.jar
RUN mkdir -p /data/files /data/tmp
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "app.jar"]
```

POM клиента копируется в образ, потому что родительский POM перечисляет все модули и Maven должен их прочитать, хотя собираются только `storage-api` и `storage-server`.

Команды (одинаковы в PowerShell и bash, кроме `cp`):

```
cd deploy
cp .env.example .env               # PowerShell: Copy-Item .env.example .env
docker compose up -d --build
docker compose logs -f server
docker compose down                # добавить -v, чтобы удалить и базу; файлы в ./data останутся
```

---

## 9. TLS: что это, когда обязателен, как включить

**Что это.** HTTPS — это HTTP внутри зашифрованного TLS-соединения. Без TLS всё, что ходит между клиентом и сервером, — пароль при входе, токены, содержимое файлов — передаётся открытым текстом. Любой, кто находится на пути трафика (владелец Wi-Fi в кафе, провайдер, сосед в той же сети), может это прочитать и подменить. TLS решает две задачи: шифрует трафик и подтверждает клиенту, что он говорит именно с вашим сервером, а не с подставным (для этого нужен сертификат).

**Когда не нужен.** Пока клиент и сервер на одном компьютере (этап 1) — трафик не покидает машину. Пока доступ идёт через Tailscale/WireGuard (вариант А) — VPN сам шифрует и проверяет подлинность узлов, второй слой шифрования ничего не добавляет.

**Когда обязателен.** В тот момент, когда порт сервера открывается в интернет напрямую (вариант Б). Без TLS публиковать сервер с паролями нельзя — это не «желательно», а требование, которое зададут на защите.

**Как включить, если дойдёт до варианта Б.** Перед сервером ставится reverse proxy Caddy: он принимает HTTPS на 443, сам получает и обновляет бесплатный сертификат Let's Encrypt (нужен только домен, указывающий на ваш IP) и передаёт запросы серверу по HTTP внутри Docker-сети. В коде сервера и клиента ничего не меняется — клиент просто подключается к `https://имя.duckdns.org`; сертификату Let's Encrypt JDK доверяет из коробки. Добавление в compose:

```yaml
  caddy:
    image: caddy:2
    ports:
      - "80:80"
      - "443:443"
    volumes:
      - ./Caddyfile:/etc/caddy/Caddyfile
      - caddy_data:/data
    depends_on:
      - server
    restart: unless-stopped
```

`deploy/Caddyfile`:

```
имя.duckdns.org {
    reverse_proxy server:8080
}
```

При этом порт `8080:8080` у сервиса `server` убирается, чтобы снаружи был доступен только Caddy.

Самоподписанный сертификат (без домена) не рассматриваем: тогда каждому клиенту нужно вручную добавлять ваш корневой сертификат в доверенные, и на защите это выглядит как костыль.

---

## 10. Безопасность — минимальный обязательный набор

- Пароли — bcrypt (`BCryptPasswordEncoder`, стоимость 10). Минимальная длина пароля — 8 символов.
- JWT HS256, секрет не короче 32 байт, только из переменной окружения. Access — 15 минут. Refresh — 30 дней, в базе хранится SHA-256 от токена, а не сам токен. Ротация: использованный refresh отзывается, при повторном использовании отозванного отзываются все токены пользователя (признак кражи).
- Каждая операция над узлом проверяет владельца в service. Чужой узел — `404`, не `403`.
- Имя узла проверяется `NameValidator` (правила — в `NODE_NAME_INVALID`). Имя никогда не используется как путь на диске.
- Секреты только в `deploy/.env`, который в `.gitignore`. В репозитории — `.env.example` с заглушками.
- В логах не печатаются пароли, токены и содержимое файлов.
- Публичные эндпоинты `/public/**` (v1) отдают только явно расшаренные файлы, проверяют срок и пароль.
- Сервер не публикуется в интернет напрямую без TLS (раздел 9).

---

## 11. Тесты и CI

**Сервер.** Unit-тесты service-слоя с Mockito там, где логика нетривиальна (`NameValidator`, проверка цикла при перемещении, ротация refresh-токенов). Интеграционные — `@SpringBootTest` + MockMvc на Postgres из Testcontainers (Docker должен быть запущен на машине). Обязательный сквозной сценарий:

регистрация → вход → `/me` → корень → создать папку → загрузить файл → скачать (байты совпадают) → переименовать → переместить → удалить папку (файл исчез с диска, `used_bytes` уменьшился)

плюс негативные: чужой узел → 404; дубликат имени → 409; перемещение папки в потомка → 409; превышение квоты → 413; загрузка без `Content-Length` → 411; повторное использование refresh → все токены отозваны.

**Клиент.** Тесты ViewModel на `FakeStorageApi` (обычный JUnit, без JavaFX Toolkit). `HttpStorageApi` тестируется против встроенного `com.sun.net.httpserver.HttpServer` из JDK, который отдаёт заранее заданные ответы (в том числе Problem Details), — без внешних библиотек.

**CI (GitHub Actions).** На каждый push и pull request в `dev` и `main`: `actions/setup-java` (Temurin 21, кеш Maven) → `mvn -B verify` из корня (Testcontainers работает на `ubuntu-latest`, Docker там есть) → `docker build -f deploy/Dockerfile.server .`. Красный CI в `main` не мерджится.

---

## 12. План работ по задачам

Разделение: **A — сервер** (Spring, БД, диск, безопасность, развёртывание), **B — клиент** (JavaFX, ViewModel, передачи). Общие вещи — `storage-api` и этот документ — правятся только по договорённости обоих.

Ключ к параллельности: контракт (раздел 6) и `FakeStorageApi`. B пишет весь клиент против интерфейса `StorageApi` и проверяет на фейке, не дожидаясь сервера; когда сервер готов, переключается на `HttpStorageApi` — меняется одна строка в `AppContext`.

### 12.1. Дорожки по неделям

| Неделя | A (сервер) | B (клиент) | Контрольная точка |
|---|---|---|---|
| 1 | T-00, T-01, T-02, T-03 | T-00, T-02 (ревью), T-06 | `mvn verify` зелёный, окно клиента открывается |
| 2 | T-04, T-05 | T-07 | |
| 3 | T-09 | T-08 | **M0**: клиент логинится в сервер из compose |
| 4–5 | T-10, T-11 | T-13, T-14 (на фейке) | |
| 6 | T-12 | T-15 | |
| 7 | багфикс по результатам B | T-16, затем T-17 вместе | **M1 / MVP**: сквозной сценарий из раздела 11 проходит руками |
| 8 | T-18, T-20 | T-19, T-21 | |
| 9 | T-22 | T-23 | |
| 10 | буфер | T-24 вместе | **M2 / v1**: демонстрация записана, тег `v1.0` |

Сроки — ориентир; важен порядок. Следующая контрольная точка не начинается, пока предыдущая не пройдена.

### 12.2. Задачи

Формат: кто · зависит от · что сделать · готово, когда. Каждая задача — отдельная ветка `feature/...` от `dev` и один PR в `dev`; ревью делает второй участник.

---

**T-00 · оба · Старт репозитория** — зависит от: —

Что сделать: создать репозиторий на GitHub; ветки `main` и `dev`; настроить защиту `main` (только через PR); `.gitignore` для Java, Maven, IDEA, `deploy/.env`, `deploy/data/`; `README.md` с одним абзацем и ссылкой на `docs/ARCHITECTURE.md`; положить этот документ в `docs/`.

Готово, когда: оба сделали по коммиту в `dev` и видят коммиты друг друга.

---

**T-01 · A · Каркас Maven** — зависит от: T-00

Что сделать: родительский `pom.xml` (`packaging pom`, `<java.version>21</java.version>`, модули `storage-api`, `storage-server`, `storage-client`; в `dependencyManagement` — импорт BOM `spring-boot-dependencies` 4.1.x, `javafx-controls`/`javafx-fxml` 21.0.x, `jjwt` 0.12.x, `springdoc-openapi-starter-webmvc-ui`, `testcontainers` BOM). `storage-api`: пустой пакет с одним классом-константой `ApiPaths` (`"/api/v1"`). `storage-server`: класс `StorageServerApplication`, стартеры web + actuator, `application.yml` с `server.port=8080`. `storage-client`: класс `Main` с пустым окном 900×600 «Cloud Storage», `javafx-maven-plugin`.

Готово, когда: `mvn -B verify` из корня зелёный; `mvn -pl storage-server spring-boot:run` → `curl localhost:8080/actuator/health` отвечает `{"status":"UP"}`; `mvn -pl storage-client javafx:run` открывает окно.

---

**T-02 · оба (пишет A, ревью B) · storage-api v1** — зависит от: T-01

Что сделать: все `record` и оба `enum` из раздела 6 ровно с теми полями; `ErrorCode` со всеми кодами из 5.6 и полем `httpStatus`. Никаких зависимостей у модуля, кроме JDK.

Готово, когда: модуль компилируется; PR одобрен B; изменения контракта после этого — только правкой раздела 6 и отдельным PR в `storage-api`.

---

**T-03 · A · Postgres в compose + Flyway** — зависит от: T-01

Что сделать: `deploy/docker-compose.yml` (пока только `postgres`), `.env.example`; в сервер — стартеры `data-jpa`, `flyway`, драйвер `postgresql`; `application.yml`: datasource из переменных окружения со значениями по умолчанию для локального запуска (`localhost:5432`, `storage`/`storage`), `spring.jpa.hibernate.ddl-auto=validate`, `spring.jpa.open-in-view=false`; `V1__users_and_tokens.sql` — таблицы `users` и `refresh_tokens` из 5.3.

Готово, когда: `docker compose up -d postgres` → healthy; сервер стартует из IDEA и в `flyway_schema_history` появилась `V1`; ещё раз запустить — миграция не применяется повторно.

---

**T-04 · A · Регистрация, вход, токены** — зависит от: T-02, T-03

Что сделать: сущности `User`, `RefreshToken` и репозитории; `PasswordEncoder` bcrypt; `JwtService` (HS256, claim `sub` = id пользователя, `exp` = +15 мин, секрет из `storage.jwt.secret`); `AuthService`: `register` (проверка уникальности email → `USER_EMAIL_TAKEN`, квота по умолчанию из `storage.default-quota-bytes`), `login`, `refresh` с ротацией и обнаружением повторного использования, `logout`; `SecurityConfig`: stateless, `permitAll` для `/api/v1/auth/**`, `/actuator/health`, `/swagger-ui/**`, `/v3/api-docs/**`, `/public/**`, всё остальное — только с JWT; `JwtAuthFilter`; аннотация или резолвер `@CurrentUser`; `AuthController` (4 эндпоинта) и `MeController` (`GET /me`).

Готово, когда: через `curl` проходит: register → login → `/me` с токеном → refresh → старый refresh отклонён → logout. Интеграционные тесты (Testcontainers) на: успешную регистрацию, дубликат email, неверный пароль, `/me` без токена → 401, ротацию refresh, повторное использование refresh → все токены пользователя отозваны.

---

**T-05 · A · Swagger и формат ошибок** — зависит от: T-04

Что сделать: springdoc с bearer-схемой (кнопка Authorize в Swagger UI); `ApiExceptionHandler` (`@RestControllerAdvice`): доменные исключения → `ProblemDetail` с полем `code`; `MethodArgumentNotValidException` → `VALIDATION_FAILED` с полем `errors` (список `{field, message}`); необработанное исключение → `INTERNAL_ERROR` без stacktrace в ответе, с записью в лог. Команда экспорта контракта в `README.md`: `curl -s localhost:8080/v3/api-docs.yaml > docs/openapi.yaml`.

Готово, когда: в Swagger UI можно зарегистрироваться, залогиниться, авторизоваться и вызвать `/me`; `docs/openapi.yaml` в репозитории; ошибка неверного пароля выглядит как `{"status":401,"code":"AUTH_INVALID_CREDENTIALS","detail":"..."}`.

---

**T-06 · B · Каркас клиента** — зависит от: T-01

Что сделать: `AppContext` (создаёт `StorageApi`, `Session`, `ExecutorService` из фиксированного пула на 4 потока); `SceneRouter` с методами `showLogin()`, `showMain()`; `login.fxml` (email, пароль, адрес сервера, кнопки «Войти»/«Зарегистрироваться», строка ошибки, индикатор занятости) и `main.fxml` (меню, слева `TreeView`, справа `TableView`, снизу панель передач и строка состояния — пока пустые); контроллеры с `@FXML`-полями без логики.

Готово, когда: клиент открывается на окне входа, кнопка «Войти» (пока без сервера) переключает на главное окно, «Выйти» — обратно.

---

**T-07 · B · StorageApi, HttpStorageApi, FakeStorageApi** — зависит от: T-02, T-06

Что сделать: интерфейс `StorageApi` с методом на каждый эндпоинт раздела 6 (в том числе `InputStream download(UUID id)` и `NodeDto upload(UUID folderId, String name, Path file, LongConsumer progress)`); `HttpStorageApi`: базовый URL из `ClientConfig`, Jackson 3, заголовок `Authorization: Bearer`, разбор Problem Details → `ApiException(ErrorCode, detail)`, `IOException` → `NetworkException`, авто-refresh при `AUTH_TOKEN_EXPIRED` с одним повтором; `Session` + `SessionStore` (`~/.cloudstorage/session.json`, `config.properties`); `FakeStorageApi`: пользователи и дерево в памяти, `upload`/`download` работают с реальными файлами во временном каталоге.

Готово, когда: unit-тесты `HttpStorageApi` против `com.sun.net.httpserver.HttpServer`: успешный login, Problem Details → правильный `ErrorCode`, 401 → refresh → повтор; `FakeStorageApi` проходит тот же набор тестов, что и контракт (регистрация, папки, upload/download).

---

**T-08 · B · Экраны входа и регистрации** — зависит от: T-07, T-04 (для проверки на живом сервере)

Что сделать: `LoginViewModel` (свойства `email`, `password`, `displayName`, `serverUrl`, `busy`, `error`; команды `login()`, `register()` через `Task`; при успехе — сохранить сессию, `SceneRouter.showMain()`); `ErrorMessages`: `ErrorCode` → текст по-русски; в главном окне — email и «занято X из Y» в строке состояния по данным `/me`.

Готово, когда: клиент регистрируется и входит на сервер из T-04, показывает email; при неверном пароле — понятный текст; при недоступном сервере — «Сервер недоступен», не stacktrace.

---

**T-09 · A · CI и Docker-образ сервера** — зависит от: T-05

Что сделать: `deploy/Dockerfile.server` из 8.5; сервис `server` в compose из 8.4; `.github/workflows/ci.yml` из раздела 11.

Готово, когда: `docker compose up -d --build` поднимает базу и сервер, `/actuator/health` UP из контейнера; workflow зелёный на PR в `dev`; бейдж в `README.md`.

**Контрольная точка M0:** клиент B входит в сервер, запущенный в compose.

---

**T-10 · A · Дерево папок** — зависит от: T-05

Что сделать: `V2__nodes.sql`; сущность `Node`, `NodeType`, `NodeRepository` (в том числе нативные запросы с `WITH RECURSIVE`: путь до корня, все id поддерева, проверка «является ли X потомком Y»); `NameValidator`; `NodeService`: `getRoot` (ленивое создание), `get` (с путём), `children` (постранично, сначала папки, потом файлы, по имени без учёта регистра), `createFolder`, `update` (переименование и/или перемещение: цель — папка того же владельца, не потомок, имя свободно), `delete` для папок без файлов (полное удаление — в T-11); `NodeController` для `root`, `{id}`, `children`, `POST`, `PATCH`, `DELETE`.

Готово, когда: интеграционные тесты: вложенные папки, дубликат имени → 409, невалидное имя → 422, перемещение в потомка → 409, перемещение в файл → 409, чужой узел → 404, путь до корня правильный.

---

**T-11 · A · Файлы: загрузка, скачивание, удаление, квота** — зависит от: T-10

Что сделать: `StorageProperties` (`storage.root`); `FileStorageService` по 5.4; в `NodeService`: `uploadFile` по алгоритму 5.5 (с проверкой квоты и обновлением `used_bytes`), `download`, полное `delete` с рекурсией и удалением файлов после коммита; `NodeController`: `PUT .../files`, `GET .../content`.

Готово, когда: интеграционные тесты: upload → download, байты совпадают; `used_bytes` растёт и уменьшается; квота → 413; без `Content-Length` → 411; удаление папки удаляет файлы поддерева с диска. Ручной тест памяти: сервер запущен с `-Xmx256m`, `curl -T big.bin` файла на 1 ГБ проходит.

---

**T-12 · A · Сквозной тест и обновление контракта** — зависит от: T-11

Что сделать: один интеграционный тест на весь сценарий из раздела 11; перегенерировать `docs/openapi.yaml`; в `README.md` — `curl`-сценарий для проверки сервера руками.

Готово, когда: тест зелёный в CI; `openapi.yaml` соответствует коду.

---

**T-13 · B · Проводник** — зависит от: T-08

Что сделать: `BrowserViewModel`: `currentFolder`, `path` (хлебные крошки), `children` (`ObservableList<NodeDto>`), `loading`, `error`; команды `openFolder(id)`, `refresh()`, `goUp()`. `MainController`: слева `TreeView<NodeDto>` только с папками, дети подгружаются при раскрытии; справа `TableView<NodeDto>` — колонки «Имя» (с иконкой папка/файл), «Размер» (`SizeFormat`, у папок пусто), «Изменён»; двойной клик по папке — открыть; хлебные крошки над таблицей; F5 — обновить.

Готово, когда: на `FakeStorageApi` навигация по дереву работает; на живом сервере (T-10) видны созданные через Swagger папки.

---

**T-14 · B · Операции над узлами** — зависит от: T-13

Что сделать: контекстное меню и кнопки панели: «Новая папка» (диалог имени), «Переименовать», «Переместить» (диалог с деревом папок для выбора цели), «Удалить» (подтверждение с текстом «Будет удалено безвозвратно», для папки — «вместе со всем содержимым»); после операции — `refresh()` текущей папки и обновление дерева; ошибка → `Alert` с текстом из `ErrorMessages`.

Готово, когда: все четыре операции работают на живом сервере, включая ошибки 409/422 с понятным текстом.

---

**T-15 · B · Передачи** — зависит от: T-13, T-11 (для проверки на живом сервере)

Что сделать: `TransferManager` (очередь, не более 2 одновременно, `ObservableList<TransferItem>`); `UploadTask`, `DownloadTask` по 7.4; в `HttpStorageApi` — потоковые реализации `upload`/`download`; UI: кнопка «Загрузить» (`FileChooser` с множественным выбором), drag-and-drop файлов из ОС на таблицу, «Скачать» в контекстном меню (`FileChooser` сохранения); панель передач: имя, направление, `ProgressBar`, статус, кнопка отмены; после завершения загрузки — `refresh()`.

Готово, когда: файл 1 ГБ загружается и скачивается с прогрессом; клиент запущен с `-Xmx256m` и не падает; отмена прерывает передачу, на сервере не остаётся узла.

---

**T-16 · B · Квота, настройки, «запомнить меня»** — зависит от: T-08

Что сделать: индикатор занятого места в строке состояния (`ProgressBar` + «X из Y»), обновляется после загрузки и удаления; диалог настроек (адрес сервера); флажок «Запомнить меня» на входе → refresh-токен сохраняется; при старте — авто-вход через refresh; «Выйти» — `logout` на сервере и очистка `session.json`.

Готово, когда: перезапуск клиента не требует повторного входа; после «Выйти» — требует.

---

**T-17 · оба · Интеграция MVP** — зависит от: T-12, T-14, T-15, T-16

Что сделать: на одном компьютере поднять полный compose и оба клиента (два пользователя); пройти руками сквозной сценарий из раздела 11; завести issue на каждую найденную проблему и закрыть; слить `dev` → `main`, тег `v0.1-mvp`.

Готово, когда: тег стоит; сценарий проходит без ошибок в консоли клиента и сервера.

**Контрольная точка M1 / MVP.**

---

**T-18 · A · Публичные ссылки** — зависит от: T-12

Что сделать: `V3__share_links.sql`; `ShareLink`, `ShareService` (`create`: токен — 32 случайных байта в base64url, пароль — bcrypt; `list`, `revoke`), `ShareController`; `PublicController`: `GET /public/{token}` и `/content` — проверка срока и пароля (`SHARE_NOT_FOUND`, `SHARE_PASSWORD_REQUIRED`), инкремент `download_count`. Удаление узла удаляет его ссылки (`ON DELETE CASCADE`).

Готово, когда: тесты: создание, скачивание без пароля, с паролем, просроченная → 404, отозванная → 404.

---

**T-19 · B · Диалог «Поделиться»** — зависит от: T-14, T-18

Что сделать: пункт «Поделиться» у файла: диалог со сроком (без срока / 1 день / 7 дней / 30 дней) и необязательным паролем; результат — ссылка `http://<сервер>/public/<token>` с кнопкой «Скопировать»; окно «Мои ссылки» со списком и кнопкой «Отозвать».

Готово, когда: ссылка, созданная в клиенте, открывается в браузере и скачивает файл.

---

**T-20 · A · Поиск** — зависит от: T-12

Что сделать: `GET /search?q=` — `ILIKE %q%` по `name` в пределах владельца, постранично, папки первыми. Индекс по `(owner_id, lower(name))` по желанию.

Готово, когда: тест: поиск находит вложенный файл, не находит чужой.

---

**T-21 · B · Поле поиска** — зависит от: T-13, T-20

Что сделать: поле поиска в панели; результаты — в той же таблице с хлебной крошкой «Результаты поиска: …»; двойной клик по результату открывает его папку.

Готово, когда: работает на живом сервере.

---

**T-22 · A · Сервер на отдельном ноутбуке + Tailscale** — зависит от: T-17

Что сделать: установить Ubuntu Server и Docker на ноутбук, выполнить 8.2; поставить Tailscale на ноутбук и на компьютеры обоих участников; написать `deploy/README.md` — пошагово, с командами, включая резервное копирование (`pg_dump` + копия `deploy/data/files`).

Готово, когда: клиент с другого компьютера из другой сети (мобильный интернет) входит на сервер по адресу `100.x.y.z:8080` и скачивает файл.

---

**T-23 · B · Инсталлятор клиента** — зависит от: T-17

Что сделать: `jpackage` через `javafx-maven-plugin` или `jpackage`-плагин: установщик для Windows (`.msi` или `.exe`); в `README.md` — команда сборки.

Готово, когда: установщик ставится на чистую машину без JDK, клиент запускается и входит на сервер.

---

**T-24 · оба · Демонстрация v1** — зависит от: T-19, T-21, T-22, T-23

Что сделать: сценарий демонстрации на защите (список шагов, 5–7 минут); прогон; `dev` → `main`, тег `v1.0`.

**Контрольная точка M2 / v1.**

---

## 13. Точки расширения (не реализуются сейчас)

Что уже заложено и что придётся добавить, если дойдём:

| Расширение | Что заложено сейчас | Что добавится |
|---|---|---|
| Загрузка по чанкам с возобновлением | эндпоинт потоковой загрузки не меняется; `FileStorageService` — единственное место записи на диск | новые эндпоинты `POST /uploads` (сессия), `PUT /uploads/{id}/parts/{n}`, `POST /uploads/{id}/complete`; таблица `upload_sessions`; в `FileStorageService` — сборка частей в `/data/tmp/<id>/` |
| Папка синхронизации | у каждого узла есть `updated_at`; все изменения проходят через `NodeService` — одно место, куда вешается журнал изменений; `StorageApi` на клиенте не зависит от UI | таблица `changes` (владелец, узел, тип, номер); `GET /changes?since=`; на клиенте — `SyncEngine` на `WatchService` поверх того же `StorageApi` |
| Другой бэкенд хранения (S3/MinIO) | все операции с диском — в `FileStorageService`; путь вычисляется из `owner_id/node_id` и годится как ключ объекта S3 | из `FileStorageService` выделяется интерфейс, добавляется вторая реализация; модель данных не меняется |
| Контрольные суммы, дедупликация, версии | — | колонка `sha256` в `nodes` с фоновым пересчётом; для дедупликации — отдельная таблица содержимого, на которую ссылаются узлы |
| Корзина | удаление сосредоточено в `NodeService.delete` | колонка `deleted_at`, эндпоинты `restore` и `trash`, фильтр `deleted_at IS NULL` во всех выборках |
| TLS при публичном доступе | сервер и клиент работают по обычному HTTP; клиент принимает любой URL | Caddy по разделу 9, домен, убрать публикацию порта 8080 |

---

## 14. Соглашения

- `main` — всегда собирающийся готовый проект; в `main` попадает только `dev`, после того как всё протестировано. `dev` — ветка разработки, в неё сливаются задачи. Ветки задач `feature/<модуль>-<что>` — по желанию, но PR в `dev` с ревью второго участника обязателен для всего, что трогает `storage-api` или этот документ.
- Коммиты: `server: потоковая загрузка файлов`, `client: очередь передач`, `api: DTO ссылок` — префикс модуля, затем описание; язык описаний единый в рамках проекта.
- Форматирование — настройки IntelliJ IDEA по умолчанию у обоих; отдельный форматтер не вводим.
- Логи сервера — через SLF4J, без `System.out`. В логах не печатаются пароли, токены и содержимое файлов.

---

## 15. История версий

| Версия | Дата | Что изменилось |
|---|---|---|
| 0.1 | 2026-09-12 | Первый черновик. |
| 0.2 | 2026-09-13 | Утверждены все решения: Maven, JDK 21, FXML, GitHub. Убрана корзина — удаление физическое. Убран `BlobStorage` и таблица `blobs` — файлы лежат в каталоге сервера, диск обслуживает один класс `FileStorageService`. Добавлен раздел про TLS с объяснением, когда он нужен. Целевое развёртывание — отдельный ноутбук с доступом через Tailscale. План переписан по задачам T-00…T-24 с параллельными дорожками. Убрано всё про контекст для ИИ-ассистента. Соглашения приведены к `main` ← `dev`. |
| 0.3 | 2026-10-04 | По итогам ревью M0: `storage-api` может зависеть от `jakarta.validation-api`; logout не требует JWT; ViewModel получают исполнители через конструктор; соглашение о коммитах приведено к практике. |
