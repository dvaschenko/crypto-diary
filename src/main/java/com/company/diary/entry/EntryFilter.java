package com.company.diary.entry;

import com.company.diary.entity.EntryKind;
import org.springframework.lang.Nullable;

import java.time.LocalDate;

/**
 * What the entry list shows: search text, period (inclusive), kind, template and whether it is the trash;
 * {@code null} means "any". {@code templateKey} is {@link EntryService#templateKey}.
 */
public record EntryFilter(@Nullable String query, @Nullable LocalDate from, @Nullable LocalDate to,
                          @Nullable EntryKind kind, @Nullable String templateKey, boolean trash) {

    public static EntryFilter all() {
        return new EntryFilter(null, null, null, null, null, false);
    }

    public static EntryFilter trashOnly() {
        return new EntryFilter(null, null, null, null, null, true);
    }
}
