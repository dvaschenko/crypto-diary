# Крипто-дневник / Crypto diary

Личный дневник с открытым исходным кодом для тех, кто пишет заведомо тайное. Записи, практики, отметки настроения, свои шаблоны и метки — всё хранится зашифрованным. Писать можно в любой момент, даже когда дневник спрятан. Прочитать — только после ввода секретного пароля.

*English version below.*

## Как это устроено

- При первом входе вы задаёте **секретный пароль**. По умолчанию дневник предлагает фразу из шести случайных слов (≈77 бит), её нужно набрать по памяти. Свой пароль принимается, только если он не слабее (проверка nbvcxz, от 64 бит). Пароль от входа и секретный пароль — разные вещи.
- У каждого пользователя есть пара ключей X25519.
  - **Публичный ключ** лежит открыто. Каждый документ запечатывается им: X25519 + HKDF-SHA256 + AES-256-GCM, свой одноразовый ключ на каждое сохранение. Поэтому писать можно без пароля.
  - **Закрытый ключ** хранится зашифрованным ключом из пароля (Argon2id, 64 MiB, 3 прохода). Он нужен только чтобы читать. После «Открыть» он лежит в памяти сервера, пока дневник открыт.
- Всё личное — это строки одной таблицы `SEALED_DOCUMENT`: id, владелец, версия и шифротекст. Тип документа, даты, заголовки, тексты, оценки и метки — всё внутри шифротекста. Открытый текст дополняется до длины, кратной 512 байтам.
- **«Спрятать всё»** — красная кнопка на каждом экране и `Ctrl+Shift+H`. Закрытый ключ стирается из памяти, со всех открытых вкладок пропадает прочитанное.
- **Писать вслепую.** Пока дневник спрятан, можно создать новую запись, начать практику по встроенному или общему шаблону, отметить настроение. Прочитать написанное получится только после «Открыть».
- **Плавное сокрытие** (настраивается в «Настройках», хранится в браузере):
  - режим фокуса: размыто всё, кроме блока, который вы пишете;
  - шторка: через 30 секунд бездействия и сразу, как только вы ушли со вкладки, всё размывается; снимается клавишей или кликом;
  - «Спрятать всё» само через 5 минут без активности. На сервере стоит страховка: 15 минут.
- Браузеру не даём лишнего:
  - поле секретного пароля браузер не узнаёт как пароль и не предлагает сохранить, но гарантировать этого нельзя;
  - проверка орфографии, автоперевод и история форм отключены;
  - страницы не кешируются;
  - заголовки запрещают странице камеру, микрофон, геолокацию и захват экрана.

## Паранойя

- **Пароль-паника.** Если вас заставят открыть дневник, введите его вместо секретного. Дневник молча уничтожится, откроется новый пустой, и паника станет его обычным паролем. Подвохи:
  - в резервных копиях базы старый дневник остаётся (зашифрованный вашим настоящим паролем);
  - уничтожение данных под давлением может иметь юридические последствия;
  - исходники открыты, так что о функции может знать и тот, кто давит.
- **Dead man's switch.** Можно выбрать 7, 30 или 90 дней: не входили столько — дневник стирается сам. Отсчёт начинается заново при каждом входе и «Открыть»; сколько осталось, видно в «Настройках». Время последнего визита хранится открыто.
- Пароль-панику и dead man's switch видно и можно менять только при открытом дневнике, а снять или изменить — только с секретным паролем. «Стереть дневник» пароля не требует: это путь для тех, кто его забыл. Значит, тот, у кого есть ваш пароль от входа, может стереть дневник, но не прочитать.
- **«Фулл параноик»** (в этом браузере):
  - текст в редакторе, списках и графиках размыт всегда, даже пока вы пишете; читать — удерживая мышь на блоке или Alt в поле;
  - секретный пароль вводится только с экранной клавиатуры, клавиши перемешиваются после каждого нажатия, кейлоггер ничего не получит;
  - шторка через 10 секунд, «Спрятать всё» через минуту.

  Запись экрана всё равно видит то, что вы решили подсмотреть, и клики по экранной клавиатуре. От заражённого компьютера по-настоящему спасает только другой, чистый компьютер.

