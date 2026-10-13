package com.company.diary.view;

import com.company.diary.DiaryApplication;
import com.company.diary.entity.EmotionTag;
import com.company.diary.entity.MoodCheckIn;
import com.company.diary.mood.MoodService;
import com.company.diary.vault.VaultService;
import com.company.diary.view.mood.MoodView;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.radiobutton.RadioButtonGroup;
import io.jmix.chartsflowui.data.item.MapDataItem;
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

import java.time.OffsetDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@UiTest
@SpringBootTest(classes = {DiaryApplication.class, FlowuiTestAssistConfiguration.class})
@ActiveProfiles("test")
class MoodViewUiTest {

    @Autowired
    DataManager dataManager;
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
        if (!vaultService.hasVault()) {
            vaultService.setup("pw".toCharArray());
        }
        vaultService.lock();
        cleanUp();
    }

    @AfterEach
    void tearDown() {
        vaultService.lock();
        cleanUp();
        authenticator.end();
    }

    private void cleanUp() {
        jdbc.update("update USER_ set TIME_ZONE_ID = null where USERNAME = 'admin'");
        jdbc.update("delete from MOOD_CHECK_IN where OWNER_ID in (select ID from USER_ where USERNAME = 'admin')");
    }

    private EmotionTag tag(String code) {
        return dataManager.load(EmotionTag.class).query("e.code = ?1", code).one();
    }

    private MoodCheckIn checkIn(int score, int daysAgo, String... codes) {
        MoodCheckIn c = moodService.checkIn(score, java.util.Arrays.stream(codes).map(this::tag).toList(),
                null, false, null);
        if (daysAgo > 0) {
            jdbc.update("update MOOD_CHECK_IN set CHECKED_AT = ? where ID = ?",
                    OffsetDateTime.now().minusDays(daysAgo), c.getId());
        }
        return c;
    }

    private MoodView open() {
        viewNavigators.view(UiTestUtils.getCurrentView(), MoodView.class).navigate();
        return UiTestUtils.getCurrentView();
    }

    @Test
    void opensWithThirtyDaysAndAverages() {
        checkIn(2, 0);
        checkIn(4, 0);
        MoodView view = open();
        List<MapDataItem> days = view.dailyItems();
        assertThat(days).hasSize(30);
        assertThat(days.get(29).getValue("average")).isEqualTo(3.0);
        assertThat(days.get(28).getValue("average")).isNull();
        assertThat(UiTestUtils.<Span>getComponent(view, "emptyHint").isVisible()).isFalse();
    }

    @Test
    @SuppressWarnings("unchecked")
    void ninetyDaysPeriod() {
        MoodView view = open();
        ((RadioButtonGroup<Integer>) UiTestUtils.getComponent(view, "periodField")).setValue(90);
        assertThat(view.dailyItems()).hasSize(90);
    }

    @Test
    void tagChartsShowLowAndHighDays() {
        checkIn(1, 0, "anxiety");
        checkIn(5, 1, "joy");
        MoodView view = open();
        assertThat(view.lowTagItems()).extracting(i -> i.getValue("count")).containsExactly(1L);
        assertThat(view.lowTagItems().get(0).getValue("tag")).isEqualTo(moodService.tagName(tag("anxiety")));
        assertThat(view.highTagItems().get(0).getValue("tag")).isEqualTo(moodService.tagName(tag("joy")));
    }

    @Test
    void lockedNoteHiddenUntilUnlock() {
        vaultService.unlock("pw".toCharArray());
        moodService.checkIn(2, List.of(), "секретная заметка", true, null);
        vaultService.lock();
        MoodView view = open();
        MoodCheckIn c = view.checkIns().get(0);
        assertThat(view.noteText(c)).isEqualTo(view.message("note.hidden"));
        vaultService.unlock("pw".toCharArray());
        assertThat(view.noteText(c)).isEqualTo("секретная заметка");
        vaultService.lock();
        assertThat(view.noteText(c)).isEqualTo(view.message("note.hidden"));
    }

    @Test
    void lostNoteShownAsLost() {
        MoodCheckIn c = checkIn(2, 0);
        jdbc.update("update MOOD_CHECK_IN set NOTE_LOST = true where ID = ?", c.getId());
        MoodView view = open();
        assertThat(view.noteText(view.checkIns().get(0))).isEqualTo(view.message("note.lost"));
    }

    @Test
    void deleteRemovesCheckIn() {
        checkIn(1, 0);
        MoodView view = open();
        assertThat(view.checkIns()).hasSize(1);
        view.deleteConfirmed(view.checkIns().get(0));
        assertThat(jdbc.queryForObject("select count(*) from MOOD_CHECK_IN", Integer.class)).isZero();
        assertThat(view.checkIns()).isEmpty();
        assertThat(view.dailyItems().get(29).getValue("average")).isNull();
    }

    @Test
    void emptyHintWhenNoCheckIns() {
        MoodView view = open();
        assertThat(UiTestUtils.<Span>getComponent(view, "emptyHint").isVisible()).isTrue();
        assertThat(view.lowTagItems()).isEmpty();
        assertThat(view.dailyItems()).hasSize(30);
    }
    @Test
    void daysFollowUserTimeZone() {
        // UTC+14: the start of the user's day is still yesterday on the server (Europe/Moscow or UTC)
        java.time.ZoneId userZone = java.time.ZoneId.of("Pacific/Kiritimati");
        authenticator.end();
        jdbc.update("update USER_ set TIME_ZONE_ID = ? where USERNAME = 'admin'", userZone.getId());
        authenticator.begin("admin");
        MoodCheckIn c = checkIn(4, 0);
        java.time.LocalDate today = java.time.LocalDate.now(userZone);
        jdbc.update("update MOOD_CHECK_IN set CHECKED_AT = ? where ID = ?",
                today.atStartOfDay(userZone).plusSeconds(1).toOffsetDateTime(), c.getId());

        MoodView view = open();
        MapDataItem last = view.dailyItems().get(29);
        assertThat(last.getValue("day")).isEqualTo(today.format(java.time.format.DateTimeFormatter.ofPattern("dd.MM")));
        assertThat(last.getValue("average")).isEqualTo(4.0);
        assertThat(view.atText(view.checkIns().get(0))).endsWith(" 00:00");
    }
}
