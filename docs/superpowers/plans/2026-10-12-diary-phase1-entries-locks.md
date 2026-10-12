# Дневник, этап 1: записи, блоки, замки — план реализации

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Рабочий дневник на Postgres: записи из блоков, любой блок закрывается замком (AES-GCM, ключ из секретного пароля через Argon2id), автоблокировка, каждый пользователь видит только своё.

**Architecture:** Jmix 3.0.3. Сущности `Entry` → `Block` (композиция), закрываемый текст хранится во встраиваемом `SecretText`. Шифрование: `CryptoService` (только байты) → `VaultService` (ключ пользователя, пароль, троттлинг) → `VaultKeyStore` (открытые ключи в памяти, по пользователю). Слушатель `EntitySavingEvent` — страховка: закрытый блок не уйдёт в базу открытым текстом. Права: ресурсная роль `diary-user` и роль строк `diary-own-rows`.

**Tech Stack:** Jmix 3.0.3 (Spring Boot 4.0.8, Vaadin 25.1, EclipseLink 5), Java 21, PostgreSQL 16, Testcontainers 2.0.5, BouncyCastle `bcprov-jdk18on` 1.84, JUnit 5, AssertJ.

**Spec:** `docs/superpowers/specs/2026-10-12-diary-design.md`

## Global Constraints

- PostgreSQL везде, включая тесты (Testcontainers); HSQL удаляется.
- AES-256-GCM, тег 128 бит, случайный 12-байтовый nonce на каждое шифрование.
- Argon2id; боевые параметры: 64 MiB (65536 KiB), 3 прохода, параллелизм 1; параметры хранятся в `UserVault`.
- AAD блока: `Block:<id>:<keyVersion>`; AAD обёртки ключа: `vault:<userId>`.
- Открытый текст закрытого блока и секретный пароль никогда не пишутся в базу и логи.
- Автоблокировка: `diary.vault.idle-timeout`, по умолчанию `15m`.
- Пауза разблокировки: после 5 ошибок подряд 30 с, далее удвоение, максимум 15 мин.
- Интерфейс ru и en: все новые ключи сообщений сразу в `messages_en.properties` и `messages_ru.properties`.
- Пакет `com.company.diary`, стиль кода как у сгенерированного Studio (`final` у параметров сеттеров, геттеры/сеттеры без Lombok).

## Отклонения от спеки (согласовать с пользователем)

1. **Нет поля `SecretText.revealed`.** Расшифрованный текст живёт только в компоненте экрана; при правке закрытого блока экран сразу вызывает `VaultService.seal(...)`, и в сущность попадают только `cipher`/`nonce`. Причина: транзиентное поле теряется при слиянии сохранённой сущности в `DataContext`. Защита «открытый текст не уйдёт в базу» остаётся — её даёт слушатель.
2. **Открытые ключи хранятся по пользователю, а не по сессии Vaadin** (`VaultKeyStore`, синглтон). Это работает и в сервисах, и в тестах без Vaadin. Закрытие — при простое (планировщик раз в минуту), по кнопке и при уничтожении HTTP-сессии. Следствие: две вкладки одного пользователя открываются и закрываются вместе.
3. Вместо Jmix-фрагмента `BlockFragment` — Java-компонент `BlockEditor` (блоки создаются динамически, XML не нужен).

## Review Focus

1. **Правка закрытого блока при закрытом дневнике** (истёк таймер, пока печатал): текст не теряется, показывается окно разблокировки, после ввода пароля правка сохраняется. Тест — задача 10, `lockedBlockEditWhileVaultClosedKeepsText`.
2. **Снятие замка, затем закрытие снова в одной сессии правки**: блок проходит `locked → open → locked`, в базе в итоге только шифротекст. Тест — задача 5, `relockAfterUnlockStoresOnlyCipher`.
3. **Пустой блок с замком** (пустая строка): шифруется и расшифровывается в пустую строку, не падает. Тест — задача 2, `encryptsEmptyPlaintext`, и задача 5, `lockEmptyBlock`.
4. **Неверный пароль на смене пароля**: старый ключ остаётся рабочим, хранилище не повреждено. Тест — задача 4, `changePasswordWithWrongOldPasswordKeepsVault`.
5. **Пароль с не-ASCII символами** (кириллица): тот же пароль всегда даёт тот же ключ. Тест — задача 4, `cyrillicPasswordRoundTrip`.

---

## Карта файлов

```
build.gradle                                    — зависимости: postgresql, bcprov, testcontainers, translations-ru
docker-compose.yml                              — Postgres для разработки (порт 5433)
src/main/resources/application.properties      — datasource Postgres, локали ru,en, diary.vault.*
src/test/resources/application-test.properties — jdbc:tc:postgresql, облегчённый Argon2
src/main/java/com/company/diary/
  DiaryConfiguration.java                       — @EnableScheduling, Clock, HttpSessionEventPublisher
  crypto/CryptoService.java, JcaCryptoService.java, Sealed.java, ArgonParams.java, CryptoException.java
  vault/VaultKeyStore.java                      — открытые ключи в памяти, простой
  vault/VaultService.java                       — setup/unlock/lock/changePassword/reset/seal/reveal
  vault/VaultProperties.java                    — diary.vault.* (timeout, argon)
  vault/VaultLockedException.java, WrongVaultPasswordException.java, VaultThrottledException.java
  vault/VaultLockers.java                       — планировщик простоя + закрытие при уничтожении сессии
  entity/SecretText.java, Entry.java, Block.java, UserVault.java, BlockType.java, EntryKind.java
  listener/BlockSealingListener.java            — страховка шифрования
  listener/EntryOwnerListener.java              — владелец при создании, запрет смены
  security/DiaryUserRole.java, DiaryOwnRowsRole.java, UserAdminRole.java
  entry/EntrySearchService.java                 — поиск по заголовку и открытым блокам
  view/vault/VaultDialogs.java                  — окна «задать пароль» и «открыть дневник»
  view/entry/EntryListView.java (+xml), EntryDetailView.java (+xml), BlockEditor.java
  view/main/MainView.java (+xml)                — кнопка замка в шапке
src/main/resources/com/company/diary/liquibase/changelog/020-diary-entries.xml
src/main/resources/com/company/diary/messages_ru.properties
src/test/java/com/company/diary/
  test_support/DiaryTestUsers.java              — создание пользователей с ролями
  crypto/JcaCryptoServiceTest.java
  vault/VaultKeyStoreTest.java, VaultServiceTest.java
  listener/BlockSealingListenerTest.java, EntryOwnerListenerTest.java
  security/DiaryRowsSecurityTest.java
  entry/EntrySearchServiceTest.java
  view/EntryDetailViewUiTest.java
```

---

### Task 1: Postgres вместо HSQL, локали ru/en

**Files:**
- Create: `docker-compose.yml`, `src/main/resources/com/company/diary/messages_ru.properties`
- Modify: `build.gradle`, `src/main/resources/application.properties`, `src/test/resources/application-test.properties`

**Interfaces:**
- Produces: работающий контекст на Postgres; тестовый профиль на Testcontainers; свойства `diary.vault.*` (используются в задаче 4).

- [ ] **Step 1: Зависимости в `build.gradle`**

Заменить `runtimeOnly 'org.hsqldb:hsqldb'` на:

```groovy
    implementation 'io.jmix.translations:jmix-translations-ru'
    implementation 'org.bouncycastle:bcprov-jdk18on:1.84'

    runtimeOnly 'org.postgresql:postgresql'

    testImplementation 'org.testcontainers:testcontainers-postgresql'
```

- [ ] **Step 2: `docker-compose.yml`**

```yaml
services:
  diary-postgres:
    image: postgres:16
    container_name: diary-postgres
    environment:
      POSTGRES_DB: diary
      POSTGRES_USER: diary
      POSTGRES_PASSWORD: diary
    ports:
      - "5433:5432"
    volumes:
      - diary-pgdata:/var/lib/postgresql/data
volumes:
  diary-pgdata:
```

- [ ] **Step 3: `application.properties`** — заменить три строки `main.datasource.*` и `jmix.core.available-locales`:

```properties
main.datasource.url=jdbc:postgresql://localhost:5433/diary
main.datasource.username=diary
main.datasource.password=diary

jmix.core.available-locales=ru,en

diary.vault.idle-timeout=15m
diary.vault.argon-memory-kib=65536
diary.vault.argon-iterations=3
diary.vault.argon-parallelism=1
```

- [ ] **Step 4: `application-test.properties`** — полностью:

```properties
main.datasource.url=jdbc:tc:postgresql:16:///diary_test
main.datasource.driver-class-name=org.testcontainers.jdbc.ContainerDatabaseDriver
main.datasource.username=test
main.datasource.password=test

diary.vault.argon-memory-kib=1024
diary.vault.argon-iterations=1
```

- [ ] **Step 5: `messages_ru.properties`** — перевод всех ключей из `messages_en.properties` (тот же набор ключей, значения по-русски; например `com.company.diary.view.main/MainView.title=Дневник`).

- [ ] **Step 6: Прогнать существующие тесты на Postgres**

Run: `./gradlew test`
Expected: PASS — `UserTest`, `UserUiTest` (контейнер Postgres поднимается автоматически).

- [ ] **Step 7: Commit**

```bash
git add -A && git commit -m "Switch to PostgreSQL, add ru locale and crypto deps"
```

---

### Task 2: CryptoService

**Files:**
- Create: `crypto/CryptoService.java`, `crypto/JcaCryptoService.java`, `crypto/Sealed.java`, `crypto/ArgonParams.java`, `crypto/CryptoException.java`
- Test: `src/test/java/com/company/diary/crypto/JcaCryptoServiceTest.java`

**Interfaces:**
- Produces:
  - `record Sealed(byte[] cipher, byte[] nonce)`
  - `record ArgonParams(int memoryKib, int iterations, int parallelism)`
  - `class CryptoException extends RuntimeException`
  - `interface CryptoService { byte[] deriveKey(char[] password, byte[] salt, ArgonParams p); byte[] randomBytes(int n); Sealed encrypt(byte[] key, byte[] plain, byte[] aad); byte[] decrypt(byte[] key, Sealed sealed, byte[] aad); }` — ключи как `byte[]` (32 байта), чтобы их можно было затереть.

- [ ] **Step 1: Тесты (обычный JUnit, без Spring)**

```java
package com.company.diary.crypto;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.HexFormat;

import static org.assertj.core.api.Assertions.*;

class JcaCryptoServiceTest {

    private final JcaCryptoService crypto = new JcaCryptoService();
    private final byte[] key = crypto.randomBytes(32);
    private final byte[] aad = "Block:1:1".getBytes(StandardCharsets.UTF_8);

    @Test
    void roundTrip() {
        Sealed sealed = crypto.encrypt(key, "секрет".getBytes(StandardCharsets.UTF_8), aad);
        assertThat(new String(crypto.decrypt(key, sealed, aad), StandardCharsets.UTF_8)).isEqualTo("секрет");
    }

    @Test
    void encryptsEmptyPlaintext() {
        Sealed sealed = crypto.encrypt(key, new byte[0], aad);
        assertThat(crypto.decrypt(key, sealed, aad)).isEmpty();
    }

    @Test
    void wrongKeyFails() {
        Sealed sealed = crypto.encrypt(key, "x".getBytes(StandardCharsets.UTF_8), aad);
        assertThatThrownBy(() -> crypto.decrypt(crypto.randomBytes(32), sealed, aad))
                .isInstanceOf(CryptoException.class);
    }

    @Test
    void tamperedCipherFails() {
        Sealed sealed = crypto.encrypt(key, "x".getBytes(StandardCharsets.UTF_8), aad);
        sealed.cipher()[0] ^= 1;
        assertThatThrownBy(() -> crypto.decrypt(key, sealed, aad)).isInstanceOf(CryptoException.class);
    }

    @Test
    void otherAadFails() {
        Sealed sealed = crypto.encrypt(key, "x".getBytes(StandardCharsets.UTF_8), aad);
        byte[] otherAad = "Block:2:1".getBytes(StandardCharsets.UTF_8);
        assertThatThrownBy(() -> crypto.decrypt(key, sealed, otherAad)).isInstanceOf(CryptoException.class);
    }

    @Test
    void freshNonceEveryTime() {
        byte[] plain = "x".getBytes(StandardCharsets.UTF_8);
        Sealed a = crypto.encrypt(key, plain, aad);
        Sealed b = crypto.encrypt(key, plain, aad);
        assertThat(a.nonce()).hasSize(12).isNotEqualTo(b.nonce());
    }

    @Test
    void argon2idReferenceVector() {
        // phc-winner-argon2 src/test.c: Argon2id v1.3, t=2, m=2^16, p=1, "password"/"somesalt"
        byte[] out = crypto.deriveKey("password".toCharArray(),
                "somesalt".getBytes(StandardCharsets.US_ASCII), new ArgonParams(65536, 2, 1));
        assertThat(HexFormat.of().formatHex(out))
                .isEqualTo("09316115d5cf24ed5a15a31a3ba326e5cf32edc24702987c02b6566f61913cf7");
    }
}
```

- [ ] **Step 2: Убедиться, что тесты падают**

Run: `./gradlew test --tests '*JcaCryptoServiceTest'`
Expected: FAIL — compilation error, классов нет.

- [ ] **Step 3: Реализация**

`Sealed.java`, `ArgonParams.java`, `CryptoException.java`:

```java
package com.company.diary.crypto;

public record Sealed(byte[] cipher, byte[] nonce) {
}
```

```java
package com.company.diary.crypto;

public record ArgonParams(int memoryKib, int iterations, int parallelism) {
}
```

```java
package com.company.diary.crypto;

public class CryptoException extends RuntimeException {
    public CryptoException(final String message, final Throwable cause) {
        super(message, cause);
    }
}
```

`CryptoService.java`:

```java
package com.company.diary.crypto;

/**
 * Stateless crypto primitives. Keys are raw 32-byte arrays so callers can wipe them.
 */
public interface CryptoService {

    byte[] deriveKey(char[] password, byte[] salt, ArgonParams params);

    byte[] randomBytes(int length);

    Sealed encrypt(byte[] key, byte[] plain, byte[] aad);

    byte[] decrypt(byte[] key, Sealed sealed, byte[] aad);
}
```

`JcaCryptoService.java`:

```java
package com.company.diary.crypto;

import org.bouncycastle.crypto.generators.Argon2BytesGenerator;
import org.bouncycastle.crypto.params.Argon2Parameters;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;

@Component
public class JcaCryptoService implements CryptoService {

    private static final int KEY_BYTES = 32;
    private static final int NONCE_BYTES = 12;
    private static final int TAG_BITS = 128;

    private final SecureRandom random = new SecureRandom();

    @Override
    public byte[] deriveKey(final char[] password, final byte[] salt, final ArgonParams params) {
        Argon2Parameters argon = new Argon2Parameters.Builder(Argon2Parameters.ARGON2_id)
                .withVersion(Argon2Parameters.ARGON2_VERSION_13)
                .withSalt(salt)
                .withMemoryAsKB(params.memoryKib())
                .withIterations(params.iterations())
                .withParallelism(params.parallelism())
                .build();
        Argon2BytesGenerator generator = new Argon2BytesGenerator();
        generator.init(argon);
        byte[] key = new byte[KEY_BYTES];
        generator.generateBytes(password, key);
        return key;
    }

    @Override
    public byte[] randomBytes(final int length) {
        byte[] bytes = new byte[length];
        random.nextBytes(bytes);
        return bytes;
    }

    @Override
    public Sealed encrypt(final byte[] key, final byte[] plain, final byte[] aad) {
        byte[] nonce = randomBytes(NONCE_BYTES);
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(TAG_BITS, nonce));
            cipher.updateAAD(aad);
            return new Sealed(cipher.doFinal(plain), nonce);
        } catch (GeneralSecurityException e) {
            throw new CryptoException("Encryption failed", e);
        }
    }

    @Override
    public byte[] decrypt(final byte[] key, final Sealed sealed, final byte[] aad) {
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"),
                    new GCMParameterSpec(TAG_BITS, sealed.nonce()));
            cipher.updateAAD(aad);
            return cipher.doFinal(sealed.cipher());
        } catch (GeneralSecurityException e) {
            throw new CryptoException("Decryption failed", e);
        }
    }
}
```

- [ ] **Step 4: Тесты проходят**

Run: `./gradlew test --tests '*JcaCryptoServiceTest'`
Expected: PASS (7 тестов). Если не сходится только эталонный вектор — сверить с `python3 -c "import argon2"` (argon2-cffi, `hash_secret_raw`), а не править ожидаемое значение наугад.

- [ ] **Step 5: Commit**

```bash
git add -A && git commit -m "Add AES-GCM and Argon2id crypto service"
```

---

### Task 3: Сущности и схема

**Files:**
- Create: `entity/SecretText.java`, `entity/Entry.java`, `entity/Block.java`, `entity/UserVault.java`, `entity/BlockType.java`, `entity/EntryKind.java`, `liquibase/changelog/020-diary-entries.xml`
- Modify: `messages_en.properties`, `messages_ru.properties` (названия сущностей и атрибутов)
- Test: `src/test/java/com/company/diary/entity/EntryPersistenceTest.java`

**Interfaces:**
- Produces:
  - `SecretText`: `getLocked/setLocked(Boolean)`, `getPlain/setPlain(String)`, `getCipher/setCipher(byte[])`, `getNonce/setNonce(byte[])`, `getLost/setLost(Boolean)`; `toString()` маскирует.
  - `Entry`: `id, version, owner(User), entryDate(LocalDate), title(String), kind(EntryKind), blocks(List<Block>), createdDate, lastModifiedDate, deletedDate, deletedBy`.
  - `Block`: `id, version, entry(Entry), position(Integer), type(BlockType), content(SecretText)`.
  - `UserVault`: `id, version, user(User), wrappedKey, wrapNonce, salt (byte[]), argonMemoryKib, argonIterations, argonParallelism, keyVersion (Integer)`.
  - Enums: `BlockType {PARAGRAPH, LIST_ITEM, CELL}`, `EntryKind {FREE, PRACTICE}` (ids — строки `"PARAGRAPH"` и т.д.).

- [ ] **Step 1: Тест сохранения и загрузки**

```java
package com.company.diary.entity;

import com.company.diary.test_support.AuthenticatedAsAdmin;
import io.jmix.core.DataManager;
import io.jmix.core.FetchPlan;
import io.jmix.core.security.CurrentAuthentication;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ExtendWith(AuthenticatedAsAdmin.class)
@ActiveProfiles("test")
class EntryPersistenceTest {

    @Autowired
    DataManager dataManager;
    @Autowired
    CurrentAuthentication currentAuthentication;

    Entry saved;

    @Test
    void savesEntryWithOrderedBlocks() {
        Entry entry = dataManager.create(Entry.class);
        entry.setOwner((User) currentAuthentication.getUser());
        entry.setEntryDate(LocalDate.of(2026, 10, 12));
        entry.setTitle("Первая");
        entry.setKind(EntryKind.FREE);
        Block second = block(entry, 1, "второй");
        Block first = block(entry, 0, "первый");

        saved = dataManager.save(entry, second, first).get(entry);

        Entry loaded = dataManager.load(Entry.class).id(saved.getId())
                .fetchPlan(fp -> fp.addFetchPlan(FetchPlan.BASE).add("blocks", FetchPlan.BASE))
                .one();
        assertThat(loaded.getBlocks()).extracting(b -> b.getContent().getPlain())
                .containsExactly("первый", "второй");
        assertThat(loaded.getBlocks().get(0).getContent().getLocked()).isFalse();
    }

    private Block block(Entry entry, int position, String text) {
        Block block = dataManager.create(Block.class);
        block.setEntry(entry);
        block.setPosition(position);
        block.setType(BlockType.PARAGRAPH);
        block.getContent().setPlain(text);
        return block;
    }

    @AfterEach
    void tearDown() {
        if (saved != null) {
            dataManager.load(Block.class).query("e.entry.id = ?1", saved.getId()).list()
                    .forEach(dataManager::remove);
            dataManager.remove(saved);
        }
    }
}
```

- [ ] **Step 2: Тест падает**

Run: `./gradlew test --tests '*EntryPersistenceTest'`
Expected: FAIL — compilation error.

- [ ] **Step 3: Перечисления**

```java
package com.company.diary.entity;

import io.jmix.core.metamodel.datatype.EnumClass;
import org.springframework.lang.Nullable;

public enum BlockType implements EnumClass<String> {

    PARAGRAPH("PARAGRAPH"),
    LIST_ITEM("LIST_ITEM"),
    CELL("CELL");

    private final String id;

    BlockType(final String id) {
        this.id = id;
    }

    @Override
    public String getId() {
        return id;
    }

    @Nullable
    public static BlockType fromId(final String id) {
        for (BlockType at : BlockType.values()) {
            if (at.getId().equals(id)) {
                return at;
            }
        }
        return null;
    }
}
```

`EntryKind` — то же самое со значениями `FREE("FREE")`, `PRACTICE("PRACTICE")`.

- [ ] **Step 4: `SecretText`**

```java
package com.company.diary.entity;

import io.jmix.core.metamodel.annotation.JmixEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Lob;

@JmixEntity(name = "diary_SecretText")
@Embeddable
public class SecretText {

    @Column(name = "LOCKED", nullable = false)
    private Boolean locked = false;

    @Lob
    @Column(name = "PLAIN")
    private String plain;

    @Column(name = "CIPHER")
    private byte[] cipher;

    @Column(name = "NONCE")
    private byte[] nonce;

    @Column(name = "LOST", nullable = false)
    private Boolean lost = false;

    // getters and setters for all five fields, setters with `final` parameters

    @Override
    public String toString() {
        return "SecretText[locked=" + locked + ", lost=" + lost + "]";
    }
}
```

(Геттеры/сеттеры пишутся полностью, по образцу `User`.)

- [ ] **Step 5: `Entry`**

```java
package com.company.diary.entity;

import io.jmix.core.DeletePolicy;
import io.jmix.core.annotation.DeletedBy;
import io.jmix.core.annotation.DeletedDate;
import io.jmix.core.entity.annotation.JmixGeneratedValue;
import io.jmix.core.entity.annotation.OnDelete;
import io.jmix.core.metamodel.annotation.Composition;
import io.jmix.core.metamodel.annotation.InstanceName;
import io.jmix.core.metamodel.annotation.JmixEntity;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@JmixEntity
@Table(name = "ENTRY", indexes = {
        @Index(name = "IDX_ENTRY_OWNER_DATE", columnList = "OWNER_ID, ENTRY_DATE")
})
@Entity
public class Entry {

    @JmixGeneratedValue
    @Id
    @Column(name = "ID", nullable = false)
    private UUID id;

    @Version
    @Column(name = "VERSION", nullable = false)
    private Integer version;

    @NotNull
    @JoinColumn(name = "OWNER_ID", nullable = false)
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private User owner;

    @NotNull
    @Column(name = "ENTRY_DATE", nullable = false)
    private LocalDate entryDate;

    @InstanceName
    @Column(name = "TITLE")
    private String title;

    @NotNull
    @Column(name = "KIND", nullable = false)
    private String kind = EntryKind.FREE.getId();

    @OnDelete(DeletePolicy.CASCADE)
    @Composition
    @OrderBy("position")
    @OneToMany(mappedBy = "entry")
    private List<Block> blocks;

    @CreatedDate
    @Column(name = "CREATED_DATE")
    private OffsetDateTime createdDate;

    @LastModifiedDate
    @Column(name = "LAST_MODIFIED_DATE")
    private OffsetDateTime lastModifiedDate;

    @DeletedDate
    @Column(name = "DELETED_DATE")
    private OffsetDateTime deletedDate;

    @DeletedBy
    @Column(name = "DELETED_BY")
    private String deletedBy;

    public EntryKind getKind() {
        return kind == null ? null : EntryKind.fromId(kind);
    }

    public void setKind(final EntryKind kind) {
        this.kind = kind == null ? null : kind.getId();
    }

    // остальные геттеры и сеттеры полностью
}
```

- [ ] **Step 6: `Block`**

```java
package com.company.diary.entity;

import io.jmix.core.entity.annotation.EmbeddedParameters;
import io.jmix.core.entity.annotation.JmixGeneratedValue;
import io.jmix.core.metamodel.annotation.JmixEntity;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

@JmixEntity
@Table(name = "BLOCK", indexes = {
        @Index(name = "IDX_BLOCK_ENTRY", columnList = "ENTRY_ID")
})
@Entity
public class Block {

    @JmixGeneratedValue
    @Id
    @Column(name = "ID", nullable = false)
    private UUID id;

    @Version
    @Column(name = "VERSION", nullable = false)
    private Integer version;

    @NotNull
    @JoinColumn(name = "ENTRY_ID", nullable = false)
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Entry entry;

    @NotNull
    @Column(name = "POSITION_", nullable = false)
    private Integer position;

    @NotNull
    @Column(name = "TYPE_", nullable = false)
    private String type = BlockType.PARAGRAPH.getId();

    @EmbeddedParameters(nullAllowed = false)
    @Embedded
    @AttributeOverrides({
            @AttributeOverride(name = "locked", column = @Column(name = "CONTENT_LOCKED")),
            @AttributeOverride(name = "plain", column = @Column(name = "CONTENT_PLAIN")),
            @AttributeOverride(name = "cipher", column = @Column(name = "CONTENT_CIPHER")),
            @AttributeOverride(name = "nonce", column = @Column(name = "CONTENT_NONCE")),
            @AttributeOverride(name = "lost", column = @Column(name = "CONTENT_LOST"))
    })
    private SecretText content;

    public BlockType getType() {
        return type == null ? null : BlockType.fromId(type);
    }

    public void setType(final BlockType type) {
        this.type = type == null ? null : type.getId();
    }

    // остальные геттеры и сеттеры полностью
}
```

Если `dataManager.create(Block.class)` не создаёт `content` сам (проверить в тесте), добавить в `Block` метод `@PostConstruct void initContent(Metadata metadata) { content = metadata.create(SecretText.class); }`.

- [ ] **Step 7: `UserVault`**

```java
package com.company.diary.entity;

import io.jmix.core.entity.annotation.JmixGeneratedValue;
import io.jmix.core.entity.annotation.SystemLevel;
import io.jmix.core.metamodel.annotation.JmixEntity;
import jakarta.persistence.*;

import java.util.UUID;

@JmixEntity
@SystemLevel
@Table(name = "USER_VAULT", uniqueConstraints = {
        @UniqueConstraint(name = "IDX_USER_VAULT_USER", columnNames = "USER_ID")
})
@Entity
public class UserVault {

    @JmixGeneratedValue
    @Id
    @Column(name = "ID", nullable = false)
    private UUID id;

    @Version
    @Column(name = "VERSION", nullable = false)
    private Integer version;

    @JoinColumn(name = "USER_ID", nullable = false)
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    private User user;

    @Column(name = "WRAPPED_KEY", nullable = false)
    private byte[] wrappedKey;

    @Column(name = "WRAP_NONCE", nullable = false)
    private byte[] wrapNonce;

    @Column(name = "SALT", nullable = false)
    private byte[] salt;

    @Column(name = "ARGON_MEMORY_KIB", nullable = false)
    private Integer argonMemoryKib;

    @Column(name = "ARGON_ITERATIONS", nullable = false)
    private Integer argonIterations;

    @Column(name = "ARGON_PARALLELISM", nullable = false)
    private Integer argonParallelism;

    @Column(name = "KEY_VERSION", nullable = false)
    private Integer keyVersion = 1;

    // геттеры и сеттеры полностью
}
```

- [ ] **Step 8: Liquibase `020-diary-entries.xml`**

