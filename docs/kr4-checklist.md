# Чек-лист приёмки КР №4

A — прямые HTTP-запросы к реальному Spring Boot и отдельному PostgreSQL на порту 18080. I — инструментальные тесты на Pixel 7 API 35. Backend-тесты Spring Boot запущены отдельно на H2. PASS относится к указанному уровню проверки. Для мобильного поведения без отдельного подтверждения сохранён NOT TESTED.

Пользователь подтвердил Gradle Sync, запуск приложения и работу входа, а также сообщил об общей успешной ручной проверке. Подробного журнала шагов нет, поэтому остальные строки опираются на отдельные свидетельства.

## Авторизация

| Требование | Статус | Место в коде | Проверка | Результат | Ручная проверка |
|---|---|---|---|---|---|
| Вход с корректными данными | **PASS** | `MainActivity.login/password/logout, SessionManager, SecureTokenStorage` | API A, пользователь | NATIVE-вход через API успешен. Пользователь подтвердил вход из приложения. | Нет |
| Ошибка при неправильном пароле | **NOT TESTED** | `MainActivity.login/password/logout, SessionManager, SecureTokenStorage` | API A | Сервер вернул 401. Сообщение в UI отдельно не проверялось. | Да, сообщение UI |
| Передача типа клиента NATIVE | **PASS** | `MainActivity.login/password/logout, SessionManager, SecureTokenStorage` | FlowerShopApiTest, API A | Заголовок присутствует в запросе Retrofit, сервер принимает NATIVE. | Нет |
| Access JWT хранится только в памяти | **PASS** | `MainActivity.login/password/logout, SessionManager, SecureTokenStorage` | I, обзор SessionManager | В тестовом SharedPreferences после входа один зашифрованный элемент без access-токена. | Нет |
| Refresh-токен зашифрован | **PASS** | `MainActivity.login/password/logout, SessionManager, SecureTokenStorage` | I | Android Keystore шифрует и расшифровывает refresh. Открытого значения в SharedPreferences нет. | Нет |
| Обязательная смена временного пароля | **PASS** | `MainActivity.login/password/logout, SessionManager, SecureTokenStorage` | API A | Чтение заказов запрещено до смены, прежний access отозван после смены. | Да, переход в UI |
| Добровольная смена пароля | **NOT TESTED** | `MainActivity.login/password/logout, SessionManager, SecureTokenStorage` | сверка реализации | Самостоятельного подтверждения этого пункта на заявленном уровне нет. | Да |
| Восстановление сессии после повторного запуска | **NOT TESTED** | `MainActivity.login/password/logout, SessionManager, SecureTokenStorage` | I | Новый SessionManager восстановил сессию из зашифрованного хранилища. Перезапуск процесса с реальным сервером отдельно не воспроизводился. | Да, перезапуск процесса |
| Обновление просроченного access JWT | **NOT TESTED** | `MainActivity.login/password/logout, SessionManager, SecureTokenStorage` | сверка реализации | Самостоятельного подтверждения этого пункта на заявленном уровне нет. | Да |
| Синхронизация параллельных refresh-запросов | **PASS** | `MainActivity.login/password/logout, SessionManager, SecureTokenStorage` | I | Два запроса с прежним access получили один новый access при одной ротации с подменённым транспортом. | Да, истечение JWT с реальным сервером |
| Выход | **PASS** | `MainActivity.login/password/logout, SessionManager, SecureTokenStorage` | I и API A | Хранилище очищено на устройстве. Серверный logout отозвал прежний access. | Да, навигация UI |
| Недоступность защищённых экранов после выхода | **NOT TESTED** | `MainActivity.login/password/logout, SessionManager, SecureTokenStorage` | сверка реализации | Самостоятельного подтверждения этого пункта на заявленном уровне нет. | Да |

## Главное меню

