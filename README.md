# FinTrack

**FinTrack** — Android-приложение для личного учёта доходов и расходов: голосовой ввод, категории и лимиты, отчёты, синхронизация через Firebase и резервная копия в Google Таблицу.

## Скачать

Последний APK: [Releases](https://github.com/aspiringcoder-ru/FinTrack/releases/latest).

> Начиная с версии 1.5 APK собирается как release и подписывается отдельным release-ключом. Для установки 1.5 поверх 1.4 удалите старую версию; данные в Firestore вернутся после входа в Google-аккаунт.

## Возможности

- Доходы и расходы, общий баланс и сводка за день, неделю, месяц или год.
- Голосовой ввод прямо с главной: «Потратил 450 на кофе», «Такси 500», «Зарплата 95 тысяч»; новые категории создаются автоматически.
- Гибкие категории: добавление, редактирование, удаление, иконки, цвета и месячные лимиты.
- Поиск по операциям по категории, комментарию, дате и сумме.
- Группировка операций по дням с датой и итогом за день.
- Отчёты и уведомления по расписанию.
- Синхронизация между устройствами через Firebase Firestore: при входе в тот же Google-аккаунт история подтягивается автоматически.
- Резервная копия в свою Google Таблицу через Apps Script: пользователь создаёт таблицу, вставляет готовый скрипт и указывает URL веб-приложения.
- Блокировка приложения: PIN/пароль и отпечаток пальца (настраивается на каждом устройстве отдельно).

## Технологии

- Kotlin, Jetpack Compose, Material 3
- Firebase Authentication и Cloud Firestore
- Gradle 9.3.1, Android SDK 37, JDK 17
- Google Apps Script для резервной копии в Google Таблицу
- GitHub Actions для сборки APK

## Требования

- Android 7.0 (API 24) и выше.
- Google-аккаунт для входа и облачной синхронизации.

## Первый запуск

1. Войдите через Google-аккаунт.
2. При необходимости настройте категории: **Ещё → Разделы и категории**.
3. Включите защиту входа: **Ещё → Безопасность и аккаунт**.
4. Для резервной копии: **Ещё → Резервная копия** — в приложении есть кнопка «Скопировать скрипт» и пошаговая инструкция.

### Скриншоты

| Обзор | Операции | Сводка | Настройки |
|:---:|:---:|:---:|:---:|
| <img src="docs/screenshots/dashboard.jpg" width="200" alt="Обзор"> | <img src="docs/screenshots/operations.jpg" width="200" alt="Операции"> | <img src="docs/screenshots/summary.jpg" width="200" alt="Сводка"> | <img src="docs/screenshots/settings.jpg" width="200" alt="Настройки"> |

## Сборка

```bash
# локальная отладочная сборка
gradle :app:assembleDebug

# релизная сборка (нужен upload.keystore и переменные KEYSTORE_PATH, STORE_PASSWORD, KEY_PASSWORD)
gradle :app:assembleRelease
```

CI: workflow **Build Android APK** запускается вручную из вкладки Actions и собирает `assembleRelease`. Для подписи используются GitHub Secrets `RELEASE_KEYSTORE_BASE64` и `RELEASE_KEYSTORE_PASSWORD`.

## Релизы

- [v1.6](https://github.com/aspiringcoder-ru/FinTrack/releases/tag/v1.6) — ровная сетка автоблокировки, «Тёмная» без переноса, добавлена украинская гривна (₴), исправлены стрелки в карточках доходов и расходов.
- [v1.5](https://github.com/aspiringcoder-ru/FinTrack/releases/tag/v1.5) — голосовой ввод прямо с главной с автоматическим созданием категорий, круглый микрофон по центру, удалена плитка «Таблица», отдельный release-ключ.
- [v1.4](https://github.com/aspiringcoder-ru/FinTrack/releases/tag/v1.4) — release-сборка без отладочного флага, защита данных от backup, приватные уведомления, очистка кэша при выходе, усиленный PIN/пароль.
- [v1.3](https://github.com/aspiringcoder-ru/FinTrack/releases/tag/v1.3) — запоминаемый период на главной, независимый от раздела «Сводка».
- [v1.2](https://github.com/aspiringcoder-ru/FinTrack/releases/tag/v1.2) — выбор периода на главной, круговые графики доходов и расходов, исправления интерфейса.
- [v1.1](https://github.com/aspiringcoder-ru/FinTrack/releases/tag/v1.1) — импорт старой базы `mmDB-backup.db` и переименование в FinTrack.
- [v1.0](https://github.com/aspiringcoder-ru/FinTrack/releases/tag/v1.0) — первый релиз.
- Новые версии публикуются в разделе **Releases** с APK-файлом. Перед релизом увеличивайте `versionCode`/`versionName` в `app/build.gradle.kts`.

## Структура

- `app/src/main/java/com/example/` — исходный код приложения
- `app/src/main/java/com/example/data/` — модели и работа с Firebase
- `app/src/main/java/com/example/ui/` — экраны и компоненты
- `app/src/main/java/com/example/voice/` — голосовой парсер
- `app/src/main/java/com/example/security/` — блокировка приложения
- `firestore.rules` — правила безопасности Firestore
- `.github/workflows/` — сборка APK
