# Архитектура Expense (C4)

Expense — сервис учёта личных доходов и расходов. Документ фиксирует архитектуру на трёх уровнях C4: Context, Container, Component.

Схемы: [`architecture/expense-c4.drawio`](architecture/expense-c4.drawio) — три страницы: `1. Context`, `2. Container`, `3. Component`.

---

## 1. Система и основной сценарий

Expense — однопользовательский трекер финансов. Пользователь вручную вносит доходы и расходы, распределяет их по категориям, смотрит отчёты за период и при необходимости включает упрощённый расчёт налога по доходам.

**Функциональные блоки:**

- транзакции — доходы и расходы (`income` / `expense`);
- категории — пользовательские категории с типом и цветом;
- настройки — параметры приложения, включая `tax_enabled` и `tax_rate`;
- отчёты — суммы, баланс и разбивка по категориям за период;
- налог — расчёт только по доходам, если функция включена;
- health-check — состояние API и подключения к базе.

**Основной сценарий:**

1. Пользователь открывает веб-интерфейс.
2. Добавляет расход: `expense`, 1500.00, категория «Продукты», дата `2026-09-15`, комментарий «Обед».
3. API сохраняет операцию в PostgreSQL.
4. Пользователь открывает отчёт за сентябрь и видит доходы, расходы, баланс и разбивку по категориям.

**Границы и ограничения:**

- система рассчитана на одного пользователя, авторизации нет;
- данные вводятся вручную, интеграции с банком нет;
- налог упрощённый: процент от дохода за период;
- PostgreSQL — основное хранилище, Redis — кэш.

---

## 2. C4 Level 1 — Context

Уровень показывает систему как «чёрный ящик»: кто её использует и с чем она связана.

| Элемент | Тип | Описание |
|---|---|---|
| Пользователь | Person | Владелец личных финансов. Вносит операции и смотрит отчёты через браузер. |
| Expense | Software System | Хранит доходы, расходы, категории и настройки; формирует отчёты и считает налог. |
| SMTP / Email-провайдер | External System | Отправка напоминаний и отчётов на почту. Планируемое расширение, в текущей версии не подключён. |

**Взаимодействия:**

| От | К | Протокол | Назначение |
|---|---|---|---|
| Пользователь | Expense | HTTPS | Работа с интерфейсом и API |
| Expense | SMTP / Email | SMTP | Напоминания и отчёты на почту (план) |

На Context не раскрываются API, база данных и Redis — это внутренние элементы системы.

---

## 3. C4 Level 2 — Container

Уровень показывает крупные части системы и протоколы между ними.

| Контейнер | Технология | Назначение | Интерфейсы |
|---|---|---|---|
| Web Client | HTML / CSS / JavaScript | Формы ввода, список операций, отчёты, настройки | HTTPS, REST/JSON |
| API Gateway | Nginx | Единая точка входа: TLS, статика, маршрутизация `/api/*`, rate limiting, балансировка реплик API | HTTPS наружу, HTTP внутрь |
| Expense API | Java 21 | REST-обработчики, валидация, бизнес-логика, отчёты, налог | HTTP, JDBC, RESP |
| PostgreSQL 16 | PostgreSQL | Основное хранилище: транзакции, категории, настройки | JDBC / TCP 5432 |
| Redis 7 | Redis | Кэш сводных отчётов | RESP / TCP 6379 |
| SMTP / Email | Внешний сервис | Напоминания и письма (план) | SMTP |

**Поток запроса:**

```text
Пользователь → Web Client → API Gateway → Expense API → PostgreSQL
                                                     └→ Redis
```

**Взаимодействия:**

| От | К | Протокол | Данные |
|---|---|---|---|
| Пользователь | Web Client | HTTPS | Страницы и действия в браузере |
| Web Client | API Gateway | HTTPS, REST/JSON | Запросы к `/api/*` |
| API Gateway | Expense API | HTTP | Проксирование API-запросов |
| Expense API | PostgreSQL | JDBC, TCP 5432 | Чтение и запись транзакций, категорий, настроек |
| Expense API | Redis | RESP, TCP 6379 | Чтение и запись кэша отчётов |
| Expense API | SMTP / Email | SMTP | Письма и напоминания (план) |

