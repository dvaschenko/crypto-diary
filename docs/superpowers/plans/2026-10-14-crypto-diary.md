# Крипто-дневник — план реализации (все этапы)

> **For agentic workers:** REQUIRED SUB-SKILL: superpowers:executing-plans. Steps use checkbox (`- [ ]`) syntax.

**Goal:** Переделать дневник в крипто-дневник по спеке: всё личное запечатано публичным ключом пользователя, слепая запись, «Спрятать всё», три слоя сокрытия.

**Spec:** `docs/superpowers/specs/2026-10-14-crypto-diary-design.md`

**Ветка / рабочая копия:** `crypto`, `.worktrees/crypto`. Тесты гоняются только здесь, без `bootRun`. Пользователь работает с приложением из основной папки, поэтому её не трогать, пока не придёт время слияния.

**Пользователь отказался читать спеки и планы** («сделай то, что решили, от начала до конца»). Поэтому план короткий: контракты и порядок работ. Код пишется по TDD. Решения записываются в журнал (`.superpowers/sdd/2026-10-14-crypto-diary/progress.md`).

## Global Constraints

- Jmix 3.0.3, Java 21, PostgreSQL везде, Testcontainers в тестах, облегчённый Argon2 в профиле `test`.
- Стиль: `final` у параметров, без Lombok, сообщения сразу в `messages_ru` и `messages_en` (`MessagesParityTest`).
- Ни открытый текст, ни пароль, ни ключи не попадают в логи и исключения.
- В `SEALED_DOCUMENT` нет колонок с датами. Открытый текст дополняется до длины, кратной 512 байтам.
- Списки слов лежат в `src/main/resources/com/company/diary/passphrase/` (en: EFF, CC BY 3.0; ru: из FrequencyWords, CC BY-SA 4.0).

## Контракты (общие для этапов)

### crypto
- `record X25519KeyPair(byte[] publicKey, byte[] privateKey)`
- `record SealedBox(byte[] ephemeralKey, byte[] nonce, byte[] cipher)`
- `CryptoService`, вдобавок к текущим методам:
  - `X25519KeyPair generateX25519()`
  - `SealedBox seal(byte[] recipientPublicKey, byte[] plain, byte[] aad)`
  - `byte[] open(byte[] recipientPrivateKey, SealedBox box, byte[] aad)`
  - `byte[] publicKeyOf(byte[] privateKey)`
- Схема `seal`:
  - X25519(ephemeral, recipient) → HKDF-SHA256(salt = ephPub ‖ recipientPub, info = `diary-doc-v1`) → AES-256-GCM;
  - `open` при любой ошибке бросает `CryptoException`.

### keys
- Сущность `UserKeys` (`USER_KEYS`):
  - `user` (1:1, unique), `publicKey`, `wrappedPrivateKey`, `wrapNonce`, `salt`;
  - `argonMemoryKib`, `argonIterations`, `argonParallelism`, `formatVersion`.
- `KeyService` (заменяет `VaultService`), всё для текущего пользователя:
  - `hasKeys()`, `setup(char[] password)`, `unlock(char[] password)` (пауза после 5 ошибок), `lock()`, `isUnlocked()`, `touch()`;
  - `changePassword(char[] old, char[] new)`, `erase()`;
  - `byte[] publicKey()`, а `byte[] privateKey()` — копия, только для `DocumentService`.
- Хранилище ключа, автоблокировка и события берутся из текущего кода, переименовываются в `KeyStore*`:
  - `VaultKeyStore`, `VaultLockers`, `VaultStateChangedEvent`, `VaultUiEvent`, `VaultUiBridge`;
  - ради меньшего числа правок имена `Vault*` можно оставить, пусть значат «сейф пользователя».
- `PassphraseService`:
  - `String generate(Locale)` — 6 слов через «-»;
  - `PasswordCheck check(String password)` → `record PasswordCheck(boolean strongEnough, double entropyBits, String hint)` (nbvcxz, порог 64 бита).

### documents
- Сущность `SealedDocument` (`SEALED_DOCUMENT`): `id`, `owner`, `version`, `ephemeralKey`, `nonce`, `cipher`.
- Модели (records, Jackson 3, в пакете `com.company.diary.doc`):
  - `sealed interface DiaryDoc` с общими полями `id`, `createdAt`, `updatedAt`, `trashed`;
  - `EntryDoc(UUID id, LocalDate date, String title, EntryKind kind, TemplateRef template, List<PracticeColumnCopy> columns, List<BlockDoc> blocks, List<List<String>> rows, boolean trashed, OffsetDateTime createdAt, OffsetDateTime updatedAt)`;
  - `BlockDoc(BlockType type, String text)`;
  - `TemplateRef(UUID id, String code, String name)`;
  - `PracticeColumnCopy(String title, String hint)`;
  - `MoodDoc(UUID id, OffsetDateTime at, int score, List<String> tags, String note, UUID entryId, boolean trashed, …)`: в `tags` коды встроенных меток или `own:<uuid>`;
  - `TemplateDoc(UUID id, String name, String description, Integer rowCount, List<ColumnDoc> columns, UUID sharedCopyId, boolean trashed, …)`;
  - `ColumnDoc(UUID id, String title, String hint, boolean archived)`;
  - `TagDoc(UUID id, String name, boolean trashed, …)`.
