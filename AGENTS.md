# Habitly

Эти правила действуют для всего репозитория. Общайся с пользователем по-русски и кратко. Имена в коде и комментарии пиши по-английски. Сохраняй русский язык интерфейса. Читай файлы по задаче, используй точечный поиск и ограничивай вывод команд. Повторно открывай файл, когда нужны новые сведения или он изменился.

## Устройство проекта

Habitly — офлайн-трекер привычек, наград и помодоро для Android. Корень Git содержит этот файл, публичный `README.md`, `LICENSE` и каталог `Habitly/`. Открывай **`Habitly/`** в Android Studio. Здесь и далее пути в таблице указаны от этого каталога.

| Путь | Назначение |
| --- | --- |
| `settings.gradle.kts`, `build.gradle.kts` | Единственный модуль `:app`, репозитории Google и Maven Central, версии плагинов Android, Compose, сериализации и KSP. |
| `gradle/wrapper/`, `gradlew`, `gradlew.bat`, `gradle.properties` | Версия Gradle, запуск сборки, параметры JVM, AndroidX и стиля Kotlin. |
| `app/build.gradle.kts` | Идентификатор приложения `com.habitly.app`, уровни SDK, версии приложения, зависимости и тестовый раннер. |
| `app/src/main/AndroidManifest.xml` | Объявляет Application, стартовую Activity, разрешение на уведомления и правила системного резервирования. |
| `app/src/main/res/`, `app/src/main/assets/licenses/` | Шрифты, иконки, тема, XML-правила резервирования и тексты лицензий. |
| `app/src/main/java/com/habitly/app/` | Код приложения. Компоненты перечислены ниже относительно этого пакета. |
| `app/src/test/`, `app/src/androidTest/` | Локальные тесты правил на JUnit 4 и инструментальные проверки Compose и Room. |
| `README.md`, `TESTING.md`, `reports/`, `screenshots/` | Описание поведения, результаты проверок конкретных версий и иллюстрации. Для 1.3.0 задокументирована сборка debug APK, тесты и lint тогда пропустили. |

### Компоненты и поток данных

- `HabitlyApplication.kt` создаёт общий `Repository`. Единственная `MainActivity.kt` запускает Compose и передаёт `AppViewModel` в `HabitlyApp`.
- `ui/App.kt` связывает Navigation Compose, экраны, системные диалоги выбора файла и импорт/экспорт. `HomeShop.kt` отвечает за главную, управление привычками, магазин и историю. `Editors.kt` содержит редакторы и настройки. `Insights.kt` — календарь и статистику, `StreakScreen.kt` — серию и вехи, `ClockScreen.kt` — часы и помодоро. Общие темы и компоненты находятся в `Design.kt`.
- `AppViewModel.kt` принимает действия UI, запускает корутины, отдаёт состояние через `StateFlow` и одноразовые сообщения через `SharedFlow`. После транзакции Room передаёт новое состояние подписчикам.
- `domain/Models.kt` определяет сериализуемый `AppState` и модели истории. `domain/Engine.kt` применяет правила расписания, XP, покупок, отмены, серий и заморозок. `domain/Pomodoro.kt` управляет фазами таймера. Начисление наград за завершённые фазы выполняет `Engine.settleTimer`.
- `notifications/Reminders.kt` планирует уникальную работу WorkManager. `ReminderWorker` проверяет оставшиеся задачи, настройки, время и разрешение, затем планирует следующий запуск.

### Хранение и совместимость

`data/Repository.kt` хранит в Room/SQLite (`habitly.db`, схема 1) одну строку `app_state` с `id = 1`. Поле `payload` содержит JSON всего `AppState`, включая настройки, привычки, журнал операций и таймер. `Repository.mutate` читает актуальную строку, обрабатывает истекшие фазы таймера, применяет действие и записывает результат в одной `withTransaction`. В Preferences DataStore `appearance` дублируется только тема.

`backup/Backup.kt` отвечает за сериализацию, валидацию и обновление формата. Экспорт — открытый JSON формата 4, импорт — форматы 1–4 до 16 МиБ через Storage Access Framework. После подтверждения `Repository.replace` проверяет состояние и заменяет его транзакционно. Системное резервирование отключено.

При изменении модели проверяй чтение существующей строки Room и импорт старых копий. Версии схемы Room, JSON и APK ведутся отдельно. Сохраняй целочисленные значения XP, разницу между заработанным и зачисленным XP, историю расписаний и защиту от повторного начисления при повторах операций. Для календаря используй локальные ISO-даты, для таймера — существующую пару настенного и монотонного времени.

## Разработка, сборка и проверки

Следуй официальному стилю Kotlin (`kotlin.code.style=official`). Размещай правила в `domain/`, постоянные изменения проводи через репозиторий. Compose-экраны получают состояние и обработчики действий. Для изменённых правил подбирай тесты на границы, повторы и совместимость данных.

Сборка использует Gradle Wrapper 9.4.1, AGP 9.2.1, плагины Compose и Kotlin Serialization 2.2.21 и KSP 2.3.14. Интерфейс построен на Compose BOM 2025.10.01 и Material 3. Основные библиотеки — Lifecycle, Navigation Compose, Room с компилятором KSP, Preferences DataStore, WorkManager и kotlinx.serialization. Точные версии смотри в двух `build.gradle.kts`.

