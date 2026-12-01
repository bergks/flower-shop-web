# Flower Shop Web

Внутренняя система учёта заказов цветочного магазина.

## Запуск приложения через Docker Compose

Установите Docker Compose. Из корня проекта создайте `.env`, если его ещё нет:

```powershell
if (-not (Test-Path .env)) { Copy-Item .env.example .env }
```

Укажите в `.env` свой `POSTGRES_PASSWORD` и случайный `JWT_SECRET_BASE64`. Сгенерировать ключ для текущей сессии PowerShell можно так:

```powershell
$jwtKey = New-Object byte[] 32
$rng = [Security.Cryptography.RandomNumberGenerator]::Create()
$rng.GetBytes($jwtKey)
$rng.Dispose()
[Convert]::ToBase64String($jwtKey)
```

Сохраните полученное значение в локальном `.env` как `JWT_SECRET_BASE64`. Ключ должен содержать не менее 32 байт после декодирования. Для первого входа задайте `BOOTSTRAP_ADMIN_ENABLED=true`, `BOOTSTRAP_ADMIN_EMAIL` и `BOOTSTRAP_ADMIN_PASSWORD`. Имя можно задать через `BOOTSTRAP_ADMIN_NAME`. Временный и новый пароли должны содержать минимум 12 символов и помещаться в 72 байта UTF-8. Bootstrap создаёт администратора с обязательной сменой пароля и сохраняет существующую учётную запись при повторном запуске. После создания администратора уберите его пароль из `.env`, отключите bootstrap и повторите `up -d --wait`, чтобы Compose применил новое окружение.

```powershell
docker compose --env-file .env -f backend/docker-compose.yml up --build -d --wait
curl.exe --fail http://localhost:8080/actuator/health
```

Откройте веб-интерфейс по адресу `http://localhost:8080/`, войдите под администратором и смените временный пароль. Этот же сервер обслуживает `/api/**` и `/actuator/health`. После входа администратору доступны `/swagger-ui.html` и `/v3/api-docs`. Compose устанавливает зависимости через `npm ci`, собирает React и упаковывает его в JAR Spring Boot. Оба сервиса привязаны к localhost, а запуск backend ожидает готовности PostgreSQL.

Профиль `local` применяет V1–V6, V8 и V9. V9 устанавливает поставляемое PostgreSQL расширение `pg_trgm` и добавляет индексы для поиска по текстовым полям. Для внешней БД проверьте, что расширение доступно и у роли Flyway есть право `CREATE` на БД, либо попросите администратора БД установить расширение заранее. Данные сохраняются в Docker volume при `docker compose down`.

Если предыдущий запуск остановился на V6 с ошибкой `42710` и PostgreSQL откатил V6, пересоберите и запустите backend обычной командой выше. Приложение автоматически подготовит ограничение из V1 перед V6. V8 удалит избыточные проверки. История Flyway и данные сохраняются.

## Запуск demo-профиля

Используйте отдельную БД и volume (не переключайте профиль на существующей рабочей БД с другими миграциями). Из корня проекта:

```powershell
$env:SPRING_PROFILES_ACTIVE = 'demo,local'
$env:POSTGRES_PORT = '55433'
$env:BACKEND_PORT = '8081'
docker compose -p flower-shop-demo --env-file .env -f backend/docker-compose.yml up --build -d --wait
```

Профиль `demo` применяет дополнительную миграцию V7 и загружает шесть клиентов, шесть букетов и двенадцать исходных заказов. Имя проекта `flower-shop-demo` выделяет отдельный volume. Повторный запуск Flyway не загружает записи повторно.

В этом примере интерфейс и health доступны на `http://localhost:8081/`, а PostgreSQL на `127.0.0.1:55433`. При HTTPS задайте `COOKIE_SECURE=true`. Локальный Compose использует `false` для HTTP.

## Демонстрационные данные для защиты в существующей БД

Разовый загрузчик добавляет 25 клиентов, 15 букетов, 100 заказов за последние три месяца, 40 заметок, 10 разных тегов и четыре учётные записи сотрудников. Он запускается вручную и работает в одной транзакции. Номера заказов выдаёт текущий `order_number_seq`. Повторный запуск пропускает ранее загруженный набор, включая изменения, сделанные после загрузки. При конфликте с существующим UUID или email транзакция откатывается. Сгенерированные номера телефонов используют учебный префикс `+7 (000)`, адреса электронной почты находятся в `example.com`.

