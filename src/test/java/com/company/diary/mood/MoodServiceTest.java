package com.company.diary.mood;

import com.company.diary.doc.DiaryCache;
import com.company.diary.doc.MoodDoc;
import com.company.diary.security.DiaryOwnRowsRole;
import com.company.diary.security.DiaryUserRole;
import com.company.diary.test_support.DiaryTestUsers;
import com.company.diary.vault.VaultService;
import io.jmix.core.security.SystemAuthenticator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.groups.Tuple.tuple;

@SpringBootTest
@ActiveProfiles("test")
class MoodServiceTest {

    static final String USER = "mood-svc-u";
    static final ZoneId MSK = ZoneId.of("Europe/Moscow");

    @Autowired
    MoodService moodService;
    @Autowired
    DiaryCache cache;
    @Autowired
    VaultService vaultService;
    @Autowired
    SystemAuthenticator authenticator;
    @Autowired
    DiaryTestUsers users;
    @Autowired
    JdbcTemplate jdbc;

    @BeforeEach
    void setUp() {
        users.create(USER, DiaryUserRole.CODE, DiaryOwnRowsRole.CODE);
        as(() -> {
            vaultService.setup("pw".toCharArray());
            return null;
        });
    }

    @AfterEach
    void tearDown() {
        as(() -> {
            vaultService.lock();
            return null;
        });
        String owner = "(select ID from USER_ where USERNAME = ?)";
        jdbc.update("delete from SEALED_DOCUMENT where OWNER_ID in " + owner, USER);
        jdbc.update("delete from USER_KEYS where USER_ID in " + owner, USER);
        users.removeAll(USER);
    }

    private <T> T as(Supplier<T> op) {
        return authenticator.withUser(USER, op::get);
    }

    private MoodDoc at(String local, int score, String... tags) {
        MoodDoc m = moodService.checkIn(score, List.of(tags), null, null);
        m.setAt(LocalDateTime.parse(local).atZone(MSK).toOffsetDateTime());
        return cache.save(m);
    }

    @Test
    void tagsBuiltInFirstThenOwnAndNoDuplicates() {
        as(() -> {
            assertThat(moodService.findOrCreateTag("Тревога")).contains("anxiety");
            assertThat(moodService.findOrCreateTag(" joy ")).contains("joy");
            String own = moodService.findOrCreateTag(" скука ").orElseThrow();
            assertThat(own).startsWith("own:");
            assertThat(moodService.findOrCreateTag("СКУКА")).contains(own);
            assertThat(moodService.findOrCreateTag("  ")).isEmpty();
            List<TagChoice> tags = moodService.availableTags();
            assertThat(tags).hasSize(11);
            assertThat(tags.get(0).key()).isEqualTo("joy");
            assertThat(tags.get(10)).extracting(TagChoice::name, TagChoice::own).containsExactly("скука", true);
            return null;
        });
    }

    @Test
    void blindCheckInWithBuiltInTagsAndNewOwnTag() {
        as(() -> {
            vaultService.lock();
            assertThat(moodService.availableTags()).hasSize(10).noneMatch(TagChoice::own);
            String own = moodService.findOrCreateTag("вслепую").orElseThrow();
            moodService.checkIn(2, List.of("anxiety", own), "заметка", null);
            vaultService.unlock("pw".toCharArray());
            assertThat(cache.moods()).singleElement().satisfies(m -> {
                assertThat(m.getScore()).isEqualTo(2);
                assertThat(m.getNote()).isEqualTo("заметка");
                assertThat(m.getTags()).containsExactly("anxiety", own);
            });
            assertThat(moodService.tagName(own)).isEqualTo("вслепую");
            return null;
        });
    }

    @Test
    void scoreOutsideOneToFiveRejected() {
        as(() -> {
            assertThatThrownBy(() -> moodService.checkIn(0, List.of(), null, null))
                    .isInstanceOf(MoodInvalidException.class);
            assertThatThrownBy(() -> moodService.checkIn(6, List.of(), null, null))
                    .isInstanceOf(MoodInvalidException.class);
            return null;
        });
    }

    @Test
    void dailyAverageUsesZoneAndEmptyDaysAreGaps() {
        as(() -> {
            at("2026-10-10T23:30", 1);
            at("2026-10-11T00:10", 5);
            at("2026-10-11T12:00", 4);
            at("2026-10-09T23:59", 3);
            MoodStats stats = moodService.stats(LocalDate.of(2026, 10, 10), LocalDate.of(2026, 10, 12), MSK);
            assertThat(stats.days()).containsExactly(
                    new MoodStats.DayMood(LocalDate.of(2026, 10, 10), 1.0, 1),
                    new MoodStats.DayMood(LocalDate.of(2026, 10, 11), 4.5, 2),
                    new MoodStats.DayMood(LocalDate.of(2026, 10, 12), null, 0));
            return null;
        });
    }

    @Test
    void tagFrequencyOnLowAndHighDays() {
        as(() -> {
            at("2026-10-01T10:00", 1, "anxiety");
            at("2026-10-01T20:00", 2, "anxiety", "tiredness");
            at("2026-10-02T10:00", 5, "joy");
            at("2026-10-02T20:00", 4, "joy", "calm");
            at("2026-10-03T10:00", 3, "interest");
            MoodStats stats = moodService.stats(LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 3), MSK);
            assertThat(stats.lowDayTags()).extracting(MoodStats.TagCount::tag, MoodStats.TagCount::count)
                    .containsExactly(tuple("anxiety", 2L), tuple("tiredness", 1L));
            assertThat(stats.highDayTags()).extracting(MoodStats.TagCount::tag, MoodStats.TagCount::count)
                    .containsExactly(tuple("joy", 2L), tuple("calm", 1L));
            return null;
        });
    }

    @Test
    void renameAndDeleteOwnTag() {
        as(() -> {
            String own = moodService.findOrCreateTag("скукаа").orElseThrow();
            moodService.findOrCreateTag("азарт");
            MoodDoc m = moodService.checkIn(3, List.of(own, "joy"), null, null);
            moodService.renameTag(own, " скука ");
            assertThat(moodService.tagName(own)).isEqualTo("скука");
            assertThatThrownBy(() -> moodService.renameTag(own, "Радость")).isInstanceOf(MoodInvalidException.class);
            assertThatThrownBy(() -> moodService.renameTag(own, "АЗАРТ")).isInstanceOf(MoodInvalidException.class);
            assertThatThrownBy(() -> moodService.renameTag("joy", "x")).isInstanceOf(MoodInvalidException.class);
            moodService.deleteTag(own);
            assertThat(moodService.ownTags()).extracting(TagChoice::name).containsExactly("азарт");
            assertThat(cache.find(m.getId(), MoodDoc.class).orElseThrow().getTags()).containsExactly("joy");
            return null;
        });
    }
}
