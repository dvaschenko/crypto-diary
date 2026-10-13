# Дневник / Diary

Личный дневник с открытым исходным кодом: записи из блоков, практики по шаблонам, отметки настроения. Любой абзац, ячейку практики или заметку можно закрыть замком: в базе она хранится зашифрованной и открывается секретным паролем.

*English version below.*

## Что умеет

- **Записи** из абзацев и пунктов списка. Каждый блок можно закрыть отдельно.
- **Практики**: «Разминка перед сценариями», утренние страницы, дневник благодарности, колесо баланса. Можно сделать свои шаблоны и поделиться ими с другими пользователями установки. Ответы всегда личные.
- **Настроение**: оценка 1–5, метки эмоций, заметка под замком, графики за 30 и 90 дней.
- **Несколько пользователей** в одной установке, каждый видит только своё.
- **Экспорт** в ZIP: JSON со всеми данными и Markdown для чтения.
- Интерфейс на русском и английском.

## Как запустить

Нужны Java 21 и PostgreSQL 16 (или Docker).

```bash
docker compose up -d diary-postgres      # база на localhost:5434, diary/diary
./gradlew bootRun                        # http://localhost:8080
```

Порт меняется так: `./gradlew bootRun --args='--server.port=8091'`. Параметры базы задаются в `src/main/resources/application.properties` (`main.datasource.*`) или переменными окружения Spring (`MAIN_DATASOURCE_URL` и т. д.).

Вход по умолчанию: `admin` / `admin`. Пользователей заводит администратор в «Пользователи» и даёт им роли `ui-minimal`, `diary-user` и `diary-own-rows`. Саморегистрации нет.

Тесты: `./gradlew test`. Нужен Docker, база поднимается через Testcontainers.

## Перед тем как открыть дневник другим людям

- Смените пароль `admin` и удалите `ui.login.defaultUsername` и `ui.login.defaultPassword` из `application.properties`.
- У `admin` стоит роль полного доступа `system-full-access`. Записи он видит только свои (роль `diary-own-rows`), но может менять роли, а значит, выдать себе доступ к чужим открытым записям. Для боевой установки заведите администратору отдельную учётку с ролью `user-admin` (только управление пользователями) и снимите полный доступ с `admin`.
- Поставьте дневник за HTTPS (обратный прокси, например nginx или Caddy). Без HTTPS секретный пароль идёт по сети открытым текстом.
- Делайте резервные копии базы. Закрытые блоки в копии остаются зашифрованными.

## Что защищено, а что нет

Замок защищает **закрытые блоки, ячейки и заметки**. В базе лежит только шифротекст AES-256-GCM. Ключ данных у каждого пользователя свой, он завёрнут ключом из секретного пароля (Argon2id, 64 MiB, 3 прохода). Утечка базы, резервной копии или любопытный администратор установки содержимое не откроют.

**Не защищены:**
- открытые блоки, заголовки записей, даты;
- оценки и метки настроения (по ним строятся графики);
- общие шаблоны практик.

**Пока дневник открыт, ключ находится в памяти сервера.** Тот, кто управляет сервером, теоретически может его достать. Шифрование происходит на сервере, а не в браузере. В Java нельзя гарантировать, что в памяти не останется копий ключа или текста. Дневник сам закрывается через 15 минут бездействия (`diary.vault.idle-timeout`) и при выходе.

**Забытый секретный пароль не восстановить.** Его нигде нет, ни в базе, ни у администратора. «Сбросить пароль» в настройках позволяет задать новый, но всё закрытое при этом пропадёт.

Вход защищён от перебора: после 5 неверных паролей пара «логин + IP» блокируется на 5 минут. После 5 неверных секретных паролей включается пауза от 30 секунд до 15 минут.

## Экспорт