Из корня проекта в PowerShell, после подтверждения загрузки в нужную БД:

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\backend\demo\seed-defense.ps1 -Container flower-shop-web-postgres-1 -Database flower_shop -DatabaseUser flower_shop_app
```

Нужны Docker, JDK 21 и собранный backend JAR. Скрипт берёт библиотеку BCrypt из JAR, по умолчанию из `backend/target/flower-shop-backend-1.0.0.jar`. При другом расположении укажите `-BackendJar`. Для тестовой БД явно передайте её контейнер, имя БД и роль. Профиль `demo` и миграция V7 предназначены для отдельной БД и для этого запуска не требуются.

Скрипт один раз выводит случайные временные пароли для `demo.manager1@example.com`, `demo.manager2@example.com`, `demo.viewer1@example.com` и `demo.viewer2@example.com`. Сохраните их в менеджере паролей. Каждому сотруднику при первом входе потребуется сменить пароль. Повторный запуск выдаёт только сообщение о наличии набора.

## Локаль PostgreSQL и перенос существующей БД

Compose инициализирует новый том с UTF-8 и ICU `ru-RU`. Для проверки базы выполните в `psql`:

```sql
SELECT datlocprovider, datlocale FROM pg_database WHERE datname = current_database();
SELECT lower('СМИРНОВА ЁЛКИН') = 'смирнова ёлкин' AS russian_case_ok;
```

Для нового тома ожидаются `i`, `ru-RU` и `true`. `POSTGRES_INITDB_ARGS` применяется только при создании кластера. Если для ранее созданной БД проверка возвращает `false`, перенесите её логическую копию в отдельную БД с ICU:

1. Остановите backend на время переноса и сделайте резервную копию исходной БД через `pg_dump --format=custom`. Сохраните файл вне контейнера. Используйте инструменты PostgreSQL 17 и сохраните таблицу `flyway_schema_history` вместе с другими данными.
2. Подключитесь к служебной БД `postgres` и создайте отдельную пустую БД. Подставьте имя роли приложения вместо `flower_shop_app`, если оно отличается.

   ```sql
   CREATE DATABASE flower_shop_icu OWNER flower_shop_app TEMPLATE template0
     ENCODING 'UTF8' LOCALE 'C' LOCALE_PROVIDER icu ICU_LOCALE 'ru-RU';
   ```

3. Восстановите копию через `pg_restore --exit-on-error --dbname=flower_shop_icu` от имени владельца. Сверьте количество записей, `flyway_schema_history`, результат `lower` и поиск по русским именам после запуска. При ошибке уникальности проверьте данные на совпадения в новой локали до переключения приложения.
4. Укажите новую БД в `POSTGRES_DB` и пересоздайте контейнеры с прежним именем Compose-проекта и прежним томом через `up -d --wait`. Сохраните исходную БД и резервную копию до завершения проверки. Для возврата к исходной БД переключите `POSTGRES_DB` обратно до возобновления записи.

## Разработка frontend

Запустите backend и PostgreSQL по инструкции выше. Установите Node.js 22.12 или новее. Выполните команды из корня репозитория в отдельном терминале.

```powershell
npm.cmd --prefix frontend ci
npm.cmd --prefix frontend run dev
```

Откройте http://localhost:5173 и войдите под учётной записью, созданной при запуске backend. При первом входе смените временный пароль и войдите снова. Vite проксирует `/api` на `http://127.0.0.1:8080`, поэтому браузер отправляет cookie через origin frontend. Для локального HTTP оставьте `COOKIE_SECURE=false` на стороне backend. Если backend работает на другом порту, задайте `BACKEND_PROXY_TARGET` перед запуском Vite, например `$env:BACKEND_PROXY_TARGET = 'http://127.0.0.1:8081'` для demo из примера выше.

Access JWT хранится в памяти. После перезагрузки страницы сессия восстанавливается через HttpOnly cookie. При истечении JWT клиент обновляет его и повторяет запрос один раз. После отзыва сессии или смены пароля приложение возвращает пользователя на страницу входа.

После входа и смены временного пароля доступны рабочие разделы в соответствии с ролями пользователя.

| Маршрут | Возможности |
|---|---|
| `/orders` | Список и архив заказов с серверным поиском, фильтрами, сортировкой и пагинацией в URL. Все роли могут скачать CSV с текущими фильтрами. MANAGER и ADMIN могут импортировать CSV и выполнять массовые действия над заказами текущей страницы, до 100 записей. |
| `/orders/new` | MANAGER и ADMIN создают заказ с активным клиентом и букетом. В форме показана предварительная стоимость, итог рассчитывает сервер. |
| `/orders/:id` | Просмотр заказа, тегов и заметок. MANAGER и ADMIN редактируют заказ с учётом статуса, архивируют и восстанавливают. ADMIN может окончательно удалить заказ из архива. |
| `/customers`, `/bouquets` | Все роли просматривают справочники. ADMIN добавляет, редактирует, активирует и деактивирует записи. |
| `/analytics` | Все роли видят показатели сервера, диаграммы по статусам, ценовым категориям и букетам, а также таблицу по клиентам. В сводке учитываются заказы из архива. |
| `/admin/users` | ADMIN создаёт и редактирует учётные записи, назначает несколько ролей, управляет активностью и сбрасывает временный пароль. Список поддерживает серверные поиск по имени и email, фильтры, сортировку и пагинацию. |
| `/admin/audit` | ADMIN просматривает события, выполняет серверный поиск по описанию, фильтрует и сортирует журнал. В подробностях события можно скопировать полные идентификаторы. |

У завершённого заказа вне архива можно менять только оплату в форме заказа. MANAGER редактирует свои заметки, ADMIN — любые. В архиве заметки доступны для чтения. Теги доступны для изменения до завершения заказа. При HTTP 409 карточка предлагает загрузить актуальные данные. Запросы изменения заказа и тегов, архивирования, восстановления, удаления и массовых операций передают `version`.

В карточке заказа показаны даты создания и изменения. Заметки показывают имя автора из поля `authorName`. API также сохраняет поле `authorId` для проверки принадлежности заметки. Теги загружаются через отдельный эндпоинт для заказов текущей страницы.

