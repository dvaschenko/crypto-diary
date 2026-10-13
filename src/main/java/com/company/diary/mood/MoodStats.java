package com.company.diary.mood;

import com.company.diary.entity.EmotionTag;

import java.time.LocalDate;
import java.util.List;

/**
 * Mood over a period: average per day and which tags come with low and high days.
 */
public record MoodStats(List<DayMood> days, List<TagCount> lowDayTags, List<TagCount> highDayTags) {

    /** {@code average} is null on a day without check-ins. */
    public record DayMood(LocalDate day, Double average, int count) {
    }

    public record TagCount(EmotionTag tag, long count) {
    }
}
