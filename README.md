# Expense — Учёт расходов

Проект для учёта личных доходов и расходов.

## Описание

Приложение помогает обычному человеку вести учёт своих финансов. Серверная часть реализована на Java и работает в связке с реляционной базой данных PostgreSQL и кэшем Redis в Docker Compose. Реализован весь REST API согласно плану [`api-plan.md`](api-plan.md): транзакции, категории, настройки, расчёт налогов и сводные отчёты. Веб-клиент — одностраничное приложение на чистом HTML/CSS/JS.

## Стек

- **Backend:** Java 21 (API)
- **База данных:** PostgreSQL 16
- **Контейнеризация:** Docker, Docker Compose
- **Frontend:** HTML / CSS / JavaScript
- **API Gateway:** Nginx (целевая схема)
- **Кэш:** Redis 7 (целевая схема)

## Архитектура

Проект описан по модели C4 на трёх уровнях: Context, Container и Component. Полное описание — [`architecture.md`](architecture.md), редактируемая схема — [`architecture/expense-c4.drawio`](architecture/expense-c4.drawio).

Целевая схема взаимодействия:

```text
Web Client → API Gateway (Nginx) → Expense API (Java 21) → PostgreSQL 16
                                            └→ Redis 7 (кэш отчётов)
```

![C4 Level 2 — Container](architecture/expense-c4-level2.drawio.png)

| Уровень | Схема |
|---|---|
| C4 Level 1 — Context | [`expense-c4-level1.drawio.png`](architecture/expense-c4-level1.drawio.png) |
| C4 Level 2 — Container | [`expense-c4-level2.drawio.png`](architecture/expense-c4-level2.drawio.png) |
| C4 Level 3 — Component | [`expense-c4-level3.drawio.png`](architecture/expense-c4-level3.drawio.png) |

- **API Gateway** — единственная внешняя точка входа: TLS, статика, маршрутизация `/api/*`, rate limiting и балансировка реплик API.
- **Expense API** — stateless-сервис на Java 21: REST-обработчики, валидация, бизнес-логика, отчёты и расчёт налога.
- **PostgreSQL** — источник истины: транзакции, категории, настройки.
- **Redis** — cache-aside для сводных отчётов (TTL 300 с, инвалидация при записи); при его недоступности API работает напрямую с PostgreSQL.

> Текущее состояние: реализованы все разделы `api-plan.md` — транзакции, категории, настройки (вкл. налоги), расчёт налогов и отчёты; веб-клиент раздаётся с `/`; Redis работает как cache-aside для отчётов (TTL 300 с). Не реализован только API Gateway (Nginx) из целевой архитектуры.

## Быстрый старт

### Клонирование и запуск

```bash
# Клонировать репозиторий
git clone https://github.com/Gre2nBlade/expense
cd expense

# Сборка и запуск сервисов (API + PostgreSQL)
docker compose up -d --build

# Проверка статуса запущенных контейнеров
docker compose ps
```

Сервер API доступен по адресу: `http://localhost:8080`.  
База данных PostgreSQL доступна на порту: `5432`.

### Остановка сервисов

```bash
docker compose down
```

## Примеры запросов к API (CRUD транзакций)

Для удобного тестирования API подготовлена Postman-коллекция: [`postman_collection.json`](postman_collection.json).

### 1. Проверка состояния сервиса (Healthcheck)

```bash
curl http://localhost:8080/api/health
```

### 2. Создание транзакции (POST)

```bash
curl -X POST http://localhost:8080/api/transactions \
  -H "Content-Type: application/json" \
  -d '{
    "type": "expense",
    "amount": 1500.00,
    "category_id": 3,
    "date": "2026-09-15",
    "comment": "Обед"
  }'
```

### 3. Получение всех транзакций (GET)

```bash
curl http://localhost:8080/api/transactions
```

### 4. Получение транзакции по ID (GET)

```bash
curl http://localhost:8080/api/transactions/1
```

### 5. Обновление транзакции (PUT)

```bash
curl -X PUT http://localhost:8080/api/transactions/1 \
  -H "Content-Type: application/json" \
  -d '{
    "type": "expense",
    "amount": 1650.00,
    "category_id": 3,
    "date": "2026-09-15",
    "comment": "Бизнес-ланч"
  }'
```

