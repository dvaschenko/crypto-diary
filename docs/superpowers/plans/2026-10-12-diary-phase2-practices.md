# Дневник, этап 2: практики — план реализации

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Практики по шаблонам: встроенный набор (ru/en), свои шаблоны с флагом «общий» для всей установки, заполнение практики таблицей «строки × колонки», где каждая ячейка — отдельный блок с замком, и замок строки разом.

**Architecture:** Новые сущности `PracticeTemplate` → `PracticeColumn` (композиция). Практика — это `Entry` с `kind = PRACTICE` и ссылкой на шаблон; ячейки — `Block` с `type = CELL`, `rowIndex` и `column`. Вся логика замков этапа 1 (`VaultService`, `BlockSealingListener`, `pending`/`sealedText` в экране) переиспользуется без изменений. Права: JPQL на чтение (свои, общие, встроенные, и те, что использованы в моих записях) и предикаты на запись (только свои, встроенные — никому).

**Tech Stack:** Jmix 3.0.3 (Spring Boot 4.0.8, Vaadin 25.1, EclipseLink 5), Java 21, PostgreSQL 16, Testcontainers 2.0.5, JUnit 5, AssertJ.

**Spec:** `docs/superpowers/specs/2026-10-12-diary-design.md` (§3 сущности `PracticeTemplate`/`PracticeColumn`, встроенные практики; §5 «Практика», «Библиотека практик»; §6 права на шаблоны; §8 UI-тест «Разминка 30×3»).

## Global Constraints

- PostgreSQL везде, тесты через Testcontainers (`jdbc:tc:postgresql:16:///diary_test`).
- Колонки не удаляются физически, только архивируются (`archived`), чтобы старые записи не ломались.
- Править шаблон может только его автор; встроенные шаблоны не правит никто.
- Ответы на практики всегда личные: ячейки — блоки записи владельца, под теми же правилами строк, что и этап 1.
- Встроенные названия, описания и заголовки колонок — через файлы локализации ru и en по `code`.
- Все новые ключи сообщений — сразу в `messages_en.properties` и `messages_ru.properties`, набор ключей совпадает.
- Стиль кода как в этапе 1 (`final` у параметров, геттеры/сеттеры полностью, без Lombok).

## Уточнения к спеке (согласовать с пользователем)

1. **Удаление шаблона, который уже кто-то заполнял, превращается в архивирование.** Шаблон получает `archived = true`, исчезает из библиотеки, но остаётся читаемым для тех, у кого есть записи по нему. Неиспользованный шаблон удаляется по-настоящему. Иначе чужие заполненные практики потеряли бы колонки.
2. **Шаблон виден не только «свои / общие / встроенные», но и тот, по которому у меня есть запись** — иначе, если автор снимет флаг «общий», мои ответы останутся без колонок.
3. **Все ячейки практики создаются сразу при открытии** (в памяти; в базу уходят при первом сохранении). «Разминка» — это 90 блоков. Так замок строки всегда применим ко всем её ячейкам, а пустые ячейки не требуют отдельной логики.
4. **«Скопировать себе»** создаёт личный (не общий) шаблон с названием «<имя> (копия)» и колонками, в которых переведённые заголовки встроенного шаблона записаны текстом текущего языка.
5. Тест паритета ключей ru/en (спека §8 «Прочее») добавляется сейчас — он нужен с первого нового ключа.

## Review Focus

1. **Автор правит шаблон, по которому уже есть записи** (добавил колонку, заархивировал колонку): старая запись открывается, архивная колонка показывается со своими ответами, новая — пустыми ячейками. Тест — задача 5, `practiceAfterTemplateEditShowsOldAndNewColumns`.
2. **Автор снимает «общий» после того, как другой пользователь заполнил практику**: заполненная практика у другого открывается с колонками. Тест — задача 2, `usedTemplateStaysVisibleAfterUnshare`.
3. **Замок строки при закрытом дневнике**: показывается окно пароля, после ввода закрываются все ячейки строки, в базе только шифротекст. Тест — задача 5, `rowLockSealsAllCellsOfRow`.
4. **Шаблон без колонок или с нулём строк**: сохранить нельзя, понятная ошибка, а не пустая практика. Тест — задача 4, `templateWithoutColumnsRejected`.
5. **Свободное число строк** («Утренние страницы»): новая практика открывается с одной строкой, «+ строка» добавляет следующую, после повторного открытия строк столько же. Тест — задача 5, `freeRowsGrowAndPersist`.

---

## Карта файлов

```
src/main/java/com/company/diary/
  entity/PracticeTemplate.java, PracticeColumn.java       — новые сущности
  entity/Entry.java                                       — поле template
  entity/Block.java                                       — поля rowIndex, column
  practice/PracticeService.java                           — библиотека, копия, удаление/архив, названия, старт
  practice/PracticeTab.java                               — BUILT_IN / SHARED / MINE
  listener/PracticeTemplateListener.java                  — владелец, запрет builtIn, валидация
  security/DiaryOwnership.java                            — canWrite(PracticeTemplate/PracticeColumn)
  security/DiaryOwnRowsRole.java, DiaryUserRole.java      — политики для шаблонов
  view/practice/PracticeLibraryView.java (+xml)           — библиотека карточками
  view/practice/PracticeTemplateDetailView.java (+xml)    — редактор шаблона
  view/practice/ColumnEditor.java                         — строка колонки в редакторе
  view/entry/EntryDetailView.java (+xml)                  — режим таблицы для PRACTICE
  view/entry/PracticeGrid.java                            — таблица ячеек
  view/entry/BlockEditor.java                             — компактный режим и префикс id
  view/entry/EntryListView.java (+xml)                    — кнопка «Новая практика»
src/main/resources/com/company/diary/
  liquibase/changelog/040-practices.xml                   — схема + встроенные шаблоны
  messages_en.properties, messages_ru.properties, menu.xml
src/test/java/com/company/diary/
  practice/BuiltInPracticesTest.java, PracticeServiceTest.java
  security/PracticeSecurityTest.java
  i18n/MessagesParityTest.java
  view/PracticeUiTest.java, PracticeTemplateDetailViewUiTest.java
```

---

### Task 1: Сущности, схема, встроенные практики, паритет сообщений

**Files:**
- Create: `entity/PracticeTemplate.java`, `entity/PracticeColumn.java`, `liquibase/changelog/040-practices.xml`
- Modify: `entity/Entry.java` (поле `template`), `entity/Block.java` (поля `rowIndex`, `column`), оба файла сообщений
- Test: `src/test/java/com/company/diary/practice/BuiltInPracticesTest.java`, `src/test/java/com/company/diary/i18n/MessagesParityTest.java`

**Interfaces:**
- Produces:
  - `PracticeTemplate`: `id, version, owner (User, nullable), builtIn (Boolean), code (String), name (String), description (String), shared (Boolean), rowCount (Integer, nullable = свободно), archived (Boolean), columns (List<PracticeColumn>, @Composition, @OrderBy("position")), createdDate`.
  - `PracticeColumn`: `id, version, template (PracticeTemplate), position (Integer), code (String), title (String), hint (String), archived (Boolean)`.
  - `Entry.getTemplate()/setTemplate(PracticeTemplate)`; `Block.getRowIndex()/setRowIndex(Integer)`, `Block.getColumn()/setColumn(PracticeColumn)`.
  - Встроенные коды шаблонов: `warmup`, `morning-pages`, `gratitude`, `life-wheel`; коды колонок: `warmup.want`, `warmup.become`, `warmup.try`, `morning-pages.thoughts`, `gratitude.thanks`, `life-wheel.area`, `life-wheel.score`, `life-wheel.improve`.
  - Ключи сообщений: группа `com.company.diary.practice`, ключи `<code>.name`, `<code>.description` для шаблонов и `<column code>` (заголовок) и `<column code>.hint` для колонок.

- [ ] **Step 1: Тесты**

`BuiltInPracticesTest.java`:

```java
package com.company.diary.practice;

import com.company.diary.entity.PracticeColumn;
import com.company.diary.entity.PracticeTemplate;
import io.jmix.core.FetchPlan;
import io.jmix.core.UnconstrainedDataManager;
import io.jmix.core.security.SystemAuthenticator;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class BuiltInPracticesTest {

    @Autowired
    UnconstrainedDataManager dataManager;
    @Autowired
    SystemAuthenticator authenticator;

    private PracticeTemplate builtIn(String code) {
        return authenticator.withSystem(() -> dataManager.load(PracticeTemplate.class)
                .query("e.code = ?1 and e.builtIn = true", code)
                .fetchPlan(fp -> fp.addFetchPlan(FetchPlan.BASE).add("columns", FetchPlan.BASE))
                .one());
    }

    @Test
    void warmupIs30RowsWithThreeColumns() {
        PracticeTemplate warmup = builtIn("warmup");
        assertThat(warmup.getRowCount()).isEqualTo(30);
        assertThat(warmup.getOwner()).isNull();
        assertThat(warmup.getColumns()).extracting(PracticeColumn::getCode)
                .containsExactly("warmup.want", "warmup.become", "warmup.try");
    }

    @Test
    void allFourBuiltInsExist() {
        assertThat(builtIn("morning-pages").getRowCount()).isNull();
        assertThat(builtIn("gratitude").getRowCount()).isEqualTo(3);
        assertThat(builtIn("life-wheel").getRowCount()).isEqualTo(8);
        assertThat(builtIn("life-wheel").getColumns()).hasSize(3);
    }
}
```

`MessagesParityTest.java`:

```java
package com.company.diary.i18n;

import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;

class MessagesParityTest {

    private Properties load(String locale) throws Exception {
        Properties p = new Properties();
        try (InputStream in = getClass().getResourceAsStream(
                "/com/company/diary/messages_" + locale + ".properties")) {
            p.load(new InputStreamReader(in, StandardCharsets.UTF_8));
        }
        return p;
    }

    @Test
    void ruAndEnHaveSameKeys() throws Exception {
        assertThat(load("ru").stringPropertyNames()).isEqualTo(load("en").stringPropertyNames());
    }

    @Test
    void noEmptyValues() throws Exception {
        for (String locale : new String[]{"ru", "en"}) {
            Properties p = load(locale);
            assertThat(p.stringPropertyNames()).allSatisfy(k -> assertThat(p.getProperty(k)).isNotBlank());
        }
    }

    @Test
    void builtInPracticesTranslated() throws Exception {
        Properties ru = load("ru");
        for (String key : new String[]{"warmup.name", "morning-pages.name", "gratitude.name", "life-wheel.name",
                "warmup.want", "life-wheel.improve"}) {
            assertThat(ru.getProperty("com.company.diary.practice/" + key)).isNotBlank();
        }
    }
}
```

- [ ] **Step 2: Тесты падают**

Run: `./gradlew test --tests '*BuiltInPracticesTest' --tests '*MessagesParityTest'`
Expected: FAIL — compilation error (`PracticeTemplate` нет); после компиляции `builtInPracticesTranslated` — FAIL.

- [ ] **Step 3: `PracticeTemplate`**

```java
package com.company.diary.entity;

import io.jmix.core.DeletePolicy;
import io.jmix.core.entity.annotation.JmixGeneratedValue;
import io.jmix.core.entity.annotation.OnDelete;
import io.jmix.core.metamodel.annotation.Composition;
import io.jmix.core.metamodel.annotation.InstanceName;
import io.jmix.core.metamodel.annotation.JmixEntity;
import jakarta.persistence.*;
import org.springframework.data.annotation.CreatedDate;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@JmixEntity
@Table(name = "PRACTICE_TEMPLATE", indexes = {
        @Index(name = "IDX_PRACTICE_TEMPLATE_OWNER", columnList = "OWNER_ID")
})
@Entity
public class PracticeTemplate {

    @JmixGeneratedValue
    @Id
    @Column(name = "ID", nullable = false)
    private UUID id;

    @Version
    @Column(name = "VERSION", nullable = false)
    private Integer version;

    @JoinColumn(name = "OWNER_ID")
    @ManyToOne(fetch = FetchType.LAZY)
    private User owner;

    @Column(name = "BUILT_IN", nullable = false)
    private Boolean builtIn = false;

    @Column(name = "CODE", length = 64)
    private String code;

    @InstanceName
    @Column(name = "NAME")
    private String name;

    @Lob
    @Column(name = "DESCRIPTION")
    private String description;

    @Column(name = "SHARED", nullable = false)
    private Boolean shared = false;

    @Column(name = "ROW_COUNT")
    private Integer rowCount;

    @Column(name = "ARCHIVED", nullable = false)
    private Boolean archived = false;

    @OnDelete(DeletePolicy.CASCADE)
    @Composition
    @OrderBy("position")
    @OneToMany(mappedBy = "template")
    private List<PracticeColumn> columns;

    @CreatedDate
    @Column(name = "CREATED_DATE")
    private OffsetDateTime createdDate;

    // геттеры и сеттеры для всех полей, по образцу Entry
}
```

- [ ] **Step 4: `PracticeColumn`**

