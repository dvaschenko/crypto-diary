# Дневник, этап 4: фильтры, экспорт, настройки, README — план реализации

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Довести первую версию до раздачи. В списке записей появляются фильтры по периоду, типу и шаблону. Экран «Настройки» позволяет:
- задать, сменить или сбросить секретный пароль;
- скачать экспорт (ZIP с JSON и Markdown);
- переименовать или удалить свои метки эмоций.

Включается штатная защита входа от перебора. README честно описывает, как поставить дневник и что он защищает.

**Architecture:**
- Фильтры описывает запись `EntryFilter`. Её принимает `EntrySearchService.search`, который строит JPQL по заполненным полям.
- `ExportService` собирает данные текущего пользователя через защищённый `DataManager` с явным условием `owner = текущий`. Результат — ZIP с `diary.json`, `entries/*.md` и `mood.md`. Закрытые тексты уходят шифротекстом вместе с AAD и параметрами хранилища.
- `SettingsView` (маршрут `settings`) собран из трёх секций. Диалоги смены и сброса пароля живут в `VaultDialogs`, рядом с уже существующими.
- Управление метками добавляется в `MoodService`: `ownTags`, `renameTag`, `deleteTag`.

**Tech Stack:** Jmix 3.0.3 (Spring Boot 4.0.8, Vaadin 25.1, EclipseLink 5), Jackson 3 (`tools.jackson.databind`, уже на compileClasspath), `java.util.zip`, Jmix `Downloader`, Java 21, PostgreSQL 16, Testcontainers 2.0.5, JUnit 5, AssertJ.

**Spec:** `docs/superpowers/specs/2026-10-12-diary-design.md`. Нужные места:
- §1 «Экспорт»;
- §5 «Список записей» (фильтры) и «Настройки»;
- §4 «Смена пароля» и «Сброс хранилища»;
- §6 «Защита входа от перебора», «Экспорт», «README»;
- §7 целиком;
- §8: экспорт только своих данных, закрытые тексты шифротекстом;
- §9: штатная защита входа.

## Global Constraints

- PostgreSQL везде, тесты через Testcontainers (`jdbc:tc:postgresql:16:///diary_test`).
- Экспорт выгружает только данные текущего пользователя. Это проверяется в сервисе явным условием на владельца, а не только правами на строки.
- Открытый текст закрытого блока или заметки не попадает ни в JSON, ни в Markdown, даже когда дневник открыт.
- JSON-экспорт хранит закрытые тексты как `{locked: true, cipher, nonce, aad}` (base64). Рядом лежат соль, параметры Argon2, `wrappedKey`, `wrapNonce` и `keyVersion` (§7).
- Смена пароля требует старый пароль и перешифровывает только ключ данных. Сброс идёт после двойного подтверждения (§4).
- Все новые ключи сообщений сразу пишутся в `messages_en.properties` и `messages_ru.properties` (`MessagesParityTest`).
- Стиль кода как в этапах 1–3: `final` у параметров, полные геттеры и сеттеры, без Lombok.
- §9: в Jmix 3.0.3 есть `jmix.security.bruteforceprotection.*`, по умолчанию выключенная. Её включаем, свой ограничитель не пишем.

## Уточнения к спеке (согласовать с пользователем)

1. **Фильтр «Период»** — два поля дат «с» и «по» включительно, любое может быть пустым. Тип: «все», «записи», «практики». Шаблон: список шаблонов, по которым у меня есть записи. Если выбран шаблон, тип сам становится «практики». Фильтры работают вместе с поиском.
2. **Свои метки** управляются в «Настройках»: переименовать и удалить. Удаление убирает метку из старых отметок, сами отметки остаются. Переименовать в название, которое уже есть (своё или встроенное), нельзя, показывается ошибка. Этого в спеке не было, мелочь пришла из ревью этапа 3.
3. **Markdown-экспорт.** Каждая запись лежит в `entries/<дата>-<первые 8 символов id>.md`. Абзац выводится текстом, пункт списка — `- `, практика — таблицей строк × колонок. Закрытый блок выводится как «🔒 скрыто», утраченный — как «⚠ утрачено». Отдельно лежит `mood.md` с таблицей отметок. В спеке Markdown упоминал только записи, а без отметок экспорт выглядит неполным.
4. **Двойное подтверждение сброса.** Первое окно: «Сбросить секретный пароль? Всё закрытое пропадёт навсегда». Второе: нужно вписать слово «СБРОС» (в английском интерфейсе «RESET»), только после этого кнопка становится активной.
5. **Защита входа:** 5 неверных паролей подряд блокируют вход для пары «логин + IP» на 5 минут. Параметры стандартные для Jmix, задаются в `application.properties`.
6. **Тема `diary-lumo` из шаблона удаляется** (§5). Она нигде не подключена, лежит мёртвыми файлами.

## Review Focus

1. **Экспорт при открытом дневнике не расшифровывает закрытое.** В архиве нет исходного текста закрытого блока или заметки, хотя ключ в памяти. Тест: задача 3, `lockedTextsStayEncryptedEvenWhenUnlocked`.
2. **Экспорт без хранилища и после сброса.** Пользователь без пароля получает `vault: null`. Утраченные блоки выгружаются как `{lost: true}` и не роняют экспорт. Тест: задача 3, `exportWithoutVaultAndWithLostBlocks`.
3. **Смена пароля с неверным старым паролем** показывает ошибку, ничего не меняет, а неудачная попытка считается для паузы. После успешной смены дневник остаётся открытым. Тест: задача 4, `changePasswordWrongOldShowsError`, `changePasswordKeepsVaultOpen`.
4. **Переименование метки в существующее название** (« Радость », «JOY», своя метка с тем же именем в другом регистре) отклоняется. Удалённая метка исчезает из отметок, а отметки остаются. Тест: задача 2, `renameToExistingNameRejected`, `deleteTagKeepsCheckIns`.
5. **Фильтр по периоду на границах:** записи за дату «с» и за дату «по» входят. Фильтр по шаблону не показывает чужие записи по общему шаблону. Тест: задача 1, `periodBoundsInclusive`, `templateFilterOnlyOwnEntries`.

---

## Файлы

- Create: `src/main/java/com/company/diary/entry/EntryFilter.java` — запись с фильтрами.
- Modify: `src/main/java/com/company/diary/entry/EntrySearchService.java` — `search(EntryFilter, int, int)`, `usedTemplates()`.
- Modify: `src/main/java/com/company/diary/view/entry/EntryListView.java`, `entry-list-view.xml` — поля фильтров.
- Modify: `src/main/java/com/company/diary/mood/MoodService.java` — `ownTags`, `renameTag`, `deleteTag`.
- Create: `src/main/java/com/company/diary/export/ExportService.java` — ZIP-архив.
- Create: `src/main/java/com/company/diary/view/settings/SettingsView.java`, `src/main/resources/com/company/diary/view/settings/settings-view.xml`.
- Modify: `src/main/java/com/company/diary/view/vault/VaultDialogs.java` — `openChangePassword`, `openReset`.
- Modify: `DiaryUserRole.java`, `menu.xml`, `messages_*.properties`, `application.properties`, `README.md`.
- Delete: `src/main/resources/META-INF/resources/themes/diary-lumo/`.
- Tests: `EntrySearchServiceTest` (дополнить), `EntryListUiTest`, `MoodTagsTest`, `ExportServiceTest`, `SettingsUiTest`, `LoginBruteForceTest`.

---

### Task 1: Фильтры списка записей

**Files:**
- Create: `src/main/java/com/company/diary/entry/EntryFilter.java`
- Modify: `src/main/java/com/company/diary/entry/EntrySearchService.java`
- Modify: `src/main/java/com/company/diary/view/entry/EntryListView.java`
- Modify: `src/main/resources/com/company/diary/view/entry/entry-list-view.xml`
- Modify: `messages_en.properties`, `messages_ru.properties`
- Test: `src/test/java/com/company/diary/entry/EntrySearchServiceTest.java` (новые тесты), `src/test/java/com/company/diary/view/EntryListUiTest.java`

**Interfaces:**
- Produces: `record EntryFilter(@Nullable String query, @Nullable LocalDate from, @Nullable LocalDate to, @Nullable EntryKind kind, @Nullable PracticeTemplate template)` со `static EntryFilter of(String query)`; `List<Entry> EntrySearchService.search(EntryFilter, int firstResult, int maxResults)`; `List<PracticeTemplate> EntrySearchService.usedTemplates()`.
- Старый `search(String, int, int)` остаётся как `search(EntryFilter.of(query), …)`, чтобы не ломать существующие тесты.

- [ ] **Step 1: Write the failing tests** (в `EntrySearchServiceTest`, под тем же пользователем `username`; в `setUp` уже есть записи «Поход в горы» и «Работа» за `LocalDate.now()`)

