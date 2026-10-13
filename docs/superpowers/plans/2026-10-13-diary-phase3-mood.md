# Дневник, этап 3: настроение — план реализации

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Отметки настроения в любой момент: оценка от 1 до 5, метки эмоций (встроенные и свои), заметка, которую можно закрыть замком, необязательная связь с записью. Экран «Настроение» показывает среднее за день за 30 или 90 дней, какие метки чаще всего бывают в плохие (среднее ≤ 2) и хорошие (≥ 4) дни, и список отметок.

**Architecture:** Новые сущности `EmotionTag` и `MoodCheckIn` (многие ко многим через `MOOD_CHECK_IN_TAG`). Заметка — тот же `SecretText`, что у блока; шифрует её `MoodSealingListener` с AAD `MoodCheckIn:<id>:<keyVersion>`, по образцу `BlockSealingListener`. Сброс хранилища помечает закрытые заметки утраченными. Права: JPQL на чтение (свои отметки; встроенные и свои метки) и предикаты на запись через `DiaryOwnership`. Подсчёты делает `MoodService`, сами графики рисует Jmix Charts (Apache ECharts).

**Tech Stack:** Jmix 3.0.3 (Spring Boot 4.0.8, Vaadin 25.1, EclipseLink 5), Jmix Charts 3.0.3 (`io.jmix.charts:jmix-charts-flowui-starter`, Apache 2.0, публичный репозиторий Jmix), Java 21, PostgreSQL 16, Testcontainers 2.0.5, JUnit 5, AssertJ.

**Spec:** `docs/superpowers/specs/2026-10-12-diary-design.md` (§1 «Настроение»; §3 `MoodCheckIn`, `EmotionTag`, встроенные метки; §4 «Сохранение»; §5 «Быстрая отметка», «Настроение», кнопка «Отметить настроение» в записи, «Как я сейчас» в верхней панели; §6 права; §8 UI-тест быстрой отметки; §9 лицензия Jmix Charts).

## Global Constraints

- PostgreSQL везде, тесты через Testcontainers (`jdbc:tc:postgresql:16:///diary_test`).
- Оценки и метки хранятся открыто (их считают графики); закрывается только заметка.
- Открытый текст закрытой заметки в базу не попадает ни при каких условиях.
- Встроенные метки: радость, спокойствие, благодарность, интерес, усталость, тревога, грусть, раздражение, злость, одиночество. Названия по `code` из файлов локализации ru и en.
- Все новые ключи сообщений сразу в `messages_en.properties` и `messages_ru.properties` (`MessagesParityTest`).
- Стиль кода как в этапах 1–2: `final` у параметров, полные геттеры и сеттеры, без Lombok.
- §9: Jmix Charts 3.0.3 лежит в публичном репозитории под Apache 2.0 (проверено по POM), поэтому графики делаем на нём, свой SVG не нужен.

## Уточнения к спеке (согласовать с пользователем)

1. **Отметки не редактируются, только удаляются.** Если ошибся, удали и отметь заново. Экран редактирования отметки в первой версии не делаем.
2. **Своя метка с тем же названием не дублируется.** Регистр и пробелы по краям не учитываются; совпадение со встроенной (на текущем языке) даёт встроенную. Экрана управления своими метками пока нет, метки добавляются прямо в окне отметки.
3. **День считается по часовому поясу сервера.** Дневник ставится на ноутбук, сервер и человек в одном поясе. Отметка в 23:30 относится к этому дню, а не к следующему по UTC.
4. **Дни без отметок на графике остаются пустыми** (разрыв линии), а не нулём.
5. **В списке закрытая заметка видна, пока дневник открыт.** Когда дневник закрыт, показывается «Скрыто», после сброса пароля «Утрачено».
6. **«Отметить настроение» в новой записи** сначала сохраняет запись, потом открывает окно, иначе не к чему привязать отметку.

## Review Focus

1. **Закрытая заметка при закрытом дневнике.** При сохранении появляется окно пароля. Пока пароль не введён, ничего не сохраняется, а введённое в окне не пропадает. После ввода в базе только шифротекст. Тест: задача 5, `lockedNoteWaitsForUnlock`.
2. **Сброс секретного пароля.** Закрытые заметки становятся «утраченными», оценки и метки остаются, графики не ломаются. Тест: задача 2, `resetMarksMoodNotesLost`.
3. **Граница суток.** Отметка в 23:30 по местному времени попадает в свой день; первый и последний день периода входят в расчёт. Тест: задача 4, `dayUsesLocalZone`.
4. **Чужие метки и записи.** Через `DataManager` нельзя прицепить к своей отметке чужую личную метку или связать её с чужой записью. Тест: задача 3, `cannotAttachForeignTag`, `cannotLinkForeignEntry`.
5. **Повтор своей метки** («Тревога», « тревога ») не создаёт дубль. Пустое название не создаёт метку. Тест: задача 4, `ownTagNotDuplicated`.

---

## Карта файлов

Создать:
- `src/main/java/com/company/diary/entity/EmotionTag.java`: метка.
- `src/main/java/com/company/diary/entity/MoodCheckIn.java`: отметка.
- `src/main/resources/com/company/diary/liquibase/changelog/050-mood.xml`: схема и 10 встроенных меток.
- `src/main/java/com/company/diary/listener/MoodListener.java`: владелец, проверки, шифрование заметки.
- `src/main/java/com/company/diary/mood/MoodInvalidException.java`
- `src/main/java/com/company/diary/mood/MoodService.java`: метки, отметка, статистика.
- `src/main/java/com/company/diary/mood/MoodStats.java`: записи `MoodStats`, `DayMood`, `TagCount`.
- `src/main/java/com/company/diary/view/mood/MoodCheckInForm.java`: содержимое окна отметки.
- `src/main/java/com/company/diary/view/mood/MoodDialogs.java`: открывает окно.
- `src/main/java/com/company/diary/view/mood/MoodView.java` и `src/main/resources/com/company/diary/view/mood/mood-view.xml`
- Тесты: `entity/MoodPersistenceTest`, `listener/MoodListenerTest`, `security/MoodSecurityTest`, `mood/MoodServiceTest`, `view/MoodCheckInUiTest`, `view/MoodViewUiTest`.

