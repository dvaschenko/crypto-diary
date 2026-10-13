package com.company.diary.mood;

import java.time.LocalDate;
import java.util.List;

/**
 * Mood over a period: average per day and which tags come with low and high days.
 */
public record MoodStats(List<DayMood> days, List<TagCount> lowDayTags, List<TagCount> highDayTags) {

    /** {@code average} is null on a day without check-ins. */
    public record DayMood(LocalDate day, Double average, int count) {
    }

    /** {@code tag} is a tag key: a built-in code or {@code own:<uuid>}. */
    public record TagCount(String tag, long count) {
    }
}