```java
    private Entry entryOn(String title, LocalDate date) {
        Entry e = dataManager.create(Entry.class);
        e.setTitle(title);
        e.setEntryDate(date);
        return dataManager.save(e);
    }

    private PracticeTemplate builtInTemplate(String code) {
        return dataManager.load(PracticeTemplate.class).query("e.code = ?1", code).one();
    }

    private Entry practiceOn(PracticeTemplate template, LocalDate date) {
        Entry e = dataManager.create(Entry.class);
        e.setEntryDate(date);
        e.setKind(EntryKind.PRACTICE);
        e.setTemplate(template);
        return dataManager.save(e);
    }

    @Test
    void periodBoundsInclusive() {
        authenticator.withUser(username, () -> {
            entryOn("f-before", LocalDate.of(2026, 9, 30));
            entryOn("f-from", LocalDate.of(2026, 10, 1));
            entryOn("f-to", LocalDate.of(2026, 10, 3));
            entryOn("f-after", LocalDate.of(2026, 10, 4));
            List<Entry> found = searchService.search(new EntryFilter("f-", LocalDate.of(2026, 10, 1),
                    LocalDate.of(2026, 10, 3), null, null), 0, 50);
            assertThat(found).extracting(Entry::getTitle).containsExactly("f-to", "f-from");
            assertThat(searchService.search(new EntryFilter("f-", null, LocalDate.of(2026, 9, 30), null, null), 0, 50))
                    .extracting(Entry::getTitle).containsExactly("f-before");
            return null;
        });
    }

    @Test
    void kindFilter() {
        authenticator.withUser(username, () -> {
            practiceOn(builtInTemplate("gratitude"), LocalDate.now());
            assertThat(searchService.search(new EntryFilter(null, null, null, EntryKind.PRACTICE, null), 0, 50))
                    .hasSize(1).allMatch(e -> e.getKind() == EntryKind.PRACTICE);
            assertThat(searchService.search(new EntryFilter(null, null, null, EntryKind.FREE, null), 0, 50))
                    .extracting(Entry::getTitle).containsExactlyInAnyOrder("Поход в горы", "Работа");
            return null;
        });
    }

    @Test
    void templateFilterOnlyOwnEntries() {
        PracticeTemplate gratitude = authenticator.withUser(username, () -> builtInTemplate("gratitude"));
        authenticator.withUser(PREFIX + "other", () -> practiceOn(gratitude, LocalDate.now()));
        authenticator.withUser(username, () -> {
            Entry mine = practiceOn(gratitude, LocalDate.now());
            practiceOn(builtInTemplate("morning-pages"), LocalDate.now());
            assertThat(searchService.search(new EntryFilter(null, null, null, null, gratitude), 0, 50))
                    .extracting(Entry::getId).containsExactly(mine.getId());
            assertThat(searchService.usedTemplates()).extracting(PracticeTemplate::getCode)
                    .containsExactlyInAnyOrder("gratitude", "morning-pages");
            return null;
        });
    }

    @Test
    void filtersCombineWithSearch() {
        authenticator.withUser(username, () -> {
            entryOn("Поход в лес", LocalDate.of(2026, 1, 5));
            assertThat(searchService.search(new EntryFilter("поход", LocalDate.of(2026, 1, 1),
                    LocalDate.of(2026, 1, 31), EntryKind.FREE, null), 0, 50))
                    .extracting(Entry::getTitle).containsExactly("Поход в лес");
            return null;
        });
    }
```

Проверь коды встроенных шаблонов в `040-practices.xml`. Если там не `gratitude` и `morning-pages`, а другие, подставь настоящие. Удаление записей в `tearDown` уже идёт по владельцу, ничего добавлять не нужно; проверь это и, если не так, добавь `delete from ENTRY where OWNER_ID in (...)`.

- [ ] **Step 2: Run tests to verify they fail**

Run: `./gradlew test --tests '*EntrySearchServiceTest'`
Expected: ошибка компиляции, `EntryFilter` не найден.

- [ ] **Step 3: Implement**

`EntryFilter.java`:

```java
package com.company.diary.entry;

import com.company.diary.entity.EntryKind;
import com.company.diary.entity.PracticeTemplate;
import org.springframework.lang.Nullable;

import java.time.LocalDate;

/**
 * What the entry list shows: search text, period (inclusive), kind and template; {@code null} means "any".
 */
public record EntryFilter(@Nullable String query, @Nullable LocalDate from, @Nullable LocalDate to,
                          @Nullable EntryKind kind, @Nullable PracticeTemplate template) {

    public static EntryFilter of(@Nullable final String query) {
        return new EntryFilter(query, null, null, null, null);
    }
}
```

`EntrySearchService`: заменить тело `search` построением условий.

```java
    public List<Entry> search(@Nullable final String query, final int firstResult, final int maxResults) {
        return search(EntryFilter.of(query), firstResult, maxResults);
    }

    public List<Entry> search(final EntryFilter filter, final int firstResult, final int maxResults) {
        List<String> where = new ArrayList<>();
        Map<String, Object> params = new HashMap<>();
        String q = filter.query() == null ? "" : filter.query().strip().toLowerCase();
        if (!q.isEmpty()) {
            where.add("""
                    (lower(e.title) like :q
                     or exists (select b from Block b where b.entry = e
                                and b.content.locked = false and lower(b.content.plain) like :q))""");
            params.put("q", "%" + q + "%");
        }
        if (filter.from() != null) {
            where.add("e.entryDate >= :from");
            params.put("from", filter.from());
        }
        if (filter.to() != null) {
            where.add("e.entryDate <= :to");
            params.put("to", filter.to());
        }
        if (filter.kind() != null) {
            where.add("e.kind = :kind");
            params.put("kind", filter.kind().getId());
        }
        if (filter.template() != null) {
            where.add("e.template = :template");
            params.put("template", filter.template());
        }
        String jpql = "select e from Entry e"
                + (where.isEmpty() ? "" : " where " + String.join(" and ", where))
                + " order by e.entryDate desc, e.createdDate desc";
        return dataManager.load(Entry.class)
                .query(jpql)
                .parameters(params)
                .fetchPlan(fp -> fp.addFetchPlan(FetchPlan.BASE).add("blocks", FetchPlan.BASE))
                .firstResult(firstResult)
                .maxResults(maxResults)
                .list();
    }

    /** Templates the current user has entries for. */
    public List<PracticeTemplate> usedTemplates() {
        return dataManager.load(PracticeTemplate.class)
                .query("select distinct t from Entry e join e.template t")
                .list();
    }
```

Если `e.kind` в JPQL ждёт не строку, а enum, передай `filter.kind()` и запиши это решением. Если `select distinct t from Entry e join e.template t` упрётся в права (загружается `PracticeTemplate`, а условие на строки ставится на корень запроса), перепиши так: `select t from PracticeTemplate t where exists (select e from Entry e where e.template = t)`. Права на `Entry` применяются к основному запросу, а не к вложенному, поэтому в этом варианте добавь `and e.owner.id = :me`, где `me` — текущий пользователь из `CurrentAuthentication`. Чужие записи не должны протекать, это проверяет `templateFilterOnlyOwnEntries`.

- [ ] **Step 4: Run tests**

Run: `./gradlew test --tests '*EntrySearchServiceTest'`
Expected: все тесты класса PASS.

- [ ] **Step 5: UI — failing test** `src/test/java/com/company/diary/view/EntryListUiTest.java`

```java
package com.company.diary.view;

import com.company.diary.DiaryApplication;
import com.company.diary.entity.Entry;
import com.company.diary.entity.EntryKind;
import com.company.diary.view.entry.EntryListView;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.datepicker.DatePicker;
import io.jmix.core.DataManager;
import io.jmix.core.security.SystemAuthenticator;
import io.jmix.flowui.ViewNavigators;
import io.jmix.flowui.component.grid.DataGrid;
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
class EntryListUiTest {

    @Autowired
    DataManager dataManager;
    @Autowired
    ViewNavigators viewNavigators;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    SystemAuthenticator authenticator;

    @BeforeEach
    void setUp() {
        authenticator.begin("admin");
        cleanUp();
        entry("list-ui-old", LocalDate.of(2026, 1, 10));
        entry("list-ui-new", LocalDate.of(2026, 3, 10));
    }

    @AfterEach
    void tearDown() {
        cleanUp();
        authenticator.end();
    }

    private void cleanUp() {
        jdbc.update("delete from ENTRY where TITLE like 'list-ui-%'");
    }

    private void entry(String title, LocalDate date) {
        Entry e = dataManager.create(Entry.class);
        e.setTitle(title);
        e.setEntryDate(date);
        dataManager.save(e);
    }

    @SuppressWarnings("unchecked")
    private DataGrid<Entry> grid(EntryListView view) {
        return (DataGrid<Entry>) UiTestUtils.getComponent(view, "entriesDataGrid");
    }

    private java.util.List<String> titles(EntryListView view) {
        return grid(view).getItems().getItems().stream().map(Entry::getTitle)
                .filter(t -> t != null && t.startsWith("list-ui-")).toList();
    }

    @Test
    @SuppressWarnings("unchecked")
    void periodAndKindFiltersReloadList() {
        viewNavigators.view(UiTestUtils.getCurrentView(), EntryListView.class).navigate();
        EntryListView view = UiTestUtils.getCurrentView();
        assertThat(titles(view)).containsExactly("list-ui-new", "list-ui-old");

        ((DatePicker) UiTestUtils.getComponent(view, "fromField")).setValue(LocalDate.of(2026, 2, 1));
        assertThat(titles(view)).containsExactly("list-ui-new");

        ((ComboBox<EntryKind>) UiTestUtils.getComponent(view, "kindField")).setValue(EntryKind.PRACTICE);
        assertThat(titles(view)).isEmpty();
    }
}
```

`grid.getItems()` у Jmix `DataGrid` возвращает `DataGridItems`; если такого метода нет, бери элементы из контейнера: `((CollectionContainer<Entry>) ViewControllerUtils.getViewData(view).getContainer("entriesDc")).getItems()`.

- [ ] **Step 6: Run** `./gradlew test --tests '*EntryListUiTest'` — Expected: FAIL, компонент `fromField` не найден.

- [ ] **Step 7: Implement UI**

В `entry-list-view.xml`, в `buttonsPanel` после `searchField`:

```xml
            <datePicker id="fromField" placeholder="msg://filter.from" width="10em" clearButtonVisible="true"/>
            <datePicker id="toField" placeholder="msg://filter.to" width="10em" clearButtonVisible="true"/>
            <comboBox id="kindField" placeholder="msg://filter.kind" width="10em" clearButtonVisible="true"/>
            <comboBox id="templateField" placeholder="msg://filter.template" width="14em" clearButtonVisible="true"/>
```

Если `buttonsPanel` не умещается, перенеси фильтры во второй `hbox id="filtersPanel"` над таблицей.

В `EntryListView`:

```java
    @ViewComponent
    private TypedDatePicker<LocalDate> fromField;
    @ViewComponent
    private TypedDatePicker<LocalDate> toField;
    @ViewComponent
    private JmixComboBox<EntryKind> kindField;
    @ViewComponent
    private JmixComboBox<PracticeTemplate> templateField;
    @Autowired
    private PracticeService practiceService;
    @Autowired
    private Messages messages;

    @Subscribe
    public void onInit(final InitEvent event) {
        kindField.setItems(EntryKind.values());
        kindField.setItemLabelGenerator(messages::getMessage);
        templateField.setItems(searchService.usedTemplates());
        templateField.setItemLabelGenerator(practiceService::displayName);
        fromField.addValueChangeListener(e -> entriesDl.load());
        toField.addValueChangeListener(e -> entriesDl.load());
        kindField.addValueChangeListener(e -> entriesDl.load());
        templateField.addValueChangeListener(e -> {
            if (e.getValue() != null) {
                kindField.setValue(EntryKind.PRACTICE);
            }
            entriesDl.load();
        });
    }
```