Изменить:
- `build.gradle`: стартер Jmix Charts.
- `vault/VaultService.java`: `moodAad`, `reset` трогает заметки.
- `security/DiaryOwnRowsRole.java`, `security/DiaryOwnership.java`, `security/DiaryUserRole.java`
- `view/main/MainView.java` и `main-view.xml`: кнопка «Как я сейчас».
- `view/entry/EntryDetailView.java` и `entry-detail-view.xml`: кнопка «Отметить настроение».
- `menu.xml`, `messages_ru.properties`, `messages_en.properties`

---

### Task 1: Сущности, схема, встроенные метки, Jmix Charts

**Files:**
- Modify: `build.gradle`
- Create: `entity/EmotionTag.java`, `entity/MoodCheckIn.java`, `liquibase/changelog/050-mood.xml`
- Modify: `messages_ru.properties`, `messages_en.properties`
- Test: `src/test/java/com/company/diary/entity/MoodPersistenceTest.java`

**Interfaces:**
- Produces: `EmotionTag` (`id`, `version`, `owner` User|null, `code` String|null, `name` String|null, `position` Integer|null); `MoodCheckIn` (`id`, `version`, `owner`, `at` OffsetDateTime, `score` Integer, `note` SecretText, `entry` Entry|null, `tags` List<EmotionTag>, `createdDate`); таблицы `EMOTION_TAG`, `MOOD_CHECK_IN` (колонка `CHECKED_AT`, `NOTE_*`), `MOOD_CHECK_IN_TAG(CHECK_IN_ID, TAG_ID)`; ключи сообщений `com.company.diary.mood/emotion.<code>`.
- Коды встроенных меток по порядку (`position` 0..9): `joy`, `calm`, `gratitude`, `interest`, `tiredness`, `anxiety`, `sadness`, `irritation`, `anger`, `loneliness`. UUID: `7b0e2c4a-3333-4a00-9000-0000000000NN`, где NN от 01 до 10.

- [ ] **Step 1: Write the failing test**

```java
package com.company.diary.entity;

@SpringBootTest
@ActiveProfiles("test")
class MoodPersistenceTest {

    @Autowired UnconstrainedDataManager dataManager;
    @Autowired JdbcTemplate jdbc;
    @Autowired Messages messages;

    @AfterEach
    void tearDown() {
        jdbc.update("delete from MOOD_CHECK_IN where SCORE is not null and NOTE_PLAIN like 'persist-%'");
    }

    private User admin() {
        return dataManager.load(User.class).query("e.username = 'admin'").one();
    }

    @Test
    void tenBuiltInTagsInSpecOrder() {
        List<EmotionTag> tags = dataManager.load(EmotionTag.class)
                .query("e.owner is null order by e.position").list();
        assertThat(tags).extracting(EmotionTag::getCode).containsExactly(
                "joy", "calm", "gratitude", "interest", "tiredness",
                "anxiety", "sadness", "irritation", "anger", "loneliness");
        for (EmotionTag t : tags) {
            assertThat(messages.getMessage("com.company.diary.mood", "emotion." + t.getCode(), Locale.of("ru")))
                    .doesNotStartWith("emotion.");
            assertThat(messages.getMessage("com.company.diary.mood", "emotion." + t.getCode(), Locale.ENGLISH))
                    .doesNotStartWith("emotion.");
        }
    }

    @Test
    void checkInWithTagsRoundTrips() {
        List<EmotionTag> two = dataManager.load(EmotionTag.class)
                .query("e.code in ('joy', 'calm')").list();
        MoodCheckIn c = dataManager.create(MoodCheckIn.class);
        c.setOwner(admin());
        c.setAt(OffsetDateTime.now());
        c.setScore(4);
        c.getNote().setPlain("persist-note");
        c.setTags(new ArrayList<>(two));
        dataManager.save(c);

        MoodCheckIn loaded = dataManager.load(MoodCheckIn.class).id(c.getId())
                .fetchPlan(fp -> fp.addFetchPlan(FetchPlan.BASE).add("tags", FetchPlan.BASE)).one();
        assertThat(loaded.getScore()).isEqualTo(4);
        assertThat(loaded.getNote().getPlain()).isEqualTo("persist-note");
        assertThat(loaded.getTags()).extracting(EmotionTag::getCode).containsExactlyInAnyOrder("joy", "calm");
    }

    @Test
    void databaseRejectsScoreOutOfRange() {
        UUID owner = admin().getId();
        assertThatThrownBy(() -> jdbc.update("""
                insert into MOOD_CHECK_IN (ID, VERSION, OWNER_ID, CHECKED_AT, SCORE, NOTE_LOCKED, NOTE_LOST)
                values (?, 1, ?, now(), 6, false, false)""", UUID.randomUUID(), owner))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
```

- [ ] **Step 2: Run it.** `./gradlew test --tests '*MoodPersistenceTest'`. Expected: компиляция падает, `EmotionTag` не найден.

- [ ] **Step 3: Charts dependency.** В `build.gradle` после `jmix-datatools-flowui-starter` добавить:

```groovy
    implementation 'io.jmix.charts:jmix-charts-flowui-starter'
```

- [ ] **Step 4: Entities.**

`EmotionTag`: `@JmixEntity @Table(name = "EMOTION_TAG") @Entity`, поля `id` (`@JmixGeneratedValue @Id`), `version` (`@Version`), `owner` (`@ManyToOne(fetch = LAZY) @JoinColumn(name = "OWNER_ID")`), `code` (`CODE`, 64), `name` (`@InstanceName`, `NAME`, 64), `position` (`POSITION_`).

`MoodCheckIn`:

```java
@JmixEntity
@Table(name = "MOOD_CHECK_IN", indexes = {
        @Index(name = "IDX_MOOD_CHECK_IN_OWNER_AT", columnList = "OWNER_ID, CHECKED_AT")
})
@Entity
public class MoodCheckIn {
    @JmixGeneratedValue @Id @Column(name = "ID", nullable = false) private UUID id;
    @Version @Column(name = "VERSION", nullable = false) private Integer version;

    @NotNull
    @JoinColumn(name = "OWNER_ID", nullable = false)
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private User owner;

    @NotNull
    @Column(name = "CHECKED_AT", nullable = false)
    private OffsetDateTime at;

    @NotNull
    @Column(name = "SCORE", nullable = false)
    private Integer score;

    @EmbeddedParameters(nullAllowed = false)
    @Embedded
    @AttributeOverrides({
            @AttributeOverride(name = "locked", column = @Column(name = "NOTE_LOCKED")),
            @AttributeOverride(name = "plain", column = @Column(name = "NOTE_PLAIN")),
            @AttributeOverride(name = "cipher", column = @Column(name = "NOTE_CIPHER")),
            @AttributeOverride(name = "nonce", column = @Column(name = "NOTE_NONCE")),
            @AttributeOverride(name = "lost", column = @Column(name = "NOTE_LOST"))
    })
    private SecretText note;

    @JoinColumn(name = "ENTRY_ID")
    @ManyToOne(fetch = FetchType.LAZY)
    private Entry entry;

    @JoinTable(name = "MOOD_CHECK_IN_TAG",
            joinColumns = @JoinColumn(name = "CHECK_IN_ID", referencedColumnName = "ID"),
            inverseJoinColumns = @JoinColumn(name = "TAG_ID", referencedColumnName = "ID"))
    @ManyToMany
    private List<EmotionTag> tags;

    @CreatedDate @Column(name = "CREATED_DATE") private OffsetDateTime createdDate;
    // getters/setters for all fields
}
```