| Требование | Статус | Место в коде | Проверка | Результат | Ручная проверка |
|---|---|---|---|---|---|
| Отображение текущего пользователя | **NOT TESTED** | `MainActivity.menu/resumeScreen` | сверка реализации | Самостоятельного подтверждения этого пункта на заявленном уровне нет. | Да |
| Доступность всех необходимых разделов | **NOT TESTED** | `MainActivity.menu/resumeScreen` | сверка реализации | Самостоятельного подтверждения этого пункта на заявленном уровне нет. | Да |
| Скрытие административных разделов для остальных ролей | **NOT TESTED** | `MainActivity.menu/resumeScreen` | сверка реализации | Самостоятельного подтверждения этого пункта на заявленном уровне нет. | Да |
| Корректная навигация | **NOT TESTED** | `MainActivity.menu/resumeScreen` | сверка реализации | Самостоятельного подтверждения этого пункта на заявленном уровне нет. | Да |

## Аналитика

| Требование | Статус | Место в коде | Проверка | Результат | Ручная проверка |
|---|---|---|---|---|---|
| Общее количество заказов | **PASS** | `MainActivity.analytics, AnalyticsTest` | API A, AnalyticsTest | В отдельном PostgreSQL получено 2 заказа. В тестах проверены пустая и наполненная выборки. | Да, UI |
| Активные и архивные заказы | **PASS** | `MainActivity.analytics, AnalyticsTest` | AnalyticsTest | Серверные счётчики проверены на активных и архивных записях. | Да, UI |
| Оплаченные и неоплаченные заказы | **PASS** | `MainActivity.analytics, AnalyticsTest` | AnalyticsTest | Проверены paidOrders и общее количество для вычисления неоплаченных. | Да, UI |
| Средний числовой показатель | **PASS** | `MainActivity.analytics, AnalyticsTest` | AnalyticsTest | Проверено среднее значение стоимости с округлением. | Да, UI |
| Группировка по справочнику | **PASS** | `MainActivity.analytics, AnalyticsTest` | AnalyticsTest | Проверены группы по клиенту и букету. | Да, UI |
| Группировка по статусу | **PASS** | `MainActivity.analytics, AnalyticsTest` | AnalyticsTest | Проверены группировки по статусам, включая нулевые значения. | Да, UI |
| Группировка по ценовой категории | **PASS** | `MainActivity.analytics, AnalyticsTest` | AnalyticsTest | Проверены группы LOW, MEDIUM и HIGH. | Да, UI |
| Соответствие данных ответу backend | **NOT TESTED** | `MainActivity.analytics, AnalyticsTest` | API A | API вернул totalOrders=2. Сравнение всех показателей с экраном отдельно не выполнялось. | Да, сверка экрана |

## Заказы