- `DocumentCodec`: JSON ↔ record с полем `type`, выравнивание до 512 байт, AAD = `doc:<id>:<ownerId>:v1`.
- `DocumentService`:
  - `<T extends DiaryDoc> T save(T doc)` — запечатывает публичным ключом, пароль не нужен; создаёт или обновляет строку с тем же `id`;
  - `List<DiaryDoc> loadAll()` — нужен открытый ключ; битый документ приходит как `BrokenDoc(id)`;
  - `void delete(UUID id)`;
  - `long count()`.
- `DiaryCache` (на пользователя, в памяти): `entries()`, `moods()`, `templates()`, `tags()`, `broken()`, `put(doc)`, `remove(id)`.
  - Загружается лениво после «Открыть» и очищается при `VaultStateChangedEvent(locked)`.
  - Сохранение идёт через `DiaryCache.save(doc)`: сначала `DocumentService.save`, потом `put`, если дневник открыт.

### security
- `SealedDocument`: JPQL на чтение `{E}.owner.id = :current_user_id`, предикаты CUD через `DiaryOwnership.canWrite(SealedDocument)` (хранимый владелец через JDBC).
- `UserKeys`: только через `KeyService` и `UnconstrainedDataManager` по текущему пользователю.
- `PracticeTemplate` и `PracticeColumn`: открыты только встроенные и общие. Чтение `builtIn or shared`, CUD только своих.

## Этап 1. Ядро
1. Crypto: X25519, `seal`/`open`, эталонные векторы RFC 7748 §6.1, подмена AAD и шифротекста, свежий одноразовый ключ.
2. Liquibase: переписать начисто.
   - `020-keys-documents.xml`: `USER_KEYS`, `SEALED_DOCUMENT`.
   - `040-practices.xml`: только открытые шаблоны и колонки плюс встроенные данные.
   - `050-emotion-tags.xml`: только встроенные метки.
   - Удалить сущности и код `Entry`, `Block`, `MoodCheckIn`, `SecretText`, `UserVault`, а также зависящие от них сервисы, экраны и тесты. Тесты переписываются в следующих задачах.
3. `UserKeys` + `KeyService` (переделка `VaultService`) + тесты: настройка, открытие, ошибка, пауза, смена пароля, стирание.
4. `PassphraseService` + nbvcxz (`me.gosimple:nbvcxz:1.5.1`) + тесты.
5. `SealedDocument`, `DocumentCodec`, `DocumentService`, `DiaryCache` + права + тесты: утечки через SQL, выравнивание, слепое сохранение, `BrokenDoc`, чужие документы.
6. Интерфейс ядра:
   - `WelcomeView` (маршрут `welcome`): мастер из 5 шагов; поле пароля без `type=password`;
   - перенаправление на него без ключей (`VaadinServiceInitListener` → `BeforeEnterListener`);
   - в `MainView`: красная «Спрятать всё» (`Ctrl+Shift+H`), когда открыт; «Открыть», когда спрятан;
   - окно «Открыть».

## Этап 2. Записи и практики
- `EntriesView` (`entries`):
  - когда открыт: список из кеша, поиск, фильтры (период, тип, шаблон), корзина отдельно;
  - когда спрятан: «Дневник скрыт» и кнопки слепой записи.
- `EntryEditorView` (`entries/:id`, `entries/new`, `entries/new?template=`):
  - `BlockEditor` без замков, практика таблицей по копии колонок;
  - автосохранение через 3 с;
  - слепой режим: пометка, редактировать можно только документ, созданный в этом окне.
- `PracticeLibraryView`: Встроенные / Общие / Мои (`TemplateDoc`). Редактор личного шаблона, «Сделать общим» и «Перестать делиться».

## Этап 3. Настроение и метки
- `MoodService` по кешу: доступные метки (встроенные + `TagDoc`), отметка, статистика.
- Окно «Как я сейчас»: в слепом режиме только встроенные метки и новая своя.
- `MoodView` по кешу: графики и список.

## Этап 4. Сокрытие и браузер
- Режим фокуса в редакторе (по умолчанию включён), шторка (30 с и `visibilitychange`/`blur`), автоматическое «Спрятать всё» через 5 мин (`diary.vault.idle-timeout=5m`).
- Пороги и включение режима фокуса хранятся в `localStorage`, задаются в настройках.
- `spellcheck`, `autocomplete`, `translate` на всех полях; `Cache-Control: no-store` (фильтр Spring Security headers); заголовок вкладки без текста.

## Этап 5. Экспорт, настройки, README, перенос hardening
- Экспорт: зашифрованная копия (всегда) и читаемый Markdown (только при открытом дневнике, с предупреждением).
- `SettingsView`: смена пароля, режим фокуса и пороги, корзина, экспорт, «Стереть дневник» (слово «СТЕРЕТЬ»).
- Из ветки `jmix-hardening` перенести (адаптировать):
  - `UserAdminRowsRole`, `UserAdminGuard`, `DiaryRolesListener`;
  - защиту от удаления пользователя (`UserDeletionGuard`, проверяет живые `SEALED_DOCUMENT` и личные шаблоны);
  - `DiaryTestUsers` с одним сохранением.
- README заново: модель угроз, что видно снаружи, совет про отдельный профиль браузера.
- Финал:
  - ревью ветки свежим агентом;
  - слияние в `main`;
  - пересоздание базы разработки (договорились о чистом листе);
  - перезапуск приложения и проверка в Playwright.
