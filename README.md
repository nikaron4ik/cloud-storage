# Cloud Storage

[![CI](https://github.com/nikaron4ik/cloud-storage/actions/workflows/ci.yml/badge.svg)](https://github.com/nikaron4ik/cloud-storage/actions/workflows/ci.yml)

Облачное файловое хранилище: десктопный клиент на JavaFX и сервер на Spring Boot.
Архитектура и план работ — в [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).

## Что нужно установить

- JDK 21
- Maven 3.9+
- Docker Desktop (для сервера и для тестов)

## Запуск сервера в Docker

```powershell
cd deploy
Copy-Item .env.example .env      # в bash: cp .env.example .env
docker compose up -d --build
curl.exe -s http://localhost:8080/actuator/health
```

Последняя команда должна вернуть `{"status":"UP"}`. Логи: `docker compose logs -f server`.

## Запуск сервера из IDEA (для разработки)

```powershell
cd deploy
docker compose up -d postgres
```

Затем запустить `StorageServerApplication` из IDEA.

## Запуск клиента

```powershell
mvn install -DskipTests
mvn -pl storage-client javafx:run
```

- Другой адрес сервера: переменная окружения `CLOUD_SERVER_URL`, например `$env:CLOUD_SERVER_URL="http://100.64.0.5:8080"`.
- Без сервера, на заглушке: VM option `-Dcloud.fake=true` в конфигурации запуска IDEA.

## Тесты

```powershell
mvn -B verify
```

Нужен запущенный Docker: серверные тесты поднимают PostgreSQL в контейнере.

## Документация API

- Swagger UI: http://localhost:8080/swagger-ui.html
- Обновить контракт в репозитории после изменения API:

```powershell
curl.exe -s http://localhost:8080/v3/api-docs.yaml -o docs/openapi.yaml
```