## Как запустить

Нужны Java 21 и PostgreSQL 16 (или Docker).

```bash
docker compose up -d diary-postgres      # база на localhost:5434, diary/diary
./gradlew bootRun                        # http://localhost:8080
```

Порт меняется так: `./gradlew bootRun --args='--server.port=8091'`. Параметры базы задаются в `main.datasource.*` (`src/main/resources/application.properties`) или переменными окружения Spring (`MAIN_DATASOURCE_URL` и т. д.). Схема рассчитана только на PostgreSQL.

Вход по умолчанию: `admin` / `admin`. Пользователей заводит администратор в «Пользователи» и выдаёт им роли `ui-minimal`, `diary-user` и `diary-own-rows`; без `diary-own-rows` роль `diary-user` назначить нельзя. Саморегистрации нет. Пользователя с непустым дневником удалить нельзя: сначала он сам стирает дневник в «Настройках».

Тесты: `./gradlew test`. Нужен Docker, PostgreSQL поднимается через Testcontainers.

## Перед тем как пускать других людей

- Смените пароль `admin` и уберите `ui.login.defaultUsername` и `ui.login.defaultPassword` из `application.properties`.
- У `admin` роль полного доступа. Прочитать чужой дневник она не даёт, там только шифротекст. Но администратор может, например, подменить программу на сервере. Доверяйте серверу так же, как доверяете тому, кто его держит.
- Для управления пользователями заведите отдельную учётку с ролями `user-admin` и `user-admin-rows`: она назначает только роли дневника и не трогает привилегированных пользователей.
- Только HTTPS (обратный прокси, например nginx или Caddy). За прокси включите `server.forward-headers-strategy=native`, иначе защита входа от перебора считает всех одним IP.
- Делайте резервные копии базы. В них только шифротекст.

## Что защищено, а что нет

**Независимого аудита криптографии не было.** Схема собрана из стандартных
примитивов (X25519, HKDF-SHA256, AES-256-GCM, Argon2id), своих алгоритмов здесь
нет, но собрана она одним человеком и никем со стороны не проверялась. Прежде
чем доверять дневнику что-то, за что вам может грозить реальная опасность,
исходите из того, что ошибка в сборке возможна. Разбор схемы и замечания
приветствуются.

**Защищено:**
- от утечки базы, резервных копий и администратора установки: снаружи только шифротекст;
- от случайного взгляда: режим фокуса, шторка, «Спрятать всё»;
- от подмены отдельных документов: шифротекст привязан к своей строке и владельцу, перенесённый или изменённый документ не откроется и будет показан как повреждённый. Подмену открытого ключа в базе дневник замечает при «Открыть», чинит и предупреждает.

**Не защищено:**
- **сервер, пока дневник открыт.** Закрытый ключ и расшифрованный текст находятся в памяти сервера, шифрование происходит на сервере, а не в браузере. В Java нельзя гарантировать, что в памяти не останется копий;
- **заражённый компьютер.** Расширения браузера, кейлоггеры и запись экрана видят то же, что и вы. Для серьёзной угрозы используйте отдельное доверенное устройство или загрузочную систему вроде Tails, а браузер — в отдельном профиле без расширений;
- **то, что можно сделать с базой незаметно, пока дневник спрятан:** добавить чужой документ (публичный ключ открыт), вернуть старую версию документа, удалить документ, подменить открытый ключ до следующего «Открыть» — записанное вслепую в это время может уйти чужому ключу;
- **метаданные:** сколько у вас документов, их примерный размер (с точностью до 512 байт) и какие строки менялись между двумя резервными копиями;
- **общие шаблоны** лежат открытым текстом, иначе их никто не увидит. Ответы по ним всегда зашифрованы;
- **читаемая копия** из «Настроек» — это Markdown открытым текстом на вашем компьютере.