- [ ] **Step 5: Liquibase `050-mood.xml`** (`logicalFilePath="com/company/diary/liquibase/changelog/050-mood.xml"`).

changeSet 1:
- `EMOTION_TAG`: ID UUID PK, VERSION INT not null, OWNER_ID UUID, CODE VARCHAR(64), NAME VARCHAR(64), POSITION_ INT; FK OWNER_ID → USER_ `onDelete="CASCADE"`; индекс по OWNER_ID.
- `MOOD_CHECK_IN`: ID, VERSION, OWNER_ID not null, CHECKED_AT TIMESTAMP WITH TIME ZONE not null, SCORE INT not null, NOTE_LOCKED BOOLEAN default false not null, NOTE_PLAIN TEXT, NOTE_CIPHER BYTEA, NOTE_NONCE BYTEA, NOTE_LOST BOOLEAN default false not null, ENTRY_ID UUID, CREATED_DATE TIMESTAMP WITH TIME ZONE; FK OWNER_ID → USER_ cascade; FK ENTRY_ID → ENTRY `onDelete="SET NULL"`; индексы `(OWNER_ID, CHECKED_AT)` и `ENTRY_ID`.
- `MOOD_CHECK_IN_TAG`: CHECK_IN_ID, TAG_ID UUID not null, составной PK; обе FK `onDelete="CASCADE"`; индекс по TAG_ID.
- `<sql>`:

```sql
ALTER TABLE MOOD_CHECK_IN ADD CONSTRAINT CK_MOOD_SCORE CHECK (SCORE BETWEEN 1 AND 5);
ALTER TABLE MOOD_CHECK_IN ADD CONSTRAINT CK_MOOD_NOTE_SECRET CHECK (
    NOTE_LOST
    OR (NOTE_LOCKED AND NOTE_PLAIN IS NULL AND NOTE_CIPHER IS NOT NULL AND NOTE_NONCE IS NOT NULL)
    OR (NOT NOTE_LOCKED AND NOTE_CIPHER IS NULL AND NOTE_NONCE IS NULL)
);
ALTER TABLE EMOTION_TAG ADD CONSTRAINT CK_EMOTION_TAG_KIND CHECK (
    (OWNER_ID IS NULL AND CODE IS NOT NULL) OR (OWNER_ID IS NOT NULL AND NAME IS NOT NULL)
);
CREATE UNIQUE INDEX IDX_EMOTION_TAG_OWNER_NAME ON EMOTION_TAG (OWNER_ID, LOWER(NAME)) WHERE OWNER_ID IS NOT NULL
```

changeSet 2: 10 `<insert tableName="EMOTION_TAG">` с ID `7b0e2c4a-3333-4a00-9000-000000000001` … `…010`, VERSION 1, CODE и POSITION_ (0–9) в порядке из Interfaces.

- [ ] **Step 6: Messages.** В оба файла добавить `com.company.diary.mood/emotion.<code>`:
  - ru: Радость, Спокойствие, Благодарность, Интерес, Усталость, Тревога, Грусть, Раздражение, Злость, Одиночество;
  - en: Joy, Calm, Gratitude, Interest, Tiredness, Anxiety, Sadness, Irritation, Anger, Loneliness.

- [ ] **Step 7: Run tests.** `./gradlew test --tests '*MoodPersistenceTest' --tests '*MessagesParityTest'`. Expected: PASS (4 tests).

- [ ] **Step 8: Commit.** `git add -A && git commit -m "Add mood check-ins, emotion tags and built-in tags"`

---

### Task 2: Шифрование заметки, владелец, проверки, сброс хранилища

**Files:**
- Create: `listener/MoodListener.java`, `mood/MoodInvalidException.java`
- Modify: `vault/VaultService.java`
- Test: `src/test/java/com/company/diary/listener/MoodListenerTest.java`

**Interfaces:**
- Consumes: `VaultService.seal(SecretText, String, String)`, `reveal(SecretText, String)`; сущности задачи 1.
- Produces: `VaultService.moodAad(MoodCheckIn)` → `"MoodCheckIn:" + id + ":" + keyVersion`; `MoodInvalidException extends RuntimeException`. `MoodListener` ставит `owner` новой отметке и новой метке, запрещает смену `owner`, проверяет `score` (1–5) и название метки (после trim непустое, не длиннее 64 символов), шифрует закрытую заметку. `VaultService.reset()` помечает закрытые заметки `lost`.

- [ ] **Step 1: Write the failing tests** (`MoodListenerTest`, `@SpringBootTest @ActiveProfiles("test")`, как `BlockSealingListenerTest`: `authenticator.begin("admin")`, своё хранилище с паролем `pw`, в `@AfterEach` чистка `MOOD_CHECK_IN` и своих меток admin, `lock()`, `end()`):

