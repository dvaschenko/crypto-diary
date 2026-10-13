package com.company.diary.mood;

import com.company.diary.entity.EmotionTag;
import com.company.diary.entity.Entry;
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

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class MoodServiceTest {

    static final String PREFIX = "mood-svc-";
    static final String ALICE = PREFIX + "alice";
    static final String BOB = PREFIX + "bob";
    static final ZoneId MSK = ZoneId.of("Europe/Moscow");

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
        jdbc.update("delete from ENTRY where OWNER_ID in " + owners, PREFIX + "%");
        users.removeAll(PREFIX);
    }

    private <T> T as(String user, Supplier<T> op) {
        return authenticator.withUser(user, op::get);
    }

    private EmotionTag tag(String code) {
        return dataManager.load(EmotionTag.class).query("e.code = ?1", code).one();
    }

    /** A check-in by the current user at the given local time in Moscow. */
    private MoodCheckIn checkInAt(String localDateTime, int score, String... codes) {
        MoodCheckIn c = moodService.checkIn(score, java.util.Arrays.stream(codes).map(this::tag).toList(),
                null, false, null);
        OffsetDateTime at = java.time.LocalDateTime.parse(localDateTime).atZone(MSK).toOffsetDateTime();
        jdbc.update("update MOOD_CHECK_IN set CHECKED_AT = ? where ID = ?", at, c.getId());
        return c;
    }

    @Test
    void availableTagsBuiltInsFirstThenOwnByName() {
        as(ALICE, () -> {
            moodService.findOrCreateTag("я");
            moodService.findOrCreateTag("Б");
            List<EmotionTag> tags = moodService.availableTags();
            assertThat(tags).hasSize(12);
            assertThat(tags.subList(0, 10)).extracting(EmotionTag::getCode)
                    .containsExactly("joy", "calm", "gratitude", "interest", "tiredness",
                            "anxiety", "sadness", "irritation", "anger", "loneliness");
            assertThat(tags.subList(10, 12)).extracting(EmotionTag::getName).containsExactly("Б", "я");
            return null;
        });
        as(BOB, () -> {
            assertThat(moodService.availableTags()).hasSize(10);
            return null;
        });
    }

    @Test
    void ownTagNotDuplicated() {
        as(ALICE, () -> {
            assertThat(moodService.findOrCreateTag("Тревога")).map(EmotionTag::getCode).contains("anxiety");
            assertThat(moodService.findOrCreateTag(" joy ")).map(EmotionTag::getCode).contains("joy");
            EmotionTag first = moodService.findOrCreateTag(" скука ").orElseThrow();
            EmotionTag second = moodService.findOrCreateTag("Скука").orElseThrow();
            assertThat(second.getId()).isEqualTo(first.getId());
            assertThat(first.getName()).isEqualTo("скука");
            assertThat(moodService.findOrCreateTag("   ")).isEmpty();
            assertThat(moodService.findOrCreateTag(null)).isEmpty();
            assertThat(moodService.availableTags()).hasSize(11);
            return null;
        });
    }

    @Test
    void checkInSavesTagsNoteAndEntry() {
        as(ALICE, () -> {
            Entry entry = dataManager.create(Entry.class);
            entry.setEntryDate(LocalDate.now());
            dataManager.save(entry);
            EmotionTag own = moodService.findOrCreateTag("своя").orElseThrow();
            MoodCheckIn c = moodService.checkIn(4, List.of(tag("joy"), own), "ok", false, entry);
            Map<String, Object> row = jdbc.queryForMap(
                    "select SCORE, NOTE_PLAIN, ENTRY_ID from MOOD_CHECK_IN where ID = ?", c.getId());
            assertThat(row).containsEntry("SCORE", 4).containsEntry("NOTE_PLAIN", "ok")
                    .containsEntry("ENTRY_ID", entry.getId());
            assertThat(jdbc.queryForObject("select count(*) from MOOD_CHECK_IN_TAG where CHECK_IN_ID = ?",
                    Integer.class, c.getId())).isEqualTo(2);
            return null;
        });
    }

    @Test
    void blankNoteStoredAsNull() {
        as(ALICE, () -> {
            MoodCheckIn c = moodService.checkIn(3, List.of(), "   ", true, null);
            Map<String, Object> row = jdbc.queryForMap(
                    "select NOTE_PLAIN, NOTE_LOCKED from MOOD_CHECK_IN where ID = ?", c.getId());
            assertThat(row).containsEntry("NOTE_PLAIN", null).containsEntry("NOTE_LOCKED", false);
            return null;
        });
    }

    @Test
    void dayUsesLocalZone() {
        as(ALICE, () -> {
            checkInAt("2026-10-10T23:30", 1);
            checkInAt("2026-10-11T00:10", 5);
            checkInAt("2026-10-09T23:59", 3); // before the period
            MoodStats stats = moodService.stats(LocalDate.of(2026, 10, 10), LocalDate.of(2026, 10, 11), MSK);
            assertThat(stats.days()).containsExactly(
                    new MoodStats.DayMood(LocalDate.of(2026, 10, 10), 1.0, 1),
                    new MoodStats.DayMood(LocalDate.of(2026, 10, 11), 5.0, 1));
            return null;
        });
    }

    @Test
    void emptyDaysHaveNullAverage() {
        as(ALICE, () -> {
            checkInAt("2026-10-02T12:00", 2);
            checkInAt("2026-10-02T13:00", 3);
            MoodStats stats = moodService.stats(LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 3), MSK);
            assertThat(stats.days()).containsExactly(
                    new MoodStats.DayMood(LocalDate.of(2026, 10, 1), null, 0),
                    new MoodStats.DayMood(LocalDate.of(2026, 10, 2), 2.5, 2),
                    new MoodStats.DayMood(LocalDate.of(2026, 10, 3), null, 0));
            return null;
        });
    }

    @Test
    void tagFrequencyOnLowAndHighDays() {
        as(ALICE, () -> {
            checkInAt("2026-10-01T10:00", 1, "anxiety");
            checkInAt("2026-10-01T20:00", 2, "anxiety", "tiredness");
            checkInAt("2026-10-02T10:00", 5, "joy");
            checkInAt("2026-10-02T20:00", 4, "joy", "calm");
            checkInAt("2026-10-03T10:00", 3, "interest");
            MoodStats stats = moodService.stats(LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 3), MSK);
            assertThat(stats.lowDayTags()).extracting(t -> t.tag().getCode(), MoodStats.TagCount::count)
                    .containsExactly(org.assertj.core.groups.Tuple.tuple("anxiety", 2L),
                            org.assertj.core.groups.Tuple.tuple("tiredness", 1L));
            assertThat(stats.highDayTags()).extracting(t -> t.tag().getCode(), MoodStats.TagCount::count)
                    .containsExactly(org.assertj.core.groups.Tuple.tuple("joy", 2L),
                            org.assertj.core.groups.Tuple.tuple("calm", 1L));
            return null;
        });
    }

    @Test
    void statsSeeOnlyOwnCheckIns() {
        as(ALICE, () -> checkInAt("2026-10-02T12:00", 1, "anxiety"));
        as(BOB, () -> {
            LocalDate from = LocalDate.of(2026, 10, 1);
            LocalDate to = LocalDate.of(2026, 10, 3);
            assertThat(moodService.checkIns(from, to, MSK)).isEmpty();
            MoodStats stats = moodService.stats(from, to, MSK);
            assertThat(stats.days()).allMatch(d -> d.count() == 0);
            assertThat(stats.lowDayTags()).isEmpty();
            return null;
        });
    }

    @Test
    void deleteRemovesOwnCheckIn() {
        as(ALICE, () -> {
            MoodCheckIn c = checkInAt("2026-10-02T12:00", 1, "anxiety");
            moodService.delete(c);
            assertThat(jdbc.queryForObject("select count(*) from MOOD_CHECK_IN where ID = ?", Integer.class,
                    c.getId())).isZero();
            return Optional.empty();
        });
    }
}