**Забытый секретный пароль не восстановить.** Его нет нигде. Мы не советуем его записывать: записанный пароль превращает крипто-дневник в обычный бумажный. «Стереть дневник» в «Настройках» удаляет всё и позволяет начать заново.

## Экспорт

- **Зашифрованная копия** доступна всегда, даже когда дневник спрятан. Внутри `keys.json` (ключи и параметры Argon2), `documents.json` (документы как в базе) и `FORMAT.txt` (как расшифровать). Открывается только секретным паролем, хранить можно где угодно.
- **Читаемая копия** (Markdown) доступна только при открытом дневнике и с предупреждением.

Импорта пока нет, но формат для него готов.

## Лицензии

- Список английских слов для фраз: EFF Large Wordlist, CC BY 3.0.
- Русский список выведен из FrequencyWords (Hermit Dave), CC BY-SA 4.0. Подробности в `src/main/resources/com/company/diary/passphrase/README.md`.
- Сам дневник распространяется под Apache License 2.0, см. `LICENSE`.

---

# Crypto diary (English)

An open-source personal diary for people who write things meant to stay secret. Entries, practices, mood check-ins, own templates and tags are all stored encrypted. You can write at any time, even while the diary is hidden; reading needs the secret password.

## How it works

- At first login you set a **secret password**. By default the diary offers a six-word random phrase (≈77 bits) that you type back from memory. An own password is accepted only if it is at least as strong (nbvcxz, 64 bits or more). The login password and the secret password are different things.
- Every user has an X25519 key pair.
  - **The public key** is stored in clear. Every document is sealed to it with X25519 + HKDF-SHA256 + AES-256-GCM, using a fresh one-time key for each save, so writing needs no password.
  - **The private key** is wrapped by a key derived from the password (Argon2id, 64 MiB, 3 passes). It is needed only for reading and stays in server memory while the diary is open.
- Everything personal is a row of one table, `SEALED_DOCUMENT`: id, owner, version and ciphertext. Type, dates, titles, texts, scores and tags are all inside, and the plaintext is padded to a multiple of 512 bytes.
- **"Hide all"** is a red button on every screen, also `Ctrl+Shift+H`. It wipes the private key from memory, and every open tab drops what it showed.
- **Blind writing.** While hidden you can create entries, start practices from built-in or shared templates and log mood. You can read them only after "Open".
- **Gradual hiding** (set in Settings, stored in the browser):
  - focus mode blurs everything but the block being written;
  - the shutter blurs everything after 30 s idle or as soon as you leave the tab; a key or a click lifts it;
  - "Hide all" happens by itself after 5 minutes without activity, with a 15-minute backstop on the server.
- The browser gets nothing extra:
  - the secret password field is not recognized as a password, so browsers do not offer to save it (not guaranteed);
  - spell check, page translation and form history are off;
  - pages are not cached;
  - headers forbid the page itself camera, microphone, location and screen capture (this does not stop screen recorders of the operating system).

## Paranoia

- **Panic password.** If you are forced to open the diary, enter it instead of the secret password. The diary is silently destroyed, a new empty one opens, and the panic password becomes its normal password. Caveats:
  - database backups still hold the old diary (encrypted with your real password);
  - destroying data under pressure may have legal consequences;
  - the code is open, so whoever pressures you may know about the feature.
- **Dead man's switch.** Choose 7, 30 or 90 days: no login for that long and the diary erases itself. Every login and "Open" restarts the countdown; Settings shows how much is left. The time of the last visit is stored in clear.
- The panic password and the dead man's switch are visible and changeable only while the diary is open, and removing or changing them needs the secret password. "Erase diary" needs no password: it is the way out for those who forgot it. So whoever has your login password can erase the diary, but not read it.
- **"Full paranoid"** (in this browser):
  - text in the editor, lists and charts is always blurred, even while typing; hold the mouse on a block or Alt in a field to read;
  - the secret password is entered only with an on-screen keyboard whose keys reshuffle after each press, so a keylogger gets nothing;
  - shutter after 10 seconds, "Hide all" after a minute.

  A screen recorder still sees what you choose to peek at and the clicks on the on-screen keyboard. Only a different, clean computer really protects against a compromised one.