«Настройки → Скачать архив». В архиве:
- `diary.json`: записи с блоками, отметки, свои шаблоны и метки. Закрытые тексты лежат шифротекстом (`cipher`, `nonce`, `aad` в base64) вместе с параметрами хранилища: солью, параметрами Argon2, `wrappedKey`, `wrapNonce`, `wrapAad`. Зная секретный пароль, их можно расшифровать вне дневника;
- `entries/*.md` по файлу на запись и `mood.md`: для чтения, закрытое показано как «🔒 скрыто».

Импорта пока нет.

## Лицензия

<!-- Choose a license before publishing (e.g. MIT or Apache-2.0) and put it in LICENSE. -->

---

# Diary (English)

An open-source personal diary: entries made of blocks, practices from templates, mood check-ins. Any paragraph, practice cell or note can be locked: it is stored encrypted and opened with a secret password.

## Features

- **Entries** of paragraphs and list items, each block lockable on its own.
- **Practices**: warm-up wishes, morning pages, gratitude journal, wheel of life. Own templates, shareable with other users of the same installation; answers are always private.
- **Mood**: score 1–5, emotion tags, lockable note, charts for 30 and 90 days.
- **Several users** per installation, everyone sees only their own data.
- **Export** to ZIP: JSON with all data and Markdown for reading.
- Russian and English UI.

## Running

Java 21 and PostgreSQL 16 (or Docker).

```bash
docker compose up -d diary-postgres      # database on localhost:5434, diary/diary
./gradlew bootRun                        # http://localhost:8080
```

Other port: `./gradlew bootRun --args='--server.port=8091'`. Database settings: `main.datasource.*` in `src/main/resources/application.properties` or Spring environment variables (`MAIN_DATASOURCE_URL` etc.).

Default login `admin` / `admin`. The administrator creates users in "Users" and grants them `ui-minimal`, `diary-user` and `diary-own-rows`; there is no self sign-up.

Tests: `./gradlew test` (needs Docker, PostgreSQL comes from Testcontainers).

## Before letting other people in

- Change the `admin` password and remove `ui.login.defaultUsername` / `ui.login.defaultPassword` from `application.properties`.
- `admin` has `system-full-access`. It sees only its own entries (`diary-own-rows`), but it can change roles and thus grant itself access to other users' open entries. For a real installation create a separate administrator with `user-admin` only (user management) and take full access away from `admin`.
- Put the diary behind HTTPS (a reverse proxy such as nginx or Caddy). Without it the secret password travels in clear text.
- Back up the database; locked blocks stay encrypted in backups.

## What is protected and what is not

**Locked blocks, cells and notes** are stored only as AES-256-GCM ciphertext. Every user has their own data key, wrapped by a key derived from the secret password (Argon2id, 64 MiB, 3 passes). A leaked database, a backup or a curious administrator cannot read them.

**Not protected:** open blocks, entry titles, dates, mood scores and tags (charts are built from them), shared practice templates.

**While the diary is open, the key is in the server's memory**, so whoever controls the server could in theory get it: encryption happens on the server, not in the browser, and Java cannot guarantee that no copies of the key or text stay in memory. The diary locks itself after 15 minutes of inactivity (`diary.vault.idle-timeout`) and on logout.

**A forgotten secret password cannot be recovered**: it is stored nowhere. "Reset password" in Settings lets you set a new one, but everything locked is lost.

Login is protected against brute force: 5 wrong passwords block login+IP for 5 minutes. 5 wrong secret passwords start a pause of 30 seconds up to 15 minutes.

## Export

Settings → Download archive. `diary.json` holds entries with blocks, check-ins, own templates and tags; locked texts are ciphertext (`cipher`, `nonce`, `aad`, base64) together with the vault parameters (salt, Argon2 parameters, `wrappedKey`, `wrapNonce`, `wrapAad`), so they can be decrypted outside the diary with the secret password. `entries/*.md` (one file per entry) and `mood.md` are for reading, locked texts appear as "🔒 hidden". No import yet.

## License

<!-- Choose a license before publishing (e.g. MIT or Apache-2.0) and put it in LICENSE. -->