```xml
<?xml version="1.0" encoding="UTF-8"?>
<databaseChangeLog
        xmlns="http://www.liquibase.org/xml/ns/dbchangelog"
        xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
        xsi:schemaLocation="http://www.liquibase.org/xml/ns/dbchangelog
                      http://www.liquibase.org/xml/ns/dbchangelog/dbchangelog-latest.xsd"
        logicalFilePath="com/company/diary/liquibase/changelog/020-diary-entries.xml">

    <changeSet id="1" author="diary">
        <createTable tableName="ENTRY">
            <column name="ID" type="UUID"><constraints primaryKey="true" nullable="false"/></column>
            <column name="VERSION" type="INT"><constraints nullable="false"/></column>
            <column name="OWNER_ID" type="UUID"><constraints nullable="false"/></column>
            <column name="ENTRY_DATE" type="DATE"><constraints nullable="false"/></column>
            <column name="TITLE" type="VARCHAR(255)"/>
            <column name="KIND" type="VARCHAR(32)"><constraints nullable="false"/></column>
            <column name="CREATED_DATE" type="TIMESTAMP WITH TIME ZONE"/>
            <column name="LAST_MODIFIED_DATE" type="TIMESTAMP WITH TIME ZONE"/>
            <column name="DELETED_DATE" type="TIMESTAMP WITH TIME ZONE"/>
            <column name="DELETED_BY" type="VARCHAR(255)"/>
        </createTable>
        <addForeignKeyConstraint baseTableName="ENTRY" baseColumnNames="OWNER_ID"
                                 constraintName="FK_ENTRY_ON_OWNER" referencedTableName="USER_"
                                 referencedColumnNames="ID"/>
        <createIndex tableName="ENTRY" indexName="IDX_ENTRY_OWNER_DATE">
            <column name="OWNER_ID"/>
            <column name="ENTRY_DATE"/>
        </createIndex>
    </changeSet>

    <changeSet id="2" author="diary">
        <createTable tableName="BLOCK">
            <column name="ID" type="UUID"><constraints primaryKey="true" nullable="false"/></column>
            <column name="VERSION" type="INT"><constraints nullable="false"/></column>
            <column name="ENTRY_ID" type="UUID"><constraints nullable="false"/></column>
            <column name="POSITION_" type="INT"><constraints nullable="false"/></column>
            <column name="TYPE_" type="VARCHAR(32)"><constraints nullable="false"/></column>
            <column name="CONTENT_LOCKED" type="BOOLEAN" defaultValueBoolean="false"><constraints nullable="false"/></column>
            <column name="CONTENT_PLAIN" type="TEXT"/>
            <column name="CONTENT_CIPHER" type="BYTEA"/>
            <column name="CONTENT_NONCE" type="BYTEA"/>
            <column name="CONTENT_LOST" type="BOOLEAN" defaultValueBoolean="false"><constraints nullable="false"/></column>
        </createTable>
        <addForeignKeyConstraint baseTableName="BLOCK" baseColumnNames="ENTRY_ID"
                                 constraintName="FK_BLOCK_ON_ENTRY" referencedTableName="ENTRY"
                                 referencedColumnNames="ID" onDelete="CASCADE"/>
        <createIndex tableName="BLOCK" indexName="IDX_BLOCK_ENTRY">
            <column name="ENTRY_ID"/>
        </createIndex>
        <sql>
            ALTER TABLE BLOCK ADD CONSTRAINT CK_BLOCK_SECRET CHECK (
                CONTENT_LOST
                OR (CONTENT_LOCKED AND CONTENT_PLAIN IS NULL AND CONTENT_CIPHER IS NOT NULL AND CONTENT_NONCE IS NOT NULL)
                OR (NOT CONTENT_LOCKED AND CONTENT_CIPHER IS NULL AND CONTENT_NONCE IS NULL)
            )
        </sql>
    </changeSet>

    <changeSet id="3" author="diary">
        <createTable tableName="USER_VAULT">
            <column name="ID" type="UUID"><constraints primaryKey="true" nullable="false"/></column>
            <column name="VERSION" type="INT"><constraints nullable="false"/></column>
            <column name="USER_ID" type="UUID"><constraints nullable="false" unique="true" uniqueConstraintName="IDX_USER_VAULT_USER"/></column>
            <column name="WRAPPED_KEY" type="BYTEA"><constraints nullable="false"/></column>
            <column name="WRAP_NONCE" type="BYTEA"><constraints nullable="false"/></column>
            <column name="SALT" type="BYTEA"><constraints nullable="false"/></column>
            <column name="ARGON_MEMORY_KIB" type="INT"><constraints nullable="false"/></column>
            <column name="ARGON_ITERATIONS" type="INT"><constraints nullable="false"/></column>
            <column name="ARGON_PARALLELISM" type="INT"><constraints nullable="false"/></column>
            <column name="KEY_VERSION" type="INT"><constraints nullable="false"/></column>
        </createTable>
        <addForeignKeyConstraint baseTableName="USER_VAULT" baseColumnNames="USER_ID"
                                 constraintName="FK_USER_VAULT_ON_USER" referencedTableName="USER_"
                                 referencedColumnNames="ID" onDelete="CASCADE"/>
    </changeSet>

</databaseChangeLog>
```

Ограничение `CK_BLOCK_SECRET` — вторая линия защиты в самой базе: строка «закрыт, но с открытым текстом» не вставится даже в обход приложения.

- [ ] **Step 9: Сообщения** — в оба файла сообщений ключи сущностей, например:

```properties
com.company.diary.entity/Entry=Entry
com.company.diary.entity/Entry.entryDate=Date
com.company.diary.entity/Entry.title=Title
com.company.diary.entity/Block=Block
com.company.diary.entity/EntryKind.FREE=Entry
com.company.diary.entity/EntryKind.PRACTICE=Practice
com.company.diary.entity/BlockType.PARAGRAPH=Paragraph
com.company.diary.entity/BlockType.LIST_ITEM=List item
com.company.diary.entity/BlockType.CELL=Cell
```

и русские значения в `messages_ru.properties` («Запись», «Дата», «Заголовок», «Блок», «Практика», «Абзац», «Пункт», «Ячейка»). Ключи для всех атрибутов `Entry`, `Block`, `SecretText`, `UserVault`.

- [ ] **Step 10: Тест проходит**

Run: `./gradlew test --tests '*EntryPersistenceTest'`
Expected: PASS.

- [ ] **Step 11: Commit**

```bash
git add -A && git commit -m "Add Entry, Block, SecretText, UserVault entities and schema"
```

---

### Task 4: VaultKeyStore и VaultService

**Files:**
- Create: `vault/VaultKeyStore.java`, `vault/VaultService.java`, `vault/VaultProperties.java`, `vault/VaultLockedException.java`, `vault/WrongVaultPasswordException.java`, `vault/VaultThrottledException.java`, `DiaryConfiguration.java`
- Test: `src/test/java/com/company/diary/vault/VaultKeyStoreTest.java`, `src/test/java/com/company/diary/vault/VaultServiceTest.java`, `src/test/java/com/company/diary/test_support/DiaryTestUsers.java`, `src/test/java/com/company/diary/test_support/MutableClock.java`

**Interfaces:**
- Consumes: `CryptoService`, `ArgonParams`, `Sealed` (задача 2); `UserVault`, `SecretText`, `Block` (задача 3).
- Produces:
  - `VaultKeyStore(Clock)`: `void put(UUID userId, byte[] key)`, `Optional<byte[]> get(UUID userId)` (продлевает активность, возвращает копию), `void touch(UUID userId)`, `void remove(UUID userId)` (затирает), `boolean contains(UUID userId)`, `void lockIdle(Duration timeout)`.
  - `VaultService`: `boolean hasVault()`, `void setup(char[] password)`, `void unlock(char[] password)` (бросает `WrongVaultPasswordException`, `VaultThrottledException`), `void lock()`, `boolean isUnlocked()`, `void touch()`, `void changePassword(char[] oldPassword, char[] newPassword)`, `void reset()`, `void seal(SecretText text, String plain, String aad)`, `String reveal(SecretText text, String aad)` (бросает `VaultLockedException`), `void unlockBlockText(SecretText text, String aad)` (снять замок: расшифровать в `plain`), `String blockAad(Block block)`.
  - `VaultThrottledException.getRetryAfter(): Duration`.
  - `DiaryTestUsers.create(String username, String... roleCodes): User`, `DiaryTestUsers.removeAll(String usernamePrefix)`.
  - `MutableClock`: `Clock` с методом `advance(Duration)`.

- [ ] **Step 1: Вспомогательные классы для тестов**

`MutableClock.java`:

```java
package com.company.diary.test_support;

import java.time.*;

public class MutableClock extends Clock {

    private Instant now;

    public MutableClock(final Instant start) {
        this.now = start;
    }

    public void advance(final Duration duration) {
        now = now.plus(duration);
    }

    @Override
    public ZoneId getZone() {
        return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(final ZoneId zone) {
        return this;
    }

    @Override
    public Instant instant() {
        return now;
    }
}
```

`DiaryTestUsers.java`:

```java
package com.company.diary.test_support;

import com.company.diary.entity.User;
import com.company.diary.security.UiMinimalRole;
import io.jmix.core.UnconstrainedDataManager;
import io.jmix.securitydata.entity.RoleAssignmentEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
public class DiaryTestUsers {

    private final UnconstrainedDataManager dataManager;
    private final PasswordEncoder passwordEncoder;

    public DiaryTestUsers(final UnconstrainedDataManager dataManager, final PasswordEncoder passwordEncoder) {
        this.dataManager = dataManager;
        this.passwordEncoder = passwordEncoder;
    }

    /** Creates a user with the given resource and row-level role codes (row-level codes end with "-rows"). */
    public User create(final String username, final String... roleCodes) {
        User user = dataManager.create(User.class);
        user.setUsername(username);
        user.setPassword(passwordEncoder.encode("pass"));
        dataManager.save(user);
        assign(username, UiMinimalRole.CODE);
        for (String code : roleCodes) {
            assign(username, code);
        }
        return user;
    }

    private void assign(final String username, final String code) {
        RoleAssignmentEntity ra = dataManager.create(RoleAssignmentEntity.class);
        ra.setUsername(username);
        ra.setRoleCode(code);
        ra.setRoleType(code.endsWith("-rows") ? "row_level" : "resource");
        dataManager.save(ra);
    }

    public void removeAll(final String usernamePrefix) {
        dataManager.load(RoleAssignmentEntity.class)
                .query("e.username like ?1", usernamePrefix + "%").list()
                .forEach(dataManager::remove);
        dataManager.load(User.class)
                .query("e.username like ?1", usernamePrefix + "%").list()
                .forEach(dataManager::remove);
    }
}
```

(Класс в `src/test/java`, поэтому как Spring-бин он виден только тестам: проверить, что `@SpringBootTest` его подхватывает сканированием пакета `com.company.diary`; если нет — `@Import(DiaryTestUsers.class)` в тестах.)

- [ ] **Step 2: Тест `VaultKeyStoreTest` (без Spring)**

```java
package com.company.diary.vault;

import com.company.diary.test_support.MutableClock;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class VaultKeyStoreTest {

    private final MutableClock clock = new MutableClock(Instant.parse("2026-10-12T10:00:00Z"));
    private final VaultKeyStore store = new VaultKeyStore(clock);
    private final UUID user = UUID.randomUUID();

    @Test
    void locksAfterIdleTimeout() {
        store.put(user, new byte[]{1, 2, 3});
        clock.advance(Duration.ofMinutes(14));
        store.lockIdle(Duration.ofMinutes(15));
        assertThat(store.contains(user)).isTrue();

        clock.advance(Duration.ofMinutes(2));
        store.lockIdle(Duration.ofMinutes(15));
        assertThat(store.contains(user)).isFalse();
    }

    @Test
    void useExtendsActivity() {
        store.put(user, new byte[]{1});
        clock.advance(Duration.ofMinutes(10));
        store.get(user);
        clock.advance(Duration.ofMinutes(10));
        store.lockIdle(Duration.ofMinutes(15));
        assertThat(store.contains(user)).isTrue();
    }

    @Test
    void removeWipesStoredKey() {
        byte[] key = {9, 9, 9};
        store.put(user, key);
        byte[] copy = store.get(user).orElseThrow();
        store.remove(user);
        assertThat(store.get(user)).isEmpty();
        assertThat(copy).containsExactly(9, 9, 9); // callers own their copies
    }
}
```

- [ ] **Step 3: Тест `VaultServiceTest`**

```java
package com.company.diary.vault;

import com.company.diary.entity.UserVault;
import com.company.diary.test_support.DiaryTestUsers;
import io.jmix.core.UnconstrainedDataManager;
import io.jmix.core.security.SystemAuthenticator;
import com.company.diary.entity.SecretText;
import io.jmix.core.Metadata;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
class VaultServiceTest {

    static final String PREFIX = "vault-test-";

    @Autowired
    VaultService vaultService;
    @Autowired
    SystemAuthenticator authenticator;
    @Autowired
    DiaryTestUsers users;
    @Autowired
    Metadata metadata;
    @Autowired
    UnconstrainedDataManager dataManager;

    String username;

    @BeforeEach
    void setUp() {
        username = PREFIX + System.nanoTime();
        users.create(username, "diary-user", "diary-own-rows");
    }

    @AfterEach
    void tearDown() {
        authenticator.withUser(username, () -> { vaultService.lock(); return null; });
        dataManager.load(UserVault.class).query("e.user.username like ?1", PREFIX + "%").list()
                .forEach(dataManager::remove);
        users.removeAll(PREFIX);
    }

    private <T> T as(SystemAuthenticator.AuthenticatedOperation<T> op) {
        return authenticator.withUser(username, op);
    }

    @Test
    void setupThenUnlockWithSamePassword() {
        as(() -> {
            assertThat(vaultService.hasVault()).isFalse();
            vaultService.setup("пароль".toCharArray());
            assertThat(vaultService.isUnlocked()).isTrue();

            SecretText text = metadata.create(SecretText.class);
            vaultService.seal(text, "тайна", "Block:x:1");
            vaultService.lock();
            assertThat(vaultService.isUnlocked()).isFalse();

            vaultService.unlock("пароль".toCharArray());
            assertThat(vaultService.reveal(text, "Block:x:1")).isEqualTo("тайна");
            return null;
        });
    }

    @Test
    void cyrillicPasswordRoundTrip() {
        as(() -> {
            vaultService.setup("Ёлка-ёжик №1".toCharArray());
            vaultService.lock();
            vaultService.unlock("Ёлка-ёжик №1".toCharArray());
            assertThat(vaultService.isUnlocked()).isTrue();
            return null;
        });
    }

    @Test
    void wrongPasswordRejected() {
        as(() -> {
            vaultService.setup("right".toCharArray());
            vaultService.lock();
            assertThatThrownBy(() -> vaultService.unlock("wrong".toCharArray()))
                    .isInstanceOf(WrongVaultPasswordException.class);
            assertThat(vaultService.isUnlocked()).isFalse();
            return null;
        });
    }

    @Test
    void throttlesAfterFiveFailures() {
        as(() -> {
            vaultService.setup("right".toCharArray());
            vaultService.lock();
            for (int i = 0; i < 5; i++) {
                assertThatThrownBy(() -> vaultService.unlock("wrong".toCharArray()))
                        .isInstanceOf(WrongVaultPasswordException.class);
            }
            assertThatThrownBy(() -> vaultService.unlock("right".toCharArray()))
                    .isInstanceOf(VaultThrottledException.class);
            return null;
        });
    }

    @Test
    void revealWhenLockedThrows() {
        as(() -> {
            vaultService.setup("p".toCharArray());
            SecretText text = metadata.create(SecretText.class);
            vaultService.seal(text, "t", "Block:x:1");
            vaultService.lock();
            assertThatThrownBy(() -> vaultService.reveal(text, "Block:x:1"))
                    .isInstanceOf(VaultLockedException.class);
            return null;
        });
    }

    @Test
    void changePasswordKeepsOldCiphertextReadable() {
        as(() -> {
            vaultService.setup("old".toCharArray());
            SecretText text = metadata.create(SecretText.class);
            vaultService.seal(text, "до смены", "Block:x:1");
            vaultService.changePassword("old".toCharArray(), "new".toCharArray());
            vaultService.lock();

            assertThatThrownBy(() -> vaultService.unlock("old".toCharArray()))
                    .isInstanceOf(WrongVaultPasswordException.class);
            vaultService.unlock("new".toCharArray());
            assertThat(vaultService.reveal(text, "Block:x:1")).isEqualTo("до смены");
            return null;
        });
    }

    @Test
    void changePasswordWithWrongOldPasswordKeepsVault() {
        as(() -> {
            vaultService.setup("old".toCharArray());
            assertThatThrownBy(() -> vaultService.changePassword("bad".toCharArray(), "new".toCharArray()))
                    .isInstanceOf(WrongVaultPasswordException.class);
            vaultService.lock();
            vaultService.unlock("old".toCharArray());
            assertThat(vaultService.isUnlocked()).isTrue();
            return null;
        });
    }

    @Test
    void setupTwiceRejected() {
        as(() -> {
            vaultService.setup("p".toCharArray());
            assertThatThrownBy(() -> vaultService.setup("q".toCharArray()))
                    .isInstanceOf(IllegalStateException.class);
            return null;
        });
    }
}
```

