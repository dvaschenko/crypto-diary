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