```java
@Test
void lockedNoteStoredAsCiphertextOnly() {
    vaultService.unlock("pw".toCharArray());
    MoodCheckIn c = newCheckIn(3);
    c.getNote().setLocked(true);
    c.getNote().setPlain("секрет настроения");
    dataManager.save(c);
    Map<String, Object> row = jdbc.queryForMap(
            "select NOTE_PLAIN, NOTE_CIPHER, OWNER_ID from MOOD_CHECK_IN where ID = ?", c.getId());
    assertThat(row.get("NOTE_PLAIN")).isNull();
    assertThat(new String((byte[]) row.get("NOTE_CIPHER"), UTF_8)).doesNotContain("секрет");
    assertThat(row.get("OWNER_ID")).isEqualTo(adminId());
    MoodCheckIn loaded = dataManager.load(MoodCheckIn.class).id(c.getId()).one();
    assertThat(vaultService.reveal(loaded.getNote(), vaultService.moodAad(loaded))).isEqualTo("секрет настроения");
}

@Test
void lockedNoteWithClosedVaultRejected() {
    MoodCheckIn c = newCheckIn(3);
    c.getNote().setLocked(true);
    c.getNote().setPlain("x");
    assertThatThrownBy(() -> dataManager.save(c)).hasRootCauseInstanceOf(VaultLockedException.class);
    assertThat(jdbc.queryForObject("select count(*) from MOOD_CHECK_IN where ID = ?", Integer.class, c.getId())).isZero();
}

@Test
void noteCiphertextMovedToAnotherCheckInDoesNotDecrypt() { /* seal in A, copy NOTE_CIPHER/NONCE to B via jdbc, reveal B → CryptoException */ }

@Test
void scoreOutsideOneToFiveRejected() {
    assertThatThrownBy(() -> dataManager.save(newCheckIn(0))).hasRootCauseInstanceOf(MoodInvalidException.class);
    assertThatThrownBy(() -> dataManager.save(newCheckIn(6))).hasRootCauseInstanceOf(MoodInvalidException.class);
}

@Test
void blankOrLongTagNameRejected() { /* name "  " and 65 chars → MoodInvalidException; "  Скука " saved as "Скука" with owner admin */ }

@Test
void ownerCannotChange() { /* save check-in, set owner = other user, save → exception */ }

@Test
void resetMarksMoodNotesLost() {
    vaultService.unlock("pw".toCharArray());
    MoodCheckIn locked = newCheckIn(2);
    locked.getNote().setLocked(true);
    locked.getNote().setPlain("закрыто");
    MoodCheckIn open = newCheckIn(4);
    open.getNote().setPlain("открыто");
    dataManager.save(locked, open);
    vaultService.reset();
    assertThat(jdbc.queryForMap("select NOTE_LOST, NOTE_CIPHER, SCORE from MOOD_CHECK_IN where ID = ?", locked.getId()))
            .containsEntry("NOTE_LOST", true).containsEntry("NOTE_CIPHER", null).containsEntry("SCORE", 2);
    assertThat(jdbc.queryForObject("select NOTE_PLAIN from MOOD_CHECK_IN where ID = ?", String.class, open.getId()))
            .isEqualTo("открыто");
}
```

`newCheckIn(score)` создаёт отметку через защищённый `DataManager` без `owner`, `at = now`.

- [ ] **Step 2: Run them.** `./gradlew test --tests '*MoodListenerTest'`. Expected: компиляция падает (`moodAad`, `MoodInvalidException`).

- [ ] **Step 3: Implement.**

`VaultService`:

```java
public String moodAad(final MoodCheckIn checkIn) {
    int keyVersion = loadVault().map(UserVault::getKeyVersion).orElse(1);
    return "MoodCheckIn:" + checkIn.getId() + ":" + keyVersion;
}
```

В `reset()` перед удалением хранилища добавить такой же проход по `MoodCheckIn` (`e.owner.id = ?1 and e.note.locked = true`): `lost = true`, `cipher`, `nonce` и `plain` в null, сохранить. Общий код вынести в `private static void markLost(SecretText)`.

`MoodListener`:

```java
@Component
public class MoodListener {
    static final int MAX_TAG_NAME = 64;
    // CurrentAuthentication, VaultService

    @EventListener
    public void onCheckInSaving(final EntitySavingEvent<MoodCheckIn> event) {
        MoodCheckIn c = event.getEntity();
        if (event.isNewEntity() && c.getOwner() == null) {
            c.setOwner((User) currentAuthentication.getUser());
        }
        if (c.getScore() == null || c.getScore() < 1 || c.getScore() > 5) {
            throw new MoodInvalidException("Score must be 1..5: " + c.getScore());
        }
        SecretText note = c.getNote();
        if (Boolean.TRUE.equals(note.getLost())) {
            return;
        }
        if (Boolean.TRUE.equals(note.getLocked())) {
            if (note.getPlain() != null) {
                vaultService.seal(note, note.getPlain(), vaultService.moodAad(c));
            }
            if (note.getCipher() == null) {
                throw new IllegalStateException("Locked note without ciphertext: " + c.getId());
            }
        } else {
            note.setCipher(null);
            note.setNonce(null);
        }
    }

    @EventListener
    public void onTagSaving(final EntitySavingEvent<EmotionTag> event) {
        EmotionTag t = event.getEntity();
        if (event.isNewEntity() && t.getOwner() == null && t.getCode() == null) {
            t.setOwner((User) currentAuthentication.getUser());
        }
        if (t.getOwner() != null) {
            String name = t.getName() == null ? "" : t.getName().strip();
            if (name.isEmpty() || name.length() > MAX_TAG_NAME) {
                throw new MoodInvalidException("Tag name must be 1.." + MAX_TAG_NAME + " characters");
            }
            t.setName(name);
        }
    }

    @EventListener
    public void onCheckInChanged(final EntityChangedEvent<MoodCheckIn> event) { /* UPDATED && isChanged("owner") → IllegalStateException */ }

    @EventListener
    public void onTagChanged(final EntityChangedEvent<EmotionTag> event) { /* same */ }
}
```

- [ ] **Step 4: Run tests.** `./gradlew test --tests '*MoodListenerTest' --tests '*VaultServiceTest'`. Expected: PASS.

- [ ] **Step 5: Commit.** `git commit -am "Seal mood notes, set owners, validate scores and tag names; vault reset loses mood notes"`, новые файлы предварительно добавить через `git add`.

---

### Task 3: Права на отметки и метки

**Files:**
- Modify: `security/DiaryOwnRowsRole.java`, `security/DiaryOwnership.java`, `security/DiaryUserRole.java`
- Test: `src/test/java/com/company/diary/security/MoodSecurityTest.java`

**Interfaces:**
- Produces: `DiaryOwnership.canWrite(MoodCheckIn)`, `DiaryOwnership.canWrite(EmotionTag)`. Чтение отметок только своих; чтение меток: встроенные и свои. Писать можно только свои отметки и свои метки, встроенные не правит никто. К отметке можно прицепить только встроенную или свою метку и только свою запись.
- В `DiaryUserRole` добавляется `@EntityPolicy`/`@EntityAttributePolicy` для `MoodCheckIn` и `EmotionTag` (ALL / `*` MODIFY); `@ViewPolicy` и `@MenuPolicy` получают `MoodCheckIn.list`.