Тест `reset()` — в задаче 5 (нужны сохранённые блоки).

- [ ] **Step 4: Тесты падают**

Run: `./gradlew test --tests '*VaultKeyStoreTest' --tests '*VaultServiceTest'`
Expected: FAIL — compilation error.

- [ ] **Step 5: Исключения и свойства**

```java
package com.company.diary.vault;

public class VaultLockedException extends RuntimeException {
    public VaultLockedException() {
        super("Diary vault is locked");
    }
}
```

```java
package com.company.diary.vault;

public class WrongVaultPasswordException extends RuntimeException {
    public WrongVaultPasswordException() {
        super("Wrong secret password");
    }
}
```

```java
package com.company.diary.vault;

import java.time.Duration;

public class VaultThrottledException extends RuntimeException {

    private final Duration retryAfter;

    public VaultThrottledException(final Duration retryAfter) {
        super("Too many attempts, retry after " + retryAfter);
        this.retryAfter = retryAfter;
    }

    public Duration getRetryAfter() {
        return retryAfter;
    }
}
```

```java
package com.company.diary.vault;

import com.company.diary.crypto.ArgonParams;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "diary.vault")
public record VaultProperties(Duration idleTimeout, int argonMemoryKib, int argonIterations, int argonParallelism) {

    public VaultProperties {
        if (idleTimeout == null) idleTimeout = Duration.ofMinutes(15);
        if (argonMemoryKib == 0) argonMemoryKib = 65536;
        if (argonIterations == 0) argonIterations = 3;
        if (argonParallelism == 0) argonParallelism = 1;
    }

    public ArgonParams argonParams() {
        return new ArgonParams(argonMemoryKib, argonIterations, argonParallelism);
    }
}
```

`DiaryConfiguration.java`:

```java
package com.company.diary;

import com.company.diary.vault.VaultProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.security.web.session.HttpSessionEventPublisher;

import java.time.Clock;

@Configuration
@EnableScheduling
@EnableConfigurationProperties(VaultProperties.class)
public class DiaryConfiguration {

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    HttpSessionEventPublisher httpSessionEventPublisher() {
        return new HttpSessionEventPublisher();
    }
}
```

- [ ] **Step 6: `VaultKeyStore`**

```java
package com.company.diary.vault;

import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Unlocked data keys, per user, in memory only. Keys are wiped on removal;
 * the JVM may still hold copies elsewhere, see README.
 */
@Component
public class VaultKeyStore {

    private record Slot(byte[] key, Instant lastUsed) {
    }

    private final Map<UUID, Slot> slots = new ConcurrentHashMap<>();
    private final Clock clock;

    public VaultKeyStore(final Clock clock) {
        this.clock = clock;
    }

    public void put(final UUID userId, final byte[] key) {
        Slot old = slots.put(userId, new Slot(key.clone(), clock.instant()));
        if (old != null) {
            Arrays.fill(old.key(), (byte) 0);
        }
    }

    public Optional<byte[]> get(final UUID userId) {
        Slot slot = slots.computeIfPresent(userId, (id, s) -> new Slot(s.key(), clock.instant()));
        return slot == null ? Optional.empty() : Optional.of(slot.key().clone());
    }

    public void touch(final UUID userId) {
        slots.computeIfPresent(userId, (id, s) -> new Slot(s.key(), clock.instant()));
    }

    public boolean contains(final UUID userId) {
        return slots.containsKey(userId);
    }

    public void remove(final UUID userId) {
        Slot slot = slots.remove(userId);
        if (slot != null) {
            Arrays.fill(slot.key(), (byte) 0);
        }
    }

    public void lockIdle(final Duration timeout) {
        Instant threshold = clock.instant().minus(timeout);
        slots.forEach((userId, slot) -> {
            if (slot.lastUsed().isBefore(threshold)) {
                remove(userId);
            }
        });
    }
}
```

- [ ] **Step 7: `VaultService`**

```java
package com.company.diary.vault;

import com.company.diary.crypto.ArgonParams;
import com.company.diary.crypto.CryptoException;
import com.company.diary.crypto.CryptoService;
import com.company.diary.crypto.Sealed;
import com.company.diary.entity.Block;
import com.company.diary.entity.SecretText;
import com.company.diary.entity.User;
import com.company.diary.entity.UserVault;
import io.jmix.core.UnconstrainedDataManager;
import io.jmix.core.security.CurrentAuthentication;
import org.springframework.stereotype.Service;

import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class VaultService {

    private static final int FREE_ATTEMPTS = 5;
    private static final Duration FIRST_PAUSE = Duration.ofSeconds(30);
    private static final Duration MAX_PAUSE = Duration.ofMinutes(15);

    private record Failures(int count, Instant blockedUntil) {
    }

    private final CryptoService crypto;
    private final VaultKeyStore keyStore;
    private final UnconstrainedDataManager dataManager;
    private final CurrentAuthentication currentAuthentication;
    private final VaultProperties properties;
    private final Clock clock;
    private final Map<UUID, Failures> failures = new ConcurrentHashMap<>();

    public VaultService(final CryptoService crypto, final VaultKeyStore keyStore,
                        final UnconstrainedDataManager dataManager,
                        final CurrentAuthentication currentAuthentication,
                        final VaultProperties properties, final Clock clock) {
        this.crypto = crypto;
        this.keyStore = keyStore;
        this.dataManager = dataManager;
        this.currentAuthentication = currentAuthentication;
        this.properties = properties;
        this.clock = clock;
    }

    public boolean hasVault() {
        return loadVault().isPresent();
    }

    public void setup(final char[] password) {
        if (hasVault()) {
            throw new IllegalStateException("Vault already exists");
        }
        User user = currentUser();
        byte[] dataKey = crypto.randomBytes(32);
        try {
            UserVault vault = dataManager.create(UserVault.class);
            vault.setUser(user);
            wrap(vault, dataKey, password, properties.argonParams());
            dataManager.save(vault);
            keyStore.put(user.getId(), dataKey);
        } finally {
            Arrays.fill(dataKey, (byte) 0);
            Arrays.fill(password, '\0');
        }
    }

    public void unlock(final char[] password) {
        UUID userId = currentUser().getId();
        checkThrottle(userId);
        UserVault vault = loadVault().orElseThrow(() -> new IllegalStateException("No vault"));
        try {
            byte[] dataKey = unwrap(vault, password);
            keyStore.put(userId, dataKey);
            Arrays.fill(dataKey, (byte) 0);
            failures.remove(userId);
        } catch (WrongVaultPasswordException e) {
            registerFailure(userId);
            throw e;
        } finally {
            Arrays.fill(password, '\0');
        }
    }

    public void lock() {
        keyStore.remove(currentUser().getId());
    }

    public boolean isUnlocked() {
        return keyStore.contains(currentUser().getId());
    }

    public void touch() {
        keyStore.touch(currentUser().getId());
    }

    public void changePassword(final char[] oldPassword, final char[] newPassword) {
        UserVault vault = loadVault().orElseThrow(() -> new IllegalStateException("No vault"));
        byte[] dataKey = unwrap(vault, oldPassword);
        try {
            wrap(vault, dataKey, newPassword, properties.argonParams());
            dataManager.save(vault);
        } finally {
            Arrays.fill(dataKey, (byte) 0);
            Arrays.fill(oldPassword, '\0');
            Arrays.fill(newPassword, '\0');
        }
    }

    /**
     * Forgets the secret password: every locked text of the current user becomes "lost".
     */
    public void reset() {
        User user = currentUser();
        dataManager.load(Block.class)
                .query("e.entry.owner.id = ?1 and e.content.locked = true", user.getId())
                .list()
                .forEach(block -> {
                    SecretText content = block.getContent();
                    content.setLost(true);
                    content.setCipher(null);
                    content.setNonce(null);
                    content.setPlain(null);
                    dataManager.save(block);
                });
        loadVault().ifPresent(dataManager::remove);
        keyStore.remove(user.getId());
        failures.remove(user.getId());
    }

    /**
     * Encrypts {@code plain} into {@code text}; the plaintext is never stored in the entity.
     */
    public void seal(final SecretText text, final String plain, final String aad) {
        byte[] key = requireKey();
        try {
            Sealed sealed = crypto.encrypt(key, plain.getBytes(StandardCharsets.UTF_8),
                    aad.getBytes(StandardCharsets.UTF_8));
            text.setLocked(true);
            text.setLost(false);
            text.setPlain(null);
            text.setCipher(sealed.cipher());
            text.setNonce(sealed.nonce());
        } finally {
            Arrays.fill(key, (byte) 0);
        }
    }

    public String reveal(final SecretText text, final String aad) {
        byte[] key = requireKey();
        try {
            byte[] plain = crypto.decrypt(key, new Sealed(text.getCipher(), text.getNonce()),
                    aad.getBytes(StandardCharsets.UTF_8));
            return new String(plain, StandardCharsets.UTF_8);
        } finally {
            Arrays.fill(key, (byte) 0);
        }
    }

    /**
     * Removes the lock from a text: decrypts it back into {@code plain}.
     */
    public void unlockBlockText(final SecretText text, final String aad) {
        String plain = reveal(text, aad);
        text.setLocked(false);
        text.setCipher(null);
        text.setNonce(null);
        text.setPlain(plain);
    }

    public String blockAad(final Block block) {
        int keyVersion = loadVault().map(UserVault::getKeyVersion).orElse(1);
        return "Block:" + block.getId() + ":" + keyVersion;
    }

    private byte[] requireKey() {
        return keyStore.get(currentUser().getId()).orElseThrow(VaultLockedException::new);
    }

    private void wrap(final UserVault vault, final byte[] dataKey, final char[] password, final ArgonParams params) {
        byte[] salt = crypto.randomBytes(16);
        byte[] kek = crypto.deriveKey(password, salt, params);
        try {
            Sealed sealed = crypto.encrypt(kek, dataKey, wrapAad(vault.getUser()));
            vault.setSalt(salt);
            vault.setWrappedKey(sealed.cipher());
            vault.setWrapNonce(sealed.nonce());
            vault.setArgonMemoryKib(params.memoryKib());
            vault.setArgonIterations(params.iterations());
            vault.setArgonParallelism(params.parallelism());
        } finally {
            Arrays.fill(kek, (byte) 0);
        }
    }

    private byte[] unwrap(final UserVault vault, final char[] password) {
        ArgonParams params = new ArgonParams(vault.getArgonMemoryKib(), vault.getArgonIterations(),
                vault.getArgonParallelism());
        byte[] kek = crypto.deriveKey(password, vault.getSalt(), params);
        try {
            return crypto.decrypt(kek, new Sealed(vault.getWrappedKey(), vault.getWrapNonce()),
                    wrapAad(vault.getUser()));
        } catch (CryptoException e) {
            throw new WrongVaultPasswordException();
        } finally {
            Arrays.fill(kek, (byte) 0);
        }
    }

    private byte[] wrapAad(final User user) {
        return ("vault:" + user.getId()).getBytes(StandardCharsets.UTF_8);
    }

    private void checkThrottle(final UUID userId) {
        Failures f = failures.get(userId);
        if (f != null && f.blockedUntil() != null && clock.instant().isBefore(f.blockedUntil())) {
            throw new VaultThrottledException(Duration.between(clock.instant(), f.blockedUntil()));
        }
    }

    private void registerFailure(final UUID userId) {
        failures.compute(userId, (id, f) -> {
            int count = f == null ? 1 : f.count() + 1;
            Instant until = null;
            if (count >= FREE_ATTEMPTS) {
                Duration pause = FIRST_PAUSE.multipliedBy(1L << Math.min(count - FREE_ATTEMPTS, 10));
                until = clock.instant().plus(pause.compareTo(MAX_PAUSE) > 0 ? MAX_PAUSE : pause);
            }
            return new Failures(count, until);
        });
    }

    private Optional<UserVault> loadVault() {
        return dataManager.load(UserVault.class)
                .query("e.user.id = ?1", currentUser().getId())
                .optional();
    }

    private User currentUser() {
        return (User) currentAuthentication.getUser();
    }
}
```

Неиспользуемые импорты (`ByteBuffer`, `CharBuffer`) удалить при реализации.

Примечание: `UserVault.user` в `loadVault()` загружается лениво; `wrapAad(vault.getUser())` использует только `id`, это работает без отдельного фетч-плана. Если EclipseLink не подтянет ссылку, загрузить с `.fetchPlan(fp -> fp.addFetchPlan(FetchPlan.BASE).add("user", FetchPlan.INSTANCE_NAME))`.

- [ ] **Step 8: Тесты проходят**

Run: `./gradlew test --tests '*VaultKeyStoreTest' --tests '*VaultServiceTest'`
Expected: PASS. Роли `diary-user`/`diary-own-rows` ещё не существуют — назначения ролей в тестах с несуществующими кодами Jmix игнорирует; если падает, временно назначать только `UiMinimalRole` до задачи 6.

- [ ] **Step 9: Commit**

```bash
git add -A && git commit -m "Add vault: key store, setup/unlock/lock, throttling, password change"
```

---

### Task 5: Слушатели — шифрование при сохранении и владелец

**Files:**
- Create: `listener/BlockSealingListener.java`, `listener/EntryOwnerListener.java`
- Test: `src/test/java/com/company/diary/listener/BlockSealingListenerTest.java`, `src/test/java/com/company/diary/listener/EntryOwnerListenerTest.java`

**Interfaces:**
- Consumes: `VaultService.seal/reveal/blockAad/reset/unlockBlockText` (задача 4).
- Produces: гарантия: сохранение `Block` с `content.locked = true` и `content.plain != null` шифрует `plain` (дневник открыт) или бросает `VaultLockedException` (закрыт). `Entry.owner` проставляется при создании; смена владельца → `IllegalStateException`.

- [ ] **Step 1: Тест `BlockSealingListenerTest`**