| Требование | Статус | Место в коде | Проверка | Результат | Ручная проверка |
|---|---|---|---|---|---|
| RecyclerView | **NOT TESTED** | `MainActivity.orders/filters/details/orderForm, OrderAdapter` | сверка реализации | Самостоятельного подтверждения этого пункта на заявленном уровне нет. | Да |
| Серверный поиск | **PASS** | `MainActivity.orders/filters/details/orderForm, OrderAdapter` | API A | Поиск по имени клиента вернул обе тестовые записи. | Да, ввод в UI |
| Поиск по кириллице | **PASS** | `MainActivity.orders/filters/details/orderForm, OrderAdapter` | API A | Кириллическое имя найдено в PostgreSQL. | Да, ввод в UI |
| Расширенные фильтры | **NOT TESTED** | `MainActivity.orders/filters/details/orderForm, OrderAdapter` | сверка реализации | Самостоятельного подтверждения этого пункта на заявленном уровне нет. | Да |
| Сортировка | **PASS** | `MainActivity.orders/filters/details/orderForm, OrderAdapter` | API A | Сортировка по сумме по возрастанию вернула заказ на 5000 на второй странице. | Да, выбор сортировки в UI |
| Серверная пагинация | **PASS** | `MainActivity.orders/filters/details/orderForm, OrderAdapter` | API A | При размере 1 сервер вернул ожидаемый заказ для page=1. | Да, кнопки UI |
| SwipeRefreshLayout | **NOT TESTED** | `MainActivity.orders/filters/details/orderForm, OrderAdapter` | сверка реализации | Самостоятельного подтверждения этого пункта на заявленном уровне нет. | Да |
| Открытие карточки | **NOT TESTED** | `MainActivity.orders/filters/details/orderForm, OrderAdapter` | сверка реализации | Самостоятельного подтверждения этого пункта на заявленном уровне нет. | Да |
| Создание заказа | **PASS** | `MainActivity.orders/filters/details/orderForm, OrderAdapter` | API A | MANAGER создал два заказа. VIEWER получил 403, количество 0 отклонено с 400. | Да, UI |
| Редактирование заказа | **PASS** | `MainActivity.orders/filters/details/orderForm, OrderAdapter` | API A | Сервер принял изменение по текущей версии и отклонил устаревшую. | Да, UI |
| Изменение оплаты | **PASS** | `MainActivity.orders/filters/details/orderForm, OrderAdapter` | API A | PUT изменил paid с false на true. | Да, UI |
| Изменение статуса | **PASS** | `MainActivity.orders/filters/details/orderForm, OrderAdapter` | API A | PUT перевёл тестовый заказ в CONFIRMED. | Да, UI |
| Серверный расчёт стоимости | **PASS** | `MainActivity.orders/filters/details/orderForm, OrderAdapter` | API A | Суммы 3000 и 5000 рассчитаны из цены букета и количества. | Нет |
| Корректность категорий на границах 3000 и 5000 | **PASS** | `MainActivity.orders/filters/details/orderForm, OrderAdapter` | API A | 3000 → MEDIUM, 5000 → HIGH. | Нет |
| Архивирование | **PASS** | `MainActivity.orders/filters/details/orderForm, OrderAdapter` | OrderOperationsTest | Серверная операция проверена на тестовых записях. | Да, UI |
| Восстановление | **PASS** | `MainActivity.orders/filters/details/orderForm, OrderAdapter` | OrderOperationsTest | Серверная операция восстановления проверена на тестовых записях. | Да, UI |
| Окончательное удаление архивного заказа администратором | **NOT TESTED** | `MainActivity.orders/filters/details/orderForm, OrderAdapter` | сверка реализации | Самостоятельного подтверждения этого пункта на заявленном уровне нет. | Да |
| Обработка HTTP 409 | **PASS** | `MainActivity.orders/filters/details/orderForm, OrderAdapter` | API A и FlowerShopApiTest | Старая версия отклонена с HTTP 409, код и correlation ID разобраны тестом клиента. | Да, сообщение UI |

## Справочники

| Требование | Статус | Место в коде | Проверка | Результат | Ручная проверка |
|---|---|---|---|---|---|
| Просмотр клиентов | **PASS** | `MainActivity.catalog/customerEditor/bouquetEditor, CatalogController` | API A | VIEWER получил созданного клиента. | Да, UI |
| Создание клиента | **PASS** | `MainActivity.catalog/customerEditor/bouquetEditor, CatalogController` | API A | ADMIN создал тестового клиента. | Да, UI |
| Изменение клиента | **PASS** | `MainActivity.catalog/customerEditor/bouquetEditor, CatalogController` | API A | ADMIN изменил телефон. | Да, UI |
| Активация и деактивация клиента | **PASS** | `MainActivity.catalog/customerEditor/bouquetEditor, CatalogController` | API A | Ответы подтвердили false и true в поле active. | Да, UI |
| Просмотр букетов | **PASS** | `MainActivity.catalog/customerEditor/bouquetEditor, CatalogController` | API A | VIEWER получил созданный букет. | Да, UI |
| Создание букета | **PASS** | `MainActivity.catalog/customerEditor/bouquetEditor, CatalogController` | API A | ADMIN создал тестовый букет, MANAGER получил 403. | Да, UI |
| Изменение букета | **PASS** | `MainActivity.catalog/customerEditor/bouquetEditor, CatalogController` | API A | Цена изменена с 3000 до 5000 для нового заказа. | Да, UI |
| Активация и деактивация букета | **PASS** | `MainActivity.catalog/customerEditor/bouquetEditor, CatalogController` | API A | Оба запроса администратора завершились успешно. | Да, UI |
| Ограничения ролей | **PASS** | `MainActivity.catalog/customerEditor/bouquetEditor, CatalogController` | API A | Создание букета менеджером запрещено. | Да, UI |

