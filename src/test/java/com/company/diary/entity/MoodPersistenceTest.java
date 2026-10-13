package com.company.diary.entity;

import io.jmix.core.FetchPlan;
import io.jmix.core.Messages;
import io.jmix.core.UnconstrainedDataManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
class MoodPersistenceTest {

    @Autowired
    UnconstrainedDataManager dataManager;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    Messages messages;

    @AfterEach
    void tearDown() {
        jdbc.update("delete from MOOD_CHECK_IN where NOTE_PLAIN like 'persist-%'");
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
            String key = "emotion." + t.getCode();
            assertThat(messages.getMessage("com.company.diary.mood", key, Locale.of("ru"))).isNotEqualTo(key);
            assertThat(messages.getMessage("com.company.diary.mood", key, Locale.ENGLISH)).isNotEqualTo(key);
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