```java
package com.company.diary.entity;

import io.jmix.core.entity.annotation.JmixGeneratedValue;
import io.jmix.core.metamodel.annotation.InstanceName;
import io.jmix.core.metamodel.annotation.JmixEntity;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

@JmixEntity
@Table(name = "PRACTICE_COLUMN", indexes = {
        @Index(name = "IDX_PRACTICE_COLUMN_TEMPLATE", columnList = "TEMPLATE_ID")
})
@Entity
public class PracticeColumn {

    @JmixGeneratedValue
    @Id
    @Column(name = "ID", nullable = false)
    private UUID id;

    @Version
    @Column(name = "VERSION", nullable = false)
    private Integer version;

    @NotNull
    @JoinColumn(name = "TEMPLATE_ID", nullable = false)
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private PracticeTemplate template;

    @NotNull
    @Column(name = "POSITION_", nullable = false)
    private Integer position;

    @Column(name = "CODE", length = 64)
    private String code;

    @InstanceName
    @Column(name = "TITLE")
    private String title;

    @Column(name = "HINT")
    private String hint;

    @Column(name = "ARCHIVED", nullable = false)
    private Boolean archived = false;

    // геттеры и сеттеры для всех полей
}
```

- [ ] **Step 5: Поля в `Entry` и `Block`**

`Entry.java`:

```java
    @JoinColumn(name = "TEMPLATE_ID")
    @ManyToOne(fetch = FetchType.LAZY)
    private PracticeTemplate template;
    // + getTemplate/setTemplate
```

`Block.java`:

```java
    @Column(name = "ROW_INDEX")
    private Integer rowIndex;

    @JoinColumn(name = "COLUMN_ID")
    @ManyToOne(fetch = FetchType.LAZY)
    private PracticeColumn column;
    // + геттеры/сеттеры
```

- [ ] **Step 6: Liquibase `040-practices.xml`**

```xml
<?xml version="1.0" encoding="UTF-8"?>
<databaseChangeLog
        xmlns="http://www.liquibase.org/xml/ns/dbchangelog"
        xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
        xsi:schemaLocation="http://www.liquibase.org/xml/ns/dbchangelog
                      http://www.liquibase.org/xml/ns/dbchangelog/dbchangelog-latest.xsd"
        logicalFilePath="com/company/diary/liquibase/changelog/040-practices.xml">

    <changeSet id="1" author="diary">
        <createTable tableName="PRACTICE_TEMPLATE">
            <column name="ID" type="UUID"><constraints primaryKey="true" nullable="false"/></column>
            <column name="VERSION" type="INT"><constraints nullable="false"/></column>
            <column name="OWNER_ID" type="UUID"/>
            <column name="BUILT_IN" type="BOOLEAN" defaultValueBoolean="false"><constraints nullable="false"/></column>
            <column name="CODE" type="VARCHAR(64)"/>
            <column name="NAME" type="VARCHAR(255)"/>
            <column name="DESCRIPTION" type="TEXT"/>
            <column name="SHARED" type="BOOLEAN" defaultValueBoolean="false"><constraints nullable="false"/></column>
            <column name="ROW_COUNT" type="INT"/>
            <column name="ARCHIVED" type="BOOLEAN" defaultValueBoolean="false"><constraints nullable="false"/></column>
            <column name="CREATED_DATE" type="TIMESTAMP WITH TIME ZONE"/>
        </createTable>
        <addForeignKeyConstraint baseTableName="PRACTICE_TEMPLATE" baseColumnNames="OWNER_ID"
                                 constraintName="FK_PRACTICE_TEMPLATE_ON_OWNER" referencedTableName="USER_"
                                 referencedColumnNames="ID" onDelete="CASCADE"/>
        <createIndex tableName="PRACTICE_TEMPLATE" indexName="IDX_PRACTICE_TEMPLATE_OWNER">
            <column name="OWNER_ID"/>
        </createIndex>
        <sql>
            ALTER TABLE PRACTICE_TEMPLATE ADD CONSTRAINT CK_PRACTICE_TEMPLATE_BUILTIN CHECK (
                (BUILT_IN AND OWNER_ID IS NULL AND CODE IS NOT NULL)
                OR (NOT BUILT_IN AND OWNER_ID IS NOT NULL)
            );
            ALTER TABLE PRACTICE_TEMPLATE ADD CONSTRAINT CK_PRACTICE_TEMPLATE_ROWS CHECK (ROW_COUNT IS NULL OR ROW_COUNT > 0)
        </sql>

        <createTable tableName="PRACTICE_COLUMN">
            <column name="ID" type="UUID"><constraints primaryKey="true" nullable="false"/></column>
            <column name="VERSION" type="INT"><constraints nullable="false"/></column>
            <column name="TEMPLATE_ID" type="UUID"><constraints nullable="false"/></column>
            <column name="POSITION_" type="INT"><constraints nullable="false"/></column>
            <column name="CODE" type="VARCHAR(64)"/>
            <column name="TITLE" type="VARCHAR(255)"/>
            <column name="HINT" type="VARCHAR(255)"/>
            <column name="ARCHIVED" type="BOOLEAN" defaultValueBoolean="false"><constraints nullable="false"/></column>
        </createTable>
        <addForeignKeyConstraint baseTableName="PRACTICE_COLUMN" baseColumnNames="TEMPLATE_ID"
                                 constraintName="FK_PRACTICE_COLUMN_ON_TEMPLATE" referencedTableName="PRACTICE_TEMPLATE"
                                 referencedColumnNames="ID" onDelete="CASCADE"/>
        <createIndex tableName="PRACTICE_COLUMN" indexName="IDX_PRACTICE_COLUMN_TEMPLATE">
            <column name="TEMPLATE_ID"/>
        </createIndex>

        <addColumn tableName="ENTRY">
            <column name="TEMPLATE_ID" type="UUID"/>
        </addColumn>
        <addForeignKeyConstraint baseTableName="ENTRY" baseColumnNames="TEMPLATE_ID"
                                 constraintName="FK_ENTRY_ON_TEMPLATE" referencedTableName="PRACTICE_TEMPLATE"
                                 referencedColumnNames="ID"/>
        <addColumn tableName="BLOCK">
            <column name="ROW_INDEX" type="INT"/>
            <column name="COLUMN_ID" type="UUID"/>
        </addColumn>
        <addForeignKeyConstraint baseTableName="BLOCK" baseColumnNames="COLUMN_ID"
                                 constraintName="FK_BLOCK_ON_COLUMN" referencedTableName="PRACTICE_COLUMN"
                                 referencedColumnNames="ID"/>
    </changeSet>

    <!-- Built-in practices. Names and column titles come from messages by code. -->
    <changeSet id="2" author="diary">
        <insert tableName="PRACTICE_TEMPLATE">
            <column name="ID" value="7b0e2c4a-1111-4a00-9000-000000000001"/>
            <column name="VERSION" value="1"/>
            <column name="BUILT_IN" valueBoolean="true"/>
            <column name="CODE" value="warmup"/>
            <column name="SHARED" valueBoolean="false"/>
            <column name="ROW_COUNT" valueNumeric="30"/>
            <column name="ARCHIVED" valueBoolean="false"/>
        </insert>
        <insert tableName="PRACTICE_TEMPLATE">
            <column name="ID" value="7b0e2c4a-1111-4a00-9000-000000000002"/>
            <column name="VERSION" value="1"/>
            <column name="BUILT_IN" valueBoolean="true"/>
            <column name="CODE" value="morning-pages"/>
            <column name="SHARED" valueBoolean="false"/>
            <column name="ARCHIVED" valueBoolean="false"/>
        </insert>
        <insert tableName="PRACTICE_TEMPLATE">
            <column name="ID" value="7b0e2c4a-1111-4a00-9000-000000000003"/>
            <column name="VERSION" value="1"/>
            <column name="BUILT_IN" valueBoolean="true"/>
            <column name="CODE" value="gratitude"/>
            <column name="SHARED" valueBoolean="false"/>
            <column name="ROW_COUNT" valueNumeric="3"/>
            <column name="ARCHIVED" valueBoolean="false"/>
        </insert>
        <insert tableName="PRACTICE_TEMPLATE">
            <column name="ID" value="7b0e2c4a-1111-4a00-9000-000000000004"/>
            <column name="VERSION" value="1"/>
            <column name="BUILT_IN" valueBoolean="true"/>
            <column name="CODE" value="life-wheel"/>
            <column name="SHARED" valueBoolean="false"/>
            <column name="ROW_COUNT" valueNumeric="8"/>
            <column name="ARCHIVED" valueBoolean="false"/>
        </insert>
        <!-- columns: id suffix = template number + column number -->
        <insert tableName="PRACTICE_COLUMN">
            <column name="ID" value="7b0e2c4a-2222-4a00-9000-000000000101"/>
            <column name="VERSION" value="1"/>
            <column name="TEMPLATE_ID" value="7b0e2c4a-1111-4a00-9000-000000000001"/>
            <column name="POSITION_" valueNumeric="0"/>
            <column name="CODE" value="warmup.want"/>
            <column name="ARCHIVED" valueBoolean="false"/>
        </insert>
        <insert tableName="PRACTICE_COLUMN">
            <column name="ID" value="7b0e2c4a-2222-4a00-9000-000000000102"/>
            <column name="VERSION" value="1"/>
            <column name="TEMPLATE_ID" value="7b0e2c4a-1111-4a00-9000-000000000001"/>
            <column name="POSITION_" valueNumeric="1"/>
            <column name="CODE" value="warmup.become"/>
            <column name="ARCHIVED" valueBoolean="false"/>
        </insert>
        <insert tableName="PRACTICE_COLUMN">
            <column name="ID" value="7b0e2c4a-2222-4a00-9000-000000000103"/>
            <column name="VERSION" value="1"/>
            <column name="TEMPLATE_ID" value="7b0e2c4a-1111-4a00-9000-000000000001"/>
            <column name="POSITION_" valueNumeric="2"/>
            <column name="CODE" value="warmup.try"/>
            <column name="ARCHIVED" valueBoolean="false"/>
        </insert>
        <insert tableName="PRACTICE_COLUMN">
            <column name="ID" value="7b0e2c4a-2222-4a00-9000-000000000201"/>
            <column name="VERSION" value="1"/>
            <column name="TEMPLATE_ID" value="7b0e2c4a-1111-4a00-9000-000000000002"/>
            <column name="POSITION_" valueNumeric="0"/>
            <column name="CODE" value="morning-pages.thoughts"/>
            <column name="ARCHIVED" valueBoolean="false"/>
        </insert>
        <insert tableName="PRACTICE_COLUMN">
            <column name="ID" value="7b0e2c4a-2222-4a00-9000-000000000301"/>
            <column name="VERSION" value="1"/>
            <column name="TEMPLATE_ID" value="7b0e2c4a-1111-4a00-9000-000000000003"/>
            <column name="POSITION_" valueNumeric="0"/>
            <column name="CODE" value="gratitude.thanks"/>
            <column name="ARCHIVED" valueBoolean="false"/>
        </insert>
        <insert tableName="PRACTICE_COLUMN">
            <column name="ID" value="7b0e2c4a-2222-4a00-9000-000000000401"/>
            <column name="VERSION" value="1"/>
            <column name="TEMPLATE_ID" value="7b0e2c4a-1111-4a00-9000-000000000004"/>
            <column name="POSITION_" valueNumeric="0"/>
            <column name="CODE" value="life-wheel.area"/>
            <column name="ARCHIVED" valueBoolean="false"/>
        </insert>
        <insert tableName="PRACTICE_COLUMN">
            <column name="ID" value="7b0e2c4a-2222-4a00-9000-000000000402"/>
            <column name="VERSION" value="1"/>
            <column name="TEMPLATE_ID" value="7b0e2c4a-1111-4a00-9000-000000000004"/>
            <column name="POSITION_" valueNumeric="1"/>
            <column name="CODE" value="life-wheel.score"/>
            <column name="ARCHIVED" valueBoolean="false"/>
        </insert>
        <insert tableName="PRACTICE_COLUMN">
            <column name="ID" value="7b0e2c4a-2222-4a00-9000-000000000403"/>
            <column name="VERSION" value="1"/>
            <column name="TEMPLATE_ID" value="7b0e2c4a-1111-4a00-9000-000000000004"/>
            <column name="POSITION_" valueNumeric="2"/>
            <column name="CODE" value="life-wheel.improve"/>
            <column name="ARCHIVED" valueBoolean="false"/>
        </insert>
    </changeSet>

</databaseChangeLog>
```

- [ ] **Step 7: Сообщения** (en / ru)