В `entriesDlLoadDelegate` вызывай `searchService.search(new EntryFilter(searchField.getValue(), fromField.getValue(), toField.getValue(), kindField.getValue(), templateField.getValue()), first, max)`.

Если у `TypedDatePicker` или `JmixComboBox` нет нужного generic-типа, бери `com.vaadin.flow.component.datepicker.DatePicker` и `ComboBox`, как в тесте. `messages::getMessage(Enum)` уже даёт локализованное имя `EntryKind`. Проверь, что ключи `com.company.diary.entity/EntryKind.FREE` и `EntryKind.PRACTICE` есть в обоих файлах; если нет, добавь их («Запись» / «Entry», «Практика» / «Practice»).

Сообщения (группа `com.company.diary.view.entry`):

```
ru: filter.from=С даты · filter.to=По дату · filter.kind=Тип · filter.template=Шаблон
en: filter.from=From · filter.to=To · filter.kind=Kind · filter.template=Template
```

(каждый ключ на своей строке: `com.company.diary.view.entry/filter.from=С даты` и т. д.)

- [ ] **Step 8: Run** `./gradlew test --tests '*EntryListUiTest' --tests '*EntrySearchServiceTest' --tests '*MessagesParityTest'` — Expected: PASS.

- [ ] **Step 9: Commit**

```bash
git add -A src docs
git commit -m "Entry list filters: period, kind, template"
```

---

### Task 2: Управление своими метками

**Files:**
- Modify: `src/main/java/com/company/diary/mood/MoodService.java`
- Test: `src/test/java/com/company/diary/mood/MoodTagsTest.java`

**Interfaces:**
- Produces: `List<EmotionTag> MoodService.ownTags()` (по имени, без учёта регистра); `EmotionTag MoodService.renameTag(EmotionTag tag, String name)` бросает `MoodInvalidException("tag.duplicate")` при совпадении с другой меткой (встроенной на любом языке или своей), `MoodInvalidException` из слушателя при пустом или длинном имени; `void MoodService.deleteTag(EmotionTag tag)`.
- Consumes: существующие `availableTags()`, `namesOf(tag)` (private), `MoodInvalidException(String)`. Если конструктор у `MoodInvalidException` другой, посмотри в файл и используй его.

- [ ] **Step 1: Write the failing test** `MoodTagsTest.java`

```java
package com.company.diary.mood;

import com.company.diary.entity.EmotionTag;
import com.company.diary.entity.MoodCheckIn;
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

import java.util.List;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
class MoodTagsTest {

    static final String PREFIX = "mood-tags-";
    static final String ALICE = PREFIX + "alice";
    static final String BOB = PREFIX + "bob";

    @Autowired
    MoodService moodService;
    @Autowired
    DataManager dataManager;
    @Autowired
    SystemAuthenticator authenticator;
    @Autowired
    DiaryTestUsers users;
    @Autowired
    JdbcTemplate jdbc;

    @BeforeEach
    void setUp() {
        users.create(ALICE, DiaryUserRole.CODE, DiaryOwnRowsRole.CODE);
        users.create(BOB, DiaryUserRole.CODE, DiaryOwnRowsRole.CODE);
    }

    @AfterEach
    void tearDown() {
        String owners = "(select ID from USER_ where USERNAME like ?)";
        jdbc.update("delete from MOOD_CHECK_IN where OWNER_ID in " + owners, PREFIX + "%");
        jdbc.update("delete from EMOTION_TAG where OWNER_ID in " + owners, PREFIX + "%");
        users.removeAll(PREFIX);
    }

    private <T> T as(String user, Supplier<T> op) {
        return authenticator.withUser(user, op::get);
    }

    private EmotionTag own(String name) {
        return moodService.findOrCreateTag(name).orElseThrow();
    }

    @Test
    void ownTagsOnlyMineSortedByName() {
        as(BOB, () -> own("бобова"));
        as(ALICE, () -> {
            own("скука");
            own("Азарт");
            assertThat(moodService.ownTags()).extracting(EmotionTag::getName).containsExactly("Азарт", "скука");
            return null;
        });
    }

    @Test
    void renameChangesName() {
        as(ALICE, () -> {
            EmotionTag t = own("скукаа");
            moodService.renameTag(t, "  скука ");
            assertThat(jdbc.queryForObject("select NAME from EMOTION_TAG where ID = ?", String.class, t.getId()))
                    .isEqualTo("скука");
            return null;
        });
    }

    @Test
    void renameToExistingNameRejected() {
        as(ALICE, () -> {
            EmotionTag t = own("скука");
            own("азарт");
            assertThatThrownBy(() -> moodService.renameTag(t, " Радость ")).isInstanceOf(MoodInvalidException.class);
            assertThatThrownBy(() -> moodService.renameTag(t, "JOY")).isInstanceOf(MoodInvalidException.class);
            assertThatThrownBy(() -> moodService.renameTag(t, "АЗАРТ")).isInstanceOf(MoodInvalidException.class);
            assertThatThrownBy(() -> moodService.renameTag(t, "   ")).isInstanceOf(MoodInvalidException.class);
            moodService.renameTag(t, "Скука"); // same tag, other case — allowed
            assertThat(jdbc.queryForObject("select NAME from EMOTION_TAG where ID = ?", String.class, t.getId()))
                    .isEqualTo("Скука");
            return null;
        });
    }

    @Test
    void deleteTagKeepsCheckIns() {
        as(ALICE, () -> {
            EmotionTag t = own("скука");
            EmotionTag joy = dataManager.load(EmotionTag.class).query("e.code = 'joy'").one();
            MoodCheckIn c = moodService.checkIn(3, List.of(t, joy), null, false, null);
            moodService.deleteTag(t);
            assertThat(jdbc.queryForObject("select count(*) from EMOTION_TAG where ID = ?", Integer.class, t.getId()))
                    .isZero();
            assertThat(jdbc.queryForList("select TAG_ID from MOOD_CHECK_IN_TAG where CHECK_IN_ID = ?",
                    java.util.UUID.class, c.getId())).containsExactly(joy.getId());
            return null;
        });
    }

    @Test
    void builtInTagCannotBeRenamedOrDeleted() {
        as(ALICE, () -> {
            EmotionTag joy = dataManager.load(EmotionTag.class).query("e.code = 'joy'").one();
            assertThatThrownBy(() -> moodService.renameTag(joy, "x")).isInstanceOf(MoodInvalidException.class);
            assertThatThrownBy(() -> moodService.deleteTag(joy)).isInstanceOf(MoodInvalidException.class);
            return null;
        });
    }
}
```

- [ ] **Step 2: Run** `./gradlew test --tests '*MoodTagsTest'` — Expected: ошибка компиляции, `ownTags` не найден.

- [ ] **Step 3: Implement** (в `MoodService`)

```java
    /** The current user's own tags, by name. */
    public List<EmotionTag> ownTags() {
        return availableTags().stream().filter(t -> t.getCode() == null).toList();
    }

    /**
     * Renames an own tag. Names of other tags (built-in in any UI language, or own) are refused.
     */
    public EmotionTag renameTag(final EmotionTag tag, @Nullable final String name) {
        requireOwn(tag);
        String wanted = name == null ? "" : name.strip();
        boolean taken = availableTags().stream()
                .filter(t -> !t.getId().equals(tag.getId()))
                .anyMatch(t -> namesOf(t).stream().anyMatch(wanted::equalsIgnoreCase));
        if (taken) {
            throw new MoodInvalidException("tag.duplicate");
        }
        EmotionTag fresh = dataManager.load(EmotionTag.class).id(tag.getId()).one();
        fresh.setName(wanted);
        return dataManager.save(fresh);
    }

    /** Deletes an own tag; check-ins keep their other tags. */
    public void deleteTag(final EmotionTag tag) {
        requireOwn(tag);
        dataManager.remove(dataManager.load(EmotionTag.class).id(tag.getId()).one());
    }

    private static void requireOwn(final EmotionTag tag) {
        if (tag.getCode() != null) {
            throw new MoodInvalidException("tag.builtIn");
        }
    }
```

Пустое имя отклоняет `MoodListener`, он уже проверяет длину и пустоту. Если удаление метки упрётся в EclipseLink (связь многие ко многим принадлежит `MoodCheckIn`, а строки в `MOOD_CHECK_IN_TAG` удаляет каскад в базе), сначала убери метку из отметок пользователя через `dataManager`, затем удаляй её, и запиши это решением.

- [ ] **Step 4: Run** `./gradlew test --tests '*MoodTagsTest' --tests '*MoodServiceTest' --tests '*MoodSecurityTest'` — Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add -A src
git commit -m "Own emotion tags: list, rename, delete"
```

---

### Task 3: Экспорт

**Files:**
- Create: `src/main/java/com/company/diary/export/ExportService.java`
- Modify: `messages_en.properties`, `messages_ru.properties` (группа `com.company.diary.export`)
- Test: `src/test/java/com/company/diary/export/ExportServiceTest.java`

**Interfaces:**
- Consumes: `VaultService.blockAad(Block)`, `VaultService.moodAad(MoodCheckIn)`, `PracticeService.displayName(template)`, `PracticeService.columnTitle(column)`, `MoodService.tagName(tag)`.
- Produces: `byte[] ExportService.exportZip()` — ZIP с `diary.json`, `entries/<yyyy-MM-dd>-<id8>.md`, `mood.md`. `String ExportService.fileName()` — `diary-export-<yyyy-MM-dd>.zip`.

Формат `diary.json`:

```json
{
  "format": "diary-export", "version": 1, "exportedAt": "…", "user": "alice",
  "vault": {"salt": "b64", "wrappedKey": "b64", "wrapNonce": "b64", "keyVersion": 1,
            "argon": {"memoryKib": 65536, "iterations": 3, "parallelism": 1}},
  "templates": [{"id": "…", "name": "…", "description": "…", "shared": false, "rowCount": 3, "archived": false,
                 "columns": [{"id": "…", "position": 0, "title": "…", "hint": "…", "archived": false}]}],
  "tags": [{"id": "…", "name": "скука"}],
  "entries": [{"id": "…", "entryDate": "2026-10-13", "title": "…", "kind": "FREE",
               "template": {"id": "…", "code": "gratitude", "name": null},
               "blocks": [{"id": "…", "position": 0, "type": "PARAGRAPH", "rowIndex": null, "columnId": null,
                           "content": {"text": "…"}}]}],
  "moodCheckIns": [{"id": "…", "at": "…", "score": 4, "tags": ["joy", "скука"], "entryId": null,
                    "note": {"text": "…"}}]
}
```

Поле `content` и `note` бывает трёх видов: `{"text": …}` для открытого текста, `{"locked": true, "cipher", "nonce", "aad"}` для закрытого и `{"lost": true}` для утраченного. Пустая заметка пишется как `null`. В `tags` у встроенной метки стоит её `code`, у своей — `name`.

- [ ] **Step 1: Write the failing test** `ExportServiceTest.java`

```java
package com.company.diary.export;