**Свойства контейнеров:**

- Web Client выполняется в браузере и входит в границы системы.
- API Gateway — единственная внешняя точка входа; API и база доступны только внутри сети.
- Expense API не хранит состояние: сессии и пользовательские данные в памяти отсутствуют.
- PostgreSQL — источник истины; данные сохраняются в томе `db_data`.
- Redis не является хранилищем данных: при его недоступности API работает с PostgreSQL.

---

## 4. C4 Level 3 — Component

Уровень раскрывает внутреннее устройство **Expense API**. PostgreSQL, Redis и Gateway показаны как внешние зависимости контейнера.

| Компонент | Слой | Назначение |
|---|---|---|
| HTTP Router | Транспорт | Принимает HTTP, разбирает URL, метод и JSON, вызывает контроллер, формирует коды ответов. Обслуживает `/api/health`. |
| CategoryController | Контроллер | `GET/POST/PUT/DELETE /api/categories` |
| SettingsController | Контроллер | `GET/PUT /api/settings` |
| TransactionController | Контроллер | CRUD `/api/transactions` |
| ReportController | Контроллер | `GET /api/reports/summary`, `GET /api/taxes/calculate` |
| CategoryService | Сервис | Правила категорий, проверка типа и цвета. |
| SettingsService | Сервис | Настройки, `tax_enabled`, `tax_rate`. |
| TransactionService | Сервис | Валидация операции, бизнес-правила, инвалидация кэша отчётов. |
| ReportService | Сервис | Агрегации за период, сборка ответа отчёта. |
| TaxCalculator | Доменный сервис | Расчёт `налог = доход × ставка`; без БД и HTTP. |
| CategoryRepository | Репозиторий | SQL по категориям. |
| SettingsRepository | Репозиторий | SQL по настройкам. |
| TransactionRepository | Репозиторий | SQL по операциям (CRUD). |
| ReportRepository | Репозиторий | Read-запросы: `SUM`, `GROUP BY`, баланс за период. |
| ReportCache | Адаптер кэша | Cache-aside для сводных отчётов: `GET`, `SETEX`, инвалидация. |
| DbPool | Инфраструктура | Пул JDBC-соединений (в целевой версии — HikariCP). |
| Модели домена | Модель | `Transaction`, `Category`, `Settings`; DTO — JSON-контракты API. |

### 4.1 Создание транзакции

```text
POST /api/transactions
  → API Gateway
  → HTTP Router
  → TransactionController
  → TransactionService        валидация type, amount, date, category
  → TransactionRepository     INSERT ... RETURNING id
  → DbPool → PostgreSQL
  → TransactionService        инвалидация кэша отчётов
  → 201 Created + JSON
```

### 4.2 Отчёт за период (cache-aside)

```text
GET /api/reports/summary?from=...&to=...
  → API Gateway
  → HTTP Router
  → ReportController
  → ReportService
      → ReportCache.GET(key)
          hit  → готовый JSON
          miss → ReportRepository (SUM / GROUP BY)
               → PostgreSQL
               → ReportCache.SETEX(key, TTL=300)
      → TaxCalculator (если tax_enabled)
  → 200 OK + JSON
```

### 4.3 Health-check

```text
GET /api/health
  → HTTP Router
  → DbPool: SELECT 1
  → 200 {"status":"ok","database":"connected"}
```

Redis в health-check не участвует: проверяется API и PostgreSQL.

---

## 5. Данные и хранилища

### PostgreSQL

Основные таблицы:

| Таблица | Поля | Назначение |
|---|---|---|
| `transactions` | `id`, `type`, `amount`, `category_id`, `date`, `comment` | Операции дохода и расхода |
| `categories` | `id`, `name`, `type`, `color` | Пользовательские категории |
| `settings` | `tax_enabled`, `tax_rate` | Настройки приложения |

`categories` и `settings` — целевые таблицы; в текущей версии создаётся только `transactions`.