- [ ] **Step 1: Write the failing tests** (по образцу `DiaryRowsSecurityTest`, префикс `mood-sec-`, пользователи alice, bob с `diary-user` + `diary-own-rows`, admin2 с `user-admin`; у alice своя метка «alice-tag», запись и отметка с меткой и записью):

```java
@Test void bobDoesNotSeeAliceCheckIns()        // bob: load MoodCheckIn → пусто; id alice → Optional.empty
@Test void bobSeesBuiltInButNotAliceTags()     // bob: 10 меток, без "alice-tag"
@Test void cannotAttachForeignTag()            // bob: отметка с тегом alice (загружен через unconstrained) → save бросает исключение; в базе нет строки
@Test void cannotLinkForeignEntry()            // bob: отметка с entry alice → исключение
@Test void nobodyEditsBuiltInTag()             // alice: встроенная joy, setName("x") → исключение
@Test void bobCannotDeleteAliceCheckIn()       // bob: remove(alice check-in из unconstrained) → исключение, строка на месте
@Test void userAdminCannotReadCheckIns()       // admin2: load MoodCheckIn → AccessDenied или пусто
```

Исключение проверяется как в `PracticeSecurityTest`, через `assertThatThrownBy(...)`. Состояние базы проверяется через `jdbc`.

- [ ] **Step 2: Run them.** `./gradlew test --tests '*MoodSecurityTest'`. Expected: FAIL. У `diary-user` ещё нет прав на `MoodCheckIn`, поэтому alice в `setUp` падает с AccessDenied.

- [ ] **Step 3: Implement.**

`DiaryOwnRowsRole`:

```java
@JpqlRowLevelPolicy(entityClass = MoodCheckIn.class, where = "{E}.owner.id = :current_user_id")
void moodCheckIn();

@JpqlRowLevelPolicy(entityClass = EmotionTag.class, where = "({E}.owner is null or {E}.owner.id = :current_user_id)")
void emotionTag();

@PredicateRowLevelPolicy(entityClass = MoodCheckIn.class,
        actions = {RowLevelPolicyAction.CREATE, RowLevelPolicyAction.UPDATE, RowLevelPolicyAction.DELETE})
default RowLevelBiPredicate<MoodCheckIn, ApplicationContext> moodCheckInWrite() {
    return (c, context) -> context.getBean(DiaryOwnership.class).canWrite(c);
}

@PredicateRowLevelPolicy(entityClass = EmotionTag.class,
        actions = {RowLevelPolicyAction.CREATE, RowLevelPolicyAction.UPDATE, RowLevelPolicyAction.DELETE})
default RowLevelBiPredicate<EmotionTag, ApplicationContext> emotionTagWrite() {
    return (t, context) -> context.getBean(DiaryOwnership.class).canWrite(t);
}
```

`DiaryOwnership`:

```java
public boolean canWrite(final MoodCheckIn checkIn) {
    UUID me = currentUserId();
    if (!entityStates.isNew(checkIn)) {
        List<UUID> stored = jdbc.queryForList("select OWNER_ID from MOOD_CHECK_IN where ID = ?", UUID.class,
                checkIn.getId());
        if (!stored.isEmpty() && !stored.get(0).equals(me)) {
            return false;
        }
    }
    if (checkIn.getOwner() != null && !Objects.equals(checkIn.getOwner().getId(), me)) {
        return false;
    }
    if (checkIn.getEntry() != null && !me.equals(storedEntryOwner(checkIn.getEntry().getId()))) {
        return false;
    }
    if (entityStates.isLoaded(checkIn, "tags") && checkIn.getTags() != null) {
        for (EmotionTag tag : checkIn.getTags()) {
            if (!canUseTag(tag, me)) {
                return false;
            }
        }
    }
    return true;
}

/** A tag may be attached if it is built-in or mine (stored owner; a new tag must be mine). */
private boolean canUseTag(final EmotionTag tag, final UUID me) {
    List<Map<String, Object>> rows = jdbc.queryForList("select OWNER_ID from EMOTION_TAG where ID = ?", tag.getId());
    if (rows.isEmpty()) {
        return tag.getOwner() == null ? tag.getCode() == null : me.equals(tag.getOwner().getId());
    }
    Object owner = rows.get(0).get("OWNER_ID");
    return owner == null || me.equals(owner);
}

public boolean canWrite(final EmotionTag tag) {
    UUID me = currentUserId();
    if (!entityStates.isNew(tag)) {
        List<Map<String, Object>> rows = jdbc.queryForList("select OWNER_ID from EMOTION_TAG where ID = ?", tag.getId());
        if (!rows.isEmpty() && !me.equals(rows.get(0).get("OWNER_ID"))) {
            return false; // built-in (null) or someone else's
        }
    }
    if (tag.getCode() != null) {
        return false;
    }
    return tag.getOwner() == null || Objects.equals(tag.getOwner().getId(), me);
}
```

Если `canUseTag` для новой метки без `owner` возвращает true: такую метку сохранят в той же транзакции, и `MoodListener` поставит владельцем текущего пользователя.

- [ ] **Step 4: Run tests.** `./gradlew test --tests '*MoodSecurityTest' --tests '*DiaryRowsSecurityTest' --tests '*PracticeSecurityTest' --tests '*MoodListenerTest'`. Expected: PASS.

- [ ] **Step 5: Commit.** `git commit -am "Row-level rules for mood check-ins and emotion tags"`

---

### Task 4: MoodService — метки, отметка, статистика

**Files:**
- Create: `mood/MoodService.java`, `mood/MoodStats.java`
- Test: `src/test/java/com/company/diary/mood/MoodServiceTest.java`

**Interfaces:**
- Consumes: сущности, `MoodListener`, права задачи 3.
- Produces:

```java
public record DayMood(LocalDate day, Double average, int count) {}          // average == null, если отметок нет
public record TagCount(EmotionTag tag, long count) {}
public record MoodStats(List<DayMood> days, List<TagCount> lowDayTags, List<TagCount> highDayTags) {}

@Service public class MoodService {
    public static final double LOW_DAY = 2.0;   // average <= LOW_DAY
    public static final double HIGH_DAY = 4.0;  // average >= HIGH_DAY
    List<EmotionTag> availableTags();                 // встроенные по position, затем свои по имени (без учёта регистра)
    String tagName(EmotionTag tag);                   // code → messages "com.company.diary.mood/emotion.<code>", иначе name
    Optional<EmotionTag> findOrCreateTag(String name); // trim; пусто → empty; совпадение с available по tagName (equalsIgnoreCase) → оно; иначе сохраняет новую свою
    MoodCheckIn checkIn(int score, Collection<EmotionTag> tags, String note, boolean lockNote, @Nullable Entry entry);
    List<MoodCheckIn> checkIns(LocalDate from, LocalDate to, ZoneId zone); // tags + entry, по убыванию at
    MoodStats stats(LocalDate from, LocalDate to, ZoneId zone);
    void delete(MoodCheckIn checkIn);
}
```