Подготовь JDK 17 или 21, Android SDK Platform 37 и совместимые Build Tools. Укажи SDK через `ANDROID_HOME` или `sdk.dir` в локальном `Habitly/local.properties`. Минимальный API устройства — 26, compile/target — 37. Первое разрешение зависимостей требует доступа к репозиториям.

Из корня Git в PowerShell:

```powershell
Set-Location Habitly
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
```

На Linux/macOS из `Habitly/` используй `sh ./gradlew` с теми же задачами. Debug APK появляется в `app/build/outputs/apk/debug/app-debug.apk`. HTML-отчёты находятся в `app/build/reports/tests/testDebugUnitTest/` и `app/build/reports/lint-results-debug.html`.

После каждой задачи проверяй сборку и соответствующие тесты. `EngineTest.kt` охватывает правила календаря, серии, покупок, XP и копий. Для изменений UI, Room и интеграции с Android дополнительно запускай `.\gradlew.bat :app:connectedDebugAndroidTest` на выделенном эмуляторе или тестовом устройстве. `DeviceTest.kt` перед каждым тестом заменяет базу свежим состоянием. При сбое укажи команду, причину и какие проверки успели выполниться.

## Git

1. В начале задачи выполни `git status --short --branch`, `git fetch origin` и `git branch -vv`. Сверь ветку с upstream. Если она только отстаёт и рабочее дерево чистое, обнови её через `git pull --ff-only`. При расхождении истории или конфликте останови интеграцию и сообщи пользователю затронутые ветки или файлы.
2. Оставляй посторонние пользовательские правки на месте, включая уже подготовленные в индексе. Добавляй только файлы или фрагменты своей задачи. Перед коммитом проверь `git diff --cached --check` и содержимое `git diff --cached`. Изолируй коммит, если в индексе есть чужие изменения.
3. Исключай секреты, пароли, ключи подписи, локальные настройки SDK, кеши, APK/AAB и другие результаты сборки. Артефакт выпуска прикрепляй к GitHub Release.
4. Завершай задачу осмысленным коммитом на английском в формате Conventional Commits, например `docs: document the release workflow`. После успешного коммита автоматически выполни обычный `git push` в upstream без дополнительного подтверждения. Проверь итоговый статус. При отклонённом push сверь удалённую ветку и сообщи о конфликте. Force push и переписывание существующих коммитов запрещены.

## Выпуск по явному запросу пользователя

1. Сверь последнюю опубликованную версию, тег и сертификат её APK. Документация 1.3.0 описывает APK с debug-подписью. Для установки поверх него Android требует совместимую подпись. Если подходящий приватный ключ недоступен, сообщи об этом до публикации. Выбор нового ключа для распространения согласуй с пользователем.
2. Обнови `versionName` и увеличь `versionCode` в `Habitly/app/build.gradle.kts`. В корневом `CHANGELOG.md` добавь версию, дату и изменения для пользователя. Создай файл при первом выпуске по этому процессу. Выполни проверки из раздела выше.
3. Из `Habitly/` выполни `.\gradlew.bat :app:assembleRelease`. В текущем Gradle-файле отсутствует `signingConfig` для release. Для файла `app/build/outputs/apk/release/app-release-unsigned.apk` используй инструменты из Android SDK Build Tools. Пример для PowerShell при доступных через PATH инструментах, с подготовленными переменными `$keystore` (внешний путь) и `$aliasName`:

   ```powershell
   $dir = 'app/build/outputs/apk/release'
   $apk = "$dir/Habitly-$version.apk"
   zipalign -c -P 16 -v 4 "$dir/app-release-unsigned.apk"
   apksigner sign --ks $keystore --ks-key-alias $aliasName --out $apk "$dir/app-release-unsigned.apk"
   apksigner verify --verbose --print-certs $apk
   ```

   Задай `$version` равной новому `versionName`. Выполняй команды последовательно, проверяя код выхода. Если требуется выравнивание, создай выровненную копию через `zipalign -P 16 -v 4` до подписи. Пароль вводи по защищённому запросу инструмента. Сверь SHA-256 сертификата с опубликованным APK, проверь package name и обе версии через `aapt dump badging`. На тестовом устройстве проверь обновление через `adb install -r` поверх предыдущего выпуска с сохранением данных. [apksigner](https://developer.android.com/tools/apksigner) · [zipalign](https://developer.android.com/tools/zipalign)
4. Закоммить и отправь изменения версии и журнала. Поставь аннотированный тег `v<versionName>` на проверенный коммит и отправь именно этот тег. Для GitHub Release используй описание этой версии из CHANGELOG и подписанный APK. Например, из `Habitly/`, где `$notes` указывает на файл описания:

   ```powershell
   git tag -a "v$version" -m "Habitly $version"
   git push origin "refs/tags/v$version"
   gh release create "v$version" $apk --verify-tag --title "Habitly $version" --notes-file $notes
   gh release view "v$version" --json url,tagName,assets
   ```

   Проверь тег, имя и размер вложения. При повторном запуске продолжай с уже созданного тега или релиза, предварительно сверив коммит и артефакт.