```java
package com.company.diary.listener;

import com.company.diary.entity.*;
import com.company.diary.test_support.DiaryTestUsers;
import com.company.diary.vault.VaultLockedException;
import com.company.diary.vault.VaultService;
import io.jmix.core.FetchPlan;
import io.jmix.core.UnconstrainedDataManager;
import io.jmix.core.security.SystemAuthenticator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Map;

import static org.assertj.core.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
class BlockSealingListenerTest {

    static final String PREFIX = "seal-test-";

    @Autowired
    UnconstrainedDataManager dataManager;
    @Autowired
    VaultService vaultService;
    @Autowired
    SystemAuthenticator authenticator;
    @Autowired
    DiaryTestUsers users;
    @Autowired
    JdbcTemplate jdbc;

    String username;

    @BeforeEach
    void setUp() {
        username = PREFIX + System.nanoTime();
        User user = users.create(username, "diary-user", "diary-own-rows");
        authenticator.withUser(username, () -> {
            vaultService.setup("pw".toCharArray());
            return null;
        });
    }

    @AfterEach
    void tearDown() {
        authenticator.withUser(username, () -> { vaultService.lock(); return null; });
        jdbc.update("delete from ENTRY where OWNER_ID in (select ID from USER_ where USERNAME like ?)", PREFIX + "%");
        jdbc.update("delete from USER_VAULT where USER_ID in (select ID from USER_ where USERNAME like ?)", PREFIX + "%");
        users.removeAll(PREFIX);
    }

    private <T> T as(SystemAuthenticator.AuthenticatedOperation<T> op) {
        return authenticator.withUser(username, op);
    }

    private Block newBlock(String text, boolean locked) {
        Entry entry = dataManager.create(Entry.class);
        entry.setEntryDate(LocalDate.now());
        Block block = dataManager.create(Block.class);
        block.setEntry(entry);
        block.setPosition(0);
        block.getContent().setPlain(text);
        block.getContent().setLocked(locked);
        dataManager.save(entry, block);
        return block;
    }

    private Map<String, Object> row(Block block) {
        return jdbc.queryForMap("select CONTENT_PLAIN, CONTENT_CIPHER from BLOCK where ID = ?", block.getId());
    }

    @Test
    void lockingOpenBlockStoresOnlyCipher() {
        as(() -> {
            Block block = newBlock("моя тайна", true);
            Map<String, Object> row = row(block);
            assertThat(row.get("CONTENT_PLAIN")).isNull();
            assertThat(new String((byte[]) row.get("CONTENT_CIPHER"), StandardCharsets.ISO_8859_1))
                    .doesNotContain("тайна");
            Block loaded = dataManager.load(Block.class).id(block.getId()).one();
            assertThat(vaultService.reveal(loaded.getContent(), vaultService.blockAad(loaded)))
                    .isEqualTo("моя тайна");
            return null;
        });
    }

    @Test
    void lockEmptyBlock() {
        as(() -> {
            Block block = newBlock("", true);
            Block loaded = dataManager.load(Block.class).id(block.getId()).one();
            assertThat(vaultService.reveal(loaded.getContent(), vaultService.blockAad(loaded))).isEmpty();
            return null;
        });
    }

    @Test
    void savingLockedPlainWithClosedVaultFails() {
        as(() -> {
            vaultService.lock();
            assertThatThrownBy(() -> newBlock("секрет", true)).isInstanceOf(VaultLockedException.class);
            assertThat(jdbc.queryForObject(
                    "select count(*) from BLOCK where CONTENT_PLAIN = 'секрет'", Integer.class)).isZero();
            return null;
        });
    }

    @Test
    void relockAfterUnlockStoresOnlyCipher() {
        as(() -> {
            Block block = newBlock("раз", true);
            Block loaded = dataManager.load(Block.class).id(block.getId()).one();
            vaultService.unlockBlockText(loaded.getContent(), vaultService.blockAad(loaded));
            loaded = dataManager.save(loaded);
            assertThat(row(loaded).get("CONTENT_PLAIN")).isEqualTo("раз");

            loaded.getContent().setLocked(true);
            loaded = dataManager.save(loaded);
            assertThat(row(loaded).get("CONTENT_PLAIN")).isNull();
            assertThat(row(loaded).get("CONTENT_CIPHER")).isNotNull();
            return null;
        });
    }

    @Test
    void cipherMovedToAnotherBlockDoesNotDecrypt() {
        as(() -> {
            Block a = newBlock("A", true);
            Block b = newBlock("B", true);
            jdbc.update("update BLOCK set CONTENT_CIPHER = (select CONTENT_CIPHER from BLOCK where ID = ?), "
                    + "CONTENT_NONCE = (select CONTENT_NONCE from BLOCK where ID = ?) where ID = ?",
                    a.getId(), a.getId(), b.getId());
            Block loadedB = dataManager.load(Block.class).id(b.getId()).one();
            assertThatThrownBy(() -> vaultService.reveal(loadedB.getContent(), vaultService.blockAad(loadedB)))
                    .isInstanceOf(com.company.diary.crypto.CryptoException.class);
            return null;
        });
    }

    @Test
    void resetMarksLockedTextsLost() {
        as(() -> {
            Block locked = newBlock("x", true);
            Block open = newBlock("y", false);
            vaultService.reset();
            assertThat(vaultService.hasVault()).isFalse();
            Block l = dataManager.load(Block.class).id(locked.getId()).one();
            Block o = dataManager.load(Block.class).id(open.getId()).one();
            assertThat(l.getContent().getLost()).isTrue();
            assertThat(l.getContent().getCipher()).isNull();
            assertThat(o.getContent().getPlain()).isEqualTo("y");
            return null;
        });
    }
}
```

- [ ] **Step 2: Тест `EntryOwnerListenerTest`**

```java
package com.company.diary.listener;

import com.company.diary.entity.Entry;
import com.company.diary.entity.User;
import com.company.diary.test_support.DiaryTestUsers;
import io.jmix.core.UnconstrainedDataManager;
import io.jmix.core.security.SystemAuthenticator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
class EntryOwnerListenerTest {

    static final String PREFIX = "owner-test-";

    @Autowired
    UnconstrainedDataManager dataManager;
    @Autowired
    SystemAuthenticator authenticator;
    @Autowired
    DiaryTestUsers users;
    @Autowired
    JdbcTemplate jdbc;

    @AfterEach
    void tearDown() {
        jdbc.update("delete from ENTRY where OWNER_ID in (select ID from USER_ where USERNAME like ?)", PREFIX + "%");
        users.removeAll(PREFIX);
    }

    @Test
    void ownerSetOnCreateAndCannotChange() {
        User alice = users.create(PREFIX + "alice");
        User bob = users.create(PREFIX + "bob");
        Entry saved = authenticator.withUser(alice.getUsername(), () -> {
            Entry e = dataManager.create(Entry.class);
            e.setEntryDate(LocalDate.now());
            return dataManager.save(e);
        });
        assertThat(saved.getOwner().getId()).isEqualTo(alice.getId());

        saved.setOwner(bob);
        assertThatThrownBy(() -> authenticator.withUser(alice.getUsername(), () -> dataManager.save(saved)))
                .hasRootCauseInstanceOf(IllegalStateException.class);
    }
}
```

- [ ] **Step 3: Тесты падают**

Run: `./gradlew test --tests '*BlockSealingListenerTest' --tests '*EntryOwnerListenerTest'`
Expected: FAIL — плейн-текст пишется в базу (нарушение `CK_BLOCK_SECRET`) / владелец не проставлен.

- [ ] **Step 4: `BlockSealingListener`**

```java
package com.company.diary.listener;

import com.company.diary.entity.Block;
import com.company.diary.entity.SecretText;
import com.company.diary.vault.VaultService;
import io.jmix.core.event.EntitySavingEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Safety net: a locked block never reaches the database as plaintext.
 */
@Component
public class BlockSealingListener {

    private final VaultService vaultService;

    public BlockSealingListener(final VaultService vaultService) {
        this.vaultService = vaultService;
    }

    @EventListener
    public void onBlockSaving(final EntitySavingEvent<Block> event) {
        Block block = event.getEntity();
        SecretText content = block.getContent();
        if (Boolean.TRUE.equals(content.getLost())) {
            return;
        }
        if (Boolean.TRUE.equals(content.getLocked())) {
            if (content.getPlain() != null) {
                vaultService.seal(content, content.getPlain(), vaultService.blockAad(block));
            }
            if (content.getCipher() == null) {
                throw new IllegalStateException("Locked block without ciphertext: " + block.getId());
            }
        } else {
            content.setCipher(null);
            content.setNonce(null);
        }
    }
}
```

- [ ] **Step 5: `EntryOwnerListener`**

```java
package com.company.diary.listener;

import com.company.diary.entity.Entry;
import com.company.diary.entity.User;
import io.jmix.core.event.EntityChangedEvent;
import io.jmix.core.event.EntitySavingEvent;
import io.jmix.core.security.CurrentAuthentication;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
public class EntryOwnerListener {

    private final CurrentAuthentication currentAuthentication;

    public EntryOwnerListener(final CurrentAuthentication currentAuthentication) {
        this.currentAuthentication = currentAuthentication;
    }

    @EventListener
    public void onEntrySaving(final EntitySavingEvent<Entry> event) {
        if (event.isNewEntity() && event.getEntity().getOwner() == null) {
            event.getEntity().setOwner((User) currentAuthentication.getUser());
        }
    }

    @EventListener
    public void onEntryChanged(final EntityChangedEvent<Entry> event) {
        if (event.getType() == EntityChangedEvent.Type.UPDATED && event.getChanges().isChanged("owner")) {
            throw new IllegalStateException("Entry owner cannot be changed");
        }
    }
}
```

- [ ] **Step 6: Тесты проходят**

Run: `./gradlew test --tests '*BlockSealingListenerTest' --tests '*EntryOwnerListenerTest'`
Expected: PASS. Если `EntitySavingEvent` для `Block` срабатывает до генерации `id` у нового блока — нет: `id` проставляется в `dataManager.create`. Если `newBlock` в `savingLockedPlainWithClosedVaultFails` бросает обёрнутое исключение — заменить на `hasRootCauseInstanceOf(VaultLockedException.class)`.

- [ ] **Step 7: Commit**

```bash
git add -A && git commit -m "Seal locked blocks on save, enforce entry owner"
```

---

### Task 6: Роли и проверка «вижу только своё»

**Files:**
- Create: `security/DiaryUserRole.java`, `security/DiaryOwnRowsRole.java`, `security/UserAdminRole.java`, `liquibase/changelog/030-admin-diary-roles.xml`
- Test: `src/test/java/com/company/diary/security/DiaryRowsSecurityTest.java`

**Interfaces:**
- Consumes: сущности задачи 3, `DiaryTestUsers` задачи 4.
- Produces: коды ролей `diary-user`, `diary-own-rows`, `user-admin`; view id `Entry.list`, `Entry.detail` (используются в задаче 9).

- [ ] **Step 1: Тест**

```java
package com.company.diary.security;

import com.company.diary.entity.Block;
import com.company.diary.entity.Entry;
import com.company.diary.test_support.DiaryTestUsers;
import io.jmix.core.DataManager;
import io.jmix.core.security.SystemAuthenticator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
class DiaryRowsSecurityTest {

    static final String PREFIX = "rows-test-";

    @Autowired
    DataManager dataManager;
    @Autowired
    SystemAuthenticator authenticator;
    @Autowired
    DiaryTestUsers users;
    @Autowired
    JdbcTemplate jdbc;

    UUID aliceEntryId;

    @BeforeEach
    void setUp() {
        users.create(PREFIX + "alice", DiaryUserRole.CODE, DiaryOwnRowsRole.CODE);
        users.create(PREFIX + "bob", DiaryUserRole.CODE, DiaryOwnRowsRole.CODE);
        users.create(PREFIX + "admin", UserAdminRole.CODE);
        aliceEntryId = authenticator.withUser(PREFIX + "alice", () -> {
            Entry e = dataManager.create(Entry.class);
            e.setEntryDate(LocalDate.now());
            e.setTitle("alice private");
            Block b = dataManager.create(Block.class);
            b.setEntry(e);
            b.setPosition(0);
            b.getContent().setPlain("alice text");
            dataManager.save(e, b);
            return e.getId();
        });
    }

    @AfterEach
    void tearDown() {
        jdbc.update("delete from ENTRY where OWNER_ID in (select ID from USER_ where USERNAME like ?)", PREFIX + "%");
        users.removeAll(PREFIX);
    }

    @Test
    void ownerSeesOwnEntry() {
        assertThat(authenticator.withUser(PREFIX + "alice",
                () -> dataManager.load(Entry.class).id(aliceEntryId).optional())).isPresent();
    }

    @Test
    void otherUserSeesNothing() {
        authenticator.withUser(PREFIX + "bob", () -> {
            assertThat(dataManager.load(Entry.class).id(aliceEntryId).optional()).isEmpty();
            assertThat(dataManager.load(Block.class).query("e.entry.id = ?1", aliceEntryId).list()).isEmpty();
            return null;
        });
    }

    @Test
    void userAdminCannotReadEntries() {
        authenticator.withUser(PREFIX + "admin", () -> {
            assertThatThrownBy(() -> dataManager.load(Entry.class).all().list())
                    .isInstanceOf(io.jmix.core.security.AccessDeniedException.class);
            return null;
        });
    }
}
```

- [ ] **Step 2: Тест падает**

Run: `./gradlew test --tests '*DiaryRowsSecurityTest'`
Expected: FAIL — compilation error (ролей нет).

- [ ] **Step 3: Роли**

```java
package com.company.diary.security;

import com.company.diary.entity.Block;
import com.company.diary.entity.Entry;
import com.company.diary.entity.SecretText;
import io.jmix.security.model.EntityAttributePolicyAction;
import io.jmix.security.model.EntityPolicyAction;
import io.jmix.security.role.annotation.EntityAttributePolicy;
import io.jmix.security.role.annotation.EntityPolicy;
import io.jmix.security.role.annotation.ResourceRole;
import io.jmix.securityflowui.role.annotation.MenuPolicy;
import io.jmix.securityflowui.role.annotation.ViewPolicy;

@ResourceRole(name = "Diary: user", code = DiaryUserRole.CODE)
public interface DiaryUserRole {

    String CODE = "diary-user";

    @EntityPolicy(entityClass = Entry.class, actions = EntityPolicyAction.ALL)
    @EntityAttributePolicy(entityClass = Entry.class, attributes = "*", action = EntityAttributePolicyAction.MODIFY)
    void entry();

    @EntityPolicy(entityClass = Block.class, actions = EntityPolicyAction.ALL)
    @EntityAttributePolicy(entityClass = Block.class, attributes = "*", action = EntityAttributePolicyAction.MODIFY)
    void block();

    @EntityPolicy(entityClass = SecretText.class, actions = EntityPolicyAction.ALL)
    @EntityAttributePolicy(entityClass = SecretText.class, attributes = "*", action = EntityAttributePolicyAction.MODIFY)
    void secretText();

    @ViewPolicy(viewIds = {"Entry.list", "Entry.detail"})
    @MenuPolicy(menuIds = "Entry.list")
    void views();
}
```

```java
package com.company.diary.security;

import com.company.diary.entity.Block;
import com.company.diary.entity.Entry;
import io.jmix.security.role.annotation.JpqlRowLevelPolicy;
import io.jmix.security.role.annotation.RowLevelRole;

@RowLevelRole(name = "Diary: own rows only", code = DiaryOwnRowsRole.CODE)
public interface DiaryOwnRowsRole {

    String CODE = "diary-own-rows";

    @JpqlRowLevelPolicy(entityClass = Entry.class, where = "{E}.owner.id = :current_user_id")
    void entry();

    @JpqlRowLevelPolicy(entityClass = Block.class, where = "{E}.entry.owner.id = :current_user_id")
    void block();
}
```