import com.company.diary.entity.Block;
import com.company.diary.entity.BlockType;
import com.company.diary.entity.Entry;
import com.company.diary.mood.MoodService;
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
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class ExportServiceTest {

    static final String PREFIX = "export-";
    static final String ALICE = PREFIX + "alice";
    static final String BOB = PREFIX + "bob";

    @Autowired
    ExportService exportService;
    @Autowired
    VaultService vaultService;
    @Autowired
    MoodService moodService;
    @Autowired
    DataManager dataManager;
    @Autowired
    SystemAuthenticator authenticator;
    @Autowired
    DiaryTestUsers users;
    @Autowired
    JdbcTemplate jdbc;

    @BeforeEach
    void setUp() {
        users.create(ALICE, DiaryUserRole.CODE, DiaryOwnRowsRole.CODE);
        users.create(BOB, DiaryUserRole.CODE, DiaryOwnRowsRole.CODE);
        authenticator.withUser(BOB, () -> {
            entry("Бобова запись", block(0, "бобов текст", false));
            return null;
        });
    }

    @AfterEach
    void tearDown() {
        for (String u : List.of(ALICE, BOB)) {
            authenticator.withUser(u, () -> {
                vaultService.lock();
                return null;
            });
        }
        String owners = "(select ID from USER_ where USERNAME like ?)";
        jdbc.update("delete from MOOD_CHECK_IN where OWNER_ID in " + owners, PREFIX + "%");
        jdbc.update("delete from EMOTION_TAG where OWNER_ID in " + owners, PREFIX + "%");
        jdbc.update("delete from ENTRY where OWNER_ID in " + owners, PREFIX + "%");
        jdbc.update("delete from PRACTICE_TEMPLATE where OWNER_ID in " + owners, PREFIX + "%");
        jdbc.update("delete from USER_VAULT where USER_ID in " + owners, PREFIX + "%");
        users.removeAll(PREFIX);
    }

    private Block block(int position, String text, boolean locked) {
        Block b = dataManager.create(Block.class);
        b.setPosition(position);
        b.setType(BlockType.PARAGRAPH);
        b.getContent().setPlain(text);
        b.getContent().setLocked(locked);
        return b;
    }

    private Entry entry(String title, Block... blocks) {
        Entry e = dataManager.create(Entry.class);
        e.setTitle(title);
        e.setEntryDate(LocalDate.of(2026, 10, 13));
        List<Block> list = new ArrayList<>();
        for (Block b : blocks) {
            b.setEntry(e);
            list.add(b);
        }
        e.setBlocks(list);
        dataManager.save(e, list.toArray());
        return e;
    }

    private Map<String, String> unzip(byte[] zip) throws Exception {
        Map<String, String> files = new LinkedHashMap<>();
        try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(zip))) {
            ZipEntry z;
            while ((z = in.getNextEntry()) != null) {
                files.put(z.getName(), new String(in.readAllBytes(), StandardCharsets.UTF_8));
            }
        }
        return files;
    }

    private Map<String, String> exportAsAlice() {
        return authenticator.withUser(ALICE, () -> {
            try {
                return unzip(exportService.exportZip());
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
    }

    @Test
    void onlyOwnDataExported() {
        authenticator.withUser(ALICE, () -> entry("Алисина запись", block(0, "алисин текст", false)));
        Map<String, String> files = exportAsAlice();
        String all = String.join("\n", files.values());
        assertThat(all).contains("Алисина запись", "алисин текст").doesNotContain("Боб", "бобов");
        assertThat(files.keySet()).contains("diary.json", "mood.md")
                .anyMatch(n -> n.startsWith("entries/2026-10-13-") && n.endsWith(".md"));
    }

    @Test
    void lockedTextsStayEncryptedEvenWhenUnlocked() throws Exception {
        Entry e = authenticator.withUser(ALICE, () -> {
            vaultService.setup("pw".toCharArray());
            Entry saved = entry("С секретом", block(0, "открытый абзац", false), block(1, "тайный абзац", true));
            moodService.checkIn(2, List.of(), "тайная заметка", true, null);
            return saved;
        });
        Map<String, String> files = exportAsAlice(); // vault still unlocked after setup
        String all = String.join("\n", files.values());
        assertThat(all).contains("открытый абзац").doesNotContain("тайный абзац", "тайная заметка");

        JsonNode json = JsonMapper.builder().build().readTree(files.get("diary.json"));
        JsonNode locked = json.get("entries").get(0).get("blocks").get(1).get("content");
        assertThat(locked.get("locked").asBoolean()).isTrue();
        assertThat(locked.get("aad").asString()).startsWith("Block:").contains(":1");
        byte[] cipher = Base64.getDecoder().decode(locked.get("cipher").asString());
        assertThat(jdbc.queryForObject("select CONTENT_CIPHER from BLOCK where ENTRY_ID = ? and POSITION = 1",
                byte[].class, e.getId())).isEqualTo(cipher);
        assertThat(json.get("moodCheckIns").get(0).get("note").get("locked").asBoolean()).isTrue();
        assertThat(json.get("vault").get("salt").asString()).isNotBlank();
        assertThat(json.get("vault").get("argon").get("iterations").asInt()).isPositive();
        assertThat(files.values().stream().filter(s -> s.contains("С секретом")).findFirst().orElseThrow())
                .contains("🔒");
    }

    @Test
    void exportWithoutVaultAndWithLostBlocks() throws Exception {
        authenticator.withUser(ALICE, () -> {
            vaultService.setup("pw".toCharArray());
            entry("Потеряно", block(0, "было тайное", true));
            vaultService.reset();
            return null;
        });
        Map<String, String> files = exportAsAlice();
        JsonNode json = JsonMapper.builder().build().readTree(files.get("diary.json"));
        assertThat(json.get("vault").isNull()).isTrue();
        assertThat(json.get("entries").get(0).get("blocks").get(0).get("content").get("lost").asBoolean()).isTrue();
        assertThat(String.join("\n", files.values())).contains("⚠");
    }

    @Test
    void practiceExportedAsTableAndMoodListed() {
        authenticator.withUser(ALICE, () -> {
            moodService.checkIn(5, List.of(dataManager.load(com.company.diary.entity.EmotionTag.class)
                    .query("e.code = 'joy'").one()), "всё хорошо", false, null);
            return null;
        });
        Map<String, String> files = exportAsAlice();
        assertThat(files.get("mood.md")).contains("| 5 |").contains("всё хорошо");
    }
}
```

Названия колонок `CONTENT_CIPHER`, `POSITION`, `BLOCK`, `PRACTICE_TEMPLATE` и `USER_VAULT.USER_ID` сверь с `020-diary-entries.xml` и `040-practices.xml`. Если в первом тесте `setBlocks` и `dataManager.save(e, …)` устроены иначе, бери способ создания записи с блоками из `BlockSealingListenerTest` (там закрытый блок сохраняется через `plain + locked`, а шифрует его слушатель). Если `JsonNode.asString()` в Jackson 3 называется иначе (`asText()`), подставь то, что есть.

Тест практики в таблице выше проверяет только `mood.md`. Добавь в него встроенную практику, заполненную через `PracticeService` или напрямую блоками `CELL`: две ячейки в строке 0, как в `PracticeUiTest`. Проверь, что в её `.md` есть строка, которая начинается с `| ` и содержит оба текста.

- [ ] **Step 2: Run** `./gradlew test --tests '*ExportServiceTest'` — Expected: ошибка компиляции, `ExportService` не найден.

- [ ] **Step 3: Implement** `ExportService.java`

```java
package com.company.diary.export;

import com.company.diary.entity.*;
import com.company.diary.mood.MoodService;
import com.company.diary.practice.PracticeService;
import com.company.diary.vault.VaultService;
import io.jmix.core.DataManager;
import io.jmix.core.FetchPlan;
import io.jmix.core.Messages;
import io.jmix.core.security.CurrentAuthentication;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.*;
import java.util.stream.Collectors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * The current user's diary as a ZIP: {@code diary.json} (locked texts as ciphertext, with vault parameters,
 * so a future import can open them with the same password) and Markdown for reading.
 */
@Service
public class ExportService {

    private static final String MESSAGES = "com.company.diary.export";

    private final DataManager dataManager;
    private final CurrentAuthentication currentAuthentication;
    private final VaultService vaultService;
    private final PracticeService practiceService;
    private final MoodService moodService;
    private final Messages messages;
    private final Clock clock;
    private final JsonMapper json = JsonMapper.builder().build();

    public ExportService(final DataManager dataManager, final CurrentAuthentication currentAuthentication,
                         final VaultService vaultService, final PracticeService practiceService,
                         final MoodService moodService, final Messages messages, final Clock clock) {
        this.dataManager = dataManager;
        this.currentAuthentication = currentAuthentication;
        this.vaultService = vaultService;
        this.practiceService = practiceService;
        this.moodService = moodService;
        this.messages = messages;
        this.clock = clock;
    }

    public String fileName() {
        return "diary-export-" + LocalDate.now(clock) + ".zip";
    }

    public byte[] exportZip() {
        User me = (User) currentAuthentication.getUser();
        List<Entry> entries = dataManager.load(Entry.class)
                .query("e.owner.id = ?1 order by e.entryDate, e.createdDate", me.getId())
                .fetchPlan(fp -> fp.addFetchPlan(FetchPlan.BASE)
                        .add("template", t -> t.addFetchPlan(FetchPlan.BASE).add("columns", FetchPlan.BASE))
                        .add("blocks", b -> b.addFetchPlan(FetchPlan.BASE).add("column", FetchPlan.BASE)))
                .list();
        List<MoodCheckIn> checkIns = dataManager.load(MoodCheckIn.class)
                .query("e.owner.id = ?1 order by e.at", me.getId())
                .fetchPlan(fp -> fp.addFetchPlan(FetchPlan.BASE).add("tags", FetchPlan.BASE)
                        .add("entry", FetchPlan.INSTANCE_NAME))
                .list();
        List<PracticeTemplate> templates = dataManager.load(PracticeTemplate.class)
                .query("e.owner.id = ?1 order by e.createdDate", me.getId())
                .fetchPlan(fp -> fp.addFetchPlan(FetchPlan.BASE).add("columns", FetchPlan.BASE))
                .list();
        List<EmotionTag> tags = dataManager.load(EmotionTag.class)
                .query("e.owner.id = ?1 order by e.name", me.getId())
                .list();
        Optional<UserVault> vault = dataManager.load(UserVault.class)
                .query("e.user.id = ?1", me.getId()).optional();

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out, StandardCharsets.UTF_8)) {
            put(zip, "diary.json", json.writerWithDefaultPrettyPrinter().writeValueAsString(
                    toJson(me, vault.orElse(null), templates, tags, entries, checkIns)));
            for (Entry entry : entries) {
                put(zip, "entries/" + entry.getEntryDate() + "-" + entry.getId().toString().substring(0, 8) + ".md",
                        entryMarkdown(entry));
            }
            put(zip, "mood.md", moodMarkdown(checkIns));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return out.toByteArray();
    }

    // ---- JSON ----

    private ObjectNode toJson(final User me, final UserVault vault, final List<PracticeTemplate> templates,
                              final List<EmotionTag> tags, final List<Entry> entries,
                              final List<MoodCheckIn> checkIns) {
        ObjectNode root = json.createObjectNode();
        root.put("format", "diary-export");
        root.put("version", 1);
        root.put("exportedAt", OffsetDateTime.now(clock).toString());
        root.put("user", me.getUsername());
        if (vault == null) {
            root.putNull("vault");
        } else {
            ObjectNode v = root.putObject("vault");
            v.put("salt", b64(vault.getSalt()));
            v.put("wrappedKey", b64(vault.getWrappedKey()));
            v.put("wrapNonce", b64(vault.getWrapNonce()));
            v.put("keyVersion", vault.getKeyVersion());
            ObjectNode argon = v.putObject("argon");
            argon.put("memoryKib", vault.getArgonMemoryKib());
            argon.put("iterations", vault.getArgonIterations());
            argon.put("parallelism", vault.getArgonParallelism());
        }
        ArrayNode ts = root.putArray("templates");
        for (PracticeTemplate t : templates) {
            ObjectNode n = ts.addObject();
            n.put("id", t.getId().toString());
            n.put("name", t.getName());
            n.put("description", t.getDescription());
            n.put("shared", t.getShared());
            n.put("rowCount", t.getRowCount());
            n.put("archived", t.getArchived());
            ArrayNode cols = n.putArray("columns");
            t.getColumns().stream().sorted(Comparator.comparing(PracticeColumn::getPosition)).forEach(c -> {
                ObjectNode cn = cols.addObject();
                cn.put("id", c.getId().toString());
                cn.put("position", c.getPosition());
                cn.put("title", c.getTitle());
                cn.put("hint", c.getHint());
                cn.put("archived", c.getArchived());
            });
        }
        ArrayNode tn = root.putArray("tags");
        tags.forEach(t -> tn.addObject().put("id", t.getId().toString()).put("name", t.getName()));
        ArrayNode es = root.putArray("entries");
        for (Entry e : entries) {
            ObjectNode n = es.addObject();
            n.put("id", e.getId().toString());
            n.put("entryDate", e.getEntryDate().toString());
            n.put("title", e.getTitle());
            n.put("kind", e.getKind().getId());
            if (e.getTemplate() == null) {
                n.putNull("template");
            } else {
                n.putObject("template").put("id", e.getTemplate().getId().toString())
                        .put("code", e.getTemplate().getCode()).put("name", e.getTemplate().getName());
            }
            ArrayNode bs = n.putArray("blocks");
            sortedBlocks(e).forEach(b -> {
                ObjectNode bn = bs.addObject();
                bn.put("id", b.getId().toString());
                bn.put("position", b.getPosition());
                bn.put("type", b.getType().getId());
                bn.put("rowIndex", b.getRowIndex());
                bn.put("columnId", b.getColumn() == null ? null : b.getColumn().getId().toString());
                bn.set("content", secret(b.getContent(), vaultService.blockAad(b)));
            });
        }
        ArrayNode ms = root.putArray("moodCheckIns");
        for (MoodCheckIn c : checkIns) {
            ObjectNode n = ms.addObject();
            n.put("id", c.getId().toString());
            n.put("at", c.getAt().toString());
            n.put("score", c.getScore());
            ArrayNode ct = n.putArray("tags");
            c.getTags().forEach(t -> ct.add(t.getCode() != null ? t.getCode() : t.getName()));
            n.put("entryId", c.getEntry() == null ? null : c.getEntry().getId().toString());
            SecretText note = c.getNote();
            if (!Boolean.TRUE.equals(note.getLocked()) && !Boolean.TRUE.equals(note.getLost())
                    && (note.getPlain() == null || note.getPlain().isEmpty())) {
                n.putNull("note");
            } else {
                n.set("note", secret(note, vaultService.moodAad(c)));
            }
        }
        return root;
    }

    private ObjectNode secret(final SecretText text, final String aad) {
        ObjectNode n = json.createObjectNode();
        if (Boolean.TRUE.equals(text.getLost())) {
            n.put("lost", true);
        } else if (Boolean.TRUE.equals(text.getLocked())) {
            n.put("locked", true);
            n.put("cipher", b64(text.getCipher()));
            n.put("nonce", b64(text.getNonce()));
            n.put("aad", aad);
        } else {
            n.put("text", text.getPlain());
        }
        return n;
    }

    // ---- Markdown ----

    private String entryMarkdown(final Entry entry) {
        StringBuilder md = new StringBuilder();
        String title = entry.getTitle() != null && !entry.getTitle().isBlank() ? entry.getTitle()
                : entry.getTemplate() != null ? practiceService.displayName(entry.getTemplate())
                : entry.getEntryDate().toString();
        md.append("# ").append(title).append("\n\n_").append(entry.getEntryDate()).append("_\n\n");
        List<Block> blocks = sortedBlocks(entry);
        if (entry.getKind() == EntryKind.PRACTICE && entry.getTemplate() != null) {
            List<PracticeColumn> columns = entry.getTemplate().getColumns().stream()
                    .sorted(Comparator.comparing(PracticeColumn::getPosition)).toList();
            md.append("| # | ").append(columns.stream().map(practiceService::columnTitle)
                    .map(ExportService::cell).collect(Collectors.joining(" | "))).append(" |\n");
            md.append("|---|").append("---|".repeat(columns.size())).append("\n");
            Map<Integer, Map<UUID, Block>> rows = new TreeMap<>();
            blocks.stream().filter(b -> b.getRowIndex() != null && b.getColumn() != null)
                    .forEach(b -> rows.computeIfAbsent(b.getRowIndex(), k -> new HashMap<>())
                            .put(b.getColumn().getId(), b));
            rows.forEach((row, cells) -> md.append("| ").append(row + 1).append(" | ")
                    .append(columns.stream().map(c -> cells.get(c.getId()))
                            .map(b -> b == null ? "" : cell(text(b.getContent())))
                            .collect(Collectors.joining(" | ")))
                    .append(" |\n"));
        } else {
            for (Block b : blocks) {
                String t = text(b.getContent());
                md.append(b.getType() == BlockType.LIST_ITEM ? "- " + t : t).append("\n\n");
            }
        }
        return md.toString();
    }

    private String moodMarkdown(final List<MoodCheckIn> checkIns) {
        StringBuilder md = new StringBuilder("# ").append(msg("mood.title")).append("\n\n");
        md.append("| ").append(msg("mood.at")).append(" | ").append(msg("mood.score")).append(" | ")
                .append(msg("mood.tags")).append(" | ").append(msg("mood.note")).append(" |\n|---|---|---|---|\n");
        for (MoodCheckIn c : checkIns) {
            md.append("| ").append(c.getAt()).append(" | ").append(c.getScore()).append(" | ")
                    .append(cell(c.getTags().stream().map(moodService::tagName).collect(Collectors.joining(", "))))
                    .append(" | ").append(cell(text(c.getNote()))).append(" |\n");
        }
        return md.toString();
    }

    private String text(final SecretText text) {
        if (Boolean.TRUE.equals(text.getLost())) {
            return msg("lost");
        }
        if (Boolean.TRUE.equals(text.getLocked())) {
            return msg("hidden");
        }
        return text.getPlain() == null ? "" : text.getPlain();
    }

    private static String cell(final String s) {
        return s.replace("|", "\\|").replace("\r", "").replace("\n", "<br>");
    }

    private static List<Block> sortedBlocks(final Entry entry) {
        return entry.getBlocks() == null ? List.of()
                : entry.getBlocks().stream().sorted(Comparator.comparing(Block::getPosition)).toList();
    }

    private static String b64(final byte[] bytes) {
        return bytes == null ? null : Base64.getEncoder().encodeToString(bytes);
    }

    private static void put(final ZipOutputStream zip, final String name, final String content) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(content.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }

    private String msg(final String key) {
        return messages.getMessage(MESSAGES, key);
    }
}
```

Сообщения (группа `com.company.diary.export`):

```
ru: hidden=🔒 скрыто · lost=⚠ утрачено · mood.title=Настроение · mood.at=Когда · mood.score=Оценка · mood.tags=Метки · mood.note=Заметка
en: hidden=🔒 hidden · lost=⚠ lost · mood.title=Mood · mood.at=When · mood.score=Score · mood.tags=Tags · mood.note=Note
```

Если `Clock` не объявлен бином (его использует `MoodService`, значит объявлен), бери его оттуда же. Если в Jackson 3 у `ObjectNode.put` нет перегрузки для `Integer` или `Boolean` с `null`, оберни значения в `putPOJO` либо явно проверь на `null`, и запиши это решением. `ObjectMapper.writerWithDefaultPrettyPrinter()` в Jackson 3 есть, `writeValueAsString` бросает непроверяемое `JacksonException`.

- [ ] **Step 4: Run** `./gradlew test --tests '*ExportServiceTest' --tests '*MessagesParityTest'` — Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add -A src
git commit -m "Export: ZIP with JSON (locked texts as ciphertext) and Markdown"
```