### 6. Удаление транзакции (DELETE)

```bash
curl -X DELETE http://localhost:8080/api/transactions/1
```

### 7. Категории — список и создание

```bash
curl http://localhost:8080/api/categories

curl -X POST http://localhost:8080/api/categories \
  -H "Content-Type: application/json" \
  -d '{
    "name": "Продукты",
    "type": "expense",
    "color": "#4CAF50"
  }'
```

Обновление и удаление — `PUT /api/categories/{id}` и `DELETE /api/categories/{id}`.

### 8. Настройки (включая налоги)

```bash
curl http://localhost:8080/api/settings

curl -X PUT http://localhost:8080/api/settings \
  -H "Content-Type: application/json" \
  -d '{
    "tax_enabled": true,
    "tax_rate": 0.13
  }'
```

### 9. Расчёт налога за период

Работает только при `tax_enabled: true`; иначе возвращает `{"enabled": false, "message": "Расчёт налогов отключён"}`.

```bash
curl "http://localhost:8080/api/taxes/calculate?from=2026-09-01&to=2026-09-30"
```

### 10. Сводка за период

```bash
curl "http://localhost:8080/api/reports/summary?from=2026-09-01&to=2026-09-30"
```

### 11. Веб-приложение

Откройте `http://localhost:8080` — веб-клиент (Обзор, транзакции, категории, настройки) в тёмной теме в стиле Google AI Studio.

## Проверка персистентности данных

Данные PostgreSQL сохраняются в именованном томе `db_data` (`/var/lib/postgresql/data`).  
После перезапуска контейнеров данные не теряются:

```bash
# 1. Добавить транзакцию
curl -X POST http://localhost:8080/api/transactions \
  -H "Content-Type: application/json" \
  -d '{
    "type": "income",
    "amount": 85000.00,
    "category_id": 1,
    "date": "2026-09-01",
    "comment": "Зарплата"
  }'

# 2. Перезапустить сервисы
docker compose down
docker compose up -d

# 3. Проверить, что созданная транзакция сохранилась
curl http://localhost:8080/api/transactions
```

## Основные возможности

| Функция                | Описание                                      |
|------------------------|-----------------------------------------------|
| Добавление расходов    | Сумма, категория, дата, комментарий           |
| Учёт доходов           | Зарплата, подработка и др.                    |
| Категории              | Свои категории для доходов и расходов         |
| Отчёты                 | Сводка по месяцам и категориям                |
| Налоги (опционально)   | Можно включить/выключить расчёт налога        |

## Структура проекта

```
expense/
├── .gitignore
├── Dockerfile
├── docker-compose.yml
├── postman_collection.json
├── README.md
├── api-plan.md
├── architecture.md
├── git-conflict.md
├── project-notes.md
├── architecture/
│   ├── expense-c4.drawio
│   ├── expense-c4-level1.drawio.png
│   ├── expense-c4-level2.drawio.png
│   └── expense-c4-level3.drawio.png
├── screenshots/
│   ├── api_request.png
│   ├── crud_check.png
│   ├── docker_compose_ps.png
│   ├── docker_logs.png
│   ├── docker_ps.png
│   ├── git-network.png
│   └── persistence_check.png
├── api/
│   ├── ExpenseServer.java
│   ├── lib/
│   │   ├── postgresql-42.7.3.jar
│   │   ├── jedis-5.1.5.jar
│   │   ├── commons-pool2-2.12.0.jar
│   │   └── slf4j-api-2.0.13.jar
│   ├── handlers/
│   │   ├── CategoryHandler.java
│   │   ├── HealthHandler.java
│   │   ├── ReportHandler.java
│   │   ├── SettingsHandler.java
│   │   ├── StaticHandler.java
│   │   ├── TaxHandler.java
│   │   └── TransactionHandler.java
│   ├── models/
│   │   ├── Category.java
│   │   ├── Settings.java
│   │   └── Transaction.java
│   ├── services/
│   │   ├── Cache.java
│   │   ├── ReportService.java
│   │   └── TaxCalculator.java
│   ├── storage/
│   │   └── Database.java
│   └── util/
│       ├── Http.java
│       ├── Json.java
│       └── Validate.java
└── web/
    ├── index.html
    ├── style.css
    └── app.js
```

## Автор

Gre2nBlade