```properties
com.company.diary.practice/warmup.name=Warm-up before scenarios / Разминка перед сценариями
com.company.diary.practice/warmup.description=30 quick lines: what you want, who you want to become, what you want to try. Don't think too long. / 30 быстрых строк: чего хочу, кем хочу стать, что хочу попробовать. Не думайте долго.
com.company.diary.practice/warmup.want=I want / Я хочу
com.company.diary.practice/warmup.want.hint=…to have, to do, to feel / …иметь, делать, чувствовать
com.company.diary.practice/warmup.become=I want to become / Я хочу стать
com.company.diary.practice/warmup.become.hint=…a person who / …человеком, который
com.company.diary.practice/warmup.try=I want to try / Я хочу попробовать
com.company.diary.practice/warmup.try.hint=…at least once / …хотя бы раз
com.company.diary.practice/morning-pages.name=Morning pages / Утренние страницы
com.company.diary.practice/morning-pages.description=Write whatever comes to mind, without editing. Add lines as you go. / Пишите всё, что приходит в голову, не редактируя. Добавляйте строки по ходу.
com.company.diary.practice/morning-pages.thoughts=Thoughts / Мысли
com.company.diary.practice/morning-pages.thoughts.hint=Just keep writing / Просто продолжайте писать
com.company.diary.practice/gratitude.name=Gratitude journal / Дневник благодарности
com.company.diary.practice/gratitude.description=Three things you are grateful for today. / Три вещи, за которые вы благодарны сегодня.
com.company.diary.practice/gratitude.thanks=What I'm grateful for today / За что я благодарен сегодня
com.company.diary.practice/gratitude.thanks.hint=Something small counts too / Мелочи тоже считаются
com.company.diary.practice/life-wheel.name=Wheel of life / Колесо баланса
com.company.diary.practice/life-wheel.description=Rate 8 areas of your life from 1 to 10 and note what to improve. / Оцените 8 сфер жизни от 1 до 10 и отметьте, что улучшить.
com.company.diary.practice/life-wheel.area=Area / Сфера
com.company.diary.practice/life-wheel.area.hint=Health, work, family… / Здоровье, работа, семья…
com.company.diary.practice/life-wheel.score=Score 1–10 / Оценка 1–10
com.company.diary.practice/life-wheel.score.hint=1 to 10 / от 1 до 10
com.company.diary.practice/life-wheel.improve=What to improve / Что улучшить
com.company.diary.practice/life-wheel.improve.hint=One small step / Один маленький шаг
```

Плюс ключи сущностей `com.company.diary.entity/PracticeTemplate=...`, `...PracticeTemplate.<attr>`, `...PracticeColumn.<attr>`, `...Entry.template`, `...Block.rowIndex`, `...Block.column` в обоих файлах. (В файлах — по одному значению: английское в `_en`, русское в `_ru`.)

- [ ] **Step 8: Тесты проходят**

Run: `./gradlew test --tests '*BuiltInPracticesTest' --tests '*MessagesParityTest'`
Expected: PASS (5 тестов).

- [ ] **Step 9: Commit**

```bash
git add -A && git commit -m "Add practice templates, columns and built-in practices"
```

---

### Task 2: Права на шаблоны

**Files:**
- Create: `listener/PracticeTemplateListener.java`
- Modify: `security/DiaryOwnership.java`, `security/DiaryOwnRowsRole.java`, `security/DiaryUserRole.java`
- Test: `src/test/java/com/company/diary/security/PracticeSecurityTest.java`

**Interfaces:**
- Consumes: `PracticeTemplate`, `PracticeColumn`, `Entry.template` (задача 1); `DiaryTestUsers.create/removeAll` (этап 1).
- Produces:
  - `DiaryOwnership.canWrite(PracticeTemplate)`, `DiaryOwnership.canWrite(PracticeColumn)`.
  - Видимость шаблона для чтения: `builtIn` или `shared` или свой или использованный в моей записи; колонки — по видимости шаблона.
  - `PracticeTemplateListener`: на новом шаблоне ставит `owner = текущий пользователь`; запрещает `builtIn = true` у шаблона с владельцем (CHECK в базе дублирует).
  - View id для задач 6–7: `PracticeTemplate.library`, `PracticeTemplate.detail`; menu id `PracticeTemplate.library`.

- [ ] **Step 1: Тест**

```java
package com.company.diary.security;

import com.company.diary.entity.Entry;
import com.company.diary.entity.PracticeColumn;
import com.company.diary.entity.PracticeTemplate;
import com.company.diary.entity.EntryKind;
import com.company.diary.test_support.DiaryTestUsers;
import io.jmix.core.DataManager;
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

import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
class PracticeSecurityTest {

    static final String PREFIX = "tpl-sec-";

    @Autowired
    DataManager dataManager;
    @Autowired
    UnconstrainedDataManager unconstrained;
    @Autowired
    SystemAuthenticator authenticator;
    @Autowired
    DiaryTestUsers users;
    @Autowired
    JdbcTemplate jdbc;

    String alice = PREFIX + "alice";
    String bob = PREFIX + "bob";

    @BeforeEach
    void setUp() {
        users.create(alice, DiaryUserRole.CODE, DiaryOwnRowsRole.CODE);
        users.create(bob, DiaryUserRole.CODE, DiaryOwnRowsRole.CODE);
    }

    @AfterEach
    void tearDown() {
        jdbc.update("delete from ENTRY where OWNER_ID in (select ID from USER_ where USERNAME like ?)", PREFIX + "%");
        jdbc.update("delete from PRACTICE_TEMPLATE where OWNER_ID in (select ID from USER_ where USERNAME like ?)",
                PREFIX + "%");
        users.removeAll(PREFIX);
    }

    private UUID template(String user, String name, boolean shared) {
        return authenticator.withUser(user, () -> {
            PracticeTemplate t = dataManager.create(PracticeTemplate.class);
            t.setName(name);
            t.setShared(shared);
            t.setRowCount(2);
            PracticeColumn c = dataManager.create(PracticeColumn.class);
            c.setTemplate(t);
            c.setPosition(0);
            c.setTitle("col");
            dataManager.save(t, c);
            return t.getId();
        });
    }

    private boolean visible(String user, UUID templateId) {
        return authenticator.withUser(user, () ->
                dataManager.load(PracticeTemplate.class).id(templateId).optional().isPresent());
    }

    @Test
    void ownerIsSetOnCreate() {
        UUID id = template(alice, "mine", false);
        UUID owner = jdbc.queryForObject("select OWNER_ID from PRACTICE_TEMPLATE where ID = ?", UUID.class, id);
        UUID aliceId = jdbc.queryForObject("select ID from USER_ where USERNAME = ?", UUID.class, alice);
        assertThat(owner).isEqualTo(aliceId);
    }

    @Test
    void privateHiddenSharedAndBuiltInVisible() {
        UUID priv = template(alice, "private", false);
        UUID shared = template(alice, "shared", true);
        assertThat(visible(bob, priv)).isFalse();
        assertThat(visible(bob, shared)).isTrue();
        assertThat(authenticator.withUser(bob, () -> dataManager.load(PracticeTemplate.class)
                .query("e.builtIn = true").list())).hasSize(4);
    }

    @Test
    void otherUserCannotEditOrDeleteSharedTemplate() {
        UUID shared = template(alice, "shared", true);
        PracticeTemplate t = authenticator.withSystem(() -> unconstrained.load(PracticeTemplate.class).id(shared)
                .fetchPlan(fp -> fp.addFetchPlan(FetchPlan.BASE).add("columns", FetchPlan.BASE)).one());
        t.setName("hacked");
        assertThatThrownBy(() -> authenticator.withUser(bob, () -> dataManager.save(t)));
        PracticeColumn col = t.getColumns().get(0);
        col.setTitle("hacked");
        assertThatThrownBy(() -> authenticator.withUser(bob, () -> dataManager.save(col)));
        assertThatThrownBy(() -> authenticator.withUser(bob, () -> {
            dataManager.remove(t);
            return null;
        }));
        assertThat(jdbc.queryForObject("select NAME from PRACTICE_TEMPLATE where ID = ?", String.class, shared))
                .isEqualTo("shared");
    }

    @Test
    void nobodyEditsBuiltIn() {
        PracticeTemplate warmup = authenticator.withSystem(() -> unconstrained.load(PracticeTemplate.class)
                .query("e.code = 'warmup'").one());
        warmup.setRowCount(1);
        assertThatThrownBy(() -> authenticator.withUser(alice, () -> dataManager.save(warmup)));
        assertThat(jdbc.queryForObject("select ROW_COUNT from PRACTICE_TEMPLATE where CODE = 'warmup'",
                Integer.class)).isEqualTo(30);
    }

    @Test
    void usedTemplateStaysVisibleAfterUnshare() {
        UUID shared = template(alice, "shared", true);
        authenticator.withUser(bob, () -> {
            Entry e = dataManager.create(Entry.class);
            e.setEntryDate(LocalDate.now());
            e.setKind(EntryKind.PRACTICE);
            e.setTemplate(dataManager.load(PracticeTemplate.class).id(shared).one());
            return dataManager.save(e);
        });
        jdbc.update("update PRACTICE_TEMPLATE set SHARED = false where ID = ?", shared);

        assertThat(visible(bob, shared)).isTrue();
        assertThat(authenticator.withUser(bob, () -> dataManager.load(PracticeColumn.class)
                .query("e.template.id = ?1", shared).list())).hasSize(1);
    }
}
```

- [ ] **Step 2: Тест падает**

Run: `./gradlew test --tests '*PracticeSecurityTest'`
Expected: FAIL — нет прав на `PracticeTemplate` у `diary-user`, владелец не ставится.

- [ ] **Step 3: `DiaryUserRole`** — добавить:

```java
    @EntityPolicy(entityClass = PracticeTemplate.class, actions = EntityPolicyAction.ALL)
    @EntityAttributePolicy(entityClass = PracticeTemplate.class, attributes = "*",
            action = EntityAttributePolicyAction.MODIFY)
    void practiceTemplate();

    @EntityPolicy(entityClass = PracticeColumn.class, actions = EntityPolicyAction.ALL)
    @EntityAttributePolicy(entityClass = PracticeColumn.class, attributes = "*",
            action = EntityAttributePolicyAction.MODIFY)
    void practiceColumn();
```

и расширить `views()`:

```java
    @ViewPolicy(viewIds = {"Entry.list", "Entry.detail", "PracticeTemplate.library", "PracticeTemplate.detail"})
    @MenuPolicy(menuIds = {"Entry.list", "PracticeTemplate.library"})
    void views();
```

- [ ] **Step 4: `DiaryOwnRowsRole`** — добавить:

```java
    String TEMPLATE_VISIBLE = "({E}.builtIn = true or {E}.shared = true or {E}.owner.id = :current_user_id"
            + " or exists (select x from Entry x where x.template = {E} and x.owner.id = :current_user_id))";

    @JpqlRowLevelPolicy(entityClass = PracticeTemplate.class, where = TEMPLATE_VISIBLE)
    void templateRead();

    @JpqlRowLevelPolicy(entityClass = PracticeColumn.class,
            where = "({E}.template.builtIn = true or {E}.template.shared = true"
                    + " or {E}.template.owner.id = :current_user_id"
                    + " or exists (select x from Entry x where x.template = {E}.template"
                    + " and x.owner.id = :current_user_id))")
    void columnRead();

    @PredicateRowLevelPolicy(entityClass = PracticeTemplate.class,
            actions = {RowLevelPolicyAction.CREATE, RowLevelPolicyAction.UPDATE, RowLevelPolicyAction.DELETE})
    default RowLevelBiPredicate<PracticeTemplate, ApplicationContext> templateWrite() {
        return (t, context) -> context.getBean(DiaryOwnership.class).canWrite(t);
    }

    @PredicateRowLevelPolicy(entityClass = PracticeColumn.class,
            actions = {RowLevelPolicyAction.CREATE, RowLevelPolicyAction.UPDATE, RowLevelPolicyAction.DELETE})
    default RowLevelBiPredicate<PracticeColumn, ApplicationContext> columnWrite() {
        return (c, context) -> context.getBean(DiaryOwnership.class).canWrite(c);
    }
```

(Если JPQL-политика с `exists` и `{E}` в подзапросе не транслируется — заменить на `{E}.id in (select x.template.id from Entry x where x.owner.id = :current_user_id)`.)

- [ ] **Step 5: `DiaryOwnership`** — добавить:

```java
    public boolean canWrite(final PracticeTemplate template) {
        if (Boolean.TRUE.equals(template.getBuiltIn())) {
            return false;
        }
        UUID me = currentUserId();
        if (!entityStates.isNew(template)) {
            List<Map<String, Object>> rows = jdbc.queryForList(
                    "select OWNER_ID, BUILT_IN from PRACTICE_TEMPLATE where ID = ?", template.getId());
            if (!rows.isEmpty()) {
                Map<String, Object> row = rows.get(0);
                if (Boolean.TRUE.equals(row.get("BUILT_IN")) || !me.equals(row.get("OWNER_ID"))) {
                    return false;
                }
            }
        }
        return template.getOwner() == null || Objects.equals(template.getOwner().getId(), me);
    }

    public boolean canWrite(final PracticeColumn column) {
        if (!entityStates.isNew(column)) {
            List<UUID> templateIds = jdbc.queryForList(
                    "select TEMPLATE_ID from PRACTICE_COLUMN where ID = ?", UUID.class, column.getId());
            if (!templateIds.isEmpty() && !canWriteStoredTemplate(templateIds.get(0))) {
                return false;
            }
        }
        PracticeTemplate template = column.getTemplate();
        if (template == null) {
            return true;
        }
        List<UUID> stored = jdbc.queryForList("select ID from PRACTICE_TEMPLATE where ID = ?", UUID.class,
                template.getId());
        return stored.isEmpty() ? canWrite(template) : canWriteStoredTemplate(template.getId());
    }

    private boolean canWriteStoredTemplate(final UUID templateId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "select OWNER_ID, BUILT_IN from PRACTICE_TEMPLATE where ID = ?", templateId);
        return !rows.isEmpty() && !Boolean.TRUE.equals(rows.get(0).get("BUILT_IN"))
                && currentUserId().equals(rows.get(0).get("OWNER_ID"));
    }
```