`checkIn`: `at = OffsetDateTime.now(clock)`, пустая или пробельная заметка → `plain = null`, `locked = false`; иначе `plain = note`, `locked = lockNote` (шифрует слушатель; при закрытом дневнике `VaultLockedException`). Работает через защищённый `DataManager`. `stats`: каждый день от `from` до `to` включительно попадает в `days`. Частоты меток считаются по отметкам дней со средним ≤ 2 (`lowDayTags`) и ≥ 4 (`highDayTags`), по убыванию счёта, при равенстве по `tagName`; не больше 10 штук.

- [ ] **Step 1: Write the failing tests** (`MoodServiceTest`, alice и bob как в задаче 3, `authenticator.withUser`). Время задаётся через `MutableClock` из `test_support`: бин `Clock` подменён в тестовом профиле, проверить `DiaryConfiguration` и `VaultLockersTest`. Если подмены нет, отметке после `checkIn` ставится `at` прямо через `unconstrained`:

```java
@Test void availableTagsBuiltInsFirstThenOwnByName()   // alice: findOrCreateTag("я"), ("Б") → первые 10 встроенные по position, потом "Б", "я"
@Test void ownTagNotDuplicated()                        // "Тревога" → встроенная anxiety (Locale ru); " скука ", "Скука" → одна и та же своя; "  " → empty
@Test void checkInSavesTagsNoteAndEntry()               // score 4, [joy, своя], note "ok", entry alice → в базе SCORE 4, 2 строки MOOD_CHECK_IN_TAG, ENTRY_ID
@Test void blankNoteStoredAsNull()                      // note "   " → NOTE_PLAIN null, NOTE_LOCKED false
@Test void dayUsesLocalZone()                           // zone Europe/Moscow: at 2026-10-10T23:30+03:00 score 1 и 2026-10-11T00:10+03:00 score 5 → stats(10.10..11.10): day 10 avg 1.0, day 11 avg 5.0
@Test void emptyDaysHaveNullAverage()                   // stats(1..3) с одной отметкой 2-го → 3 дня, 1 и 3 average null count 0
@Test void tagFrequencyOnLowAndHighDays()               // день A: 1 [anxiety], 2 [anxiety, tiredness] (avg 1.5); день B: 5 [joy], 4 [joy, calm] (avg 4.5); день C: 3 [interest] → low: anxiety 2, tiredness 1; high: joy 2, calm 1; interest нигде
@Test void statsSeeOnlyOwnCheckIns()                    // bob: отметки alice не входят ни в checkIns, ни в stats
```

- [ ] **Step 2: Run them.** `./gradlew test --tests '*MoodServiceTest'`. Expected: компиляция падает.

- [ ] **Step 3: Implement** `MoodStats.java` (три record в одном файле: `MoodStats` публичный, `DayMood` и `TagCount` как вложенные `public record` внутри `MoodStats`) и `MoodService`:

```java
public MoodStats stats(final LocalDate from, final LocalDate to, final ZoneId zone) {
    List<MoodCheckIn> list = checkIns(from, to, zone);
    Map<LocalDate, List<MoodCheckIn>> byDay = list.stream()
            .collect(Collectors.groupingBy(c -> c.getAt().atZoneSameInstant(zone).toLocalDate()));
    List<MoodStats.DayMood> days = new ArrayList<>();
    for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) {
        List<MoodCheckIn> day = byDay.getOrDefault(d, List.of());
        Double avg = day.isEmpty() ? null
                : Math.round(day.stream().mapToInt(MoodCheckIn::getScore).average().orElseThrow() * 100) / 100.0;
        days.add(new MoodStats.DayMood(d, avg, day.size()));
    }
    return new MoodStats(days, tagCounts(byDay, avg -> avg <= LOW_DAY), tagCounts(byDay, avg -> avg >= HIGH_DAY));
}

public List<MoodCheckIn> checkIns(final LocalDate from, final LocalDate to, final ZoneId zone) {
    return dataManager.load(MoodCheckIn.class)
            .query("e.at >= ?1 and e.at < ?2 order by e.at desc",
                    from.atStartOfDay(zone).toOffsetDateTime(), to.plusDays(1).atStartOfDay(zone).toOffsetDateTime())
            .fetchPlan(fp -> fp.addFetchPlan(FetchPlan.BASE)
                    .add("tags", FetchPlan.BASE).add("entry", FetchPlan.INSTANCE_NAME))
            .list();
}
```

`tagCounts` для каждого дня считает среднее, оставляет дни, проходящие условие, и считает метки по их отметкам: `Map<UUID, TagCount>`, сортировка, `limit(10)`.

- [ ] **Step 4: Run tests.** `./gradlew test --tests '*MoodServiceTest'`. Expected: PASS (8).

- [ ] **Step 5: Commit.** `git commit -am "MoodService: tags, check-in, daily averages and tag frequency"`, новые файлы добавить через `git add`.

---

### Task 5: Окно быстрой отметки, «Как я сейчас», «Отметить настроение»

**Files:**
- Create: `view/mood/MoodCheckInForm.java`, `view/mood/MoodDialogs.java`
- Modify: `view/main/MainView.java`, `main-view.xml`, `view/entry/EntryDetailView.java`, `entry-detail-view.xml`, сообщения
- Test: `src/test/java/com/company/diary/view/MoodCheckInUiTest.java`

**Interfaces:**
- Consumes: `MoodService`, `VaultDialogs.ensureUnlocked(Runnable)`.
- Produces: `MoodDialogs.open(@Nullable Entry entry, Runnable onSaved)` → `MoodCheckInForm`, открытый в `Dialog`. ID компонентов формы:
  - `mood-score-1` … `mood-score-5`: кнопки, выбранная получает тему `primary`;
  - `mood-tag-<code>` для встроенной метки и `mood-tag-<uuid>` для своей: кнопки-переключатели, выбранная с темой `primary`;
  - `mood-new-tag` (TextField) и `mood-add-tag` (кнопка);
  - `mood-note` (TextArea), `mood-note-lock` (Checkbox), `mood-save`, `mood-cancel`.
