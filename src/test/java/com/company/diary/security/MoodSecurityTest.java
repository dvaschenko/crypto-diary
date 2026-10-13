package com.company.diary.security;

import com.company.diary.entity.EmotionTag;
import com.company.diary.entity.Entry;
import com.company.diary.entity.MoodCheckIn;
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
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
class MoodSecurityTest {

    static final String PREFIX = "mood-sec-";
    static final String ALICE = PREFIX + "alice";
    static final String BOB = PREFIX + "bob";
    static final String ADMIN = PREFIX + "admin";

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

    UUID aliceTagId;
    UUID aliceEntryId;
    UUID aliceCheckInId;

    @BeforeEach
    void setUp() {
        users.create(ALICE, DiaryUserRole.CODE, DiaryOwnRowsRole.CODE);
        users.create(BOB, DiaryUserRole.CODE, DiaryOwnRowsRole.CODE);
        users.create(ADMIN, UserAdminRole.CODE);
        authenticator.withUser(ALICE, () -> {
            EmotionTag tag = dataManager.create(EmotionTag.class);
            tag.setName("alice-tag");
            Entry entry = dataManager.create(Entry.class);
            entry.setEntryDate(LocalDate.now());
            entry.setTitle("alice entry");
            MoodCheckIn c = dataManager.create(MoodCheckIn.class);
            c.setAt(OffsetDateTime.now());
            c.setScore(2);
            c.setEntry(entry);
            c.setTags(new ArrayList<>(List.of(tag, builtIn("joy"))));
            dataManager.save(tag, entry, c);
            aliceTagId = tag.getId();
            aliceEntryId = entry.getId();
            aliceCheckInId = c.getId();
            return null;
        });
    }

    @AfterEach
    void tearDown() {
        String owners = "(select ID from USER_ where USERNAME like ?)";
        jdbc.update("delete from MOOD_CHECK_IN where OWNER_ID in " + owners, PREFIX + "%");
        jdbc.update("delete from EMOTION_TAG where OWNER_ID in " + owners, PREFIX + "%");
        jdbc.update("delete from ENTRY where OWNER_ID in " + owners, PREFIX + "%");
        users.removeAll(PREFIX);
    }

    private EmotionTag builtIn(String code) {
        return unconstrained.load(EmotionTag.class).query("e.code = ?1", code).one();
    }

    private MoodCheckIn bobCheckIn() {
        MoodCheckIn c = dataManager.create(MoodCheckIn.class);
        c.setAt(OffsetDateTime.now());
        c.setScore(3);
        return c;
    }

    private int checkInsOf(String username) {
        return jdbc.queryForObject("""
                select count(*) from MOOD_CHECK_IN c join USER_ u on u.ID = c.OWNER_ID where u.USERNAME = ?""",
                Integer.class, username);
    }

    @Test
    void bobDoesNotSeeAliceCheckIns() {
        authenticator.withUser(BOB, () -> {
            assertThat(dataManager.load(MoodCheckIn.class).all().list()).isEmpty();
            assertThat(dataManager.load(MoodCheckIn.class).id(aliceCheckInId).optional()).isEmpty();
            return null;
        });
    }

    @Test
    void bobSeesBuiltInButNotAliceTags() {
        authenticator.withUser(BOB, () -> {
            List<EmotionTag> tags = dataManager.load(EmotionTag.class).all().list();
            assertThat(tags).hasSize(10).allMatch(t -> t.getOwner() == null);
            return null;
        });
        authenticator.withUser(ALICE, () -> {
            assertThat(dataManager.load(EmotionTag.class).all().list()).hasSize(11);
            return null;
        });
    }

    @Test
    void cannotAttachForeignTag() {
        EmotionTag foreign = unconstrained.load(EmotionTag.class).id(aliceTagId).one();
        assertThatThrownBy(() -> authenticator.withUser(BOB, () -> {
            MoodCheckIn c = bobCheckIn();
            c.setTags(new ArrayList<>(List.of(foreign)));
            return dataManager.save(c);
        }));
        assertThat(checkInsOf(BOB)).isZero();
    }

    @Test
    void cannotAttachForeignTagToExistingCheckIn() {
        EmotionTag foreign = unconstrained.load(EmotionTag.class).id(aliceTagId).one();
        UUID id = authenticator.withUser(BOB, () -> dataManager.save(bobCheckIn()).getId());
        assertThatThrownBy(() -> authenticator.withUser(BOB, () -> {
            MoodCheckIn c = dataManager.load(MoodCheckIn.class).id(id)
                    .fetchPlan(fp -> fp.addFetchPlan(FetchPlan.BASE).add("tags", FetchPlan.BASE)).one();
            c.getTags().add(foreign);
            return dataManager.save(c);
        }));
        assertThat(jdbc.queryForObject("select count(*) from MOOD_CHECK_IN_TAG where CHECK_IN_ID = ?",
                Integer.class, id)).isZero();
    }

    @Test
    void cannotLinkForeignEntry() {
        Entry foreign = unconstrained.load(Entry.class).id(aliceEntryId).one();
        assertThatThrownBy(() -> authenticator.withUser(BOB, () -> {
            MoodCheckIn c = bobCheckIn();
            c.setEntry(foreign);
            return dataManager.save(c);
        }));
        assertThat(checkInsOf(BOB)).isZero();
    }

    @Test
    void nobodyEditsBuiltInTag() {
        assertThatThrownBy(() -> authenticator.withUser(ALICE, () -> {
            EmotionTag joy = dataManager.load(EmotionTag.class).query("e.code = 'joy'").one();
            joy.setName("x");
            return dataManager.save(joy);
        }));
        assertThat(jdbc.queryForObject("select NAME from EMOTION_TAG where CODE = 'joy'", String.class)).isNull();
    }

    @Test
    void bobCannotChangeOrDeleteAliceData() {
        MoodCheckIn aliceCheckIn = unconstrained.load(MoodCheckIn.class).id(aliceCheckInId).one();
        assertThatThrownBy(() -> authenticator.withUser(BOB, () -> {
            dataManager.remove(aliceCheckIn);
            return null;
        }));
        aliceCheckIn.setScore(5);
        assertThatThrownBy(() -> authenticator.withUser(BOB, () -> dataManager.save(aliceCheckIn)));
        EmotionTag aliceTag = unconstrained.load(EmotionTag.class).id(aliceTagId).one();
        aliceTag.setName("hacked");
        assertThatThrownBy(() -> authenticator.withUser(BOB, () -> dataManager.save(aliceTag)));
        assertThat(jdbc.queryForObject("select SCORE from MOOD_CHECK_IN where ID = ?", Integer.class, aliceCheckInId))
                .isEqualTo(2);
        assertThat(jdbc.queryForObject("select NAME from EMOTION_TAG where ID = ?", String.class, aliceTagId))
                .isEqualTo("alice-tag");
    }

    @Test
    void userAdminCannotReadCheckIns() {
        authenticator.withUser(ADMIN, () -> {
            assertThat(dataManager.load(MoodCheckIn.class).all().list()).isEmpty();
            return null;
        });
    }
}