```java
package com.company.diary.security;

import com.company.diary.entity.User;
import io.jmix.security.model.EntityAttributePolicyAction;
import io.jmix.security.model.EntityPolicyAction;
import io.jmix.security.role.annotation.EntityAttributePolicy;
import io.jmix.security.role.annotation.EntityPolicy;
import io.jmix.security.role.annotation.ResourceRole;
import io.jmix.security.role.annotation.SpecificPolicy;
import io.jmix.securityflowui.role.annotation.MenuPolicy;
import io.jmix.securityflowui.role.annotation.ViewPolicy;

@ResourceRole(name = "User administration", code = UserAdminRole.CODE)
public interface UserAdminRole {

    String CODE = "user-admin";

    @EntityPolicy(entityClass = User.class, actions = EntityPolicyAction.ALL)
    @EntityAttributePolicy(entityClass = User.class, attributes = "*", action = EntityAttributePolicyAction.MODIFY)
    @EntityPolicy(entityName = "sec_RoleAssignmentEntity", actions = EntityPolicyAction.ALL)
    @EntityAttributePolicy(entityName = "sec_RoleAssignmentEntity", attributes = "*", action = EntityAttributePolicyAction.MODIFY)
    @ViewPolicy(viewIds = {"User.list", "User.detail", "sec_RoleAssignmentView", "sec_ResourceRoleModel.lookup",
            "sec_RowLevelRoleModel.lookup", "sec_ChangePasswordView"})
    @MenuPolicy(menuIds = "User.list")
    @SpecificPolicy(resources = {"ui.genericfilter.modifyConfiguration"})
    void users();
}
```

Точные id экранов назначения ролей сверить в `jmix-security-flowui-3.0.3.jar` (`unzip -l ... | grep -i view`), неверные id не ломают сборку, но экран не откроется.

- [ ] **Step 4: Админу из шаблона — строки только свои**

`030-admin-diary-roles.xml`: changeSet вставляет в `SEC_ROLE_ASSIGNMENT` для `admin` роль `diary-own-rows` (`ROLE_TYPE` = `row_level`), id `b1c5d7e2-3f4a-4b6c-8d9e-0a1b2c3d4e5f`. Формат как changeSet 4 в `010-init-user.xml`.

- [ ] **Step 5: Тест проходит**

Run: `./gradlew test --tests '*DiaryRowsSecurityTest'`
Expected: PASS. Если `userAdminCannotReadEntries` получает пустой список вместо исключения (поведение `DataManager` при отсутствии entity-права на чтение в 3.0.3) — проверять `isEmpty()` и записать в отчёт, как ведёт себя Jmix.

- [ ] **Step 6: Прогнать всё**

Run: `./gradlew test`
Expected: PASS (тесты задач 4–5 теперь с реальными ролями).

- [ ] **Step 7: Commit**

```bash
git add -A && git commit -m "Add diary roles: own rows only, user admin without diary access"
```

---

### Task 7: Поиск по открытым блокам

**Files:**
- Create: `entry/EntrySearchService.java`
- Test: `src/test/java/com/company/diary/entry/EntrySearchServiceTest.java`

**Interfaces:**
- Consumes: `Entry`, `Block` (задача 3), роли (задача 6).
- Produces: `List<Entry> EntrySearchService.search(@Nullable String query, int firstResult, int maxResults)` — записи текущего пользователя, новые сверху, с блоками (фетч-план `blocks`), отфильтрованные по `title` и открытым блокам без учёта регистра; `null`/пустая строка — все записи.

- [ ] **Step 1: Тест**

```java
package com.company.diary.entry;

import com.company.diary.entity.Block;
import com.company.diary.entity.Entry;
import com.company.diary.security.DiaryOwnRowsRole;
import com.company.diary.security.DiaryUserRole;
import com.company.diary.test_support.DiaryTestUsers;
import com.company.diary.vault.VaultService;
import io.jmix.core.DataManager;
import io.jmix.core.security.SystemAuthenticator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class EntrySearchServiceTest {

    static final String PREFIX = "search-test-";

    @Autowired
    EntrySearchService searchService;
    @Autowired
    DataManager dataManager;
    @Autowired
    VaultService vaultService;
    @Autowired
    SystemAuthenticator authenticator;
    @Autowired
    DiaryTestUsers users;
    @Autowired
    JdbcTemplate jdbc;

    String username = PREFIX + "u";

    @BeforeEach
    void setUp() {
        users.create(username, DiaryUserRole.CODE, DiaryOwnRowsRole.CODE);
        authenticator.withUser(username, () -> {
            vaultService.setup("pw".toCharArray());
            entry("Поход в горы", "Видел орла", false);
            entry("Работа", "Секретный план Орлан", true);
            return null;
        });
    }

    @AfterEach
    void tearDown() {
        authenticator.withUser(username, () -> { vaultService.lock(); return null; });
        jdbc.update("delete from ENTRY where OWNER_ID in (select ID from USER_ where USERNAME like ?)", PREFIX + "%");
        jdbc.update("delete from USER_VAULT where USER_ID in (select ID from USER_ where USERNAME like ?)", PREFIX + "%");
        users.removeAll(PREFIX);
    }

    private void entry(String title, String text, boolean locked) {
        Entry e = dataManager.create(Entry.class);
        e.setEntryDate(LocalDate.now());
        e.setTitle(title);
        Block b = dataManager.create(Block.class);
        b.setEntry(e);
        b.setPosition(0);
        b.getContent().setPlain(text);
        b.getContent().setLocked(locked);
        dataManager.save(e, b);
    }

    @Test
    void findsByTitleAndOpenBlocksIgnoringCase() {
        authenticator.withUser(username, () -> {
            assertThat(searchService.search("ГОРЫ", 0, 50)).extracting(Entry::getTitle).containsExactly("Поход в горы");
            assertThat(searchService.search("орла", 0, 50)).extracting(Entry::getTitle).containsExactly("Поход в горы");
            return null;
        });
    }

    @Test
    void lockedBlocksAreNotSearchable() {
        authenticator.withUser(username, () -> {
            assertThat(searchService.search("Орлан", 0, 50)).isEmpty();
            return null;
        });
    }

    @Test
    void emptyQueryReturnsAll() {
        authenticator.withUser(username, () -> {
            assertThat(searchService.search(" ", 0, 50)).hasSize(2);
            return null;
        });
    }
}
```

- [ ] **Step 2: Тест падает**

Run: `./gradlew test --tests '*EntrySearchServiceTest'`
Expected: FAIL — compilation error.

- [ ] **Step 3: Реализация**

```java
package com.company.diary.entry;

import com.company.diary.entity.Entry;
import io.jmix.core.DataManager;
import io.jmix.core.FetchPlan;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class EntrySearchService {

    private final DataManager dataManager;

    public EntrySearchService(final DataManager dataManager) {
        this.dataManager = dataManager;
    }

    public List<Entry> search(@Nullable final String query, final int firstResult, final int maxResults) {
        String q = query == null ? "" : query.strip().toLowerCase();
        var loader = q.isEmpty()
                ? dataManager.load(Entry.class).query("select e from Entry e order by e.entryDate desc, e.createdDate desc")
                : dataManager.load(Entry.class).query("""
                        select e from Entry e
                        where lower(e.title) like :q
                           or exists (select b from Block b where b.entry = e
                                      and b.content.locked = false and lower(b.content.plain) like :q)
                        order by e.entryDate desc, e.createdDate desc""")
                .parameter("q", "%" + q + "%");
        return loader
                .fetchPlan(fp -> fp.addFetchPlan(FetchPlan.BASE).add("blocks", FetchPlan.BASE))
                .firstResult(firstResult)
                .maxResults(maxResults)
                .list();
    }
}
```

Если `lower()` над `TEXT`-колонкой (`@Lob`) не транслируется EclipseLink — заменить `@Lob` у `SecretText.plain` на `@Column(length = ...)` без `@Lob` нельзя (текст длинный); вместо этого использовать `like` с `ilike` через `@Lob` + `lower(cast(...))` — сначала проверить, работает ли как есть.

- [ ] **Step 4: Тест проходит**

Run: `./gradlew test --tests '*EntrySearchServiceTest'`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add -A && git commit -m "Add entry search over titles and open blocks"
```

---

### Task 8: Автоблокировка и закрытие при выходе

**Files:**
- Create: `vault/VaultLockers.java`
- Test: `src/test/java/com/company/diary/vault/VaultLockersTest.java`

**Interfaces:**
- Consumes: `VaultKeyStore.lockIdle/remove`, `VaultProperties.idleTimeout()`.
- Produces: планировщик раз в минуту; закрытие ключа пользователя при `HttpSessionDestroyedEvent`.

- [ ] **Step 1: Тест**

```java
package com.company.diary.vault;

import com.company.diary.entity.User;
import com.company.diary.test_support.MutableClock;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextImpl;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.session.HttpSessionDestroyedEvent;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class VaultLockersTest {

    private final MutableClock clock = new MutableClock(Instant.parse("2026-10-12T10:00:00Z"));
    private final VaultKeyStore store = new VaultKeyStore(clock);
    private final VaultLockers lockers = new VaultLockers(store,
            new VaultProperties(Duration.ofMinutes(15), 0, 0, 0));

    @Test
    void scheduledRunLocksIdleKeys() {
        UUID id = UUID.randomUUID();
        store.put(id, new byte[]{1});
        clock.advance(Duration.ofMinutes(16));
        lockers.lockIdleVaults();
        assertThat(store.contains(id)).isFalse();
    }

    @Test
    void sessionDestroyLocksUser() {
        User user = new User();
        user.setId(UUID.randomUUID());
        store.put(user.getId(), new byte[]{1});

        MockHttpSession session = new MockHttpSession();
        session.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY,
                new SecurityContextImpl(new UsernamePasswordAuthenticationToken(user, null)));
        lockers.onSessionDestroyed(new HttpSessionDestroyedEvent(session));

        assertThat(store.contains(user.getId())).isFalse();
    }
}
```

- [ ] **Step 2: Тест падает**

Run: `./gradlew test --tests '*VaultLockersTest'`
Expected: FAIL — compilation error.

- [ ] **Step 3: Реализация**

```java
package com.company.diary.vault;

import com.company.diary.entity.User;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.web.session.HttpSessionDestroyedEvent;
import org.springframework.stereotype.Component;

@Component
public class VaultLockers {

    private final VaultKeyStore keyStore;
    private final VaultProperties properties;

    public VaultLockers(final VaultKeyStore keyStore, final VaultProperties properties) {
        this.keyStore = keyStore;
        this.properties = properties;
    }

    @Scheduled(fixedDelay = 60_000)
    public void lockIdleVaults() {
        keyStore.lockIdle(properties.idleTimeout());
    }

    @EventListener
    public void onSessionDestroyed(final HttpSessionDestroyedEvent event) {
        for (SecurityContext context : event.getSecurityContexts()) {
            if (context.getAuthentication() != null
                    && context.getAuthentication().getPrincipal() instanceof User user) {
                keyStore.remove(user.getId());
            }
        }
    }
}
```

- [ ] **Step 4: Тест проходит**

Run: `./gradlew test --tests '*VaultLockersTest'`
Expected: PASS. (`MockHttpSession` из `spring-test` уже в `spring-boot-starter-test`.)

- [ ] **Step 5: Commit**

```bash
git add -A && git commit -m "Auto-lock idle vaults and lock on session end"
```

---

### Task 9: Окна пароля и кнопка замка в шапке

**Files:**
- Create: `view/vault/VaultDialogs.java`
- Modify: `view/main/main-view.xml`, `view/main/MainView.java`, `messages_en.properties`, `messages_ru.properties`

**Interfaces:**
- Consumes: `VaultService.hasVault/setup/unlock/lock/isUnlocked` и исключения (задача 4).
- Produces: `VaultDialogs` (Spring-бин): `void ensureUnlocked(Runnable onUnlocked)` — если открыт, сразу `onUnlocked.run()`; если нет хранилища — окно настройки; иначе окно разблокировки; `void openSetup(Runnable onDone)`, `void openUnlock(Runnable onDone)`. Компонент шапки с id `vaultButton`.

- [ ] **Step 1: Сообщения** (оба файла; русские значения в скобках)

```properties
com.company.diary.view.vault/setup.header=Set secret password            (Задайте секретный пароль)
com.company.diary.view.vault/setup.password=Secret password              (Секретный пароль)
com.company.diary.view.vault/setup.repeat=Repeat password                (Повторите пароль)
com.company.diary.view.vault/setup.understand=I understand: if I forget this password, locked parts are lost forever  (Понимаю: если забуду пароль, закрытое пропадёт навсегда)
com.company.diary.view.vault/setup.hint=Use a password different from your login password  (Не используйте пароль от входа)
com.company.diary.view.vault/setup.mismatch=Passwords do not match       (Пароли не совпадают)
com.company.diary.view.vault/setup.empty=Password must not be empty      (Пароль не может быть пустым)
com.company.diary.view.vault/unlock.header=Open diary                    (Открыть дневник)
com.company.diary.view.vault/unlock.wrong=Wrong password                 (Неверный пароль)
com.company.diary.view.vault/unlock.throttled=Too many attempts. Try again in %s s  (Слишком много попыток. Попробуйте через %s с)
com.company.diary.view.vault/ok=OK                                       (ОК)
com.company.diary.view.vault/cancel=Cancel                               (Отмена)
com.company.diary.view.main/vault.locked=Diary is locked — click to open (Дневник закрыт — нажмите, чтобы открыть)
com.company.diary.view.main/vault.unlocked=Diary is open — click to lock (Дневник открыт — нажмите, чтобы закрыть)
```

(В файлах — по одному значению на ключ, без скобок.)

- [ ] **Step 2: `VaultDialogs`**

```java
package com.company.diary.view.vault;

import com.company.diary.vault.VaultService;
import com.company.diary.vault.VaultThrottledException;
import com.company.diary.vault.WrongVaultPasswordException;
import com.vaadin.flow.component.Key;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.PasswordField;
import io.jmix.core.Messages;
import org.springframework.stereotype.Component;

@Component
public class VaultDialogs {

    private static final String GROUP = "com.company.diary.view.vault";

    private final VaultService vaultService;
    private final Messages messages;

    public VaultDialogs(final VaultService vaultService, final Messages messages) {
        this.vaultService = vaultService;
        this.messages = messages;
    }

    public void ensureUnlocked(final Runnable onUnlocked) {
        if (vaultService.isUnlocked()) {
            onUnlocked.run();
        } else if (vaultService.hasVault()) {
            openUnlock(onUnlocked);
        } else {
            openSetup(onUnlocked);
        }
    }