## Заметки и теги

| Требование | Статус | Место в коде | Проверка | Результат | Ручная проверка |
|---|---|---|---|---|---|
| Загрузка заметок | **PASS** | `MainActivity.notes/noteEditor/tags, FlowerShopApi` | OrderOperationsTest | Серверный список проверен по области заказа. | Да, UI |
| Создание заметки | **PASS** | `MainActivity.notes/noteEditor/tags, FlowerShopApi` | OrderOperationsTest | Проверены создание, автор от сервера и область заказа. | Да, UI |
| Изменение заметки | **PASS** | `MainActivity.notes/noteEditor/tags, FlowerShopApi` | OrderOperationsTest | Проверены обновление и правила владения. | Да, UI |
| Удаление заметки | **NOT TESTED** | `MainActivity.notes/noteEditor/tags, FlowerShopApi` | сверка реализации | Самостоятельного подтверждения этого пункта на заявленном уровне нет. | Да |
| Закрепление заметки | **PASS** | `MainActivity.notes/noteEditor/tags, FlowerShopApi` | OrderOperationsTest | Сервер сортирует закреплённые заметки первыми. | Да, UI |
| Отображение автора и времени | **NOT TESTED** | `MainActivity.notes/noteEditor/tags, FlowerShopApi` | OrderOperationsTest | Данные автора и времени возвращаются сервером, экран отдельно не сверялся. | Да, UI |
| Ограничения редактирования чужих заметок | **PASS** | `MainActivity.notes/noteEditor/tags, FlowerShopApi` | OrderOperationsTest | Проверены владение заметкой и область заказа. | Да, UI |
| Добавление тега | **PASS** | `MainActivity.notes/noteEditor/tags, FlowerShopApi` | API A | Тег появился в серверном ответе. | Да, UI |
| Удаление тега | **PASS** | `MainActivity.notes/noteEditor/tags, FlowerShopApi` | API A и FlowerShopApiTest | Старый DELETE с JSON дал 400. Комбинация DELETE и query-параметров успешно удалила тег. Retrofit проверен отдельным тестом. | Да, нажатие в UI |
| Обновление версии заказа | **PASS** | `MainActivity.notes/noteEditor/tags, FlowerShopApi` | API A и OrderOperationsTest | После добавления тега новая версия использована для удаления. | Да, UI |

## Массовые операции

| Требование | Статус | Место в коде | Проверка | Результат | Ручная проверка |
|---|---|---|---|---|---|
| Выбор нескольких заказов | **NOT TESTED** | `MainActivity.toggleSelected/chooseBulk, OrderBulkService` | сверка реализации | Самостоятельного подтверждения этого пункта на заявленном уровне нет. | Да |
| Массовое архивирование | **PASS** | `MainActivity.toggleSelected/chooseBulk, OrderBulkService` | OrderOperationsTest | Операция ARCHIVE проверена в тестовой БД. | Да, UI |
| Массовое восстановление | **PASS** | `MainActivity.toggleSelected/chooseBulk, OrderBulkService` | OrderOperationsTest | Операция RESTORE проверена в тестовой БД. | Да, UI |
| Массовое изменение статуса | **PASS** | `MainActivity.toggleSelected/chooseBulk, OrderBulkService` | OrderOperationsTest | Операция CHANGE_STATUS проверена в тестовой БД. | Да, UI |
| Массовое добавление тега | **PASS** | `MainActivity.toggleSelected/chooseBulk, OrderBulkService` | API A | ADD_TAG дал 1 успех и 1 ошибку для отсутствующей записи. | Да, UI |
| Массовое удаление тега | **PASS** | `MainActivity.toggleSelected/chooseBulk, OrderBulkService` | OrderOperationsTest | Операция REMOVE_TAG проверена в тестовой БД. | Да, UI |
| Отображение частичного успеха и ошибок | **NOT TESTED** | `MainActivity.toggleSelected/chooseBulk, OrderBulkService` | API A и OrderOperationsTest | Сервер вернул раздельные счётчики и результаты. Отображение UI отдельно не проверялось. | Да, UI |