(Импорты: `java.util.Map`, сущности.)

- [ ] **Step 6: `PracticeTemplateListener`**

```java
package com.company.diary.listener;

import com.company.diary.entity.PracticeTemplate;
import com.company.diary.entity.User;
import io.jmix.core.event.EntityChangedEvent;
import io.jmix.core.event.EntitySavingEvent;
import io.jmix.core.security.CurrentAuthentication;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * User templates belong to their author; built-in templates come only from migrations.
 */
@Component
public class PracticeTemplateListener {

    private final CurrentAuthentication currentAuthentication;

    public PracticeTemplateListener(final CurrentAuthentication currentAuthentication) {
        this.currentAuthentication = currentAuthentication;
    }

    @EventListener
    public void onTemplateSaving(final EntitySavingEvent<PracticeTemplate> event) {
        PracticeTemplate template = event.getEntity();
        if (event.isNewEntity() && template.getOwner() == null && !Boolean.TRUE.equals(template.getBuiltIn())) {
            template.setOwner((User) currentAuthentication.getUser());
        }
    }

    @EventListener
    public void onTemplateChanged(final EntityChangedEvent<PracticeTemplate> event) {
        if (event.getType() == EntityChangedEvent.Type.UPDATED
                && (event.getChanges().isChanged("owner") || event.getChanges().isChanged("builtIn"))) {
            throw new IllegalStateException("Template owner and built-in flag cannot be changed");
        }
    }
}
```

- [ ] **Step 7: Тест проходит, весь набор зелёный**

Run: `./gradlew test --tests '*PracticeSecurityTest'` → PASS (5). Затем `./gradlew test` → PASS.

- [ ] **Step 8: Commit**

```bash
git add -A && git commit -m "Secure practice templates: own, shared, built-in, used"
```

---

### Task 3: PracticeService — библиотека, названия, копия, удаление

**Files:**
- Create: `practice/PracticeTab.java`, `practice/PracticeService.java`
- Test: `src/test/java/com/company/diary/practice/PracticeServiceTest.java`

**Interfaces:**
- Consumes: сущности задачи 1, права задачи 2.
- Produces:
  - `enum PracticeTab { BUILT_IN, SHARED, MINE }`
  - `PracticeService`:
    - `List<PracticeTemplate> library(PracticeTab tab)` — не архивные, с колонками (фетч-план `columns`, `owner` с `_instance_name`); `SHARED` — общие чужие; `MINE` — свои (общие и личные).
    - `String displayName(PracticeTemplate t)`, `String description(PracticeTemplate t)` — для встроенных из сообщений по `code`, иначе поля.
    - `String columnTitle(PracticeColumn c)`, `String columnHint(PracticeColumn c)` — аналогично (`<code>` и `<code>.hint`).
    - `List<PracticeColumn> activeColumns(PracticeTemplate t)` — не архивные, по `position`.
    - `PracticeTemplate copyToMine(PracticeTemplate source)` — сохранённая личная копия.
    - `boolean deleteOrArchive(PracticeTemplate t)` — `true`, если удалён; `false`, если заархивирован (есть записи по нему).

- [ ] **Step 1: Тест**

```java
package com.company.diary.practice;

import com.company.diary.entity.Entry;
import com.company.diary.entity.EntryKind;
import com.company.diary.entity.PracticeColumn;
import com.company.diary.entity.PracticeTemplate;
import com.company.diary.security.DiaryOwnRowsRole;
import com.company.diary.security.DiaryUserRole;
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
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class PracticeServiceTest {

    static final String PREFIX = "practice-svc-";

    @Autowired
    PracticeService practiceService;
    @Autowired
    DataManager dataManager;
    @Autowired
    SystemAuthenticator authenticator;
    @Autowired
    DiaryTestUsers users;
    @Autowired
    JdbcTemplate jdbc;

    String alice = PREFIX + "alice";
    String bob = PREFIX + "bob";

    @BeforeEach
    void setUp() {
        users.create(alice, DiaryUserRole.CODE, DiaryOwnRowsRole.CODE);
        users.create(bob, DiaryUserRole.CODE, DiaryOwnRowsRole.CODE);
    }

    @AfterEach
    void tearDown() {
        jdbc.update("delete from ENTRY where OWNER_ID in (select ID from USER_ where USERNAME like ?)", PREFIX + "%");
        jdbc.update("delete from PRACTICE_TEMPLATE where OWNER_ID in (select ID from USER_ where USERNAME like ?)",
                PREFIX + "%");
        users.removeAll(PREFIX);
    }

    private PracticeTemplate template(String user, String name, boolean shared) {
        return authenticator.withUser(user, () -> {
            PracticeTemplate t = dataManager.create(PracticeTemplate.class);
            t.setName(name);
            t.setShared(shared);
            PracticeColumn c = dataManager.create(PracticeColumn.class);
            c.setTemplate(t);
            c.setPosition(0);
            c.setTitle("Колонка");
            c.setHint("подсказка");
            dataManager.save(t, c);
            return t;
        });
    }

    @Test
    void tabsSplitLibrary() {
        template(alice, "alice-shared", true);
        template(alice, "alice-private", false);
        template(bob, "bob-own", false);
        authenticator.withUser(bob, () -> {
            assertThat(practiceService.library(PracticeTab.BUILT_IN)).hasSize(4);
            assertThat(practiceService.library(PracticeTab.SHARED)).extracting(PracticeTemplate::getName)
                    .containsExactly("alice-shared");
            assertThat(practiceService.library(PracticeTab.MINE)).extracting(PracticeTemplate::getName)
                    .containsExactly("bob-own");
            return null;
        });
    }

    @Test
    void builtInNamesAreTranslated() {
        authenticator.withUser(alice, () -> {
            PracticeTemplate warmup = practiceService.library(PracticeTab.BUILT_IN).stream()
                    .filter(t -> "warmup".equals(t.getCode())).findFirst().orElseThrow();
            assertThat(practiceService.displayName(warmup)).isNotBlank().isNotEqualTo("warmup");
            assertThat(practiceService.activeColumns(warmup)).extracting(practiceService::columnTitle)
                    .doesNotContainNull().doesNotHaveDuplicates().hasSize(3);
            return null;
        });
    }

    @Test
    void copyToMineCreatesPrivateCopyWithColumns() {
        authenticator.withUser(bob, () -> {
            PracticeTemplate warmup = practiceService.library(PracticeTab.BUILT_IN).stream()
                    .filter(t -> "warmup".equals(t.getCode())).findFirst().orElseThrow();
            PracticeTemplate copy = practiceService.copyToMine(warmup);
            assertThat(copy.getBuiltIn()).isFalse();
            assertThat(copy.getShared()).isFalse();
            assertThat(copy.getRowCount()).isEqualTo(30);
            assertThat(practiceService.library(PracticeTab.MINE)).singleElement().satisfies(t -> {
                assertThat(t.getName()).endsWith(")");
                assertThat(practiceService.activeColumns(t)).extracting(PracticeColumn::getTitle)
                        .doesNotContainNull().hasSize(3);
            });
            return null;
        });
    }

    @Test
    void unusedTemplateIsDeletedUsedOneArchived() {
        PracticeTemplate unused = template(alice, "unused", true);
        PracticeTemplate used = template(alice, "used", true);
        authenticator.withUser(bob, () -> {
            Entry e = dataManager.create(Entry.class);
            e.setEntryDate(LocalDate.now());
            e.setKind(EntryKind.PRACTICE);
            e.setTemplate(dataManager.load(PracticeTemplate.class).id(used.getId()).one());
            return dataManager.save(e);
        });
        authenticator.withUser(alice, () -> {
            assertThat(practiceService.deleteOrArchive(unused)).isTrue();
            assertThat(practiceService.deleteOrArchive(
                    dataManager.load(PracticeTemplate.class).id(used.getId()).one())).isFalse();
            assertThat(practiceService.library(PracticeTab.MINE)).isEmpty();
            return null;
        });
        assertThat(jdbc.queryForObject("select count(*) from PRACTICE_TEMPLATE where ID = ?", Integer.class,
                unused.getId())).isZero();
        assertThat(authenticator.withUser(bob, () ->
                dataManager.load(PracticeTemplate.class).id(used.getId()).optional())).isPresent();
    }
}
```

- [ ] **Step 2: Тест падает**

Run: `./gradlew test --tests '*PracticeServiceTest'`
Expected: FAIL — compilation error.

- [ ] **Step 3: Реализация**

```java
package com.company.diary.practice;

public enum PracticeTab {
    BUILT_IN, SHARED, MINE
}
```

```java
package com.company.diary.practice;

import com.company.diary.entity.PracticeColumn;
import com.company.diary.entity.PracticeTemplate;
import com.company.diary.entity.User;
import io.jmix.core.DataManager;
import io.jmix.core.FetchPlan;
import io.jmix.core.Messages;
import io.jmix.core.SaveContext;
import io.jmix.core.security.CurrentAuthentication;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.List;

/**
 * The practice library: built-in, shared and own templates.
 */
@Service
public class PracticeService {

    private static final String MESSAGES = "com.company.diary.practice";

    private final DataManager dataManager;
    private final Messages messages;
    private final CurrentAuthentication currentAuthentication;
    private final JdbcTemplate jdbc;

    public PracticeService(final DataManager dataManager, final Messages messages,
                           final CurrentAuthentication currentAuthentication, final JdbcTemplate jdbc) {
        this.dataManager = dataManager;
        this.messages = messages;
        this.currentAuthentication = currentAuthentication;
        this.jdbc = jdbc;
    }

    public List<PracticeTemplate> library(final PracticeTab tab) {
        String where = switch (tab) {
            case BUILT_IN -> "e.builtIn = true";
            case SHARED -> "e.shared = true and e.builtIn = false and e.owner.id <> :me";
            case MINE -> "e.builtIn = false and e.owner.id = :me";
        };
        var loader = dataManager.load(PracticeTemplate.class)
                .query("select e from PracticeTemplate e where e.archived = false and " + where
                        + " order by e.createdDate, e.code");
        if (tab != PracticeTab.BUILT_IN) {
            loader = loader.parameter("me", currentUser().getId());
        }
        return loader
                .fetchPlan(fp -> fp.addFetchPlan(FetchPlan.BASE)
                        .add("columns", FetchPlan.BASE)
                        .add("owner", FetchPlan.INSTANCE_NAME))
                .list();
    }

    public String displayName(final PracticeTemplate template) {
        return Boolean.TRUE.equals(template.getBuiltIn())
                ? messages.getMessage(MESSAGES, template.getCode() + ".name")
                : template.getName();
    }

    public String description(final PracticeTemplate template) {
        return Boolean.TRUE.equals(template.getBuiltIn())
                ? messages.getMessage(MESSAGES, template.getCode() + ".description")
                : template.getDescription();
    }

    public String columnTitle(final PracticeColumn column) {
        return column.getCode() != null ? messages.getMessage(MESSAGES, column.getCode()) : column.getTitle();
    }

    public String columnHint(final PracticeColumn column) {
        return column.getCode() != null ? messages.getMessage(MESSAGES, column.getCode() + ".hint")
                : column.getHint();
    }

    public List<PracticeColumn> activeColumns(final PracticeTemplate template) {
        return template.getColumns() == null ? List.of() : template.getColumns().stream()
                .filter(c -> !Boolean.TRUE.equals(c.getArchived()))
                .sorted(Comparator.comparing(PracticeColumn::getPosition))
                .toList();
    }

    public PracticeTemplate copyToMine(final PracticeTemplate source) {
        PracticeTemplate copy = dataManager.create(PracticeTemplate.class);
        copy.setName(messages.formatMessage(MESSAGES, "copyName", displayName(source)));
        copy.setDescription(description(source));
        copy.setRowCount(source.getRowCount());
        copy.setShared(false);
        SaveContext context = new SaveContext().saving(copy);
        int position = 0;
        for (PracticeColumn sourceColumn : activeColumns(source)) {
            PracticeColumn column = dataManager.create(PracticeColumn.class);
            column.setTemplate(copy);
            column.setPosition(position++);
            column.setTitle(columnTitle(sourceColumn));
            column.setHint(columnHint(sourceColumn));
            context.saving(column);
        }
        return dataManager.save(context).get(copy);
    }

    public boolean deleteOrArchive(final PracticeTemplate template) {
        Integer uses = jdbc.queryForObject("select count(*) from ENTRY where TEMPLATE_ID = ?", Integer.class,
                template.getId());
        PracticeTemplate fresh = dataManager.load(PracticeTemplate.class).id(template.getId()).one();
        if (uses != null && uses > 0) {
            fresh.setArchived(true);
            fresh.setShared(false);
            dataManager.save(fresh);
            return false;
        }
        dataManager.remove(fresh);
        return true;
    }

    private User currentUser() {
        return (User) currentAuthentication.getUser();
    }
}
```

Сообщения: `com.company.diary.practice/copyName=%s (copy)` / `%s (копия)`.

Важно для `deleteOrArchive`: `fresh.setShared(false)` архивного шаблона не мешает тем, кто им пользуется, — видимость через `exists (… Entry x where x.template = {E} …)` из задачи 2.

- [ ] **Step 4: Тест проходит**

Run: `./gradlew test --tests '*PracticeServiceTest'`
Expected: PASS (4).

- [ ] **Step 5: Commit**