## Running

Java 21 and PostgreSQL 16 (or Docker).

```bash
docker compose up -d diary-postgres      # database on localhost:5434, diary/diary
./gradlew bootRun                        # http://localhost:8080
```

Other port: `./gradlew bootRun --args='--server.port=8091'`. Database settings: `main.datasource.*` or Spring environment variables. PostgreSQL only.

Default login `admin` / `admin`. The administrator creates users and grants `ui-minimal`, `diary-user` and `diary-own-rows`; `diary-user` cannot exist without `diary-own-rows`. There is no self sign-up. A user with a non-empty diary cannot be deleted: they erase it in Settings first.

Tests: `./gradlew test` (needs Docker).

## Before letting other people in

- Change the `admin` password and remove `ui.login.defaultUsername` / `ui.login.defaultPassword`.
- `admin` has full access. That does not let it read anyone's diary, which is ciphertext only, but whoever runs the server could replace the software. Trust the server as much as its operator.
- For user management create a separate account with `user-admin` and `user-admin-rows`: it grants only diary roles and cannot touch privileged users.
- HTTPS only (a reverse proxy such as nginx or Caddy). Behind a proxy set `server.forward-headers-strategy=native`, otherwise login brute-force protection sees every client as one IP.
- Back up the database; backups hold ciphertext only.

## What is protected and what is not

**The cryptography has had no independent audit.** The scheme is built from
standard primitives (X25519, HKDF-SHA256, AES-256-GCM, Argon2id) and invents
nothing of its own, but it was assembled by one person and reviewed by nobody
else. Before trusting this diary with something that could put you in real
danger, assume an assembly mistake is possible. Review and criticism of the
scheme are welcome.

**Protected:**
- against leaked databases, backups and the installation's administrator: only ciphertext is stored;
- against a casual glance: focus mode, shutter, "Hide all";
- against tampering with single documents: a ciphertext is bound to its row and owner, so a moved or altered document does not open and is reported as damaged. A replaced public key is noticed at "Open", fixed, and reported.

**Not protected:**
- **the server while the diary is open.** The private key and decrypted text are in server memory; encryption happens on the server, not in the browser; Java cannot guarantee no copies remain;
- **a compromised computer.** Browser extensions, keyloggers and screen recorders see what you see. For a serious threat use a separate trusted device or a live system such as Tails, and a browser profile without extensions;
- **what can be done to the database unnoticed while the diary is hidden:** adding a forged document (the public key is public), replaying an old version, deleting a document, swapping the public key until the next "Open" — blind writing meanwhile may be sealed to someone else;
- **metadata:** how many documents you have, their approximate size (to 512 bytes), and which rows changed between two backups;
- **shared templates** are in clear text, otherwise nobody would see them. Answers to them are always encrypted;
- **the readable copy** from Settings is clear-text Markdown on your computer.

**A forgotten secret password cannot be recovered.** It is stored nowhere. We advise not to write it down: a written password turns a crypto diary into a paper one. "Erase diary" in Settings deletes everything so you can start over.

## Export

- **Sealed backup**, available even while hidden: `keys.json` (keys and Argon2 parameters), `documents.json` (documents as stored) and `FORMAT.txt` (how to decrypt). It opens only with the secret password and can be kept anywhere.
- **Readable copy** (Markdown): only while the diary is open, with a warning.

No import yet; the format is ready for it.

## Licenses

- English passphrase words: EFF Large Wordlist, CC BY 3.0.
- The Russian list is derived from FrequencyWords (Hermit Dave), CC BY-SA 4.0; see `src/main/resources/com/company/diary/passphrase/README.md`.
- The diary itself is distributed under the Apache License 2.0, see `LICENSE`.