## CSV

| Требование | Статус | Место в коде | Проверка | Результат | Ручная проверка |
|---|---|---|---|---|---|
| Выбор файла через системный picker | **NOT TESTED** | `MainActivity.chooseImport/previewCsv/csvReport/exportCsv, OrderCsvController` | сверка реализации | Самостоятельного подтверждения этого пункта на заявленном уровне нет. | Да |
| Multipart-запрос | **NOT TESTED** | `MainActivity.chooseImport/previewCsv/csvReport/exportCsv, OrderCsvController` | OrderCsvTest | Backend принял multipart-файл в тесте. Отправка с Android отдельно не проверялась. | Да, UI |
| Предварительная проверка | **PASS** | `MainActivity.chooseImport/previewCsv/csvReport/exportCsv, OrderCsvController` | OrderCsvTest | Preview проверяет строки без изменений в БД и без расходования номера заказа. | Да, диалог UI |
| Отображение корректных и ошибочных строк | **NOT TESTED** | `MainActivity.chooseImport/previewCsv/csvReport/exportCsv, OrderCsvController` | сверка реализации | Самостоятельного подтверждения этого пункта на заявленном уровне нет. | Да |
| Запрет подтверждения при ошибках preview | **NOT TESTED** | `MainActivity.chooseImport/previewCsv/csvReport/exportCsv, OrderCsvController` | сверка реализации | Самостоятельного подтверждения этого пункта на заявленном уровне нет. | Да |
| Импорт CREATE_ONLY | **PASS** | `MainActivity.chooseImport/previewCsv/csvReport/exportCsv, OrderCsvController` | OrderCsvTest | Создание с выдачей номеров проверено на тестовой БД. | Да, импорт на эмуляторе |
| Импорт UPSERT | **PASS** | `MainActivity.chooseImport/previewCsv/csvReport/exportCsv, OrderCsvController` | OrderCsvTest | Обновление повторно проверяет версию и сохраняет историческую цену до изменения количества. | Да, импорт на эмуляторе |
| Отображение результата apply | **NOT TESTED** | `MainActivity.chooseImport/previewCsv/csvReport/exportCsv, OrderCsvController` | сверка реализации | Самостоятельного подтверждения этого пункта на заявленном уровне нет. | Да |
| Экспорт с фильтрами | **PASS** | `MainActivity.chooseImport/previewCsv/csvReport/exportCsv, OrderCsvController` | API A и OrderCsvTest | Изолированный backend вернул CSV при paid=true. Тест проверил фильтрацию, сортировку и BOM. | Да, сохранение файла |
| Сохранение файла через системный диалог | **NOT TESTED** | `MainActivity.chooseImport/previewCsv/csvReport/exportCsv, OrderCsvController` | сверка реализации | Самостоятельного подтверждения этого пункта на заявленном уровне нет. | Да |

## Администрирование

