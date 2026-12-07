# Flower Shop CRM для Android

Нативный Java-клиент КР №4 для REST API КР №3. Приложение использует общую PostgreSQL через Spring Boot. Экраны включают вход, смену пароля, заказы, клиентов, букеты, аналитику, пользователей и аудит.

## Окружение

- Android Studio с поддержкой AGP 8.13.2, JDK 17 для Gradle и Android SDK Platform 37. Android SDK Build-Tools установятся при синхронизации, если приняты лицензии и доступен репозиторий Google.
- Эмулятор Android или физическое устройство с Android 8.0 (API 26) и выше. В Device Manager создайте устройство с образом API 35 для проверки поведения targetSdk 35.
- Docker Desktop для backend и PostgreSQL. Backend использует JDK 21.

Java 17 и XML, Groovy DSL, Gradle Wrapper 8.13, AGP 8.13.2, compileSdk 37, targetSdk 35, minSdk 26. AppCompat 1.7.0, Activity 1.10.1, CoordinatorLayout 1.2.0, RecyclerView 1.4.0, SwipeRefreshLayout 1.1.0, Material 1.12.0. Retrofit и Gson Converter 2.11.0, OkHttp 4.12.0, Gson 2.11.0. JUnit 4.13.2, AndroidX Test JUnit 1.2.1, Espresso 3.6.1, desugar_jdk_libs 2.1.5.

## Запуск

Подготовьте `.env` и выполните команды из корня репозитория. [Инструкция КР №3](../README.md#запуск)

```powershell
docker compose --env-file .env -f backend/docker-compose.yml up --build -d --wait
Invoke-RestMethod http://localhost:8080/actuator/health
```

Команда пересобирает backend с NATIVE-маршрутами, используя заданное окружение Compose. Для демонстрационных операций выберите изолированный проект и учётные записи из уже подготовленного набора [тестовых данных КР №3](../README.md#тестовые-данные).

Откройте каталог `android-client` в Android Studio. В настройках Gradle выберите JDK 17. Через SDK Manager установите Android SDK Platform 37 и Platform-Tools. После Gradle Sync запустите конфигурацию `app` на эмуляторе и войдите под существующей учётной записью.

Debug по умолчанию использует `http://10.0.2.2:8080/api/`. Для запуска по USB выполните следующие команды.

```powershell
adb devices
adb reverse tcp:8080 tcp:8080
Set-Location android-client
.\gradlew.bat :app:installDebug '-PFLOWERSHOP_DEBUG_API_URL=http://127.0.0.1:8080/api/'
```

В release задайте `-PFLOWERSHOP_API_URL=https://ваш-сервер/api/`. Значение по умолчанию `https://example.invalid/api/` служит placeholder. Для release включены R8, удаление неиспользуемых ресурсов и запрет HTTP. Debug допускает HTTP к двум локальным адресам.

## Сборка и тестирование

Выполните сборку, тесты и lint из каталога `android-client`.

```powershell
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
```

Ожидаемый путь APK — `app/build/outputs/apk/debug/app-debug.apk`. С установленным эмулятором или подключённым устройством выполните `adb install -r app/build/outputs/apk/debug/app-debug.apk`.

Если Gradle не видит SDK, задайте `sdk.dir` через Android Studio или настройте `ANDROID_HOME`. Если запросы не проходят, проверьте `/actuator/health`, адрес сборки, `adb reverse` для устройства и наличие NATIVE-маршрутов в запущенной версии backend. Ошибка загрузки Gradle или зависимостей требует доступа к официальным репозиториям. Текущие результаты и статусы мобильных проверок указаны в [чек-листе](../docs/kr4-checklist.md).

Сборка проверена с Gradle 8.13, AGP 8.13.2 и Android SDK Platform 37.0. Если SDK ещё не установлен, установите Platform 37.0 через SDK Manager. Команда `sdkmanager --licenses` позволяет просмотреть и принять лицензии при установке через Command-line Tools.

Для release выполните `.\gradlew.bat :app:assembleRelease`. Без настройки подписи результат сохраняется в `app/build/outputs/apk/release/app-release-unsigned.apk`.

Для тестов на эмуляторе проверьте `adb devices` и выполните `.\gradlew.bat :app:connectedDebugAndroidTest`. При запущенном backend добавьте аргумент PowerShell `'-Pandroid.testInstrumentationRunnerArguments.liveBackend=true'`. Сетевой тест читает health и проверяет отказ на неавторизованный запрос заказов. Для демонстрации с данными используйте отдельную БД и подготовленные учётные записи из раздела «Тестовые данные» корневого README.

## Экраны и роли

| Экран | Возможности |
|---|---|
| Вход и меню | Восстановление сессии, смена временного или обычного пароля, выход |
| Заказы | Серверный поиск, фильтры, сортировка, страницы, архив, карточка, заметки и теги, CSV |
| Клиенты и букеты | Просмотр, а для ADMIN также добавление, изменение и управление активностью |
| Аналитика | KPI и серверные группировки по статусу, категории, клиенту и букету |
| Пользователи и аудит | Серверные списки, поиск, фильтры, страницы. ADMIN управляет учётными записями и открывает детали аудита |

VIEWER читает данные и экспортирует CSV. MANAGER дополнительно работает с заказами, заметками, тегами, массовыми операциями и импортом. ADMIN также окончательно удаляет архивные заказы, редактирует справочники и открывает административные разделы. Backend проверяет все права и правила предметной области.

При удержании строки заказа она включается в выбранные для массовой операции. CSV импортируется через системный диалог, затем пользователь видит preview и подтверждает загрузку, если сервер принял все строки. Для демонстрации начните с экспорта файла и следуйте [сценарию защиты](../docs/kr4-defense.md).

## Код и авторизация

`app/src/main/java` содержит пакеты `model`, `net`, `security`, `ui`, `ui.adapter` и `util`. `app/src/main/res` содержит макеты, тему и текст приложения. `app/src/debug` хранит локальную сетевую настройку, а `app/src/test` — JVM-тесты.

Android отправляет `X-Client-Type: NATIVE` на `/api/auth/native/login`, `refresh` и `logout`. Access JWT используется из памяти. Refresh-токен зашифрован AES-GCM ключом Android Keystore и хранится в закрытых SharedPreferences. При 401 клиент синхронизирует refresh, проверяет поколение сессии и повторяет запрос один раз. После смены пароля требуется новый вход. HTTP и сетевые ошибки выводятся на экране. При конфликте версии откройте запись заново, чтобы принять актуальные данные.

При пересоздании экрана сохраняются раздел, фильтры, страница и идентификатор открытого заказа. Незавершённые правки формы, массовый выбор и проверенный CSV нужно заново открыть или выбрать.

[Архитектура и карта API](../docs/kr4-architecture.md)