```bash
git add -A && git commit -m "Add practice library service: tabs, names, copy, delete or archive"
```

---

### Task 4: Проверка шаблона перед сохранением

**Files:**
- Modify: `listener/PracticeTemplateListener.java`
- Test: `src/test/java/com/company/diary/practice/PracticeTemplateValidationTest.java`

**Interfaces:**
- Consumes: `PracticeTemplateListener` (задача 2).
- Produces: сохранение пользовательского шаблона без имени, без активных колонок или с `rowCount <= 0` бросает `PracticeTemplateInvalidException(String messageKey)` с ключом `template.noName` / `template.noColumns` / `template.badRows` (группа `com.company.diary.practice`). Используется редактором в задаче 7.

- [ ] **Step 1: Тест**

```java
package com.company.diary.practice;

import com.company.diary.entity.PracticeColumn;
import com.company.diary.entity.PracticeTemplate;
import com.company.diary.security.DiaryOwnRowsRole;
import com.company.diary.security.DiaryUserRole;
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

import static org.assertj.core.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
class PracticeTemplateValidationTest {

    static final String PREFIX = "tpl-valid-";

    @Autowired
    DataManager dataManager;
    @Autowired
    SystemAuthenticator authenticator;
    @Autowired
    DiaryTestUsers users;
    @Autowired
    JdbcTemplate jdbc;

    String user = PREFIX + "u";

    @BeforeEach
    void setUp() {
        users.create(user, DiaryUserRole.CODE, DiaryOwnRowsRole.CODE);
    }

    @AfterEach
    void tearDown() {
        jdbc.update("delete from PRACTICE_TEMPLATE where OWNER_ID in (select ID from USER_ where USERNAME like ?)",
                PREFIX + "%");
        users.removeAll(PREFIX);
    }

    @Test
    void templateWithoutColumnsRejected() {
        assertThatThrownBy(() -> authenticator.withUser(user, () -> {
            PracticeTemplate t = dataManager.create(PracticeTemplate.class);
            t.setName("empty");
            return dataManager.save(t);
        })).hasStackTraceContaining("template.noColumns");
    }

    @Test
    void zeroRowsRejected() {
        assertThatThrownBy(() -> authenticator.withUser(user, () -> {
            PracticeTemplate t = dataManager.create(PracticeTemplate.class);
            t.setName("zero");
            t.setRowCount(0);
            PracticeColumn c = dataManager.create(PracticeColumn.class);
            c.setTemplate(t);
            c.setPosition(0);
            c.setTitle("c");
            return dataManager.save(t, c);
        })).hasStackTraceContaining("template.badRows");
    }

    @Test
    void blankNameRejected() {
        assertThatThrownBy(() -> authenticator.withUser(user, () -> {
            PracticeTemplate t = dataManager.create(PracticeTemplate.class);
            t.setName("  ");
            PracticeColumn c = dataManager.create(PracticeColumn.class);
            c.setTemplate(t);
            c.setPosition(0);
            c.setTitle("c");
            return dataManager.save(t, c);
        })).hasStackTraceContaining("template.noName");
    }
}
```

- [ ] **Step 2: Тест падает**

Run: `./gradlew test --tests '*PracticeTemplateValidationTest'`
Expected: FAIL — шаблоны сохраняются (кроме `rowCount = 0`, который ловит CHECK базы — но без нашего ключа).

- [ ] **Step 3: Реализация**

`practice/PracticeTemplateInvalidException.java`:

```java
package com.company.diary.practice;

/**
 * A user template that cannot be saved; {@link #getMessageKey()} is a key in
 * the {@code com.company.diary.practice} message group.
 */
public class PracticeTemplateInvalidException extends RuntimeException {

    private final String messageKey;

    public PracticeTemplateInvalidException(final String messageKey) {
        super("Invalid practice template: " + messageKey);
        this.messageKey = messageKey;
    }

    public String getMessageKey() {
        return messageKey;
    }
}
```

В `PracticeTemplateListener` добавить проверку в транзакции, когда известны и шаблон, и колонки (колонки сохраняются в том же `SaveContext`, поэтому проверяем по базе после записи всех строк — в `EntityChangedEvent`, он срабатывает до коммита):

```java
    private final JdbcTemplate jdbc;
    // в конструктор добавить JdbcTemplate jdbc

    @EventListener
    public void onTemplateChanged(final EntityChangedEvent<PracticeTemplate> event) {
        if (event.getType() == EntityChangedEvent.Type.UPDATED
                && (event.getChanges().isChanged("owner") || event.getChanges().isChanged("builtIn"))) {
            throw new IllegalStateException("Template owner and built-in flag cannot be changed");
        }
        if (event.getType() != EntityChangedEvent.Type.DELETED) {
            validate((java.util.UUID) event.getEntityId().getValue());
        }
    }

    @EventListener
    public void onColumnChanged(final EntityChangedEvent<PracticeColumn> event) {
        if (event.getType() != EntityChangedEvent.Type.DELETED) {
            java.util.UUID templateId = jdbc.queryForObject(
                    "select TEMPLATE_ID from PRACTICE_COLUMN where ID = ?", java.util.UUID.class,
                    event.getEntityId().getValue());
            validate(templateId);
        }
    }

    private void validate(final java.util.UUID templateId) {
        Map<String, Object> t = jdbc.queryForMap(
                "select NAME, ROW_COUNT, BUILT_IN from PRACTICE_TEMPLATE where ID = ?", templateId);
        if (Boolean.TRUE.equals(t.get("BUILT_IN"))) {
            return;
        }
        Object name = t.get("NAME");
        if (name == null || name.toString().isBlank()) {
            throw new PracticeTemplateInvalidException("template.noName");
        }
        Object rows = t.get("ROW_COUNT");
        if (rows != null && ((Number) rows).intValue() <= 0) {
            throw new PracticeTemplateInvalidException("template.badRows");
        }
        Integer columns = jdbc.queryForObject(
                "select count(*) from PRACTICE_COLUMN where TEMPLATE_ID = ? and ARCHIVED = false",
                Integer.class, templateId);
        if (columns == null || columns == 0) {
            throw new PracticeTemplateInvalidException("template.noColumns");
        }
    }
```

Проверка `rowCount` в Java должна сработать до CHECK базы: CHECK срабатывает на `INSERT` при flush — если тест `zeroRowsRejected` получит ошибку базы вместо нашего ключа, проверять `rowCount` дополнительно в `onTemplateSaving` (`EntitySavingEvent`, до записи). Сообщения (en/ru): `template.noName=Give the practice a name / Дайте практике название`, `template.noColumns=Add at least one column / Добавьте хотя бы одну колонку`, `template.badRows=Number of rows must be at least 1, or leave it empty / Строк должно быть не меньше одной, или оставьте поле пустым`.

- [ ] **Step 4: Тест проходит, набор зелёный**

Run: `./gradlew test --tests '*PracticeTemplateValidationTest'` → PASS (3); `./gradlew test` → PASS (тесты задач 2–3 создают валидные шаблоны).

- [ ] **Step 5: Commit**

```bash
git add -A && git commit -m "Validate practice templates: name, columns, rows"
```

---

### Task 5: Заполнение практики таблицей

**Files:**
- Create: `view/entry/PracticeGrid.java`
- Modify: `view/entry/BlockEditor.java` (компактный режим, префикс id), `view/entry/EntryDetailView.java`, `view/entry/entry-detail-view.xml`, сообщения
- Test: `src/test/java/com/company/diary/view/PracticeUiTest.java`

**Interfaces:**
- Consumes: `PracticeService.activeColumns/columnTitle/columnHint/displayName` (задача 3); `VaultService`, `VaultDialogs` (этап 1); `EntryDetailView.Callbacks` уже реализует `textChanged/toggleLock/reveal`.
- Produces:
  - `BlockEditor(Block, String hidden, String reveal, String lost, Callbacks, String idPrefix, boolean compact)` — компактный: без «выше/ниже/удалить»; id компонентов `<idPrefix>-text|-hidden|-reveal|-lock`. Старый конструктор оставляет `idPrefix = "block-" + position`, `compact = false`.
  - id ячеек: `cell-<row>-<columnPosition>`; id замка строки: `row-<row>-lock`; кнопка `addRowButton`.
  - Режим экрана выбирается по `entry.kind`: `FREE` — блоки, `PRACTICE` — `PracticeGrid`.
  - `EntryDetailView.lockRow(int row)` — public для тестов.
  - Навигация «заполнить практику»: `viewNavigators.detailView(this, Entry.class).newEntity().withInitializer(e -> { e.setKind(PRACTICE); e.setTemplate(t); e.setTitle(displayName(t)); })` — используется в задаче 6.

- [ ] **Step 1: UI-тест**

```java
package com.company.diary.view;

import com.company.diary.DiaryApplication;
import com.company.diary.entity.Block;
import com.company.diary.entity.Entry;
import com.company.diary.entity.EntryKind;
import com.company.diary.entity.PracticeColumn;
import com.company.diary.entity.PracticeTemplate;
import com.company.diary.vault.VaultService;
import com.company.diary.view.entry.EntryDetailView;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.textfield.TextArea;
import io.jmix.core.DataManager;
import io.jmix.core.FetchPlan;
import io.jmix.core.security.SystemAuthenticator;
import io.jmix.flowui.ViewNavigators;
import io.jmix.flowui.component.UiComponentUtils;
import io.jmix.flowui.testassist.FlowuiTestAssistConfiguration;
import io.jmix.flowui.testassist.UiTest;
import io.jmix.flowui.testassist.UiTestUtils;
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
class PracticeUiTest {

    @Autowired
    DataManager dataManager;
    @Autowired
    ViewNavigators viewNavigators;
    @Autowired
    VaultService vaultService;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    SystemAuthenticator authenticator;

    @BeforeEach
    void setUp() {
        authenticator.begin("admin");
        if (!vaultService.hasVault()) {
            vaultService.setup("pw".toCharArray());
        }
        vaultService.lock();
    }

    @AfterEach
    void tearDown() {
        vaultService.lock();
        jdbc.update("delete from ENTRY where TITLE like 'practice-ui-%'");
        jdbc.update("delete from PRACTICE_TEMPLATE where NAME like 'practice-ui-%'");
        authenticator.end();
    }

    private PracticeTemplate builtIn(String code) {
        return dataManager.load(PracticeTemplate.class).query("e.code = ?1", code)
                .fetchPlan(fp -> fp.addFetchPlan(FetchPlan.BASE).add("columns", FetchPlan.BASE)).one();
    }

    private EntryDetailView startPractice(PracticeTemplate template, String title) {
        viewNavigators.detailView(UiTestUtils.getCurrentView(), Entry.class)
                .newEntity()
                .withInitializer(e -> {
                    e.setKind(EntryKind.PRACTICE);
                    e.setTemplate(template);
                    e.setTitle(title);
                })
                .navigate();
        return UiTestUtils.getCurrentView();
    }

    private EntryDetailView reopen(EntryDetailView view) {
        Entry saved = dataManager.load(Entry.class).id(view.getEditedEntity().getId()).one();
        viewNavigators.detailView(UiTestUtils.getCurrentView(), Entry.class).editEntity(saved).navigate();
        return UiTestUtils.getCurrentView();
    }

    private boolean has(Component view, String id) {
        return UiComponentUtils.findComponent(view, id).isPresent();
    }

    @Test
    void warmupOpensAs30By3() {
        EntryDetailView view = startPractice(builtIn("warmup"), "practice-ui-warmup");
        assertThat(has(view, "cell-29-2-text")).isTrue();
        assertThat(has(view, "cell-30-0-text")).isFalse();
        assertThat(has(view, "cell-0-3-text")).isFalse();
        assertThat(has(view, "addRowButton") && UiTestUtils.getComponent(view, "addRowButton").isVisible())
                .isFalse();
    }

    @Test
    void rowLockSealsAllCellsOfRow() {
        EntryDetailView view = startPractice(builtIn("warmup"), "practice-ui-lock");
        ((TextArea) UiTestUtils.getComponent(view, "cell-0-0-text")).setValue("хочу море");
        ((TextArea) UiTestUtils.getComponent(view, "cell-0-1-text")).setValue("стать спокойнее");

        view.lockRow(0); // vault closed → dialog
        vaultService.unlock("pw".toCharArray());
        view.lockRow(0);

        assertThat(jdbc.queryForObject("""
                select count(*) from BLOCK b join ENTRY e on e.ID = b.ENTRY_ID
                where e.TITLE = 'practice-ui-lock' and b.ROW_INDEX = 0
                  and (b.CONTENT_LOCKED = false or b.CONTENT_PLAIN is not null)""", Integer.class)).isZero();
        assertThat(jdbc.queryForObject("""
                select count(*) from BLOCK b join ENTRY e on e.ID = b.ENTRY_ID
                where e.TITLE = 'practice-ui-lock' and b.ROW_INDEX = 0""", Integer.class)).isEqualTo(3);
    }

    @Test
    void freeRowsGrowAndPersist() {
        EntryDetailView view = startPractice(builtIn("morning-pages"), "practice-ui-free");
        assertThat(has(view, "cell-0-0-text")).isTrue();
        assertThat(has(view, "cell-1-0-text")).isFalse();
        Button addRow = UiTestUtils.getComponent(view, "addRowButton");
        addRow.click();
        ((TextArea) UiTestUtils.getComponent(view, "cell-1-0-text")).setValue("вторая мысль");

        EntryDetailView reopened = reopen(view);
        assertThat(((TextArea) UiTestUtils.getComponent(reopened, "cell-1-0-text")).getValue())
                .isEqualTo("вторая мысль");
        assertThat(has(reopened, "cell-2-0-text")).isFalse();
    }

    @Test
    void practiceAfterTemplateEditShowsOldAndNewColumns() {
        PracticeTemplate t = dataManager.create(PracticeTemplate.class);
        t.setName("practice-ui-tpl");
        t.setRowCount(1);
        PracticeColumn first = dataManager.create(PracticeColumn.class);
        first.setTemplate(t);
        first.setPosition(0);
        first.setTitle("first");
        dataManager.save(t, first);
        PracticeTemplate loaded = dataManager.load(PracticeTemplate.class).id(t.getId())
                .fetchPlan(fp -> fp.addFetchPlan(FetchPlan.BASE).add("columns", FetchPlan.BASE)).one();
        EntryDetailView view = startPractice(loaded, "practice-ui-edit");
        ((TextArea) UiTestUtils.getComponent(view, "cell-0-0-text")).setValue("старый ответ");

        // author archives the first column and adds a second one
        jdbc.update("update PRACTICE_COLUMN set ARCHIVED = true where ID = ?", first.getId());
        PracticeColumn second = dataManager.create(PracticeColumn.class);
        second.setTemplate(dataManager.load(PracticeTemplate.class).id(t.getId()).one());
        second.setPosition(1);
        second.setTitle("second");
        dataManager.save(second);

        EntryDetailView reopened = reopen(view);
        assertThat(((TextArea) UiTestUtils.getComponent(reopened, "cell-0-0-text")).getValue())
                .isEqualTo("старый ответ");
        assertThat(has(reopened, "cell-0-1-text")).isTrue();
    }
}
```

