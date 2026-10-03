# Cloud Storage
[![CI](https://github.com/nikaron4ik/cloud-storage/actions/workflows/ci.yml/badge.svg)](https://github.com/nikaron4ik/cloud-storage/actions/workflows/ci.yml)

Проект облачного хранилища файлов (Java Spring Boot + JavaFX).

Подробное описание и архитектура находятся в [ARCHITECTURE.md](docs/ARCHITECTURE.md).

## Документация API
После запуска сервера интерактивная документация доступна по адресу:
- **Swagger UI**: [http://localhost:8080/swagger-ui/index.html](http://localhost:8080/swagger-ui/index.html)

## Экспорт OpenAPI контракта
```bash
curl -s http://localhost:8080/v3/api-docs.yaml > docs/openapi.yaml