| Требование | Статус | Место в коде | Проверка | Результат | Ручная проверка |
|---|---|---|---|---|---|
| Просмотр пользователей | **NOT TESTED** | `MainActivity.adminList/userEditor/resetPassword/adminFilters, AdminController` | сверка реализации | Самостоятельного подтверждения этого пункта на заявленном уровне нет. | Да |
| Поиск пользователей | **PASS** | `MainActivity.adminList/userEditor/resetPassword/adminFilters, AdminController` | AdminTest | Проверены поиск по имени и email и сочетание с фильтрами. | Да, UI |
| Создание пользователя | **PASS** | `MainActivity.adminList/userEditor/resetPassword/adminFilters, AdminController` | API A | Созданы тестовые MANAGER и VIEWER с временными паролями. | Да, UI |
| Редактирование пользователя | **NOT TESTED** | `MainActivity.adminList/userEditor/resetPassword/adminFilters, AdminController` | сверка реализации | Самостоятельного подтверждения этого пункта на заявленном уровне нет. | Да |
| Изменение ролей | **NOT TESTED** | `MainActivity.adminList/userEditor/resetPassword/adminFilters, AdminController` | сверка реализации | Самостоятельного подтверждения этого пункта на заявленном уровне нет. | Да |
| Активация и деактивация | **NOT TESTED** | `MainActivity.adminList/userEditor/resetPassword/adminFilters, AdminController` | сверка реализации | Самостоятельного подтверждения этого пункта на заявленном уровне нет. | Да |
| Сброс временного пароля | **NOT TESTED** | `MainActivity.adminList/userEditor/resetPassword/adminFilters, AdminController` | сверка реализации | Самостоятельного подтверждения этого пункта на заявленном уровне нет. | Да |
| Просмотр аудита | **PASS** | `MainActivity.adminList/userEditor/resetPassword/adminFilters, AdminController` | API A | ADMIN получил непустую страницу событий. | Да, UI |
| Поиск событий аудита | **PASS** | `MainActivity.adminList/userEditor/resetPassword/adminFilters, AdminController` | AdminTest | Проверены фильтры, границы дат и пагинация аудита. | Да, UI |
| Недоступность административных функций другим ролям | **PASS** | `MainActivity.adminList/userEditor/resetPassword/adminFilters, AdminController` | API A и AdminTest | MANAGER и VIEWER получили 403 на журнал аудита. | Да, видимость меню |

## Дополнительные требования методички

| Требование | Статус | Место в коде | Проверка | Результат | Ручная проверка |
|---|---|---|---|---|---|
| Отдельная форма и обязательные поля, выбор справочников и статуса, количество, оплата, версия | **NOT TESTED** | `MainActivity.orderForm/renderOrderForm` | Обзор кода, API A | Сервер отклонил количество 0 и устаревшую версию. Валидация полей и выбор значений через форму ожидают проверки. | Да |
| Ввод тегов | **NOT TESTED** | `MainActivity.details/tags` | Обзор кода, API A | В карточке есть отдельный экран тегов. Проверены серверное добавление и удаление. | Да |
| Обновление справочника после записи | **NOT TESTED** | `MainActivity.catalog/customerEditor/bouquetEditor` | Обзор кода | Повторный запрос после сохранения предусмотрен. Обновление экрана отдельно не зафиксировано. | Да |
| Retrofit, Gson и предметные DTO | **PASS** | `FlowerShopApi, model, FlowerShopApiTest` | JVM | Контракт создаётся, UUID, версия и денежное значение преобразуются корректно. | Нет |
| Bearer и correlation ID | **NOT TESTED** | `ApiClient` | Обзор перехватчиков, API A | API принимает Bearer и возвращает correlation ID при конфликте. Заголовки успешного защищённого запроса из приложения отдельно не сняты. | Да |
| Authenticator и однократный повтор после 401 | **NOT TESTED** | `ApiClient, SessionManager` | I, обзор кода | Проверена синхронизация SessionManager. Полный цикл 401 и повтор исходного запроса через Authenticator с реальным истёкшим JWT не воспроизводился. | Да |
| Истечение или отзыв, возврат на вход | **NOT TESTED** | `SessionManager.refresh, MainActivity.request` | API A | Старый refresh и отозванный access дали 401. Возврат на вход через Android UI отдельно не зафиксирован. | Да |
| Сеть вне UI-потока | **NOT TESTED** | `MainActivity.run` | Обзор кода | Сетевые действия передаются ExecutorService. Отдельная проверка StrictMode не проводилась. | Да |
| Сетевая ошибка с возможностью повторить действие | **NOT TESTED** | `MainActivity.showError/restore` | Обзор кода | Предусмотрено сообщение при IOException. Разрыв связи во время работы не воспроизводился. | Да |
| Пароли и токены не сохраняются открыто | **PASS** | `SecureTokenStorage, SessionManager, view_login.xml` | I, обзор кода | Хранилище содержит только шифротекст refresh. Поле пароля исключено из сохранения состояния. | Нет |
| Разделение WEB и NATIVE | **PASS** | `SecurityConfig, AuthController, NativeAuthController` | API A, Spring Boot, React | WEB-вход с NATIVE-заголовком без CSRF отклонён. NATIVE получает отдельный JSON-ответ. Тесты WEB-сессии прошли. | Да, короткий вход через браузер |
| Java, SDK, Gradle Wrapper, XML, разрешение INTERNET | **PASS** | `android-client/app/build.gradle, gradle/wrapper, app/src/main` | Сборки debug и release | Проект воспроизводится из каталога Android. XML используется для оболочки, входа и строк списков. Остальные формы и меню создаются нативно в Java. Отдельного res/menu нет. | Нет |
| Версии и три обязательные категории unit-тестов | **PASS** | `app/build.gradle, app/src/test` | Gradle | Прошли проверки пароля, денежного формата и статусов, а также тесты REST. | Нет |