Правило показа колонок, которое закрепляет последний тест: в таблице показываются активные колонки шаблона **плюс** архивные колонки, у которых в этой записи есть непустые ответы. Индекс колонки в id — её `position`.

- [ ] **Step 2: Тест падает**

Run: `./gradlew test --tests '*PracticeUiTest'`
Expected: FAIL — нет ячеек `cell-…` (экран рисует обычные блоки).

- [ ] **Step 3: `BlockEditor` — компактный режим**

Добавить второй конструктор и поле `idPrefix`:

```java
    private final String idPrefix;

    public BlockEditor(final Block block, final String hiddenLabel, final String revealLabel,
                       final String lostLabel, final Callbacks callbacks) {
        this(block, hiddenLabel, revealLabel, lostLabel, callbacks, "block-" + block.getPosition(), false);
    }

    public BlockEditor(final Block block, final String hiddenLabel, final String revealLabel,
                       final String lostLabel, final Callbacks callbacks,
                       final String idPrefix, final boolean compact) {
        this.block = block;
        this.idPrefix = idPrefix;
        // … прежнее тело конструктора …
        // в конце, вместо add(text, hidden, reveal, lock, up, down, delete):
        if (compact) {
            add(text, hidden, reveal, lock);
        } else {
            add(text, hidden, reveal, lock, up, down, delete);
        }
    }

    public void setPlaceholder(final String placeholder) {
        text.setPlaceholder(placeholder == null ? "" : placeholder);
    }
```

`assignIds()` использует `idPrefix` вместо `"block-" + block.getPosition()` (у удаления — `idPrefix + "-delete"`).

- [ ] **Step 4: `PracticeGrid`**

```java
package com.company.diary.view.entry;

import com.company.diary.entity.Block;
import com.company.diary.entity.PracticeColumn;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.IntConsumer;

/**
 * Practice as a table: one row per rowIndex, one cell (a BlockEditor) per column,
 * plus a lock button for the whole row.
 */
public class PracticeGrid extends VerticalLayout {

    public PracticeGrid(final List<PracticeColumn> columns, final int rows,
                        final Map<String, Block> cells,
                        final Function<PracticeColumn, String> title,
                        final Function<PracticeColumn, String> hint,
                        final Function<Block, BlockEditor> editorFactory,
                        final IntConsumer lockRow,
                        final Function<Integer, Boolean> rowLocked) {
        setPadding(false);
        setSpacing(false);
        setWidthFull();

        HorizontalLayout header = new HorizontalLayout();
        header.setWidthFull();
        for (PracticeColumn column : columns) {
            Span span = new Span(title.apply(column));
            span.getStyle().set("font-weight", "600");
            header.add(span);
            header.setFlexGrow(1, span);
        }
        header.add(new Span()); // place over the row-lock column
        add(header);

        for (int row = 0; row < rows; row++) {
            HorizontalLayout line = new HorizontalLayout();
            line.setWidthFull();
            line.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.START);
            for (PracticeColumn column : columns) {
                Block cell = cells.get(key(row, column));
                BlockEditor editor = editorFactory.apply(cell);
                editor.setPlaceholder(hint.apply(column));
                line.add(editor);
                line.setFlexGrow(1, editor);
            }
            int r = row;
            Button lock = new Button(Boolean.TRUE.equals(rowLocked.apply(row))
                    ? VaadinIcon.LOCK.create() : VaadinIcon.UNLOCK.create(), e -> lockRow.accept(r));
            lock.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
            lock.setId("row-" + row + "-lock");
            line.add(lock);
            add(line);
        }
    }

    public static String key(final int row, final PracticeColumn column) {
        return row + ":" + column.getId();
    }
}
```

- [ ] **Step 5: `EntryDetailView` — режим практики**

1. В XML: внутри `<instance id="entryDc">` в `fetchPlan` добавить `<property name="template" fetchPlan="_base"><property name="columns" fetchPlan="_base"/></property>` и у `blocks` — `<property name="column" fetchPlan="_base"/>`; в `<hbox id="detailActions">` после `addBlockButton` — `<button id="addRowButton" text="msg://addRow" icon="PLUS" visible="false"/>`.

2. В классе:

```java
    @ViewComponent
    private JmixButton addBlockButton;
    @ViewComponent
    private JmixButton addRowButton;
    @Autowired
    private PracticeService practiceService;

    private boolean isPractice() {
        return getEditedEntity().getKind() == EntryKind.PRACTICE && getEditedEntity().getTemplate() != null;
    }
```

`onReady`:

```java
    @Subscribe
    public void onReady(final ReadyEvent event) {
        if (isPractice()) {
            addBlockButton.setVisible(false);
            addRowButton.setVisible(getEditedEntity().getTemplate().getRowCount() == null);
            ensureCells(practiceRows());
        } else if (blocksDc.getItems().isEmpty()) {
            addBlock();
            return;
        }
        rebuildEditors();
        Shortcuts.addShortcutListener(blocksBox, this::addBlock, Key.ENTER, KeyModifier.CONTROL)
                .listenOn(blocksBox);
    }
```

(`addBlock()` в конце вызывает `rebuildEditors()`, поэтому ветка FREE с пустой записью выходит раньше; Ctrl+Enter для практики не нужен — для FREE регистрировать shortcut и в ветке `addBlock()` до `return`.)

Колонки, строки и ячейки:

```java
    /** Active columns plus archived ones that still hold answers in this entry. */
    private List<PracticeColumn> practiceColumns() {
        PracticeTemplate template = getEditedEntity().getTemplate();
        Set<UUID> answered = blocksDc.getItems().stream()
                .filter(b -> b.getColumn() != null && hasContent(b))
                .map(b -> b.getColumn().getId())
                .collect(Collectors.toSet());
        return template.getColumns().stream()
                .filter(c -> !Boolean.TRUE.equals(c.getArchived()) || answered.contains(c.getId()))
                .sorted(Comparator.comparing(PracticeColumn::getPosition))
                .toList();
    }

    private static boolean hasContent(final Block b) {
        return Boolean.TRUE.equals(b.getContent().getLocked())
                || (b.getContent().getPlain() != null && !b.getContent().getPlain().isBlank());
    }

    private int practiceRows() {
        Integer fixed = getEditedEntity().getTemplate().getRowCount();
        int used = blocksDc.getItems().stream().map(Block::getRowIndex).filter(Objects::nonNull)
                .max(Integer::compare).map(i -> i + 1).orElse(1);
        return fixed != null ? fixed : used;
    }

    private Map<String, Block> cellsByKey() {
        Map<String, Block> cells = new HashMap<>();
        for (Block b : blocksDc.getItems()) {
            if (b.getColumn() != null && b.getRowIndex() != null) {
                cells.put(b.getRowIndex() + ":" + b.getColumn().getId(), b);
            }
        }
        return cells;
    }

    private void ensureCells(final int rows) {
        Map<String, Block> cells = cellsByKey();
        for (int row = 0; row < rows; row++) {
            for (PracticeColumn column : practiceColumns()) {
                if (!cells.containsKey(PracticeGrid.key(row, column))) {
                    Block cell = dataContext.create(Block.class);
                    cell.setEntry(getEditedEntity());
                    cell.setType(BlockType.CELL);
                    cell.setRowIndex(row);
                    cell.setColumn(column);
                    cell.setPosition(row * 1000 + column.getPosition());
                    blocksDc.getMutableItems().add(cell);
                }
            }
        }
    }

    @Subscribe(id = "addRowButton", subject = "clickListener")
    public void onAddRowButtonClick(final ClickEvent<JmixButton> event) {
        ensureCells(practiceRows() + 1);
        saveNow();
        rebuildEditors();
    }
```

`rebuildEditors()` — две ветки:

```java
    private void rebuildEditors() {
        blocksBox.removeAll();
        editors.clear();
        if (isPractice()) {
            List<PracticeColumn> columns = practiceColumns();
            blocksBox.add(new PracticeGrid(columns, practiceRows(), cellsByKey(),
                    practiceService::columnTitle, practiceService::columnHint,
                    cell -> createEditor(cell, "cell-" + cell.getRowIndex() + "-" + cell.getColumn().getPosition(),
                            true),
                    this::lockRow, this::isRowLocked));
            return;
        }
        for (Block block : sortedBlocks()) {
            blocksBox.add(createEditor(block, "block-" + block.getPosition(), false));
        }
    }

    private BlockEditor createEditor(final Block block, final String idPrefix, final boolean compact) {
        BlockEditor editor = new BlockEditor(block,
                messageBundle.getMessage("block.hidden"),
                messageBundle.getMessage("block.reveal"),
                messageBundle.getMessage("block.lost"), this, idPrefix, compact);
        String known = pending.containsKey(block.getId()) ? pending.get(block.getId())
                : sealedText.get(block.getId());
        if (known != null && vaultService.isUnlocked()) {
            editor.showRevealed(known);
        }
        editors.add(editor);
        return editor;
    }
```

Замок строки:

```java
    private List<Block> rowCells(final int row) {
        return blocksDc.getItems().stream()
                .filter(b -> b.getRowIndex() != null && b.getRowIndex() == row)
                .toList();
    }

    private boolean isRowLocked(final int row) {
        List<Block> cells = rowCells(row);
        return !cells.isEmpty() && cells.stream().allMatch(b -> Boolean.TRUE.equals(b.getContent().getLocked()));
    }

    /** Locks every cell of the row, or unlocks all of them if the row is already locked. Public for UI tests. */
    public void lockRow(final int row) {
        vaultDialogs.ensureUnlocked(() -> {
            boolean lock = !isRowLocked(row);
            for (Block cell : rowCells(row)) {
                boolean locked = Boolean.TRUE.equals(cell.getContent().getLocked());
                if (lock && !locked) {
                    String plain = cell.getContent().getPlain() == null ? "" : cell.getContent().getPlain();
                    vaultService.seal(cell.getContent(), plain, vaultService.blockAad(cell));
                    sealedText.put(cell.getId(), plain);
                } else if (!lock && locked) {
                    String plain = pending.containsKey(cell.getId()) ? pending.remove(cell.getId())
                            : sealedText.containsKey(cell.getId()) ? sealedText.get(cell.getId())
                            : vaultService.reveal(cell.getContent(), vaultService.blockAad(cell));
                    cell.getContent().setLocked(false);
                    cell.getContent().setCipher(null);
                    cell.getContent().setNonce(null);
                    cell.getContent().setPlain(plain);
                    sealedText.remove(cell.getId());
                }
            }
            saveNow();
            rebuildEditors();
        });
    }
```

Перед замком строки текст из открытых ячеек должен быть в `plain`: открытые ячейки при вводе сразу пишут `plain` (`textChanged`), так что это уже так.

`move`/`remove` для практики не вызываются (компактные редакторы без этих кнопок).

`onInitEntity` не трогает `kind`, если он уже задан инициализатором навигации:

```java
    @Subscribe
    public void onInitEntity(final InitEntityEvent<Entry> event) {
        Entry entry = event.getEntity();
        if (entry.getEntryDate() == null) {
            entry.setEntryDate(LocalDate.now());
        }
        if (entry.getTemplate() == null) {
            entry.setKind(EntryKind.FREE);
        }
    }
```

(`InitEntityEvent` срабатывает до `withInitializer`? — проверить; если инициализатор срабатывает раньше, условие защищает `PRACTICE`; если позже — инициализатор перезапишет `kind`. Оба порядка дают верный результат.)