    public void openSetup(final Runnable onDone) {
        Dialog dialog = new Dialog();
        dialog.setHeaderTitle(msg("setup.header"));
        PasswordField password = new PasswordField(msg("setup.password"));
        password.setHelperText(msg("setup.hint"));
        password.setWidthFull();
        PasswordField repeat = new PasswordField(msg("setup.repeat"));
        repeat.setWidthFull();
        Checkbox understand = new Checkbox(msg("setup.understand"));
        dialog.add(new VerticalLayout(password, repeat, understand));

        Button ok = new Button(msg("ok"), e -> {
            if (password.getValue().isEmpty()) {
                password.setInvalid(true);
                password.setErrorMessage(msg("setup.empty"));
            } else if (!password.getValue().equals(repeat.getValue())) {
                repeat.setInvalid(true);
                repeat.setErrorMessage(msg("setup.mismatch"));
            } else {
                vaultService.setup(password.getValue().toCharArray());
                password.clear();
                repeat.clear();
                dialog.close();
                onDone.run();
            }
        });
        ok.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        ok.setEnabled(false);
        understand.addValueChangeListener(e -> ok.setEnabled(e.getValue()));
        dialog.getFooter().add(new Button(msg("cancel"), e -> dialog.close()), ok);
        dialog.open();
        password.focus();
    }

    public void openUnlock(final Runnable onDone) {
        Dialog dialog = new Dialog();
        dialog.setHeaderTitle(msg("unlock.header"));
        PasswordField password = new PasswordField(msg("setup.password"));
        password.setWidth("20em");
        dialog.add(password);

        Button ok = new Button(msg("ok"), e -> {
            try {
                vaultService.unlock(password.getValue().toCharArray());
                password.clear();
                dialog.close();
                onDone.run();
            } catch (WrongVaultPasswordException ex) {
                password.clear();
                password.setInvalid(true);
                password.setErrorMessage(msg("unlock.wrong"));
            } catch (VaultThrottledException ex) {
                password.setInvalid(true);
                password.setErrorMessage(String.format(msg("unlock.throttled"),
                        Math.max(1, ex.getRetryAfter().toSeconds())));
            }
        });
        ok.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        ok.addClickShortcut(Key.ENTER);
        dialog.getFooter().add(new Button(msg("cancel"), e -> dialog.close()), ok);
        dialog.open();
        password.focus();
    }

    private String msg(final String key) {
        return messages.getMessage(GROUP, key);
    }
}
```

(`ButtonVariant.LUMO_PRIMARY` в Vaadin 25 с темой Aura может называться иначе — если не компилируется, использовать `ButtonVariant.PRIMARY` или `addThemeName("primary")`.)

- [ ] **Step 3: Кнопка в шапке**

В `main-view.xml` в `<header>` перед `<userMenu>`:

```xml
                <button id="vaultButton" themeNames="tertiary icon"/>
```

В `MainView.java`:

```java
    @ViewComponent
    private JmixButton vaultButton;
    @Autowired
    private VaultService vaultService;
    @Autowired
    private VaultDialogs vaultDialogs;

    @Subscribe
    public void onReady(final ReadyEvent event) {
        refreshVaultButton();
        UI ui = UI.getCurrent();
        ui.setPollInterval(30_000);
        ui.addPollListener(e -> refreshVaultButton());
    }

    @Subscribe(id = "vaultButton", subject = "clickListener")
    public void onVaultButtonClick(final ClickEvent<JmixButton> event) {
        if (vaultService.isUnlocked()) {
            vaultService.lock();
            refreshVaultButton();
            UI.getCurrent().getPage().reload();
        } else {
            vaultDialogs.ensureUnlocked(() -> {
                refreshVaultButton();
                UI.getCurrent().getPage().reload();
            });
        }
    }

    private void refreshVaultButton() {
        boolean unlocked = vaultService.isUnlocked();
        vaultButton.setIcon(unlocked ? VaadinIcon.UNLOCK.create() : VaadinIcon.LOCK.create());
        vaultButton.setTooltipText(messages.getMessage(unlocked ? "vault.unlocked" : "vault.locked"));
    }
```

(Импорты: `com.vaadin.flow.component.UI`, `ClickEvent`, `VaadinIcon`, `io.jmix.flowui.kit.component.button.JmixButton`, `io.jmix.flowui.view.Subscribe`, `ViewComponent`, `com.company.diary.vault.VaultService`, `com.company.diary.view.vault.VaultDialogs`. `messages.getMessage("vault.locked")` берёт группу пакета контроллера — проверить, иначе `messages.getMessage(getClass(), "vault.locked")`.) Перезагрузка страницы после смены состояния — самый простой способ перерисовать закрытые блоки на открытом экране.

- [ ] **Step 4: Компиляция и существующие тесты**

Run: `./gradlew test`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add -A && git commit -m "Add vault dialogs and lock button in header"
```

---

### Task 10: Экраны записей

**Files:**
- Create: `view/entry/EntryListView.java`, `view/entry/entry-list-view.xml`, `view/entry/EntryDetailView.java`, `view/entry/entry-detail-view.xml`, `view/entry/BlockEditor.java`
- Modify: `menu.xml`, `messages_en.properties`, `messages_ru.properties`
- Test: `src/test/java/com/company/diary/view/EntryDetailViewUiTest.java`

**Interfaces:**
- Consumes: `EntrySearchService.search` (задача 7), `VaultService.seal/reveal/unlockBlockText/blockAad/isUnlocked/touch` (задача 4), `VaultDialogs.ensureUnlocked` (задача 9), `VaultLockedException`.
- Produces: экраны `Entry.list` (route `entries`), `Entry.detail` (route `entries/:id`). Компоненты с id: `searchField`, `entriesDataGrid`, `blocksBox`, `addBlockButton`, `saveStatus`; у редактора блока `block-<position>-text`, `block-<position>-lock`, `block-<position>-hidden`, `block-<position>-reveal`.

- [ ] **Step 1: UI-тест**

```java
package com.company.diary.view;

import com.company.diary.DiaryApplication;
import com.company.diary.entity.Block;
import com.company.diary.entity.Entry;
import com.company.diary.view.entry.EntryDetailView;
import com.company.diary.vault.VaultService;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.textfield.TextArea;
import io.jmix.core.DataManager;
import io.jmix.core.FetchPlan;
import io.jmix.flowui.ViewNavigators;
import io.jmix.flowui.testassist.FlowuiTestAssistConfiguration;
import io.jmix.flowui.testassist.UiTest;
import io.jmix.flowui.testassist.UiTestUtils;
import io.jmix.flowui.kit.component.button.JmixButton;
import com.vaadin.flow.component.button.Button;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

@UiTest
@SpringBootTest(classes = {DiaryApplication.class, FlowuiTestAssistConfiguration.class})
@ActiveProfiles("test")
class EntryDetailViewUiTest {

    @Autowired
    DataManager dataManager;
    @Autowired
    ViewNavigators viewNavigators;
    @Autowired
    VaultService vaultService;
    @Autowired
    JdbcTemplate jdbc;

    Entry entry;

    @BeforeEach
    void setUp() {
        // UiTest authenticates as admin
        if (!vaultService.hasVault()) {
            vaultService.setup("pw".toCharArray());
        } else if (!vaultService.isUnlocked()) {
            vaultService.unlock("pw".toCharArray());
        }
        entry = dataManager.create(Entry.class);
        entry.setEntryDate(LocalDate.now());
        entry.setTitle("ui-test");
        Block block = dataManager.create(Block.class);
        block.setEntry(entry);
        block.setPosition(0);
        block.getContent().setPlain("скрытый текст");
        block.getContent().setLocked(true);
        dataManager.save(entry, block);
        vaultService.lock();
    }

    @AfterEach
    void tearDown() {
        vaultService.lock();
        jdbc.update("delete from ENTRY where TITLE = 'ui-test'");
    }

    private EntryDetailView open() {
        Entry loaded = dataManager.load(Entry.class).id(entry.getId()).one();
        viewNavigators.detailView(UiTestUtils.getCurrentView(), Entry.class)
                .editEntity(loaded)
                .navigate();
        return UiTestUtils.getCurrentView();
    }

    @Test
    void lockedBlockHiddenUntilVaultOpened() {
        EntryDetailView view = open();
        Component hidden = UiTestUtils.getComponent(view, "block-0-hidden");
        assertThat(hidden.isVisible()).isTrue();
        TextArea text = UiTestUtils.getComponent(view, "block-0-text");
        assertThat(text.isVisible()).isFalse();

        vaultService.unlock("pw".toCharArray());
        Button reveal = UiTestUtils.getComponent(view, "block-0-reveal");
        reveal.click();

        assertThat(text.isVisible()).isTrue();
        assertThat(text.getValue()).isEqualTo("скрытый текст");
    }

    @Test
    void lockedBlockEditWhileVaultClosedKeepsText() {
        vaultService.unlock("pw".toCharArray());
        EntryDetailView view = open();
        Button reveal = UiTestUtils.getComponent(view, "block-0-reveal");
        reveal.click();
        TextArea text = UiTestUtils.getComponent(view, "block-0-text");

        vaultService.lock(); // idle timeout fired while typing
        text.setValue("новый текст");

        assertThat(text.getValue()).isEqualTo("новый текст");
        assertThat(jdbc.queryForObject(
                "select count(*) from BLOCK where CONTENT_PLAIN = 'новый текст'", Integer.class)).isZero();

        vaultService.unlock("pw".toCharArray());
        view.saveNow();
        Block saved = dataManager.load(Block.class).query("e.entry.id = ?1", entry.getId()).one();
        assertThat(vaultService.reveal(saved.getContent(), vaultService.blockAad(saved))).isEqualTo("новый текст");
    }
}
```

- [ ] **Step 2: Тест падает**

Run: `./gradlew test --tests '*EntryDetailViewUiTest'`
Expected: FAIL — compilation error.

- [ ] **Step 3: `BlockEditor`**

```java
package com.company.diary.view.entry;

import com.company.diary.entity.Block;
import com.company.diary.entity.SecretText;
import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.data.value.ValueChangeMode;

/**
 * One block row. Holds the plaintext of a locked block only in its TextArea.
 */
public class BlockEditor extends Composite<HorizontalLayout> {

    public interface Callbacks {
        /** Text typed by the user; editor already shows it. */
        void textChanged(BlockEditor editor, String text);

        void toggleLock(BlockEditor editor);

        void reveal(BlockEditor editor);

        void move(BlockEditor editor, int delta);

        void remove(BlockEditor editor);
    }

    private final Block block;
    private final TextArea text = new TextArea();
    private final Span hidden = new Span();
    private final Button reveal = new Button();
    private final Button lock = new Button();
    private boolean revealed;

    public BlockEditor(final Block block, final String hiddenLabel, final String revealLabel,
                       final String lostLabel, final Callbacks callbacks) {
        this.block = block;
        text.setWidthFull();
        text.setValueChangeMode(ValueChangeMode.LAZY);
        text.setValueChangeTimeout(3000);
        text.addValueChangeListener(e -> {
            if (e.isFromClient() || !e.getHasValue().isReadOnly()) {
                callbacks.textChanged(this, e.getValue());
            }
        });

        hidden.setText(Boolean.TRUE.equals(block.getContent().getLost()) ? lostLabel : hiddenLabel);
        reveal.setText(revealLabel);
        reveal.addClickListener(e -> callbacks.reveal(this));
        lock.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
        lock.addClickListener(e -> callbacks.toggleLock(this));

        Button up = new Button(VaadinIcon.ARROW_UP.create(), e -> callbacks.move(this, -1));
        Button down = new Button(VaadinIcon.ARROW_DOWN.create(), e -> callbacks.move(this, 1));
        Button delete = new Button(VaadinIcon.TRASH.create(), e -> callbacks.remove(this));
        for (Button b : new Button[]{up, down, delete}) {
            b.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
        }

        HorizontalLayout root = getContent();
        root.setWidthFull();
        root.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.START);
        root.add(text, hidden, reveal, lock, up, down, delete);
        root.setFlexGrow(1, text);
        refreshIds();
        refresh();
    }

    public Block getBlock() {
        return block;
    }

    public boolean isRevealed() {
        return revealed;
    }

    public String getText() {
        return text.getValue();
    }

    /** Shows decrypted text of a locked block. */
    public void showRevealed(final String plain) {
        revealed = true;
        text.setValue(plain);
        refresh();
    }

    public void refreshIds() {
        int p = block.getPosition();
        text.setId("block-" + p + "-text");
        hidden.setId("block-" + p + "-hidden");
        reveal.setId("block-" + p + "-reveal");
        lock.setId("block-" + p + "-lock");
    }

    public void refresh() {
        SecretText content = block.getContent();
        boolean locked = Boolean.TRUE.equals(content.getLocked());
        boolean lost = Boolean.TRUE.equals(content.getLost());
        boolean showText = !locked || revealed;
        if (!locked && !text.getValue().equals(nullToEmpty(content.getPlain()))) {
            text.setValue(nullToEmpty(content.getPlain()));
        }
        text.setVisible(showText && !lost);
        hidden.setVisible(!showText || lost);
        reveal.setVisible(locked && !revealed && !lost);
        lock.setIcon(locked ? VaadinIcon.LOCK.create() : VaadinIcon.UNLOCK.create());
        lock.setEnabled(!lost);
    }

    private static String nullToEmpty(final String s) {
        return s == null ? "" : s;
    }
}
```

Важно: `text.setValue(...)` программно вызывает слушатель с `isFromClient() == false`; условие в слушателе пропускает его только чтобы тест через `setValue` (в UI-тестах нет клиента) отрабатывал как ввод. Чтобы `showRevealed`/`refresh` не порождали ложное «изменение», в `EntryDetailView.textChanged` сравнивать новый текст с текущим состоянием (см. ниже) — для открытого блока с `plain`, для закрытого с последним запечатанным текстом.

- [ ] **Step 4: `entry-detail-view.xml`**

```xml
<?xml version="1.0" encoding="UTF-8" standalone="no"?>
<view xmlns="http://jmix.io/schema/flowui/view"
      title="msg://EntryDetailView.title"
      focusComponent="titleField">
    <data>
        <instance id="entryDc" class="com.company.diary.entity.Entry">
            <fetchPlan extends="_base">
                <property name="blocks" fetchPlan="_base"/>
            </fetchPlan>
            <loader id="entryDl"/>
            <collection id="blocksDc" property="blocks"/>
        </instance>
    </data>
    <facets>
        <dataLoadCoordinator auto="true"/>
    </facets>
    <actions>
        <action id="saveAction" type="detail_saveClose"/>
        <action id="closeAction" type="detail_close"/>
    </actions>
    <layout>
        <formLayout id="form" dataContainer="entryDc">
            <datePicker id="entryDateField" property="entryDate"/>
            <textField id="titleField" property="title" helperText="msg://title.notEncrypted"/>
        </formLayout>
        <vbox id="blocksBox" padding="false" width="100%"/>
        <hbox id="detailActions">
            <button id="addBlockButton" text="msg://addBlock" icon="PLUS"/>
            <button id="saveAndCloseButton" action="saveAction"/>
            <button id="closeButton" action="closeAction"/>
            <span id="saveStatus"/>
        </hbox>
    </layout>
</view>
```