Чтобы импортировать заказы, откройте **Импорт CSV**, выберите файл UTF-8 с разделителем `;` и режим. Нажмите **Проверить файл**, проверьте результаты по строкам и подтвердите импорт. Сервер повторно проверяет данные и возвращает фактические номера созданных или обновлённых заказов и причины отказа. Список заказов обновляется, даже если некоторые строки отклонены. Для примеров формата и правил повторного импорта см. раздел [«Импорт и экспорт CSV через Swagger»](#импорт-и-экспорт-csv-через-swagger).

В аналитике выручка относится к доставленным заказам, а показатель оплаченных заказов отображается отдельно. При сбросе пароля пользователя текущие сессии отзываются. При следующем входе требуется смена временного пароля. Администратор не может отключить собственную учётную запись или снять с себя роль ADMIN. Фильтры пользователей и аудита сохраняются в URL. Границы дат аудита вводятся в часовом поясе браузера и передаются в ISO 8601 с часовым поясом.

Профиль и смена пароля работают через REST API.

```powershell
npm.cmd --prefix frontend test
npm.cmd --prefix frontend run build
```

Результат сборки находится в `frontend/dist`. Maven включает это содержимое в статические ресурсы JAR, если каталог уже собран.

## Ручная проверка авторизации

Выполните запросы с одного origin и сохраните cookie между вызовами. Для `login`, `refresh` и `logout` передавайте заголовок из ответа `GET /api/auth/csrf` и связанную cookie. Access JWT действует 15 минут. Refresh cookie работает до 14 дней с момента входа. Успешный refresh заменяет её значение. Ошибки содержат `code`, `message`, `fieldErrors` и `correlationId`, который также возвращается в заголовке `X-Correlation-ID`.

| Запрос | Что передать | Ожидаемый результат |
|---|---|---|
| `GET /api/auth/csrf` | Сохранить cookie, `headerName` и `token` из JSON | 200 |
| `POST /api/auth/login` | CSRF и JSON `{"email":"…","password":"…"}` | 200, `accessToken`, refresh cookie и флаг `user.mustChangePassword` |
| `GET /api/auth/me` | `Authorization: Bearer <accessToken>` | 200, данные и текущие роли |
| `POST /api/auth/change-password` | Bearer и JSON `{"currentPassword":"…","newPassword":"…"}` | 204, выход из всех сессий |
| `POST /api/auth/login` | Сначала получить свежий CSRF через `GET /api/auth/csrf`, затем отправить новый пароль | 200, `mustChangePassword=false` |
| `POST /api/auth/refresh` | CSRF и актуальная refresh cookie | 200, новый JWT и новая refresh cookie |
| `POST /api/auth/logout` | CSRF и актуальная refresh cookie | 204, текущая сессия отозвана |
| `GET /api/auth/me` | JWT, выданный перед logout | 401 |

Повторите refresh со старым значением cookie и ожидайте 401. Для POST без CSRF заголовка ожидайте 403. После пяти неверных паролей на одной учётной записи вход блокируется на 15 минут.

### Первый вход в Swagger

Swagger UI и OpenAPI доступны роли `ADMIN` после смены временного пароля.

1. Откройте `http://localhost:8080/swagger-ui.html`. Если сессия документации истекла, приложение предложит войти или откроет раздел **Swagger API** после восстановления сессии. Этот раздел также доступен через меню администратора.
2. Войдите под `ADMIN`. Если требуется, смените временный пароль и войдите повторно с новым паролем.
3. В разделе **Swagger API** нажмите **Скопировать токен**, затем **Открыть Swagger UI**. Если Swagger открылся сразу, перейдите в `http://localhost:8080/admin/swagger` за токеном.
4. В Swagger нажмите **Authorize**, вставьте токен без префикса `Bearer` и подтвердите. Для проверки выполните **GET /api/orders → Try it out → Execute**. Если API вернул 401 после истечения токена, получите новый токен в разделе **Swagger API** и повторите авторизацию.

Документация использует отдельную HttpOnly cookie. Для запросов к REST API Swagger передаёт обычный access JWT. Для `login`, `refresh` и `logout` применяйте CSRF по таблице выше.

## Сборка и тесты

Для локальной сборки итогового JAR нужны Node.js, JDK 21 и Maven. Выполните из корня:

```powershell
npm.cmd --prefix frontend ci
npm.cmd --prefix frontend test
npm.cmd --prefix frontend run build
mvn -B -f backend/pom.xml verify
```

Результат находится в `backend/target/flower-shop-backend-1.0.0.jar`. При запуске JAR вне Compose задайте `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD` и параметры JWT и bootstrap в окружении. Для локального HTTP установите `SPRING_PROFILES_ACTIVE=local`.

Для демонстрации удобно использовать отдельный demo-проект. Покажите health и смену временного пароля, выполните под MANAGER создание и изменение заказа, поиск, сортировку, пагинацию, заметку, массовую операцию, архивирование и восстановление. Проверьте CSV, аналитику и ограничения VIEWER. Под ADMIN покажите пользователей, аудит и Swagger. SQL ниже проверяет применённые миграции и структуру данных.

### Проверка схемы и demo-данных (psql)

```sql
SELECT version();
SELECT version, description, success FROM flyway_schema_history ORDER BY installed_rank;
SELECT count(*) FROM customers; -- demo: 6
SELECT count(*) FROM bouquets;  -- demo: 6
SELECT count(*) FROM orders;    -- demo: 12
SELECT order_number, customer_id, bouquet_id, total_price, status, order_date, delivery_date, paid, archived FROM orders ORDER BY order_number;
SELECT CASE WHEN total_price < 3000 THEN 'LOW' WHEN total_price < 5000 THEN 'MEDIUM' ELSE 'HIGH' END AS category, count(*) FROM orders GROUP BY 1 ORDER BY 1; -- 2 / 6 / 4
SELECT last_value, is_called FROM order_number_seq;
SELECT count(*) FROM orders o LEFT JOIN customers c ON c.id=o.customer_id LEFT JOIN bouquets b ON b.id=o.bouquet_id WHERE c.id IS NULL OR b.id IS NULL; -- 0
```

## Ручная проверка API этапа 4 через Swagger

Откройте `/swagger-ui.html`, войдите как ADMIN и нажмите **Authorize**, указав access JWT. Все примеры ниже выполняются в Swagger; для UUID используйте значения из ответов API.

1. `GET /api/customers` и `GET /api/bouquets` — посмотреть справочники. Создание/изменение доступно ADMIN:
   - `POST /api/customers`: `{"fullName":"Иван Иванов","phone":"+7 (999) 123-45-67","email":"ivan.ivanov@example.org"}`
   - `POST /api/bouquets`: `{"name":"Весенний букет","description":"Розы и тюльпаны","price":3500.00}`
   - `PUT /api/customers/{id}`: `{"fullName":"Иван Иванов","phone":"+7 (999) 123-45-67","email":"ivan.ivanov@example.org"}`
   - `PUT /api/bouquets/{id}`: `{"name":"Весенний букет","description":"Обновлённое описание","price":3600.00}`
   - `POST /api/customers/{id}/deactivate`, `POST /api/customers/{id}/activate`; аналогичные пути есть для `/bouquets/{id}`.
2. Создать заказ через `POST /api/orders`:
   `{"customerId":"<UUID клиента>","bouquetId":"<UUID букета>","quantity":2,"orderDate":"2026-01-15","deliveryDate":"2026-01-16","description":"Без упаковки","paid":false}`
   Сервер задаёт `orderNumber`, `status=NEW`, `totalPrice` и `amountCategory`. В ответе сохраните `id` и `version`.
3. Проверить `GET /api/orders` и `GET /api/orders/{id}`. Для изменения используйте `PUT /api/orders/{id}` с теми же полями и полученной версией, например:
   `{"customerId":"<UUID клиента>","bouquetId":"<UUID букета>","quantity":3,"orderDate":"2026-01-15","deliveryDate":"2026-01-16","description":"Открытка приложена","status":"CONFIRMED","paid":true,"version":0}`
   При изменении букета или количества сумма рассчитывается заново; поле `totalPrice`, переданное клиентом, не принимается.
4. Перевести заказ через `IN_DELIVERY` в `DELIVERED` (каждый раз подставлять свежие `version` и полный PUT DTO), затем вызвать `DELETE /api/orders/{id}?version={version}`. Восстановить через `POST /api/orders/{id}/restore?version={version}` — статус останется `DELIVERED`.
5. Для окончательного удаления архивировать заказ и вызвать `DELETE /api/orders/{id}/permanent?version={version}` под ADMIN. Для проверки конфликтов повторно отправьте запрос с предыдущей версией: ожидается HTTP 409. Архивные заказы не изменяются через PUT.
6. Для проверки ролей используйте токены VIEWER и MANAGER: VIEWER может выполнять GET, MANAGER — операции с заказами, но не удаление `/permanent`; изменения клиентов и букетов доступны только ADMIN. Неактивные записи нельзя выбирать при создании/замене клиента или букета.

## Поиск и фильтрация заказов через Swagger

Откройте **GET /api/orders → Try it out** и заполните нужные поля. Фильтры применяются совместно. Передайте UUID из `GET /api/customers` и `GET /api/bouquets`.

| Параметры | Значение |
|---|---|
| `search` | Частичное совпадение по номеру заказа, имени клиента, названию букета, пожеланиям клиента или сумме с десятичной точкой. Регистр игнорируется. Краевые пробелы убираются, пустой поиск пропускается, символы `%` и `_` ищутся буквально. |
| `customerId`, `bouquetId` | UUID клиента или букета |
| `status` | `NEW`, `CONFIRMED`, `IN_DELIVERY`, `DELIVERED`, `CANCELLED` |
| `paid`, `archived` | `true` или `false`. По умолчанию учитывается любая оплата и только неархивные заказы. Для архивного списка передайте `archived=true`. |
| `amountCategory` | `LOW` для суммы < 3000, `MEDIUM` для суммы от 3000 включительно до 5000, `HIGH` для суммы от 5000 включительно |
| `tag` | Точное совпадение с тегом с учётом регистра, до 50 символов. Краевые пробелы убираются, пустое значение пропускается. |
| `priceOperator`, `priceValue` | Передаются вместе. Операторы `EQ`, `GT`, `GTE`, `LT`, `LTE`. Сумма от 0 до 99999999.99, до двух знаков после точки. |
| `dateFrom`, `dateTo` | Границы даты оформления включительно в формате `YYYY-MM-DD`. Можно указать только одну границу. |
| `sort` | Одна пара `поле,направление`. Поля `orderDate`, `totalPrice`, `customerName`. Направления `asc` и `desc`. По умолчанию `orderDate,desc`. При равенстве применяется `id,asc`. |
| `page`, `size` | Страница с 0, по умолчанию 0. Размер от 1 до 100, по умолчанию 20. |

```http
GET /api/orders?status=CONFIRMED&paid=false&amountCategory=MEDIUM&dateFrom=2026-09-01&sort=totalPrice,asc&size=10
GET /api/orders?archived=true&search=ORD-&priceOperator=GTE&priceValue=5000&sort=customerName,asc
```

Успешный ответ содержит `content` (массив DTO заказов, как в `GET /api/orders/{id}`), `page`, `size`, `totalElements` и `totalPages`. Итоги относятся ко всей отфильтрованной выборке. При отсутствии совпадений возвращается HTTP 200, например:

```json
{"content":[],"page":0,"size":20,"totalElements":0,"totalPages":0}
```

Некорректные значения, обратный диапазон дат или неполная пара параметров цены возвращают HTTP 400 в едином формате с `code`, `message`, `fieldErrors` и `correlationId`.

## Заметки, теги и массовые операции в Swagger

Передайте access JWT через **Authorize**. В примерах подставьте UUID из ответов API и текущую версию заказа. Примеры тегов и массовой операции показаны для исходной версии `0`.

### Заметки

| Запрос | Результат |
|---|---|
| `GET /api/orders/{id}/notes` | HTTP 200 и массив заметок. Сначала закреплённые, затем остальные. Внутри группы порядок от новых к старым, при равенстве по UUID. |
| `POST /api/orders/{id}/notes` | HTTP 201 и созданная заметка |
| `PUT /api/orders/{id}/notes/{noteId}` | HTTP 200 и обновлённая заметка |
| `DELETE /api/orders/{id}/notes/{noteId}` | HTTP 204 |

Тело POST и PUT

```json
{"content":"Позвонить перед доставкой","pinned":true}
```

Пример ответа POST

```json
{
  "id": "ef8c622d-8fe1-4492-a290-51906703583c",
  "orderId": "20000000-0000-0000-0000-000000000008",
  "authorId": "52f115fa-6ee8-44c9-8ee8-ab61d1b4f793",
  "authorName": "Имя сотрудника",
  "content": "Позвонить перед доставкой",
  "pinned": true,
  "createdAt": "2026-12-01T10:00:00Z",
  "updatedAt": "2026-12-01T10:00:00Z"
}
```

Автор берётся из сессии, текст должен содержать непробельный символ. Список доступен всем ролям, включая VIEWER. MANAGER создаёт заметки и меняет или удаляет свои. ADMIN управляет любыми заметками. Заметки архивного заказа доступны только для чтения. При обращении к заметке другого заказа возвращается HTTP 404.

### Теги

| Запрос | Что передать |
|---|---|
| `GET /api/orders/{id}/tags` | UUID заказа |
| `POST /api/orders/{id}/tags` | JSON с `tag` и `version` |
| `DELETE /api/orders/{id}/tags?tag=urgent&version=1` | Тег и версия в query-параметрах |

Пример POST для заказа без тегов

```json
{"tag":" urgent ","version":0}
```

Все три запроса возвращают HTTP 200 с массивом тегов и версией заказа. Пример ответа POST

```json
{"tags":["urgent"],"version":1}
```

Пробелы по краям убираются перед проверкой длины в 1–50 символов. Регистр учитывается при записи и фильтрации, например `GET /api/orders?tag=urgent`. Повторное добавление и удаление отсутствующего тега сохраняют набор и версию. Устаревшая версия возвращает HTTP 409 с кодом `VERSION_CONFLICT`. Читать теги могут все роли, менять их могут MANAGER и ADMIN у неархивных заказов в статусах `NEW`, `CONFIRMED` и `IN_DELIVERY`.

### Массовые операции

`POST /api/orders/bulk` доступен MANAGER и ADMIN. Передайте от 1 до 100 элементов `items` с уникальными `id` и текущими `version`. Поддерживаются `ARCHIVE`, `RESTORE`, `CHANGE_STATUS` с полем `status`, а также `ADD_TAG` и `REMOVE_TAG` с полем `tag`.

Пример запроса с устаревшей версией второго заказа

```json
{
  "operation": "ADD_TAG",
  "tag": "urgent",
  "items": [
    {"id":"20000000-0000-0000-0000-000000000008","version":0},
    {"id":"20000000-0000-0000-0000-000000000009","version":99}
  ]
}
```

Пример частично успешного ответа HTTP 200

```json
{
  "total": 2,
  "succeeded": 1,
  "failed": 1,
  "results": [
    {"id":"20000000-0000-0000-0000-000000000008","success":true,"code":null,"message":null,"version":1},
    {"id":"20000000-0000-0000-0000-000000000009","success":false,"code":"VERSION_CONFLICT","message":"Order version is stale","version":null}
  ]
}
```

Каждый элемент и его аудит сохраняются в отдельной транзакции. Результаты возвращаются в порядке запроса. Для корректного пакета ответ всегда HTTP 200 с результатами, в том числе когда все элементы завершились ошибкой. Некорректный пакет возвращает HTTP 400 до обработки элементов. Успешные повторы операций с тегами записываются в аудит с указанием, что набор уже был в запрошенном состоянии.

## Импорт и экспорт CSV через Swagger

Откройте Swagger UI, войдите как ADMIN и укажите access JWT через **Authorize**. API экспорта также доступен MANAGER и VIEWER. Preview и apply доступны ADMIN и MANAGER.

В **GET /api/orders/export → Try it out** доступны те же фильтры и сортировка, что у списка заказов. По умолчанию выгружаются неархивные заказы. Допустимые значения `page` и `size` проверяются, в файл попадает вся отфильтрованная выборка.

```http
GET /api/orders/export?status=CONFIRMED&amountCategory=MEDIUM&sort=totalPrice,desc
```

Скачиваемый файл `orders.csv` имеет тип `text/csv;charset=UTF-8`, кодировку UTF-8 с BOM и разделитель `;`. Первая запись содержит заголовки. Даты записываются как `YYYY-MM-DD`, суммы — с десятичной точкой. Кавычки внутри экранированного поля удваиваются. Формульные префиксы в текстовых полях защищены ведущим апострофом, собственный ведущий апостроф удваивается. Импорт восстанавливает исходное значение защищённых полей `orderNumber` и `description`.

```csv
orderNumber;customerId;customerName;bouquetId;bouquetName;quantity;orderDate;deliveryDate;status;paid;description;totalPrice;amountCategory;archived;version
```

| Столбцы | Правила импорта |
|---|---|
| `customerId`, `bouquetId`, `quantity`, `orderDate` | Обязательны заголовки и значения. Для справочников используются UUID существующих записей. |
| `orderNumber` | Необязателен. Используется для поиска существующего заказа. Новые номера выдаёт сервер. |
| `version` | Обязателен при обновлении существующего заказа. При создании версия назначается сервером. |
| `status`, `paid` | Необязательны. При создании по умолчанию `NEW` и `false`. При обновлении пустое поле сохраняет текущее значение. |
| `deliveryDate`, `description` | Необязательны. Пустое или пропущенное поле задаёт отсутствие значения, за исключением сохранения существующего пустого описания. |
| `customerName`, `bouquetName`, `totalPrice`, `amountCategory`, `archived` | Информационные. Сумма определяется правилами заказа, архивность управляется обычными операциями архивации и восстановления. |

Импорт принимает UTF-8 с BOM или без него, до 5 МиБ и до 1000 записей данных. Порядок столбцов можно менять. Повторяющиеся и неизвестные заголовки, файл без данных, превышение лимитов и нарушения синтаксиса возвращают HTTP 400. Номера записей в ответе считаются с заголовком как записью 1. Поле с переносом строки остаётся частью одной CSV-записи.

### Preview и apply

В **POST /api/orders/import/preview → Try it out** выберите файл и укажите `mode`. В **POST /api/orders/import/apply → Try it out** отправьте файл и режим повторно. Оба запроса используют `multipart/form-data`, файл передаётся в поле `file`.

- `CREATE_ONLY` создаёт заказы для строк с пустым или неизвестным номером и отклоняет строки с существующим номером.
- `UPSERT` создаёт заказы для строк с пустым или неизвестным номером и обновляет существующий заказ при актуальной версии. UUID и номер существующего заказа сохраняются.
- Новые заказы создаются в статусе `NEW`. Для обновлений действуют обычные ограничения заказов. Если номер повторён внутри файла, отклоняются все строки с этим номером.
- Preview не расходует номера. Apply заново проверяет файл и состояние БД, обрабатывает строки независимо и сохраняет успешные изменения вместе с аудитом.
- Повторный импорт строк с пустым или всё ещё неизвестным номером может создать дубликаты. Для повторного обновления используйте фактический номер и актуальную версию.

Пример `new-orders.csv` для demo-базы

```csv
customerId;bouquetId;quantity;orderDate;description
00000000-0000-0000-0000-000000000001;10000000-0000-0000-0000-000000000001;1;2026-08-01;"Открытка; подпись ""С праздником!"""
00000000-0000-0000-0000-000000000001;10000000-0000-0000-0000-000000000001;abc;2026-08-01;
```

Пример `update-orders.csv` для UPSERT на исходных demo-данных

```csv
orderNumber;customerId;bouquetId;quantity;orderDate;paid;description;version
ORD-000008;00000000-0000-0000-0000-000000000006;10000000-0000-0000-0000-000000000003;1;2026-09-20;true;Без упаковки;0
```

```powershell
curl.exe -H "Authorization: Bearer $env:ACCESS_TOKEN" -F "mode=CREATE_ONLY" -F "file=@new-orders.csv;type=text/csv" http://localhost:8080/api/orders/import/preview
curl.exe -H "Authorization: Bearer $env:ACCESS_TOKEN" -F "mode=CREATE_ONLY" -F "file=@new-orders.csv;type=text/csv" http://localhost:8080/api/orders/import/apply
```

Пример ответа preview для `new-orders.csv`

```json
{
  "total": 2, "created": 1, "updated": 0, "failed": 1,
  "rows": [
    {
      "row": 2, "action": "CREATE", "id": null, "orderNumber": null,
      "data": {
        "customerId": "00000000-0000-0000-0000-000000000001",
        "bouquetId": "10000000-0000-0000-0000-000000000001",
        "quantity": 1, "orderDate": "2026-08-01", "deliveryDate": null,
        "status": "NEW", "paid": false, "description": "Открытка; подпись \"С праздником!\"", "version": null
      },
      "errors": []
    },
    {
      "row": 3, "action": "ERROR", "id": null, "orderNumber": null,
      "data": {
        "customerId": "00000000-0000-0000-0000-000000000001",
        "bouquetId": "10000000-0000-0000-0000-000000000001",
        "quantity": null, "orderDate": "2026-08-01", "deliveryDate": null,
        "status": null, "paid": null, "description": null, "version": null
      },
      "errors": [{"field":"quantity","code":"INVALID_VALUE","message":"Invalid value for quantity"}]
    }
  ]
}
```

Пример ответа apply на чистой demo-базе. Первая строка содержит фактический UUID, номер и версию. Ошибка второй строки остаётся в массиве `rows`. Оба ответа возвращают HTTP 200.

```json
{
  "total": 2, "created": 1, "updated": 0, "failed": 1,
  "rows": [
    {
      "row": 2, "action": "CREATE", "id": "ef8c622d-8fe1-4492-a290-51906703583c", "orderNumber": "ORD-000013",
      "data": {
        "customerId": "00000000-0000-0000-0000-000000000001",
        "bouquetId": "10000000-0000-0000-0000-000000000001",
        "quantity": 1, "orderDate": "2026-08-01", "deliveryDate": null,
        "status": "NEW", "paid": false, "description": "Открытка; подпись \"С праздником!\"", "version": 0
      },
      "errors": []
    },
    {
      "row": 3, "action": "ERROR", "id": null, "orderNumber": null,
      "data": {
        "customerId": "00000000-0000-0000-0000-000000000001",
        "bouquetId": "10000000-0000-0000-0000-000000000001",
        "quantity": null, "orderDate": "2026-08-01", "deliveryDate": null,
        "status": null, "paid": null, "description": null, "version": null
      },
      "errors": [{"field":"quantity","code":"INVALID_VALUE","message":"Invalid value for quantity"}]
    }
  ]
}
```

## Аналитика заказов

`GET /api/analytics/summary` доступен VIEWER, MANAGER и ADMIN. В Swagger откройте операцию, укажите access JWT через **Authorize** и выполните запрос без параметров.

| Поля ответа | Правило расчёта |
|---|---|
| `metrics.totalOrders`, `nonArchivedOrders`, `archivedOrders` | Все заказы и разбиение по признаку `archived`. Статус заказа учитывается независимо. |
| `metrics.paidOrders` | Число заказов с `paid=true`, включая архивные. |
| `metrics.averageOrderPrice`, `minOrderPrice`, `maxOrderPrice` | Среднее, минимум и максимум сохранённой `totalPrice` по всем заказам. Для пустой выборки — `null`. |
| `metrics.deliveredRevenue` | Сумма сохранённой `totalPrice` по статусу `DELIVERED`, включая архивные и неоплаченные заказы. При отсутствии доставленных заказов — `0.00`. |
| `metrics.totalCustomers`, `totalBouquets` | Все записи справочников, включая деактивированные и записи без заказов. |
| `metrics.cancellationRatePercent` | Число заказов `CANCELLED`, делённое на общее число заказов и умноженное на 100. Учитывается архив, для пустой выборки — `0.00`. |
| `byStatus`, `byAmountCategory` | Количество заказов по каждому статусу и каждой ценовой категории, включая нули. `LOW` < 3000, `MEDIUM` от 3000 включительно до 5000, `HIGH` от 5000 включительно. |
| `byCustomer`, `byBouquet` | Группы по UUID клиента или букета с названием и числом заказов. Присутствуют все группы с заказами, включая деактивированные справочники. Порядок по убыванию количества, затем по UUID. |
| `mostPopularBouquet` | Букет с наибольшим числом неотменённых заказов, включая архивные. При равенстве выбирается наименьший UUID. `count` содержит число таких заказов. При их отсутствии поле равно `null`. |

Денежные поля выражены в рублях. Средняя стоимость и доля отменённых округляются до двух знаков по правилу `HALF_UP`. Количества — целые числа. Для пустой БД группировки по клиентам и букетам возвращают пустые массивы.

Пример ответа HTTP 200 на исходных demo-данных

```json
{
  "metrics": {
    "totalOrders": 12,
    "nonArchivedOrders": 10,
    "archivedOrders": 2,
    "paidOrders": 3,
    "averageOrderPrice": 4466.67,
    "minOrderPrice": 1800.00,
    "maxOrderPrice": 8400.00,
    "totalCustomers": 6,
    "totalBouquets": 6,
    "deliveredRevenue": 14200.00,
    "cancellationRatePercent": 16.67
  },
  "byStatus": [
    {"status":"NEW","count":3},
    {"status":"CONFIRMED","count":2},
    {"status":"IN_DELIVERY","count":2},
    {"status":"DELIVERED","count":3},
    {"status":"CANCELLED","count":2}
  ],
  "byCustomer": [
    {"id":"00000000-0000-0000-0000-000000000001","name":"Анна Смирнова","count":2},
    {"id":"00000000-0000-0000-0000-000000000002","name":"Дмитрий Кузнецов","count":2},
    {"id":"00000000-0000-0000-0000-000000000003","name":"Ольга Иванова","count":2},
    {"id":"00000000-0000-0000-0000-000000000004","name":"Сергей Попов","count":2},
    {"id":"00000000-0000-0000-0000-000000000005","name":"Мария Соколова","count":2},
    {"id":"00000000-0000-0000-0000-000000000006","name":"Игорь Волков","count":2}
  ],
  "byBouquet": [
    {"id":"10000000-0000-0000-0000-000000000001","name":"Розы \"Классика\"","count":2},
    {"id":"10000000-0000-0000-0000-000000000002","name":"Пионы \"Нежность\"","count":2},
    {"id":"10000000-0000-0000-0000-000000000003","name":"Тюльпаны \"Весна\"","count":2},
    {"id":"10000000-0000-0000-0000-000000000004","name":"Хризантемы \"Уют\"","count":2},
    {"id":"10000000-0000-0000-0000-000000000005","name":"Свадебный \"Белый сад\"","count":2},
    {"id":"10000000-0000-0000-0000-000000000006","name":"Микс \"Полевой\"","count":2}
  ],
  "byAmountCategory": [
    {"category":"LOW","count":2},
    {"category":"MEDIUM","count":6},
    {"category":"HIGH","count":4}
  ],
  "mostPopularBouquet": {"id":"10000000-0000-0000-0000-000000000001","name":"Розы \"Классика\"","count":2}
}
```

## Управление пользователями и журнал аудита

Откройте Swagger UI, войдите как ADMIN со сменённым временным паролем и укажите access JWT через **Authorize**. Все маршруты раздела требуют роль ADMIN.

| Метод и путь | Результат |
|---|---|
| `GET /api/admin/users` | HTTP 200 и страница пользователей |
| `GET /api/admin/users/{id}` | HTTP 200 и карточка пользователя по UUID |
| `POST /api/admin/users` | HTTP 201 и карточка созданного пользователя |
| `PUT /api/admin/users/{id}` | HTTP 200 и карточка после замены имени, email, ролей и активности |
| `POST /api/admin/users/{id}/reset-password` | HTTP 204 |
| `GET /api/admin/audit` | HTTP 200 и страница событий |

Тело POST для создания

```json
{"fullName":"Анна Иванова","email":"anna.staff@example.test","roles":["MANAGER"],"temporaryPassword":"example-only-password"}
```

Пример ответа HTTP 201

```json
{
  "id": "ef8c622d-8fe1-4492-a290-51906703583c",
  "fullName": "Анна Иванова",
  "email": "anna.staff@example.test",
  "roles": ["MANAGER"],
  "active": true,
  "mustChangePassword": true,
  "createdAt": "2026-12-01T10:00:00Z",
  "updatedAt": "2026-12-01T10:00:00Z"
}
```

Тело PUT для деактивации и изменения роли. Для активации передайте `active: true`.

```json
{"fullName":"Анна Иванова","email":"anna.staff@example.test","roles":["VIEWER"],"active":false}
```

Тело POST для сброса пароля

```json
{"temporaryPassword":"example-reset-password"}
```

Допустимы роли `VIEWER`, `MANAGER` и `ADMIN`. Требуется хотя бы одна роль. Email сохраняется в нижнем регистре, совпадение без учёта регистра даёт HTTP 409. Создание активирует учётную запись. Временный пароль передаёт администратор. Пароль должен содержать минимум 12 символов и занимать максимум 72 байта UTF-8. До смены временного пароля доступны только предусмотренные операции авторизации.

Деактивация или снятие роли у последнего активного администратора дают HTTP 400 `LAST_ACTIVE_ADMIN`. При наличии других администраторов те же действия над собственной учётной записью дают HTTP 400 `SELF_ADMIN_CHANGE`. Изменение email, ролей или активности, а также сброс пароля отзывают все сессии пользователя. При отзыве ранее выданные access JWT и refresh-токены дают HTTP 401. Сброс снимает временную блокировку и обнуляет счётчик неудачных попыток входа. Успешные изменения и события аудита фиксируются в одной транзакции.

### Поиск пользователей и аудит

Для обоих списков `page` начинается с 0 и равен 0 по умолчанию. `size` по умолчанию равен 20, допустимый диапазон — 1–100. Формат сортировки — `поле,asc` или `поле,desc`. По умолчанию `createdAt,desc`. При равенстве применяется `id,asc`. Ответы содержат `content`, `page`, `size`, `totalElements`, `totalPages`.

- Пользователи. `search` ищет часть имени или email без учёта регистра. Фильтры `role` и `active` применяются совместно. Сортировка по `fullName`, `email` или `createdAt`.
- Аудит. `search` ищет часть описания без учёта регистра. `userId`, `eventType`, `entityType`, `entityId`, `correlationId` фильтруют по точному совпадению. `dateFrom` и `dateTo` — включительные границы ISO 8601 с часовым поясом. При передаче смещения через URL экранируйте `+` как `%2B`. Сортировка по `createdAt`, `eventType` или `entityType`.

```http
GET /api/admin/users?search=anna&role=MANAGER&active=true&sort=email,asc&size=10
GET /api/admin/audit?entityType=USER_ACCOUNT&eventType=RESET_PASSWORD&dateFrom=2026-12-01T10:00:00Z&sort=createdAt,desc
```

Пример ответа списка аудита

```json
{
  "content": [
    {
      "id": "43e2276b-bdf2-4551-a450-eb87d884906c",
      "userId": "52f115fa-6ee8-44c9-8ee8-ab61d1b4f793",
      "userFullName": "Администратор",
      "userEmail": "admin@example.test",
      "eventType": "RESET_PASSWORD",
      "entityType": "USER_ACCOUNT",
      "entityId": "ef8c622d-8fe1-4492-a290-51906703583c",
      "description": "Temporary password reset and all sessions revoked",
      "correlationId": "admin-password-reset",
      "createdAt": "2026-12-01T10:12:00Z"
    }
  ],
  "page": 0, "size": 20, "totalElements": 1, "totalPages": 1
}
```

Поля пользователя показывают текущие имя и email автора. При неизвестном пользователе все три поля пользователя равны `null`. `entityId` также может быть `null`. UUID удалённого заказа сохраняется в истории. Операции с учётной записью записываются с типами `CREATE`, `UPDATE`, `CHANGE_ROLES`, `ACTIVATE`, `DEACTIVATE` и `RESET_PASSWORD`.
