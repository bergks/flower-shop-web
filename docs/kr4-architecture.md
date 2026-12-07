# Архитектура Android-клиента

`FlowerShopApplication` создаёт один `ApiClient` на процесс. `model` содержит REST-модели с UUID, денежными полями BigDecimal и датами ISO. `net` содержит Retrofit-интерфейс, общий OkHttp-клиент и преобразование HTTP-ошибок. `security` управляет сессией и хранилищем. `ui` содержит формы и навигацию, `ui.adapter` привязывает страницы заказов и событий к RecyclerView, `util` форматирует суммы и статусы и проверяет пароль.

Запросы выполняются в рабочем потоке. Экран принимает результат в главном потоке, если совпадает номер операции и Activity ещё существует. При пересоздании восстанавливаются выбранный раздел, поисковые параметры, страницы и идентификатор заказа. Массовый выбор и проверенный файл CSV относятся к текущему экземпляру экрана. Пароли в Bundle не попадают.

Android передаёт тип NATIVE в заголовке `X-Client-Type`. В backend добавлены три JSON-маршрута, которые используют существующий AuthService, ротацию, отзыв, проверки активной учётной записи и аудит. Контроллер принимает JSON без Cookie, возвращает токены с `Cache-Control: no-store`. WEB-маршруты продолжают требовать CSRF и используют прежнюю cookie. `/auth/me` и `/auth/change-password` используют действующий Bearer JWT.

Refresh выполняется отдельным OkHttp-клиентом без authenticator. SessionManager синхронизирует ротацию и проверяет поколение сессии. Параллельные 401 на один JWT получают уже обновлённый JWT, когда первая ротация успешна. Клиент проверяет число ответов в цепочке, ограничивая повтор ресурса одной попыткой. Для восстановления сессии refresh расшифровывается локально ключом Android Keystore. При отзыве refresh память и сохранённая запись очищаются.

Список заказов использует нумерацию страниц с нуля и `totalPages` из ответа. Поиск передаётся серверу спустя 350 мс после ввода. Изменение фильтров сбрасывает страницу. Карточка использует текущую `version` при записи, а теги используют версию из ответа отдельного маршрута. Backend рассчитывает сумму и ценовую категорию. LOW имеет сумму меньше 3000, MEDIUM — от 3000 до 5000 без включения 5000, HIGH — от 5000.

CSV использует Android Storage Access Framework. Preview и apply отправляют одни и те же байты файла в поле multipart `file` и режим через query `mode`. Apply доступен после успешного preview без ошибочных строк. Экспорт передаёт текущие фильтры и потоково записывает результат в URI документа.

## Карта REST API

Пути приведены относительно `/api/`.

| Раздел | Контракт |
|---|---|
| Сессия | POST `auth/native/login`, `auth/native/refresh`, `auth/native/logout`<br>GET `auth/me`<br>POST `auth/change-password` |
| Заказы | GET и POST `orders`<br>GET, PUT, DELETE `orders/{id}`<br>POST `orders/{id}/restore`<br>DELETE `orders/{id}/permanent` |
| Заметки и теги | GET и POST `orders/{id}/notes`<br>PUT и DELETE `orders/{id}/notes/{noteId}`<br>GET, POST и DELETE `orders/{id}/tags` |
| Массовые операции | POST `orders/bulk`. Для каждой записи передаются UUID и версия. |
| CSV | GET `orders/export`<br>POST `orders/import/preview`, `orders/import/apply` |
| Справочники | GET и POST `customers`, `bouquets`<br>PUT `{id}`<br>POST `{id}/activate`, `{id}/deactivate` |
| Аналитика | GET `analytics/summary` |
| Администрирование | GET и POST `admin/users`<br>GET и PUT `admin/users/{id}`<br>POST `admin/users/{id}/reset-password`<br>GET `admin/audit` |

Контракт КР №3 первоначально поддерживал только WEB-refresh через cookie. Добавление NATIVE сохраняет прежние методы, таблицы и миграции.