Сообщения (en/ru): `com.company.diary.view.entry/addRow=Add row / Добавить строку`.

- [ ] **Step 6: Тест проходит**

Run: `./gradlew test --tests '*PracticeUiTest'`
Expected: PASS (4). Затем `./gradlew test --tests '*EntryDetailViewUiTest'` → PASS (обычные записи не сломаны).

- [ ] **Step 7: Commit**

```bash
git add -A && git commit -m "Fill practices as a table with per-cell and per-row locks"
```

---

### Task 6: Библиотека практик и «Новая практика» в списке

**Files:**
- Create: `view/practice/PracticeLibraryView.java`, `view/practice/practice-library-view.xml`
- Modify: `menu.xml`, `view/entry/entry-list-view.xml`, `view/entry/EntryListView.java`, сообщения
- Test: `src/test/java/com/company/diary/view/PracticeLibraryUiTest.java`

**Interfaces:**
- Consumes: `PracticeService.library/displayName/description/activeColumns/columnTitle/copyToMine/deleteOrArchive` (задача 3), `PracticeTab`.
- Produces: экран `PracticeTemplate.library` (route `practices`), вкладки с id `tabBuiltIn`, `tabShared`, `tabMine`; карточки с id `card-<templateId>`, кнопки `fill-<templateId>`, `copy-<templateId>`, `edit-<templateId>`, `delete-<templateId>`; кнопка `createTemplateButton`. В списке записей кнопка `newPracticeButton` ведёт в библиотеку.

- [ ] **Step 1: UI-тест**

```java
package com.company.diary.view;

import com.company.diary.DiaryApplication;
import com.company.diary.entity.EntryKind;
import com.company.diary.entity.PracticeTemplate;
import com.company.diary.view.entry.EntryDetailView;
import com.company.diary.view.entry.EntryListView;
import com.company.diary.view.practice.PracticeLibraryView;
import com.vaadin.flow.component.button.Button;
import io.jmix.core.DataManager;
import io.jmix.core.security.SystemAuthenticator;
import io.jmix.flowui.ViewNavigators;
import io.jmix.flowui.testassist.FlowuiTestAssistConfiguration;
import io.jmix.flowui.testassist.UiTest;
import io.jmix.flowui.testassist.UiTestUtils;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

@UiTest
@SpringBootTest(classes = {DiaryApplication.class, FlowuiTestAssistConfiguration.class})
@ActiveProfiles("test")
class PracticeLibraryUiTest {

    @Autowired
    ViewNavigators viewNavigators;
    @Autowired
    DataManager dataManager;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    SystemAuthenticator authenticator;

    @BeforeEach
    void setUp() {
        authenticator.begin("admin");
    }

    @AfterEach
    void tearDown() {
        jdbc.update("delete from ENTRY where TEMPLATE_ID is not null and OWNER_ID = "
                + "(select ID from USER_ where USERNAME = 'admin')");
        jdbc.update("delete from PRACTICE_TEMPLATE where OWNER_ID = (select ID from USER_ where USERNAME = 'admin')");
        authenticator.end();
    }

    private PracticeTemplate warmup() {
        return dataManager.load(PracticeTemplate.class).query("e.code = 'warmup'").one();
    }

    @Test
    void newPracticeFromListOpensLibrary() {
        viewNavigators.view(UiTestUtils.getCurrentView(), EntryListView.class).navigate();
        Button newPractice = UiTestUtils.getComponent(UiTestUtils.getCurrentView(), "newPracticeButton");
        newPractice.click();
        assertThat((Object) UiTestUtils.getCurrentView()).isInstanceOf(PracticeLibraryView.class);
    }

    @Test
    void fillOpensPracticeEntry() {
        viewNavigators.view(UiTestUtils.getCurrentView(), PracticeLibraryView.class).navigate();
        PracticeLibraryView library = UiTestUtils.getCurrentView();
        Button fill = UiTestUtils.getComponent(library, "fill-" + warmup().getId());
        fill.click();

        EntryDetailView detail = UiTestUtils.getCurrentView();
        assertThat(detail.getEditedEntity().getKind()).isEqualTo(EntryKind.PRACTICE);
        assertThat(detail.getEditedEntity().getTemplate().getId()).isEqualTo(warmup().getId());
        assertThat(detail.getEditedEntity().getTitle()).isNotBlank();
    }

    @Test
    void copyAppearsInMineTab() {
        viewNavigators.view(UiTestUtils.getCurrentView(), PracticeLibraryView.class).navigate();
        PracticeLibraryView library = UiTestUtils.getCurrentView();
        Button copy = UiTestUtils.getComponent(library, "copy-" + warmup().getId());
        copy.click();

        library.showTab(com.company.diary.practice.PracticeTab.MINE);
        PracticeTemplate mine = dataManager.load(PracticeTemplate.class)
                .query("e.owner.username = 'admin' and e.builtIn = false").one();
        assertThat(UiTestUtils.getComponent(library, "card-" + mine.getId()).isVisible()).isTrue();
    }
}
```

- [ ] **Step 2: Тест падает**

Run: `./gradlew test --tests '*PracticeLibraryUiTest'`
Expected: FAIL — compilation error (`PracticeLibraryView` нет).

- [ ] **Step 3: `practice-library-view.xml`**

```xml
<?xml version="1.0" encoding="UTF-8" standalone="no"?>
<view xmlns="http://jmix.io/schema/flowui/view"
      title="msg://PracticeLibraryView.title">
    <layout>
        <hbox width="100%" alignItems="CENTER">
            <tabs id="tabs">
                <tab id="tabBuiltIn" label="msg://tab.builtIn"/>
                <tab id="tabShared" label="msg://tab.shared"/>
                <tab id="tabMine" label="msg://tab.mine"/>
            </tabs>
            <button id="createTemplateButton" text="msg://createTemplate" icon="PLUS"/>
        </hbox>
        <div id="cards" width="100%"
             classNames="practice-cards"/>
    </layout>
</view>
```

(CSS для `practice-cards` — в `themes/diary-aura/diary.css`: `display: grid; grid-template-columns: repeat(auto-fill, minmax(18rem, 1fr)); gap: var(--lumo-space-m);` и `.practice-card { border: 1px solid var(--lumo-contrast-10pct); border-radius: var(--lumo-border-radius-l); padding: var(--lumo-space-m); }`.)

- [ ] **Step 4: `PracticeLibraryView`**

```java
package com.company.diary.view.practice;

import com.company.diary.entity.Entry;
import com.company.diary.entity.EntryKind;
import com.company.diary.entity.PracticeTemplate;
import com.company.diary.entity.User;
import com.company.diary.practice.PracticeService;
import com.company.diary.practice.PracticeTab;
import com.company.diary.view.main.MainView;
import com.vaadin.flow.component.ClickEvent;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.tabs.Tab;
import com.vaadin.flow.component.tabs.Tabs;
import com.vaadin.flow.router.Route;
import io.jmix.core.security.CurrentAuthentication;
import io.jmix.flowui.Dialogs;
import io.jmix.flowui.Notifications;
import io.jmix.flowui.ViewNavigators;
import io.jmix.flowui.action.DialogAction;
import io.jmix.flowui.kit.component.button.JmixButton;
import io.jmix.flowui.view.*;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.Objects;
import java.util.stream.Collectors;

@Route(value = "practices", layout = MainView.class)
@ViewController(id = "PracticeTemplate.library")
@ViewDescriptor(path = "practice-library-view.xml")
public class PracticeLibraryView extends StandardView {

    @ViewComponent
    private Tabs tabs;
    @ViewComponent
    private Tab tabBuiltIn;
    @ViewComponent
    private Tab tabShared;
    @ViewComponent
    private Tab tabMine;
    @ViewComponent
    private Div cards;
    @ViewComponent
    private MessageBundle messageBundle;

    @Autowired
    private PracticeService practiceService;
    @Autowired
    private ViewNavigators viewNavigators;
    @Autowired
    private CurrentAuthentication currentAuthentication;
    @Autowired
    private Dialogs dialogs;
    @Autowired
    private Notifications notifications;

    private PracticeTab current = PracticeTab.BUILT_IN;

    @Subscribe
    public void onReady(final ReadyEvent event) {
        tabs.addSelectedChangeListener(e -> showTab(
                e.getSelectedTab() == tabShared ? PracticeTab.SHARED
                        : e.getSelectedTab() == tabMine ? PracticeTab.MINE : PracticeTab.BUILT_IN));
        showTab(PracticeTab.BUILT_IN);
    }

    /** Public for UI tests. */
    public void showTab(final PracticeTab tab) {
        current = tab;
        cards.removeAll();
        for (PracticeTemplate template : practiceService.library(tab)) {
            cards.add(card(template));
        }
    }

    private Div card(final PracticeTemplate template) {
        Div card = new Div();
        card.setId("card-" + template.getId());
        card.addClassName("practice-card");
        card.add(new H3(practiceService.displayName(template)));
        String description = practiceService.description(template);
        if (description != null && !description.isBlank()) {
            card.add(new Paragraph(description));
        }
        card.add(new Span(practiceService.activeColumns(template).stream()
                .map(practiceService::columnTitle).collect(Collectors.joining(" · "))));
        if (current == PracticeTab.SHARED && template.getOwner() != null) {
            Paragraph author = new Paragraph(messageBundle.formatMessage("author",
                    template.getOwner().getDisplayName()));
            card.add(author);
        }

        HorizontalLayout actions = new HorizontalLayout();
        Button fill = new Button(messageBundle.getMessage("fill"), e -> fill(template));
        fill.setId("fill-" + template.getId());
        fill.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        actions.add(fill);
        if (isMine(template)) {
            Button edit = new Button(messageBundle.getMessage("edit"), e -> edit(template));
            edit.setId("edit-" + template.getId());
            Button delete = new Button(messageBundle.getMessage("delete"), e -> confirmDelete(template));
            delete.setId("delete-" + template.getId());
            actions.add(edit, delete);
        } else {
            Button copy = new Button(messageBundle.getMessage("copy"), e -> copy(template));
            copy.setId("copy-" + template.getId());
            actions.add(copy);
        }
        card.add(actions);
        return card;
    }

    private boolean isMine(final PracticeTemplate template) {
        return template.getOwner() != null
                && Objects.equals(template.getOwner().getId(), ((User) currentAuthentication.getUser()).getId());
    }

    private void fill(final PracticeTemplate template) {
        viewNavigators.detailView(this, Entry.class)
                .newEntity()
                .withInitializer(entry -> {
                    entry.setKind(EntryKind.PRACTICE);
                    entry.setTemplate(template);
                    entry.setTitle(practiceService.displayName(template));
                })
                .navigate();
    }

    private void copy(final PracticeTemplate template) {
        practiceService.copyToMine(template);
        notifications.show(messageBundle.getMessage("copied"));
        showTab(current);
    }

    private void edit(final PracticeTemplate template) {
        viewNavigators.detailView(this, PracticeTemplate.class).editEntity(template).navigate();
    }

    private void confirmDelete(final PracticeTemplate template) {
        dialogs.createOptionDialog()
                .withHeader(messageBundle.getMessage("deleteHeader"))
                .withText(messageBundle.getMessage("deleteText"))
                .withActions(
                        new DialogAction(DialogAction.Type.YES).withHandler(e -> {
                            boolean deleted = practiceService.deleteOrArchive(template);
                            notifications.show(messageBundle.getMessage(deleted ? "deleted" : "archived"));
                            showTab(current);
                        }),
                        new DialogAction(DialogAction.Type.NO))
                .open();
    }

    @Subscribe(id = "createTemplateButton", subject = "clickListener")
    public void onCreateTemplateButtonClick(final ClickEvent<JmixButton> event) {
        viewNavigators.detailView(this, PracticeTemplate.class).newEntity().navigate();
    }
}
```

(Если в карточке `template.getColumns()` ленивые — фетч-план в `library()` уже их грузит.)

- [ ] **Step 5: Кнопка в списке записей и меню**

`entry-list-view.xml` после `createButton`: `<button id="newPracticeButton" text="msg://newPractice" icon="CLIPBOARD_TEXT"/>`.

`EntryListView`:

```java
    @Autowired
    private ViewNavigators viewNavigators;

    @Subscribe(id = "newPracticeButton", subject = "clickListener")
    public void onNewPracticeButtonClick(final ClickEvent<JmixButton> event) {
        viewNavigators.view(this, PracticeLibraryView.class).navigate();
    }
```

`menu.xml` после пункта `Entry.list`: `<item view="PracticeTemplate.library" title="msg://com.company.diary.view.practice/PracticeLibraryView.title"/>`.

Сообщения (en/ru), группа `com.company.diary.view.practice`: `PracticeLibraryView.title=Practices / Практики`, `tab.builtIn=Built-in / Встроенные`, `tab.shared=Shared / Общие`, `tab.mine=Mine / Мои`, `createTemplate=New template / Новый шаблон`, `fill=Fill in / Заполнить`, `copy=Copy to mine / Скопировать себе`, `edit=Edit / Изменить`, `delete=Delete / Удалить`, `copied=Copied to "Mine" / Скопировано в «Мои»`, `author=Author: %s / Автор: %s`, `deleteHeader=Delete template? / Удалить шаблон?`, `deleteText=If someone has already filled it in, it will be archived instead: hidden from the library, but their answers stay. / Если по нему уже кто-то заполнял практику, шаблон будет архивирован: исчезнет из библиотеки, но ответы останутся.`, `deleted=Template deleted / Шаблон удалён`, `archived=Template archived: it has filled-in practices / Шаблон архивирован: по нему есть заполненные практики`. И `com.company.diary.view.entry/newPractice=New practice / Новая практика`.

