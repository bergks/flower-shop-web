# Flower Shop Web

Внутренняя система учёта заказов цветочного магазина. Веб-интерфейс написан на React, API — на Spring Boot, данные хранятся в PostgreSQL.

## Запуск

Нужен запущенный Docker с Compose. Команды выполняются в PowerShell из корня проекта.

```powershell
if (-not (Test-Path .env)) { Copy-Item .env.example .env }

$jwtKey = New-Object byte[] 32
$rng = [Security.Cryptography.RandomNumberGenerator]::Create()
$rng.GetBytes($jwtKey)
$rng.Dispose()
[Convert]::ToBase64String($jwtKey)
```

В `.env` задайте свой `POSTGRES_PASSWORD` для новой БД и сохраните выведенный ключ в `JWT_SECRET_BASE64`. Для уже настроенного проекта используйте текущие значения.

Для первого запуска с новой БД задайте `BOOTSTRAP_ADMIN_ENABLED=true`, `BOOTSTRAP_ADMIN_EMAIL` и `BOOTSTRAP_ADMIN_PASSWORD`. Временный пароль должен содержать минимум 12 символов и занимать до 72 байт в UTF-8. Имя администратора можно задать через `BOOTSTRAP_ADMIN_NAME`.

```powershell
docker compose --env-file .env -f backend/docker-compose.yml up --build -d --wait
```

Откройте [веб-интерфейс](http://localhost:8080/). Войдите с указанными email и временным паролем, смените пароль и войдите снова. После создания администратора задайте `BOOTSTRAP_ADMIN_ENABLED=false`, очистите `BOOTSTRAP_ADMIN_PASSWORD` в `.env` и повторите команду запуска.

Состояние сервера можно проверить по [`/actuator/health`](http://localhost:8080/actuator/health). Для остановки выполните `docker compose --env-file .env -f backend/docker-compose.yml down`. Данные сохраняются в Docker-томе.

## Функции и маршруты

После входа главная страница открывает список заказов.

| Маршрут | Что можно сделать |
| --- | --- |
| `/login` | Войти по email и паролю |
| `/profile`, `/change-password` | Посмотреть данные своей учётной записи и сменить пароль |
| `/orders` | Искать, фильтровать и сортировать заказы, просматривать архив и экспортировать CSV. Менеджер и администратор могут импортировать CSV с предварительной проверкой и выполнять массовые операции |
| `/orders/new` | Создать заказ с выбором клиента и букета. Доступно менеджеру и администратору |
| `/orders/:id` | Посмотреть заказ, заметки и теги. Менеджер и администратор могут редактировать заказ, управлять заметками и тегами, архивировать и восстанавливать заказ. Окончательное удаление из архива доступно администратору |
| `/customers`, `/bouquets` | Просматривать справочники клиентов и букетов. Администратор может добавлять, редактировать, активировать и деактивировать записи |
| `/analytics` | Смотреть статистику заказов, выручку по доставленным заказам и популярность букетов |
| `/admin/users`, `/admin/audit` | Управлять учётными записями и ролями, сбрасывать пароли и просматривать журнал действий. Доступно администратору |

Роль `VIEWER` даёт доступ к просмотру рабочих разделов и экспорту CSV. `MANAGER` также может работать с заказами, а `ADMIN` управляет системой.

Основные маршруты REST API:

| Маршрут | Назначение |
| --- | --- |
| `/api/auth/*` | Вход, выход, обновление сессии, профиль и смена пароля |
| `/api/orders`, `/api/orders/{id}` | Список, создание и работа с отдельным заказом |
| `/api/orders/{id}/notes`, `/api/orders/{id}/tags`, `/api/orders/bulk` | Заметки, теги и массовые операции |
| `/api/orders/export`, `/api/orders/import/preview`, `/api/orders/import/apply` | Экспорт CSV, предварительная проверка и применение импорта |
| `/api/customers`, `/api/bouquets` | Справочники клиентов и букетов |
| `/api/analytics/summary` | Сводка по заказам |
| `/api/admin/users`, `/api/admin/audit` | Пользователи и аудит |

Чтобы открыть документацию API, войдите как администратор и перейдите в [раздел Swagger API](http://localhost:8080/admin/swagger). Нажмите **Скопировать токен**, затем **Открыть Swagger UI**. В Swagger нажмите **Authorize** и вставьте токен. Там доступны методы, параметры и схемы ответов.

## КР №4. Android-клиент

Откройте `android-client` в Android Studio после запуска backend. Инструкции по SDK, адресу REST API, сборке и входу находятся в [README Android-клиента](android-client/README.md).

## Тестовые данные

### Быстрый старт в отдельной БД

Настройте `.env` по разделу «Запуск» и включите создание администратора для новой БД. Вместо обычной команды запуска выполните:

```powershell
$env:SPRING_PROFILES_ACTIVE = 'demo,local'
$env:POSTGRES_PORT = '55433'
$env:BACKEND_PORT = '8081'
docker compose -p flower-shop-demo --env-file .env -f backend/docker-compose.yml up --build -d --wait
Remove-Item Env:SPRING_PROFILES_ACTIVE, Env:POSTGRES_PORT, Env:BACKEND_PORT
```

Откройте [демо-версию](http://localhost:8081/), войдите под созданным администратором и смените временный пароль. В отдельную базу автоматически загружаются 6 клиентов, 6 букетов и 12 заказов, включая архивные. В разделе **Заказы** попробуйте поиск по номеру `ORD-000001` и переключатель **Архив**. В разделе **Аналитика** можно посмотреть сводку по этим заказам.

Для повторного запуска используйте тот же блок команд. Для остановки выполните `docker compose -p flower-shop-demo --env-file .env -f backend/docker-compose.yml down`.

### Расширенный набор для демонстрации

Этот вариант добавляет в выбранную БД 25 клиентов, 15 букетов, 100 заказов, заметки, теги и четыре учётные записи сотрудников. Нужны запущенный проект и JDK 21. Команды ниже используют JAR из запущенного контейнера и загружают данные в БД обычного Compose-проекта с настройками из `.env.example`.

```powershell
New-Item -ItemType Directory -Force backend/target | Out-Null
docker compose --env-file .env -f backend/docker-compose.yml cp backend:/app/app.jar backend/target/demo-app.jar
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\backend\demo\seed-defense.ps1 -Container flower-shop-web-postgres-1 -Database flower_shop -DatabaseUser flower_shop_app -BackendJar backend/target/demo-app.jar
```

Укажите имя нужного контейнера PostgreSQL в `-Container` и значения `POSTGRES_DB` и `POSTGRES_USER` из `.env` в параметрах `-Database` и `-DatabaseUser`. Для отдельной demo-БД добавьте `-p flower-shop-demo` к команде `docker compose` и укажите контейнер `flower-shop-demo-postgres-1` в команде загрузки.

Сохраните временные пароли из вывода скрипта. Они выводятся только при первой загрузке. Войдите как `demo.manager1@example.com` или `demo.manager2@example.com`, чтобы проверить работу с заказами, и как `demo.viewer1@example.com` или `demo.viewer2@example.com`, чтобы проверить режим просмотра. При первом входе смените временный пароль. Повторный запуск скрипта пропускает уже загруженный набор.