- [ ] **Step 5: `EntryDetailView`**

```java
package com.company.diary.view.entry;

import com.company.diary.entity.Block;
import com.company.diary.entity.BlockType;
import com.company.diary.entity.Entry;
import com.company.diary.entity.EntryKind;
import com.company.diary.vault.VaultLockedException;
import com.company.diary.vault.VaultService;
import com.company.diary.view.main.MainView;
import com.company.diary.view.vault.VaultDialogs;
import com.vaadin.flow.component.ClickEvent;
import com.vaadin.flow.component.Key;
import com.vaadin.flow.component.KeyModifier;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.Route;
import io.jmix.core.Metadata;
import io.jmix.flowui.Notifications;
import io.jmix.flowui.kit.component.button.JmixButton;
import io.jmix.flowui.model.CollectionContainer;
import io.jmix.flowui.model.DataContext;
import io.jmix.flowui.view.*;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Route(value = "entries/:id", layout = MainView.class)
@ViewController(id = "Entry.detail")
@ViewDescriptor(path = "entry-detail-view.xml")
@EditedEntityContainer("entryDc")
public class EntryDetailView extends StandardDetailView<Entry> implements BlockEditor.Callbacks {

    @ViewComponent
    private VerticalLayout blocksBox;
    @ViewComponent
    private Span saveStatus;
    @ViewComponent
    private CollectionContainer<Block> blocksDc;
    @ViewComponent
    private DataContext dataContext;
    @ViewComponent
    private MessageBundle messageBundle;

    @Autowired
    private Metadata metadata;
    @Autowired
    private VaultService vaultService;
    @Autowired
    private VaultDialogs vaultDialogs;
    @Autowired
    private Notifications notifications;

    private final List<BlockEditor> editors = new ArrayList<>();
    /** Plaintext of locked blocks as last sealed, to ignore no-op value changes. */
    private final Map<Block, String> sealedText = new HashMap<>();
    /** Locked-block edits that could not be sealed because the vault was closed. */
    private final Map<Block, String> pending = new HashMap<>();

    @Subscribe
    public void onInitEntity(final InitEntityEvent<Entry> event) {
        Entry entry = event.getEntity();
        entry.setEntryDate(LocalDate.now());
        entry.setKind(EntryKind.FREE);
    }

    @Subscribe
    public void onReady(final ReadyEvent event) {
        if (blocksDc.getItems().isEmpty()) {
            addBlock();
        }
        rebuildEditors();
        addShortcut(Key.ENTER, KeyModifier.CONTROL);
    }

    private void addShortcut(final Key key, final KeyModifier modifier) {
        blocksBox.getElement().addEventListener("keydown", e -> addBlock())
                .setFilter("event.key === 'Enter' && event.ctrlKey");
    }

    @Subscribe(id = "addBlockButton", subject = "clickListener")
    public void onAddBlockButtonClick(final ClickEvent<JmixButton> event) {
        addBlock();
    }

    private void addBlock() {
        Block block = dataContext.create(Block.class);
        block.setEntry(getEditedEntity());
        block.setType(BlockType.PARAGRAPH);
        block.setPosition(blocksDc.getItems().size());
        blocksDc.getMutableItems().add(block);
        rebuildEditors();
    }

    private void rebuildEditors() {
        blocksBox.removeAll();
        editors.clear();
        blocksDc.getItems().stream()
                .sorted(Comparator.comparing(Block::getPosition))
                .forEach(block -> {
                    BlockEditor editor = new BlockEditor(block,
                            messageBundle.getMessage("block.hidden"),
                            messageBundle.getMessage("block.reveal"),
                            messageBundle.getMessage("block.lost"), this);
                    String known = pending.containsKey(block) ? pending.get(block) : sealedText.get(block);
                    if (known != null) {
                        editor.showRevealed(known);
                    }
                    editors.add(editor);
                    blocksBox.add(editor);
                });
    }

    @Override
    public void textChanged(final BlockEditor editor, final String text) {
        Block block = editor.getBlock();
        if (!Boolean.TRUE.equals(block.getContent().getLocked())) {
            if (!text.equals(block.getContent().getPlain() == null ? "" : block.getContent().getPlain())) {
                block.getContent().setPlain(text);
                saveNow();
            }
            return;
        }
        if (text.equals(sealedText.get(block)) && !pending.containsKey(block)) {
            return;
        }
        pending.put(block, text);
        if (vaultService.isUnlocked()) {
            saveNow();
        } else {
            vaultDialogs.ensureUnlocked(this::saveNow);
        }
    }

    @Override
    public void toggleLock(final BlockEditor editor) {
        vaultDialogs.ensureUnlocked(() -> {
            Block block = editor.getBlock();
            if (Boolean.TRUE.equals(block.getContent().getLocked())) {
                String plain = pending.containsKey(block) ? pending.remove(block)
                        : vaultService.reveal(block.getContent(), vaultService.blockAad(block));
                block.getContent().setLocked(false);
                block.getContent().setCipher(null);
                block.getContent().setNonce(null);
                block.getContent().setPlain(plain);
                sealedText.remove(block);
            } else {
                String plain = editor.getText();
                vaultService.seal(block.getContent(), plain, vaultService.blockAad(block));
                sealedText.put(block, plain);
            }
            saveNow();
            rebuildEditors();
        });
    }

    @Override
    public void reveal(final BlockEditor editor) {
        vaultDialogs.ensureUnlocked(() -> revealAll());
    }

    private void revealAll() {
        for (BlockEditor editor : editors) {
            Block block = editor.getBlock();
            if (Boolean.TRUE.equals(block.getContent().getLocked())
                    && !Boolean.TRUE.equals(block.getContent().getLost()) && !editor.isRevealed()) {
                String plain = vaultService.reveal(block.getContent(), vaultService.blockAad(block));
                sealedText.put(block, plain);
                editor.showRevealed(plain);
            }
        }
    }

    @Override
    public void move(final BlockEditor editor, final int delta) {
        List<Block> sorted = blocksDc.getItems().stream().sorted(Comparator.comparing(Block::getPosition)).toList();
        int from = sorted.indexOf(editor.getBlock());
        int to = from + delta;
        if (to < 0 || to >= sorted.size()) {
            return;
        }
        Block other = sorted.get(to);
        other.setPosition(from);
        editor.getBlock().setPosition(to);
        saveNow();
        rebuildEditors();
    }

    @Override
    public void remove(final BlockEditor editor) {
        Block block = editor.getBlock();
        blocksDc.getMutableItems().remove(block);
        dataContext.remove(block);
        List<Block> sorted = blocksDc.getItems().stream().sorted(Comparator.comparing(Block::getPosition)).toList();
        for (int i = 0; i < sorted.size(); i++) {
            sorted.get(i).setPosition(i);
        }
        sealedText.remove(block);
        pending.remove(block);
        saveNow();
        rebuildEditors();
    }

    /** Seals pending locked edits and saves. Public for UI tests. */
    public void saveNow() {
        try {
            for (Map.Entry<Block, String> e : new ArrayList<>(pending.entrySet())) {
                vaultService.seal(e.getKey().getContent(), e.getValue(), vaultService.blockAad(e.getKey()));
                sealedText.put(e.getKey(), e.getValue());
                pending.remove(e.getKey());
            }
            dataContext.save();
            if (vaultService.isUnlocked()) {
                vaultService.touch();
            }
            saveStatus.setText(messageBundle.getMessage("saved"));
        } catch (VaultLockedException e) {
            saveStatus.setText(messageBundle.getMessage("notSavedLocked"));
        }
    }
}
```

Заметки для исполнителя:
- Ключи `sealedText`/`pending` — сами объекты `Block`; после `dataContext.save()` `DataContext` сливает сохранённые данные в те же экземпляры. Если тест покажет, что экземпляры заменяются, перевести ключи на `block.getId()`.
- `addShortcut` выше — черновой: если `Ctrl+Enter` через `addEventListener` на `vbox` не срабатывает, использовать `Shortcuts.addShortcutListener(blocksBox, this::addBlock, Key.ENTER, KeyModifier.CONTROL).listenOn(blocksBox)` и удалить неиспользуемые параметры.
- После `saveAndClose` для новой записи без заголовка и с пустым блоком запись всё равно сохраняется — это нормально.

- [ ] **Step 6: `entry-list-view.xml` и `EntryListView`**

```xml
<?xml version="1.0" encoding="UTF-8" standalone="no"?>
<view xmlns="http://jmix.io/schema/flowui/view"
      title="msg://EntryListView.title"
      focusComponent="searchField">
    <data>
        <collection id="entriesDc" class="com.company.diary.entity.Entry">
            <fetchPlan extends="_base">
                <property name="blocks" fetchPlan="_base"/>
            </fetchPlan>
            <loader id="entriesDl" readOnly="true"/>
        </collection>
    </data>
    <facets>
        <dataLoadCoordinator auto="true"/>
    </facets>
    <layout>
        <hbox width="100%">
            <textField id="searchField" placeholder="msg://search" width="24em" clearButtonVisible="true"/>
            <button id="createButton" action="entriesDataGrid.createAction"/>
            <button id="removeButton" action="entriesDataGrid.removeAction"/>
        </hbox>
        <dataGrid id="entriesDataGrid" width="100%" minHeight="20em" dataContainer="entriesDc">
            <actions>
                <action id="createAction" type="list_create"/>
                <action id="editAction" type="list_edit"/>
                <action id="removeAction" type="list_remove"/>
            </actions>
            <columns>
                <column property="entryDate" width="10em" flexGrow="0"/>
                <column property="title"/>
                <column key="preview" header="msg://preview"/>
            </columns>
        </dataGrid>
    </layout>
</view>
```

```java
package com.company.diary.view.entry;

import com.company.diary.entity.Block;
import com.company.diary.entity.Entry;
import com.company.diary.entry.EntrySearchService;
import com.company.diary.view.main.MainView;
import com.vaadin.flow.component.AbstractField;
import com.vaadin.flow.data.value.ValueChangeMode;
import com.vaadin.flow.router.Route;
import io.jmix.core.LoadContext;
import io.jmix.flowui.component.grid.DataGrid;
import io.jmix.flowui.component.textfield.TypedTextField;
import io.jmix.flowui.model.CollectionLoader;
import io.jmix.flowui.view.*;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.Comparator;
import java.util.List;

@Route(value = "entries", layout = MainView.class)
@ViewController(id = "Entry.list")
@ViewDescriptor(path = "entry-list-view.xml")
@LookupComponent("entriesDataGrid")
@DialogMode(width = "64em")
public class EntryListView extends StandardListView<Entry> {

    private static final int PREVIEW_LENGTH = 80;

    @ViewComponent
    private TypedTextField<String> searchField;
    @ViewComponent
    private CollectionLoader<Entry> entriesDl;
    @ViewComponent
    private DataGrid<Entry> entriesDataGrid;
    @ViewComponent
    private MessageBundle messageBundle;

    @Autowired
    private EntrySearchService searchService;

    @Subscribe
    public void onInit(final InitEvent event) {
        searchField.setValueChangeMode(ValueChangeMode.LAZY);
        searchField.addValueChangeListener(e -> entriesDl.load());
        entriesDataGrid.getColumnByKey("preview").setRenderer(
                new com.vaadin.flow.data.renderer.TextRenderer<>(this::preview));
        entriesDataGrid.addItemDoubleClickListener(e ->
                entriesDataGrid.getAction("editAction").actionPerform(entriesDataGrid));
    }

    @Install(to = "entriesDl", target = Target.DATA_LOADER)
    private List<Entry> entriesDlLoadDelegate(final LoadContext<Entry> loadContext) {
        LoadContext.Query query = loadContext.getQuery();
        int first = query == null ? 0 : query.getFirstResult();
        int max = query == null || query.getMaxResults() == 0 ? 200 : query.getMaxResults();
        return searchService.search(searchField.getValue(), first, max);
    }

    private String preview(final Entry entry) {
        if (entry.getBlocks() == null) {
            return "";
        }
        return entry.getBlocks().stream()
                .sorted(Comparator.comparing(Block::getPosition))
                .map(b -> Boolean.TRUE.equals(b.getContent().getLocked()) ? "🔒" : b.getContent().getPlain())
                .filter(s -> s != null && !s.isBlank())
                .findFirst()
                .map(s -> s.length() > PREVIEW_LENGTH ? s.substring(0, PREVIEW_LENGTH) + "…" : s)
                .orElse("");
    }
}
```

(Неиспользуемый импорт `AbstractField` удалить. Если `TypedTextField.setValueChangeMode` недоступен, задать `valueChangeMode="LAZY"` в XML.)

- [ ] **Step 7: Меню и сообщения**

`menu.xml` — первым пунктом в `application`:

```xml
        <item view="Entry.list" title="msg://com.company.diary.view.entry/EntryListView.title"/>
```

Сообщения (en / ru):

```properties
com.company.diary.view.entry/EntryListView.title=Diary / Дневник
com.company.diary.view.entry/EntryDetailView.title=Entry / Запись
com.company.diary.view.entry/search=Search titles and open text / Поиск по заголовкам и открытому тексту
com.company.diary.view.entry/preview=Text / Текст
com.company.diary.view.entry/addBlock=Add block (Ctrl+Enter) / Добавить блок (Ctrl+Enter)
com.company.diary.view.entry/title.notEncrypted=Title is not encrypted / Заголовок не шифруется
com.company.diary.view.entry/block.hidden=Hidden / Скрыто
com.company.diary.view.entry/block.reveal=Open / Открыть
com.company.diary.view.entry/block.lost=Content lost after vault reset / Содержимое утрачено после сброса пароля
com.company.diary.view.entry/saved=Saved / Сохранено
com.company.diary.view.entry/notSavedLocked=Not saved: diary is locked / Не сохранено: дневник закрыт
```

(В `messages_en.properties` — английская часть, в `messages_ru.properties` — русская.)

- [ ] **Step 8: Тест проходит**

Run: `./gradlew test --tests '*EntryDetailViewUiTest'`
Expected: PASS.

- [ ] **Step 9: Весь набор**

Run: `./gradlew test`
Expected: PASS.

- [ ] **Step 10: Ручная проверка**

```bash
docker compose up -d diary-postgres
./gradlew bootRun
```

Открыть `http://localhost:8080`, войти `admin`/`admin`: меню «Дневник» → «Создать» → набрать два абзаца → замок на втором → задать секретный пароль → выйти из записи → в списке во втором блоке «🔒» → закрыть дневник кнопкой в шапке → открыть запись → «Скрыто» → «Открыть» → пароль → текст виден. Проверить в базе: `docker exec diary-postgres psql -U diary -c "select content_locked, content_plain is null as no_plain from block"`.

- [ ] **Step 11: Commit**

```bash
git add -A && git commit -m "Add entry list and block editor views"
```