- `transactions.id` — `SERIAL PRIMARY KEY`.
- `amount` — `NUMERIC(10,2)`.
- `date` — `YYYY-MM-DD`.
- Целевые индексы: `transactions(date)`, `transactions(category_id)`, `transactions(type, date)`.
- Данные хранятся в томе `db_data` (`/var/lib/postgresql/data`).

### Redis

| Параметр | Значение |
|---|---|
| Ключ | `report:summary:{from}:{to}:v{N}` |
| TTL | 300 секунд |
| Инвалидация | При создании, изменении или удалении транзакции |
| Режим | Cache-aside |

Redis хранит только производные данные отчётов. PostgreSQL остаётся источником истины.

**Выбор дополнительного компонента.** Redis выбран как кэш сводных отчётов: это самый тяжёлый читающий сценарий, а кэш разделяется между репликами API. TTL ограничивает устаревание, запись инвалидирует ключи, при недоступности Redis API работает напрямую с PostgreSQL. Queue не выбрана, потому что фоновых задач в MVP нет; file/object storage — потому что в системе нет файлов.

---

## 6. Развёртывание

Целевая схема Docker Compose:

```text
Internet
  → gateway (Nginx) :80/:443
      → api (Java 21) :8080
          → db (PostgreSQL 16) :5432
          → redis (Redis 7) :6379
```

| Сервис | Образ / сборка | Порты | Данные |
|---|---|---|---|
| `gateway` | Nginx | 80, 443 | Конфигурация, статика |
| `api` | `Dockerfile`, Java 21 | 8080 (внутренний) | — |
| `db` | `postgres:16` | 5432 (внутренний) | Том `db_data` |
| `redis` | `redis:7` | 6379 (внутренний) | Кэш, без постоянного хранения |

Параметры API: `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USER`, `DB_PASSWORD`.

В текущем `docker-compose.yml` запущены только `api` и `db`. Gateway и Redis входят в целевую конфигурацию. Порт API `8080` в текущем compose опубликован наружу; в целевой схеме снаружи доступен только gateway.

---

## 7. Масштабирование и отказоустойчивость

| Элемент | Решение |
|---|---|
| Expense API | Stateless; несколько реплик за Gateway; sticky sessions не требуются. |
| API Gateway | L7-маршрутизация и распределение запросов между репликами API. |
| PostgreSQL | Вертикальное масштабирование, индексы, регулярный backup; в перспективе read replica для отчётов. |
| Redis | Один инстанс для текущего объёма; кэш не обязателен для работы API. |
| Web Client | Статика, кэшируется браузером. |

**Поведение при отказах:**

| Отказ | Поведение системы |
|---|---|
| Реплика API | Gateway исключает её из балансировки, остальные реплики работают. |
| Redis | API читает PostgreSQL напрямую; ответы медленнее, данные корректны. |
| PostgreSQL | API возвращает 5xx; health-check показывает `database: disconnected`. |
| Gateway | Внешний доступ к системе недоступен. |

---

## 8. Текущее состояние

| Элемент | Состояние |
|---|---|
| Context, Container, Component | Описаны в схемах и разделах 2–4 |
| Expense API | Реализованы `GET /api/health` и CRUD `/api/transactions` |
| PostgreSQL 16 | Запущен в Docker Compose, том `db_data` |
| Web Client | В репозитории отсутствует |
| API Gateway | В репозитории отсутствует |
| Redis | В репозитории отсутствует |
| Категории, настройки, отчёты, налог | Описаны в `api-plan.md`, в коде ещё не реализованы |

Текущий API работает на `com.sun.net.httpserver.HttpServer` с одним JDBC-соединением. Целевая версия использует пул соединений и выделенные слои контроллеров, сервисов и репозиториев.

---

## 9. Файлы

| Файл | Содержимое |
|---|---|
| `architecture/expense-c4.drawio` | Редактируемая схема, три страницы C4 |
| `architecture.md` | Описание архитектуры |
| `architecture/expense-c4-level1.drawio.png` | Экспорт Context |
| `architecture/expense-c4-level2.drawio.png` | Экспорт Container |
| `architecture/expense-c4-level3.drawio.png` | Экспорт Component |