## Технические результаты

| Проверка | Статус | Место в коде или отчёт | Способ и результат | Ручная проверка |
|---|---|---|---|---|
| Backend | **PASS** | `backend/src/test` | Maven, 111 тестов Spring Boot и сервисов, без ошибок. | Нет |
| Веб | **PASS** | `frontend/test, frontend/dist` | 24 теста и production-сборка Vite. Веб-UI в браузере отдельно не повторялся. | Да, WEB-вход и список заказов |
| Android JVM | **PASS** | `app/build/test-results/testDebugUnitTest` | Gradle, 7 тестов. | Нет |
| Android Lint | **PASS** | `app/build/reports/lint-results-debug.html` | 0 ошибок, 1 рекомендация обновить Gradle Wrapper. Предупреждение AGP о SDK 37.0 сохраняется. | Нет |
| APK debug и release | **PASS** | `app/build/outputs/apk` | Оба варианта собраны. Debug подписан, release без подписи и с HTTPS placeholder. | Да, для развёрнутого release нужен действительный HTTPS-URL и подпись |
| Эмулятор и реальный backend | **PASS** | `SessionSecurityTest` | Pixel 7 API 35, три инструментальных теста прошли без пропусков. Через HTTP получен health UP, защищённый список без JWT вернул 401. Итоговый debug APK установлен и запущен. | Да, полноценный авторизованный сценарий UI |
| HTTP debug, HTTPS release | **PASS** | `debug_network.xml, AndroidManifest.xml, app/build.gradle` | I проверил два разрешённых хоста и запрет для других. Конфигурация release запрещает cleartext и отклоняет HTTP как адрес API. | Да, HTTPS к развёрнутому серверу |
| Секреты и журналы | **PASS** | `.gitignore, SecureTokenStorage, ApiClient` | Проверены Git-кандидаты и выборка журналов запуска. Совпадений с проверенными признаками JWT и тестового bootstrap-пароля не найдено. | Да, при авторизованном сеансе проверить Logcat |

Исправлен контракт удаления тега. Retrofit передаёт `tag` и `version` в query, как ожидает `OrderController.removeTag`. Для изменяющих API-проверок использованы образ запущенного backend и отдельный PostgreSQL. Рабочие данные и Docker volumes сохранены. Контейнеры приёмки остановлены, временный файл тестового пароля удалён.