---

### Task 4: Экран «Настройки»

**Files:**
- Create: `src/main/java/com/company/diary/view/settings/SettingsView.java`
- Create: `src/main/resources/com/company/diary/view/settings/settings-view.xml`
- Modify: `src/main/java/com/company/diary/view/vault/VaultDialogs.java`
- Modify: `DiaryUserRole.java` (view и menu `Settings`), `menu.xml`, `messages_*.properties`
- Test: `src/test/java/com/company/diary/view/SettingsUiTest.java`

**Interfaces:**
- Consumes: `VaultService.hasVault/isUnlocked/changePassword/reset`, `VaultDialogs.openSetup`, `ExportService.exportZip/fileName`, `MoodService.ownTags/renameTag/deleteTag`, `MoodInvalidException`.
- Produces: `VaultDialogs.openChangePassword(Runnable onDone)`, `VaultDialogs.openReset(Runnable onDone)`. Компоненты с id: в диалоге смены — `vault-old`, `vault-new`, `vault-repeat`, `vault-change-ok`; в сбросе — `vault-reset-word`, `vault-reset-ok`. В `SettingsView` кнопки `setupButton`, `changeButton`, `resetButton`, `exportButton` и таблица `tagsGrid`. Для тестов публичные методы `SettingsView.renameTag(EmotionTag, String)` и `SettingsView.deleteTagConfirmed(EmotionTag)`, `SettingsView.tags()` — тот же приём, что `MoodView.deleteConfirmed`.