- [ ] **Step 6: Тест проходит**

Run: `./gradlew test --tests '*PracticeLibraryUiTest'`
Expected: PASS (3).

- [ ] **Step 7: Commit**

```bash
git add -A && git commit -m "Add practice library view and New practice button"
```

---

### Task 7: Редактор шаблона

**Files:**
- Create: `view/practice/PracticeTemplateDetailView.java`, `view/practice/practice-template-detail-view.xml`, `view/practice/ColumnEditor.java`
- Modify: сообщения
- Test: `src/test/java/com/company/diary/view/PracticeTemplateDetailViewUiTest.java`

**Interfaces:**
- Consumes: `PracticeTemplateInvalidException.getMessageKey()` (задача 4), `PracticeService` (задача 3).
- Produces: экран `PracticeTemplate.detail` (route `practices/:id`); компоненты: `nameField`, `descriptionField`, `rowCountField`, `sharedField`, `addColumnButton`, `column-<i>-title`, `column-<i>-hint`, `column-<i>-archive`, `saveAndCloseButton`. После сохранения возвращается в библиотеку (стандартное закрытие detail view).

- [ ] **Step 1: UI-тест**

```java
package com.company.diary.view;

import com.company.diary.DiaryApplication;
import com.company.diary.entity.PracticeColumn;
import com.company.diary.entity.PracticeTemplate;
import com.company.diary.view.practice.PracticeTemplateDetailView;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.textfield.TextField;
import io.jmix.core.DataManager;
import io.jmix.core.FetchPlan;
import io.jmix.core.security.SystemAuthenticator;
import io.jmix.flowui.ViewNavigators;
import io.jmix.flowui.component.textfield.TypedTextField;
import io.jmix.flowui.testassist.FlowuiTestAssistConfiguration;
import io.jmix.flowui.testassist.UiTest;
import io.jmix.flowui.testassist.UiTestUtils;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

@UiTest
@SpringBootTest(classes = {DiaryApplication.class, FlowuiTestAssistConfiguration.class})
@ActiveProfiles("test")
class PracticeTemplateDetailViewUiTest {

    @Autowired
    ViewNavigators viewNavigators;
    @Autowired
    DataManager dataManager;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    SystemAuthenticator authenticator;

    @BeforeEach
    void setUp() {
        authenticator.begin("admin");
    }

    @AfterEach
    void tearDown() {
        jdbc.update("delete from PRACTICE_TEMPLATE where OWNER_ID = (select ID from USER_ where USERNAME = 'admin')");
        authenticator.end();
    }

    private PracticeTemplateDetailView openNew() {
        viewNavigators.detailView(UiTestUtils.getCurrentView(), PracticeTemplate.class).newEntity().navigate();
        return UiTestUtils.getCurrentView();
    }

    @Test
    void createsTemplateWithColumns() {
        PracticeTemplateDetailView view = openNew();
        ((TypedTextField<String>) UiTestUtils.getComponent(view, "nameField")).setValue("Моя практика");
        ((TextField) UiTestUtils.getComponent(view, "column-0-title")).setValue("Что было");
        ((Button) UiTestUtils.getComponent(view, "addColumnButton")).click();
        ((TextField) UiTestUtils.getComponent(view, "column-1-title")).setValue("Что понял");
        ((Button) UiTestUtils.getComponent(view, "saveAndCloseButton")).click();

        PracticeTemplate saved = dataManager.load(PracticeTemplate.class).query("e.name = 'Моя практика'")
                .fetchPlan(fp -> fp.addFetchPlan(FetchPlan.BASE).add("columns", FetchPlan.BASE)).one();
        assertThat(saved.getColumns()).extracting(PracticeColumn::getTitle).containsExactly("Что было", "Что понял");
        assertThat(saved.getRowCount()).isNull();
    }

    @Test
    void invalidTemplateStaysOpenWithMessage() {
        PracticeTemplateDetailView view = openNew();
        ((TypedTextField<String>) UiTestUtils.getComponent(view, "nameField")).setValue("Без колонок");
        ((Button) UiTestUtils.getComponent(view, "column-0-archive")).click(); // the only column
        ((Button) UiTestUtils.getComponent(view, "saveAndCloseButton")).click();

        assertThat((Object) UiTestUtils.getCurrentView()).isSameAs(view);
        assertThat(jdbc.queryForObject("select count(*) from PRACTICE_TEMPLATE where NAME = 'Без колонок'",
                Integer.class)).isZero();
    }
}
```

- [ ] **Step 2: Тест падает**

Run: `./gradlew test --tests '*PracticeTemplateDetailViewUiTest'`
Expected: FAIL — compilation error.

- [ ] **Step 3: `practice-template-detail-view.xml`**

```xml
<?xml version="1.0" encoding="UTF-8" standalone="no"?>
<view xmlns="http://jmix.io/schema/flowui/view"
      title="msg://PracticeTemplateDetailView.title"
      focusComponent="nameField">
    <data>
        <instance id="templateDc" class="com.company.diary.entity.PracticeTemplate">
            <fetchPlan extends="_base">
                <property name="columns" fetchPlan="_base"/>
            </fetchPlan>
            <loader id="templateDl"/>
            <collection id="columnsDc" property="columns"/>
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
        <formLayout id="form" dataContainer="templateDc">
            <textField id="nameField" property="name"/>
            <integerField id="rowCountField" property="rowCount" helperText="msg://rowCount.hint"/>
            <textArea id="descriptionField" property="description" colspan="2"/>
            <checkbox id="sharedField" property="shared" helperText="msg://shared.hint"/>
        </formLayout>
        <h4 text="msg://columns"/>
        <vbox id="columnsBox" padding="false" width="100%"/>
        <hbox id="detailActions">
            <button id="addColumnButton" text="msg://addColumn" icon="PLUS"/>
            <button id="saveAndCloseButton" action="saveAction"/>
            <button id="closeButton" action="closeAction"/>
        </hbox>
    </layout>
</view>
```

(Если `integerField` в Jmix 3.0.3 называется иначе — использовать `<textField id="rowCountField" property="rowCount" datatype="int"/>`.)

- [ ] **Step 4: `ColumnEditor`**

```java
package com.company.diary.view.practice;

import com.company.diary.entity.PracticeColumn;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.textfield.TextField;

/**
 * One column of a template: title, hint, archive.
 */
public class ColumnEditor extends HorizontalLayout {

    public ColumnEditor(final PracticeColumn column, final int index, final String titleLabel,
                        final String hintLabel, final Runnable onArchive) {
        TextField title = new TextField(titleLabel);
        title.setId("column-" + index + "-title");
        title.setValue(column.getTitle() == null ? "" : column.getTitle());
        title.addValueChangeListener(e -> column.setTitle(e.getValue()));
        TextField hint = new TextField(hintLabel);
        hint.setId("column-" + index + "-hint");
        hint.setValue(column.getHint() == null ? "" : column.getHint());
        hint.addValueChangeListener(e -> column.setHint(e.getValue()));
        Button archive = new Button(VaadinIcon.TRASH.create(), e -> onArchive.run());
        archive.setId("column-" + index + "-archive");
        archive.addThemeVariants(ButtonVariant.LUMO_TERTIARY);

        setWidthFull();
        setDefaultVerticalComponentAlignment(FlexComponent.Alignment.BASELINE);
        add(title, hint, archive);
        setFlexGrow(1, title, hint);
    }
}
```

- [ ] **Step 5: `PracticeTemplateDetailView`**

```java
package com.company.diary.view.practice;

import com.company.diary.entity.PracticeColumn;
import com.company.diary.entity.PracticeTemplate;
import com.company.diary.practice.PracticeTemplateInvalidException;
import com.company.diary.view.main.MainView;
import com.vaadin.flow.component.ClickEvent;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.Route;
import io.jmix.core.Messages;
import io.jmix.flowui.Notifications;
import io.jmix.flowui.kit.component.button.JmixButton;
import io.jmix.flowui.model.CollectionContainer;
import io.jmix.flowui.model.DataContext;
import io.jmix.flowui.view.*;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.Comparator;
import java.util.List;

@Route(value = "practices/:id", layout = MainView.class)
@ViewController(id = "PracticeTemplate.detail")
@ViewDescriptor(path = "practice-template-detail-view.xml")
@EditedEntityContainer("templateDc")
public class PracticeTemplateDetailView extends StandardDetailView<PracticeTemplate> {

    @ViewComponent
    private VerticalLayout columnsBox;
    @ViewComponent
    private CollectionContainer<PracticeColumn> columnsDc;
    @ViewComponent
    private DataContext dataContext;
    @ViewComponent
    private MessageBundle messageBundle;

    @Autowired
    private Messages messages;
    @Autowired
    private Notifications notifications;

    @Subscribe
    public void onReady(final ReadyEvent event) {
        if (columnsDc.getItems().isEmpty()) {
            addColumn();
        } else {
            rebuild();
        }
    }

    @Subscribe(id = "addColumnButton", subject = "clickListener")
    public void onAddColumnButtonClick(final ClickEvent<JmixButton> event) {
        addColumn();
    }

    private void addColumn() {
        PracticeColumn column = dataContext.create(PracticeColumn.class);
        column.setTemplate(getEditedEntity());
        column.setPosition(columnsDc.getItems().stream().mapToInt(PracticeColumn::getPosition).max().orElse(-1) + 1);
        columnsDc.getMutableItems().add(column);
        rebuild();
    }

    private List<PracticeColumn> activeColumns() {
        return columnsDc.getItems().stream()
                .filter(c -> !Boolean.TRUE.equals(c.getArchived()))
                .sorted(Comparator.comparing(PracticeColumn::getPosition))
                .toList();
    }

    private void rebuild() {
        columnsBox.removeAll();
        List<PracticeColumn> active = activeColumns();
        for (int i = 0; i < active.size(); i++) {
            PracticeColumn column = active.get(i);
            columnsBox.add(new ColumnEditor(column, i, messageBundle.getMessage("column.title"),
                    messageBundle.getMessage("column.hint"), () -> archive(column)));
        }
    }

    /** New columns are dropped; saved ones are archived so filled-in practices keep their answers. */
    private void archive(final PracticeColumn column) {
        if (getEditedEntity().getVersion() == null || column.getVersion() == null) {
            columnsDc.getMutableItems().remove(column);
            dataContext.remove(column);
        } else {
            column.setArchived(true);
        }
        rebuild();
    }

    /**
     * Same rules as the server-side check (task 4), shown before saving so the view stays open.
     */
    @Subscribe
    public void onBeforeSave(final BeforeSaveEvent event) {
        PracticeTemplate template = getEditedEntity();
        String error = null;
        if (template.getName() == null || template.getName().isBlank()) {
            error = "template.noName";
        } else if (template.getRowCount() != null && template.getRowCount() <= 0) {
            error = "template.badRows";
        } else if (activeColumns().stream().noneMatch(c -> c.getTitle() != null && !c.getTitle().isBlank())) {
            error = "template.noColumns";
        }
        if (error != null) {
            event.preventSave();
            notifications.create(messages.getMessage("com.company.diary.practice", error))
                    .withType(Notifications.Type.WARNING)
                    .show();
        }
    }
}
```

Проверка «колонка новая» в `archive()` — через `EntityStates.isNew(column)` (`@Autowired EntityStates entityStates`) вместо `getVersion() == null`. Колонки с пустым названием при сохранении удаляются из `DataContext` (в `onBeforeSave` до проверки): пустая строка в редакторе — не колонка.

Сообщения (en/ru), группа `com.company.diary.view.practice`: `PracticeTemplateDetailView.title=Practice template / Шаблон практики`, `rowCount.hint=Leave empty to add rows freely / Оставьте пустым, чтобы добавлять строки свободно`, `shared.hint=Everyone in this diary instance will see it; answers stay private / Увидят все пользователи этой установки; ответы останутся личными`, `columns=Columns / Колонки`, `addColumn=Add column / Добавить колонку`, `column.title=Column title / Название колонки`, `column.hint=Hint / Подсказка`.

- [ ] **Step 6: Тест проходит, набор зелёный**

Run: `./gradlew test --tests '*PracticeTemplateDetailViewUiTest'` → PASS (2); `./gradlew test` → PASS.

- [ ] **Step 7: Ручная проверка**

```bash
docker compose up -d diary-postgres
./gradlew bootRun --args='--server.port=8091'
```

Войти `admin`/`admin` → «Практики» → «Встроенные» → «Разминка» → «Заполнить» → таблица 30×3 с подсказками → заполнить две ячейки первой строки → замок строки → пароль → в базе `select row_index, content_locked, content_plain is null from block where row_index = 0` даёт 3 закрытые строки без текста → «Скопировать себе» у «Колеса баланса» → вкладка «Мои» → «Изменить» → добавить колонку → сохранить → заполнить → новая колонка в таблице.

- [ ] **Step 8: Commit**

```bash
git add -A && git commit -m "Add practice template editor"
```