- Методы формы: `selectScore(int)`, `toggleTag(EmotionTag)`, `save()` (сохраняет и закрывает; без оценки показывает уведомление «Выберите оценку»).
- Кнопка `moodButton` в `MainView` и в `EntryDetailView`.

- [ ] **Step 1: Write the failing tests** (`@UiTest`, как `PracticeUiTest`: `authenticator.begin("admin")`, хранилище `pw`, `lock()`; чистка `MOOD_CHECK_IN` и своих меток admin):

```java
@Test
void quickCheckInCreatesMoodCheckInWithTags() {           // спека §8
    MoodCheckInForm form = moodDialogs.open(null, () -> {});
    form.selectScore(4);
    form.toggleTag(tag("joy"));
    form.toggleTag(tag("calm"));
    form.toggleTag(tag("calm"));                           // снял
    ((TextField) find(form, "mood-new-tag")).setValue("ui-скука");
    ((Button) find(form, "mood-add-tag")).click();         // добавлена и сразу выбрана
    ((Button) find(form, "mood-save")).click();
    assertThat(jdbc.queryForObject("select SCORE from MOOD_CHECK_IN", Integer.class)).isEqualTo(4);
    assertThat(jdbc.queryForList("""
            select coalesce(t.CODE, t.NAME) from MOOD_CHECK_IN_TAG x join EMOTION_TAG t on t.ID = x.TAG_ID""",
            String.class)).containsExactlyInAnyOrder("joy", "ui-скука");
}

@Test
void saveWithoutScoreKeepsDialogOpen() { /* save() без оценки → строк 0, form.isAttached / dialog opened */ }

@Test
void lockedNoteWaitsForUnlock() {
    MoodCheckInForm form = moodDialogs.open(null, () -> {});
    form.selectScore(2);
    ((TextArea) find(form, "mood-note")).setValue("тяжёлый день");
    ((Checkbox) find(form, "mood-note-lock")).setValue(true);
    form.save();                                           // дневник закрыт → окно пароля, ничего не сохранено
    assertThat(count()).isZero();
    vaultService.unlock("pw".toCharArray());
    form.save();
    assertThat(jdbc.queryForObject("select NOTE_PLAIN is null and NOTE_CIPHER is not null from MOOD_CHECK_IN",
            Boolean.class)).isTrue();
}

@Test
void entryButtonLinksCheckInToEntry() {
    // открыть новую запись (EntryDetailView), задать title "mood-ui-entry", нажать moodButton:
    // запись сохранена, открыт диалог; через MoodDialogs.lastForm() (package-private, для теста) выбрать 5, save
    // → MOOD_CHECK_IN.ENTRY_ID = id записи
}
```

Как найти открытую форму в тесте: `MoodDialogs` хранит последнюю открытую форму в поле, `lastForm()` видна только внутри пакета. Если это слишком неудобно, тест ищет `MoodCheckInForm` среди открытых `Dialog` через `UI.getCurrent().getChildren()`. Выбранный способ записать в журнал как Ruling.

- [ ] **Step 2: Run them.** `./gradlew test --tests '*MoodCheckInUiTest'`. Expected: компиляция падает.

- [ ] **Step 3: Implement.**

`MoodDialogs` (`@Component`, зависимости `MoodService`, `VaultDialogs`, `Messages`, `Notifications`):

```java
public MoodCheckInForm open(@Nullable final Entry entry, final Runnable onSaved) {
    Dialog dialog = new Dialog();
    dialog.setHeaderTitle(messages.getMessage(GROUP, "checkIn.title"));
    MoodCheckInForm form = new MoodCheckInForm(moodService, vaultDialogs, messages, notifications, entry, () -> {
        dialog.close();
        onSaved.run();
    }, dialog::close);
    dialog.add(form);
    dialog.open();
    lastForm = form;
    return form;
}
```

`MoodCheckInForm extends VerticalLayout`:
- Ряд из пяти кнопок с текстом `1`…`5` и подсказкой из `score.<n>`:
  - ru: «очень плохо», «плохо», «так себе», «хорошо», «отлично»;
  - en: «awful», «bad», «so-so», «good», «great».
- `FlexLayout` с переносом: чипы `moodService.availableTags()` с текстом `tagName`, выбранные хранятся в `LinkedHashSet<EmotionTag>`.
- Поле и кнопка «+», которые вызывают `findOrCreateTag`. Если такого чипа ещё нет, добавляют его, затем выбирают.
- `TextArea` заметки и `Checkbox` «Закрыть заметку».
- Кнопки «Сохранить» и «Отмена».

`save()`:

```java
public void save() {
    if (score == null) {
        notifications.create(messages.getMessage(GROUP, "checkIn.scoreRequired")).show();
        return;
    }
    boolean needsVault = lock.getValue() && !note.getValue().isBlank();
    Runnable doSave = () -> {
        moodService.checkIn(score, selected, note.getValue(), lock.getValue(), entry);
        onSaved.run();
    };
    if (needsVault) {
        vaultDialogs.ensureUnlocked(doSave);
    } else {
        doSave.run();
    }
}
```

`MainView`: в `main-view.xml` рядом с `vaultButton` добавить `<button id="moodButton" text="msg://moodButton.text" icon="SMILEY_O" themeNames="tertiary"/>`. Обработчик вызывает `moodDialogs.open(null, () -> notifications.create(msg "checkIn.saved").show())`.

`EntryDetailView`: в `detailActions` добавить `<button id="moodButton" text="msg://moodButton.text" icon="SMILEY_O"/>`. Обработчик такой: если запись новая или изменена, сначала `saveNow()`. Если запись сохранилась (не новая), вызвать `moodDialogs.open(getEditedEntity(), ...)`.

Сообщения в обоих языках:
- `com.company.diary.view.mood/checkIn.title`: «Как вы сейчас?» / «How are you now?»;
- `checkIn.scoreRequired`, `checkIn.saved`, `checkIn.newTag`, `checkIn.note`, `checkIn.lockNote`, `score.1`…`score.5`;
- `com.company.diary.view.main/moodButton.text`: «Как я сейчас» / «How I feel»;
- `com.company.diary.view.entry/moodButton.text`: «Отметить настроение» / «Log mood».