- [ ] **Step 1: Write the failing test** `SettingsUiTest.java`

```java
package com.company.diary.view;

import com.company.diary.DiaryApplication;
import com.company.diary.entity.EmotionTag;
import com.company.diary.mood.MoodService;
import com.company.diary.vault.VaultService;
import com.company.diary.view.settings.SettingsView;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.textfield.PasswordField;
import com.vaadin.flow.component.textfield.TextField;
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

import static org.assertj.core.api.Assertions.assertThat;

@UiTest
@SpringBootTest(classes = {DiaryApplication.class, FlowuiTestAssistConfiguration.class})
@ActiveProfiles("test")
class SettingsUiTest {

    @Autowired
    ViewNavigators viewNavigators;
    @Autowired
    VaultService vaultService;
    @Autowired
    MoodService moodService;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    SystemAuthenticator authenticator;

    @BeforeEach
    void setUp() {
        authenticator.begin("admin");
        cleanUp();
    }

    @AfterEach
    void tearDown() {
        cleanUp();
        authenticator.end();
    }

    private void cleanUp() {
        vaultService.lock();
        String admin = "(select ID from USER_ where USERNAME = 'admin')";
        jdbc.update("delete from EMOTION_TAG where NAME like 'set-%' and OWNER_ID in " + admin);
        if (vaultService.hasVault()) {
            vaultService.reset();
        }
    }

    private SettingsView open() {
        viewNavigators.view(UiTestUtils.getCurrentView(), SettingsView.class).navigate();
        return UiTestUtils.getCurrentView();
    }

    private Dialog openedDialog() {
        return UI.getCurrent().getChildren().filter(c -> c instanceof Dialog d && d.isOpened())
                .map(Dialog.class::cast).reduce((a, b) -> b).orElseThrow(() -> new AssertionError("no dialog"));
    }

    @SuppressWarnings("unchecked")
    private <T extends Component> T find(Component root, String id) {
        return (T) UiComponentUtils.findComponent(root, id).orElseThrow(() -> new AssertionError("no " + id));
    }

    @Test
    void withoutVaultOnlySetupVisible() {
        SettingsView view = open();
        assertThat(UiTestUtils.<Button>getComponent(view, "setupButton").isVisible()).isTrue();
        assertThat(UiTestUtils.<Button>getComponent(view, "changeButton").isVisible()).isFalse();
        assertThat(UiTestUtils.<Button>getComponent(view, "resetButton").isVisible()).isFalse();
    }

    @Test
    void changePasswordKeepsVaultOpen() {
        vaultService.setup("old".toCharArray());
        SettingsView view = open();
        UiTestUtils.<Button>getComponent(view, "changeButton").click();
        Dialog d = openedDialog();
        ((PasswordField) find(d, "vault-old")).setValue("old");
        ((PasswordField) find(d, "vault-new")).setValue("new");
        ((PasswordField) find(d, "vault-repeat")).setValue("new");
        ((Button) find(d, "vault-change-ok")).click();
        assertThat(d.isOpened()).isFalse();
        assertThat(vaultService.isUnlocked()).isTrue();
        vaultService.lock();
        vaultService.unlock("new".toCharArray());
        assertThat(vaultService.isUnlocked()).isTrue();
    }

    @Test
    void changePasswordWrongOldShowsError() {
        vaultService.setup("old".toCharArray());
        SettingsView view = open();
        UiTestUtils.<Button>getComponent(view, "changeButton").click();
        Dialog d = openedDialog();
        ((PasswordField) find(d, "vault-old")).setValue("bad");
        ((PasswordField) find(d, "vault-new")).setValue("new");
        ((PasswordField) find(d, "vault-repeat")).setValue("new");
        ((Button) find(d, "vault-change-ok")).click();
        assertThat(d.isOpened()).isTrue();
        assertThat(((PasswordField) find(d, "vault-old")).isInvalid()).isTrue();
        vaultService.lock();
        vaultService.unlock("old".toCharArray());
    }

    @Test
    void changePasswordMismatchShowsError() {
        vaultService.setup("old".toCharArray());
        SettingsView view = open();
        UiTestUtils.<Button>getComponent(view, "changeButton").click();
        Dialog d = openedDialog();
        ((PasswordField) find(d, "vault-old")).setValue("old");
        ((PasswordField) find(d, "vault-new")).setValue("new");
        ((PasswordField) find(d, "vault-repeat")).setValue("other");
        ((Button) find(d, "vault-change-ok")).click();
        assertThat(d.isOpened()).isTrue();
        assertThat(((PasswordField) find(d, "vault-repeat")).isInvalid()).isTrue();
    }

    @Test
    void resetNeedsTypedWord() {
        vaultService.setup("pw".toCharArray());
        SettingsView view = open();
        UiTestUtils.<Button>getComponent(view, "resetButton").click();
        // first confirmation: Jmix option dialog — click its "yes"
        Dialog first = openedDialog();
        UiComponentUtils.findComponent(first, "yes").map(Button.class::cast).orElseThrow().click();
        Dialog second = openedDialog();
        Button ok = find(second, "vault-reset-ok");
        assertThat(ok.isEnabled()).isFalse();
        ((TextField) find(second, "vault-reset-word")).setValue("нет");
        assertThat(ok.isEnabled()).isFalse();
        ((TextField) find(second, "vault-reset-word")).setValue(view.message("reset.word"));
        assertThat(ok.isEnabled()).isTrue();
        ok.click();
        assertThat(vaultService.hasVault()).isFalse();
        assertThat(UiTestUtils.<Button>getComponent(view, "setupButton").isVisible()).isTrue();
    }

    @Test
    void ownTagsRenameAndDelete() {
        EmotionTag t = moodService.findOrCreateTag("set-скукаа").orElseThrow();
        SettingsView view = open();
        assertThat(view.tags()).extracting(EmotionTag::getName).contains("set-скукаа");
        view.renameTag(t, "set-скука");
        assertThat(view.tags()).extracting(EmotionTag::getName).contains("set-скука").doesNotContain("set-скукаа");
        view.renameTag(view.tags().stream().filter(x -> x.getName().equals("set-скука")).findFirst().orElseThrow(),
                "Радость"); // refused, notification shown, nothing changes
        assertThat(view.tags()).extracting(EmotionTag::getName).contains("set-скука");
        view.deleteTagConfirmed(view.tags().stream().filter(x -> x.getName().equals("set-скука")).findFirst()
                .orElseThrow());
        assertThat(view.tags()).extracting(EmotionTag::getName).doesNotContain("set-скука");
    }

    @Test
    void exportButtonExists() {
        SettingsView view = open();
        assertThat(UiTestUtils.<Button>getComponent(view, "exportButton").isEnabled()).isTrue();
    }
}
```

Первое подтверждение сброса строится через Jmix `Dialogs.createOptionDialog()` с `DialogAction(Type.YES)` и `Type.NO`. Если у кнопок в таком окне нет id `yes`, найди кнопку с текстом из `messages.getMessage("actions.Yes")` и запиши это решением. Если окно Jmix не находится среди детей `UI`, сделай первое подтверждение своим `Dialog` с кнопкой `vault-reset-confirm`, по образцу второго.

- [ ] **Step 2: Run** `./gradlew test --tests '*SettingsUiTest'` — Expected: ошибка компиляции, `SettingsView` не найден.

- [ ] **Step 3: Implement dialogs** (в `VaultDialogs`; конструктор получает ещё `Dialogs jmixDialogs`)

