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