- [ ] **Step 4: Run tests.** `./gradlew test --tests '*MoodCheckInUiTest' --tests '*EntryDetailViewUiTest' --tests '*MessagesParityTest'`. Expected: PASS.

- [ ] **Step 5: Commit.** `git commit -am "Quick mood check-in dialog from header and entry"`, новые файлы добавить через `git add`.

---

### Task 6: Экран «Настроение» с графиками и списком

**Files:**
- Create: `view/mood/MoodView.java`, `src/main/resources/com/company/diary/view/mood/mood-view.xml`
- Modify: `menu.xml`, `DiaryUserRole` (уже сделано в задаче 3, проверить), сообщения
- Test: `src/test/java/com/company/diary/view/MoodViewUiTest.java`

**Interfaces:**
- Consumes: `MoodService.stats`, `checkIns`, `delete`, `tagName`; `MoodDialogs.open`; `VaultService`, `VaultUiEvent`.
- Produces: экран `@Route(value = "mood", layout = MainView.class) @ViewController(id = "MoodCheckIn.list")`. Компоненты:
  - `periodField`: `RadioButtonGroup<Integer>` со значениями 30 и 90, по умолчанию 30;
  - `dailyChart`: Chart, линия `average` по категории `day` в формате `dd.MM`, ось Y от 1 до 5, `connectNulls(false)`;
  - `lowTagsChart` и `highTagsChart`: Chart, столбики `count` по категории `tag`;
  - `emptyHint`: Span «Пока нет отметок», виден, если за период ничего нет;
  - `checkInsGrid`: Grid<MoodCheckIn> с колонками «Когда» (`dd.MM.yyyy HH:mm`), «Оценка», «Метки» через запятую, «Заметка», «Запись» и кнопкой удаления в строке `delete-<id>` с подтверждением;
  - `newCheckInButton`: открывает `MoodDialogs` и после сохранения перерисовывает экран.
- Package-private методы для тестов: `List<MapDataItem> dailyItems()`, `lowTagItems()`, `highTagItems()`, `String noteText(MoodCheckIn)`, `void deleteConfirmed(MoodCheckIn)`.

Как строится график (Java, в `refresh()`):

```java
ListChartItems<MapDataItem> items = new ListChartItems<>();
for (MoodStats.DayMood d : stats.days()) {
    items.addItem(new MapDataItem().add("day", d.day().format(DAY)).add("average", d.average()));
}
dailyChart.setDataSet(new DataSet().withSource(new DataSet.Source<MapDataItem>()
        .withDataProvider(items).withCategoryField("day").withValueFields("average")));
```

Сами графики создаются один раз в `onInit` через `uiComponents.create(Chart.class)`:

```java
.withXAxis(new XAxis().withType(AxisType.CATEGORY))
.withYAxis(new YAxis().withType(AxisType.VALUE).withMin("1").withMax("5"))
.withSeries(new LineSeries().withName(msg "average").withConnectNulls(false)
        .withEncode(new Encode().withX("day").withY("average")))
```

Графики меток строятся так же: `BarSeries`, категория `tag`, значение `count`. Если `MapDataItem` с `null` ломает сериализацию, вместо `null` подставляется `"-"`. По соглашению ECharts это пропущенное значение. Решение записать в журнал как Ruling.

`noteText`:
- `lost` → «Утрачено»;
- закрыта, дневник закрыт → «Скрыто»;
- закрыта, дневник открыт → `vaultService.reveal(note, vaultService.moodAad(c))`;
- иначе `plain`, а если его нет, пустая строка.

`@EventListener onVaultUiEvent`: перерисовать таблицу (`grid.getDataProvider().refreshAll()`).

- [ ] **Step 1: Write the failing tests** (`MoodViewUiTest`, admin, хранилище `pw`; отметки создаются через `MoodService.checkIn`, а `at` выставляется через `jdbc`):

```java
@Test void opensWithThirtyDaysAndAverages()      // 2 отметки сегодня (2 и 4) → dailyItems().size() == 30, последний average 3.0, предыдущий null
@Test void ninetyDaysPeriod()                     // periodField.setValue(90) → 90 элементов
@Test void tagChartsShowLowAndHighDays()          // сегодня 1 [anxiety]; вчера 5 [joy] → lowTagItems: Тревога 1; highTagItems: Радость 1
@Test void lockedNoteHiddenUntilUnlock()          // закрытая заметка: noteText == "Скрыто"; unlock → текст; lock → снова "Скрыто"
@Test void deleteRemovesCheckIn()                 // deleteConfirmed → строки нет, dailyItems пересчитаны
@Test void emptyHintWhenNoCheckIns()              // без отметок → emptyHint виден, графики пустые не падают
```

Перейти на экран: `viewNavigators.view(UiTestUtils.getCurrentView(), MoodView.class).navigate()`.

- [ ] **Step 2: Run them.** `./gradlew test --tests '*MoodViewUiTest'`. Expected: компиляция падает.

- [ ] **Step 3: Implement** экран, XML (`<view title="msg://MoodView.title">` с `layout`: `hbox` с `periodField` и `newCheckInButton`, `emptyHint`, `vbox id="chartsBox"`, `div` под таблицу; графики и Grid добавляются в Java), пункт меню `<item view="MoodCheckIn.list" title="msg://com.company.diary.view.mood/MoodView.title"/>` между практиками и пользователями, сообщения:
  - `MoodView.title`: «Настроение» / «Mood»;
  - `period.30`, `period.90`, `chart.average`, `chart.lowDays` («Метки в плохие дни (≤ 2)»), `chart.highDays` («Метки в хорошие дни (≥ 4)»), `empty`, `col.at`, `col.score`, `col.tags`, `col.note`, `col.entry`, `note.hidden`, `note.lost`, `delete.confirm`.

- [ ] **Step 4: Run all tests.** `./gradlew test`. Expected: всё зелёное (84 старых + новые).

- [ ] **Step 5: Manual check.**
  1. `./gradlew bootRun --args='--server.port=8091'`. При первом запуске Vaadin пересоберёт фронтенд ради ECharts, это займёт несколько минут.
  2. Через «Как я сейчас» сделать 2–3 отметки, одну с закрытой заметкой.
  3. Открыть «Настроение»: график, метки, список, «Скрыто» и текст после ввода пароля.
  4. «Отметить настроение» из записи.
  5. Переключить язык на en.
  6. После проверки удалить тестовые данные.

- [ ] **Step 6: Commit.** `git commit -am "Mood view: daily average and tag frequency charts, check-in list"`, новые файлы добавить через `git add`.