```java
    public void openChangePassword(final Runnable onDone) {
        Dialog dialog = new Dialog();
        dialog.setHeaderTitle(msg("change.header"));
        PasswordField old = new PasswordField(msg("change.old"));
        old.setId("vault-old");
        PasswordField password = new PasswordField(msg("change.new"));
        password.setId("vault-new");
        PasswordField repeat = new PasswordField(msg("setup.repeat"));
        repeat.setId("vault-repeat");
        VerticalLayout content = new VerticalLayout(old, password, repeat);
        content.setPadding(false);
        content.setWidth("24em");
        content.getChildren().forEach(c -> ((PasswordField) c).setWidthFull());
        dialog.add(content);

        Button ok = new Button(msg("ok"), e -> {
            old.setInvalid(false);
            repeat.setInvalid(false);
            if (password.getValue().isEmpty()) {
                password.setInvalid(true);
                password.setErrorMessage(msg("setup.empty"));
            } else if (!password.getValue().equals(repeat.getValue())) {
                repeat.setInvalid(true);
                repeat.setErrorMessage(msg("setup.mismatch"));
            } else {
                try {
                    vaultService.changePassword(old.getValue().toCharArray(), password.getValue().toCharArray());
                    old.clear();
                    password.clear();
                    repeat.clear();
                    dialog.close();
                    onDone.run();
                } catch (WrongVaultPasswordException ex) {
                    old.clear();
                    old.setInvalid(true);
                    old.setErrorMessage(msg("unlock.wrong"));
                } catch (VaultThrottledException ex) {
                    old.setInvalid(true);
                    old.setErrorMessage(String.format(msg("unlock.throttled"),
                            Math.max(1, ex.getRetryAfter().toSeconds())));
                }
            }
        });
        ok.setId("vault-change-ok");
        ok.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        dialog.getFooter().add(new Button(msg("cancel"), e -> dialog.close()), ok);
        dialog.open();
        old.focus();
    }

    public void openReset(final Runnable onDone) {
        jmixDialogs.createOptionDialog()
                .withHeader(msg("reset.header"))
                .withText(msg("reset.text"))
                .withActions(
                        new DialogAction(DialogAction.Type.YES).withHandler(e -> openResetWord(onDone)),
                        new DialogAction(DialogAction.Type.NO))
                .open();
    }

    private void openResetWord(final Runnable onDone) {
        Dialog dialog = new Dialog();
        dialog.setHeaderTitle(msg("reset.header"));
        TextField word = new TextField(String.format(msg("reset.typeWord"), msg("reset.word")));
        word.setId("vault-reset-word");
        word.setWidth("24em");
        word.setValueChangeMode(ValueChangeMode.EAGER);
        dialog.add(word);
        Button ok = new Button(msg("reset.ok"), e -> {
            vaultService.reset();
            dialog.close();
            onDone.run();
        });
        ok.setId("vault-reset-ok");
        ok.addThemeVariants(ButtonVariant.LUMO_ERROR, ButtonVariant.LUMO_PRIMARY);
        ok.setEnabled(false);
        word.addValueChangeListener(e -> ok.setEnabled(e.getValue().strip().equals(msg("reset.word"))));
        dialog.getFooter().add(new Button(msg("cancel"), e -> dialog.close()), ok);
        dialog.open();
        word.focus();
    }
```

Если `changePassword` не бросает исключение из-за того, что `vaultService.changePassword` вызывается до `checkThrottle`, это поведение сервиса, а не диалога; не трогай.

- [ ] **Step 4: Implement view**

`settings-view.xml`:

```xml
<?xml version="1.0" encoding="UTF-8" standalone="no"?>
<view xmlns="http://jmix.io/schema/flowui/view"
      title="msg://SettingsView.title">
    <layout>
        <h4 text="msg://section.password"/>
        <span id="passwordState"/>
        <hbox>
            <button id="setupButton" text="msg://password.setup" icon="KEY"/>
            <button id="changeButton" text="msg://password.change" icon="KEY"/>
            <button id="resetButton" text="msg://password.reset" icon="TRASH" themeNames="error tertiary"/>
        </hbox>
        <h4 text="msg://section.export"/>
        <span text="msg://export.hint"/>
        <button id="exportButton" text="msg://export.download" icon="DOWNLOAD"/>
        <h4 text="msg://section.tags"/>
        <vbox id="tagsBox" padding="false" width="100%"/>
    </layout>
</view>
```

`SettingsView.java`:

```java
package com.company.diary.view.settings;

import com.company.diary.entity.EmotionTag;
import com.company.diary.export.ExportService;
import com.company.diary.mood.MoodInvalidException;
import com.company.diary.mood.MoodService;
import com.company.diary.vault.VaultService;
import com.company.diary.vault.VaultUiEvent;
import com.company.diary.view.main.MainView;
import com.company.diary.view.vault.VaultDialogs;
import com.vaadin.flow.component.ClickEvent;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.router.Route;
import io.jmix.core.Messages;
import io.jmix.flowui.Dialogs;
import io.jmix.flowui.Notifications;
import io.jmix.flowui.action.DialogAction;
import io.jmix.flowui.download.DownloadFormat;
import io.jmix.flowui.download.Downloader;
import io.jmix.flowui.kit.component.button.JmixButton;
import io.jmix.flowui.view.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.event.EventListener;

import java.util.List;

/**
 * Secret password (set, change, reset), export, own emotion tags.
 */
@Route(value = "settings", layout = MainView.class)
@ViewController(id = "Settings")
@ViewDescriptor(path = "settings-view.xml")
public class SettingsView extends StandardView {

    @ViewComponent
    private Span passwordState;
    @ViewComponent
    private JmixButton setupButton;
    @ViewComponent
    private JmixButton changeButton;
    @ViewComponent
    private JmixButton resetButton;
    @ViewComponent
    private VerticalLayout tagsBox;

    @Autowired
    private VaultService vaultService;
    @Autowired
    private VaultDialogs vaultDialogs;
    @Autowired
    private ExportService exportService;
    @Autowired
    private MoodService moodService;
    @Autowired
    private Downloader downloader;
    @Autowired
    private Dialogs dialogs;
    @Autowired
    private Notifications notifications;
    @Autowired
    private Messages messages;

    private final Grid<EmotionTag> tagsGrid = new Grid<>();
    private List<EmotionTag> tags = List.of();

    @Subscribe
    public void onInit(final InitEvent event) {
        tagsGrid.setId("tagsGrid");
        tagsGrid.setAllRowsVisible(true);
        tagsGrid.addColumn(EmotionTag::getName).setHeader(message("tags.name"));
        tagsGrid.addComponentColumn(this::tagActions).setAutoWidth(true).setFlexGrow(0);
        tagsBox.add(tagsGrid);
        refresh();
    }

    @Subscribe(id = "setupButton", subject = "clickListener")
    public void onSetupButtonClick(final ClickEvent<JmixButton> event) {
        vaultDialogs.openSetup(this::refresh);
    }

    @Subscribe(id = "changeButton", subject = "clickListener")
    public void onChangeButtonClick(final ClickEvent<JmixButton> event) {
        vaultDialogs.openChangePassword(() -> {
            notifications.create(message("password.changed")).show();
            refresh();
        });
    }

    @Subscribe(id = "resetButton", subject = "clickListener")
    public void onResetButtonClick(final ClickEvent<JmixButton> event) {
        vaultDialogs.openReset(this::refresh);
    }

    @Subscribe(id = "exportButton", subject = "clickListener")
    public void onExportButtonClick(final ClickEvent<JmixButton> event) {
        downloader.download(exportService.exportZip(), exportService.fileName(), DownloadFormat.ZIP);
    }

    @EventListener
    public void onVaultUiEvent(final VaultUiEvent event) {
        refresh();
    }

    public List<EmotionTag> tags() {
        return tags;
    }

    public void renameTag(final EmotionTag tag, final String name) {
        try {
            moodService.renameTag(tag, name);
        } catch (MoodInvalidException e) {
            notifications.create(message("tags.renameFailed"))
                    .withType(Notifications.Type.WARNING).show();
        }
        refresh();
    }

    public void deleteTagConfirmed(final EmotionTag tag) {
        moodService.deleteTag(tag);
        refresh();
    }

    public String message(final String key) {
        return messages.getMessage(getClass(), key);
    }

    private HorizontalLayout tagActions(final EmotionTag tag) {
        Button rename = new Button(VaadinIcon.EDIT.create(), e -> openRename(tag));
        rename.addThemeVariants(ButtonVariant.LUMO_TERTIARY_INLINE);
        rename.setTooltipText(message("tags.rename"));
        Button delete = new Button(VaadinIcon.TRASH.create(), e -> dialogs.createOptionDialog()
                .withHeader(message("tags.deleteHeader"))
                .withText(String.format(message("tags.deleteText"), tag.getName()))
                .withActions(new DialogAction(DialogAction.Type.YES).withHandler(x -> deleteTagConfirmed(tag)),
                        new DialogAction(DialogAction.Type.NO))
                .open());
        delete.addThemeVariants(ButtonVariant.LUMO_TERTIARY_INLINE, ButtonVariant.LUMO_ERROR);
        delete.setTooltipText(message("tags.delete"));
        return new HorizontalLayout(rename, delete);
    }

    private void openRename(final EmotionTag tag) {
        TextField field = new TextField();
        field.setValue(tag.getName());
        field.setWidthFull();
        com.vaadin.flow.component.dialog.Dialog dialog = new com.vaadin.flow.component.dialog.Dialog(field);
        dialog.setHeaderTitle(message("tags.rename"));
        Button ok = new Button(message("ok"), e -> {
            dialog.close();
            renameTag(tag, field.getValue());
        });
        ok.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        dialog.getFooter().add(new Button(message("cancel"), e -> dialog.close()), ok);
        dialog.open();
        field.focus();
    }

    private void refresh() {
        boolean hasVault = vaultService.hasVault();
        setupButton.setVisible(!hasVault);
        changeButton.setVisible(hasVault);
        resetButton.setVisible(hasVault);
        passwordState.setText(message(hasVault ? "password.set" : "password.notSet"));
        tags = moodService.ownTags();
        tagsGrid.setItems(tags);
    }
}
```

`MoodView.message` устроен так же, публичный `message(key)` используется в тестах.

Права: в `DiaryUserRole.views()` добавь `"Settings"` в `viewIds` и `menuIds`. В `menu.xml` после `MoodCheckIn.list`:

```xml
        <item view="Settings" title="msg://com.company.diary.view.settings/SettingsView.title"/>
```

Сообщения, группа `com.company.diary.view.settings`:

| ключ | ru | en |
|---|---|---|
| SettingsView.title | Настройки | Settings |
| section.password | Секретный пароль | Secret password |
| password.set | Секретный пароль задан. Закрытые блоки и заметки открываются только им. | The secret password is set. Locked blocks and notes open only with it. |
| password.notSet | Секретный пароль не задан, замки пока недоступны. | No secret password yet, locks are unavailable. |
| password.setup | Задать пароль | Set password |
| password.change | Сменить пароль | Change password |
| password.reset | Сбросить пароль | Reset password |
| password.changed | Пароль изменён | Password changed |
| section.export | Экспорт | Export |
| export.hint | ZIP-архив: diary.json со всеми данными (закрытое остаётся зашифрованным) и Markdown для чтения. | ZIP: diary.json with all data (locked texts stay encrypted) and Markdown for reading. |
| export.download | Скачать архив | Download archive |
| section.tags | Мои метки эмоций | My emotion tags |
| tags.name | Название | Name |
| tags.rename | Переименовать | Rename |
| tags.delete | Удалить | Delete |
| tags.deleteHeader | Удалить метку? | Delete tag? |
| tags.deleteText | Метка «%s» пропадёт из всех отметок, сами отметки останутся. | Tag "%s" will be removed from all check-ins; the check-ins stay. |
| tags.renameFailed | Такое название уже есть или оно пустое | This name is already taken or empty |
| ok | ОК | OK |
| cancel | Отмена | Cancel |

Группа `com.company.diary.view.vault` (дополнить):

| ключ | ru | en |
|---|---|---|
| change.header | Смена секретного пароля | Change secret password |
| change.old | Текущий пароль | Current password |
| change.new | Новый пароль | New password |
| reset.header | Сброс секретного пароля | Reset secret password |
| reset.text | Все закрытые блоки и заметки пропадут навсегда, их нельзя будет открыть даже старым паролем. Продолжить? | All locked blocks and notes will be lost forever, even the old password won't open them. Continue? |
| reset.typeWord | Чтобы подтвердить, впишите слово %s | To confirm, type %s |
| reset.word | СБРОС | RESET |
| reset.ok | Сбросить | Reset |

- [ ] **Step 5: Run** `./gradlew test --tests '*SettingsUiTest' --tests '*MessagesParityTest'` — Expected: PASS.

- [ ] **Step 6: Commit**

```bash
git add -A src
git commit -m "Settings view: secret password, export download, own tags"
```

---

### Task 5: Защита входа, README, уборка

**Files:**
- Modify: `src/main/resources/application.properties`
- Modify: `README.md`
- Delete: `src/main/resources/META-INF/resources/themes/diary-lumo/`
- Test: `src/test/java/com/company/diary/security/LoginBruteForceTest.java`

- [ ] **Step 1: Write the failing test**

```java
package com.company.diary.security;

import com.company.diary.test_support.DiaryTestUsers;
import io.jmix.core.security.AuthenticationManagerSupplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
class LoginBruteForceTest {

    static final String USER = "bruteforce-u";

    @Autowired
    AuthenticationManagerSupplier authenticationManagerSupplier;
    @Autowired
    DiaryTestUsers users;

    @BeforeEach
    void setUp() {
        users.create(USER, DiaryUserRole.CODE, DiaryOwnRowsRole.CODE);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("10.0.0.7");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    }

    @AfterEach
    void tearDown() {
        RequestContextHolder.resetRequestAttributes();
        users.removeAll(USER);
    }

    @Test
    void fiveWrongPasswordsBlockLogin() {
        AuthenticationManager manager = authenticationManagerSupplier.getAuthenticationManager();
        for (int i = 0; i < 5; i++) {
            assertThatThrownBy(() -> manager.authenticate(new UsernamePasswordAuthenticationToken(USER, "wrong")))
                    .isInstanceOf(BadCredentialsException.class);
        }
        assertThatThrownBy(() -> manager.authenticate(
                new UsernamePasswordAuthenticationToken(USER, DiaryTestUsers.PASSWORD)))
                .isInstanceOf(LockedException.class);
    }
}
```

Пароль, с которым `DiaryTestUsers.create` заводит пользователей, посмотри в этом классе. Если константы `PASSWORD` нет, добавь её в тестовый класс поддержки, а не в рабочий код. Если `getIpAddress` в `BruteForceProtectionAuthenticationChecks` берёт адрес не из `RequestContextHolder`, а из внедрённого `HttpServletRequest`, сделай так, чтобы запрос в тесте был виден в обоих местах, и запиши это решением. Проверь, что `spring-test` (`MockHttpServletRequest`) есть в testClasspath: он входит в `spring-boot-starter-test`.

- [ ] **Step 2: Run** `./gradlew test --tests '*LoginBruteForceTest'` — Expected: FAIL. Шестая попытка с верным паролем проходит, потому что защита выключена.

- [ ] **Step 3: Enable** (в `application.properties`, рядом с `diary.vault.*`)

```properties
# Login brute-force protection: 5 wrong passwords in a row block login+IP for 5 minutes
jmix.security.bruteforceprotection.enabled=true
jmix.security.bruteforceprotection.max-login-attempts-number=5
jmix.security.bruteforceprotection.block-interval=5m
```

- [ ] **Step 4: Run** `./gradlew test --tests '*LoginBruteForceTest' --tests '*UserUiTest' --tests '*UserTest'` — Expected: PASS.

- [ ] **Step 5: Delete unused theme**

```bash
grep -rn "diary-lumo" src build.gradle || git rm -r src/main/resources/META-INF/resources/themes/diary-lumo
```

Expected: `grep` ничего не находит, папка удалена.

- [ ] **Step 6: README** — полностью заменить на текст ниже: двуязычный, сначала русский, потом английский, с тем же содержанием.

```markdown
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

Вход по умолчанию: `admin` / `admin`. Пользователей заводит администратор в «Пользователи» и даёт им роли `diary-user` и `diary-own-rows`. Саморегистрации нет.

Тесты: `./gradlew test`. Нужен Docker, база поднимается через Testcontainers.

## Перед тем как открыть дневник другим людям

- Смените пароль `admin` и удалите `ui.login.defaultUsername` и `ui.login.defaultPassword` из `application.properties`.
- У `admin` стоит роль полного доступа `system-full-access`, она видит всё, в том числе открытые записи всех пользователей. Для боевой установки заведите администратору отдельную учётку с ролью `user-admin` (только управление пользователями) и снимите полный доступ с `admin`.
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
- `diary.json`: записи с блоками, отметки, свои шаблоны и метки. Закрытые тексты лежат шифротекстом (`cipher`, `nonce`, `aad` в base64) вместе с параметрами хранилища: солью, параметрами Argon2, `wrappedKey`, `wrapNonce`. Зная секретный пароль, их можно расшифровать вне дневника;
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

Default login `admin` / `admin`. The administrator creates users in "Users" and grants them `diary-user` and `diary-own-rows`; there is no self sign-up.

Tests: `./gradlew test` (needs Docker, PostgreSQL comes from Testcontainers).

## Before letting other people in

- Change the `admin` password and remove `ui.login.defaultUsername` / `ui.login.defaultPassword` from `application.properties`.
- `admin` has `system-full-access` and sees everything, including other users' open entries. For a real installation create a separate administrator with `user-admin` only (user management) and take full access away from `admin`.
- Put the diary behind HTTPS (a reverse proxy such as nginx or Caddy). Without it the secret password travels in clear text.
- Back up the database; locked blocks stay encrypted in backups.

## What is protected and what is not

**Locked blocks, cells and notes** are stored only as AES-256-GCM ciphertext. Every user has their own data key, wrapped by a key derived from the secret password (Argon2id, 64 MiB, 3 passes). A leaked database, a backup or a curious administrator cannot read them.

**Not protected:** open blocks, entry titles, dates, mood scores and tags (charts are built from them), shared practice templates.

**While the diary is open, the key is in the server's memory**, so whoever controls the server could in theory get it: encryption happens on the server, not in the browser, and Java cannot guarantee that no copies of the key or text stay in memory. The diary locks itself after 15 minutes of inactivity (`diary.vault.idle-timeout`) and on logout.

**A forgotten secret password cannot be recovered**: it is stored nowhere. "Reset password" in Settings lets you set a new one, but everything locked is lost.

Login is protected against brute force: 5 wrong passwords block login+IP for 5 minutes. 5 wrong secret passwords start a pause of 30 seconds up to 15 minutes.

## Export

Settings → Download archive. `diary.json` holds entries with blocks, check-ins, own templates and tags; locked texts are ciphertext (`cipher`, `nonce`, `aad`, base64) together with the vault parameters (salt, Argon2 parameters, `wrappedKey`, `wrapNonce`), so they can be decrypted outside the diary with the secret password. `entries/*.md` (one file per entry) and `mood.md` are for reading, locked texts appear as "🔒 hidden". No import yet.

## License

<!-- Choose a license before publishing (e.g. MIT or Apache-2.0) and put it in LICENSE. -->
```

Сверь с кодом коды ролей (`system-full-access`, `user-admin`, `diary-user`, `diary-own-rows`) и имя сервиса в `docker-compose.yml`. Названия переменных окружения проверь по тому, как Spring разбирает `main.datasource.url`. Если что-то не совпадает, исправь текст README, а не код. Лицензию выбирает пользователь; спроси об этом в итоговом сообщении, сам не выбирай.

- [ ] **Step 7: Run full suite** `./gradlew test` — Expected: все тесты PASS (125 старых плюс новые этого этапа).

- [ ] **Step 8: Commit**

```bash
git add -A src README.md
git commit -m "Login brute-force protection, README, remove unused Lumo theme"
```

---

## Ручная проверка после всех задач

На `./gradlew bootRun --args='--server.port=8091'`, через Playwright (snapshot и evaluate, скриншоты в этом окружении не работают):

1. Список записей: фильтр «с даты» и тип сужают список, шаблон сам ставит тип «практики».
2. «Настройки»:
   - без пароля видна только кнопка «Задать пароль»;
   - задать пароль, затем сменить его: после смены дневник открыт, новый пароль открывает дневник после закрытия;
   - сброс: после «Да» второе окно, кнопка активна только после слова «СБРОС».
3. Экспорт: кнопка отдаёт ZIP. Скачать его через `evaluate`/сеть или проверить ответ сервера. Внутри `diary.json`, `entries/…md` и `mood.md`, нет исходного текста закрытого блока.
4. Свои метки: переименование, попытка дать имя «Радость» (предупреждение), удаление.
5. Вход: 5 неверных паролей подряд, шестой верный не пускает.

Тестовые данные и хранилище `admin` после проверки удалить.
