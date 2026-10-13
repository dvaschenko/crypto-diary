package com.company.diary.mood;

/** A tag to pick: {@code key} is a built-in code or {@code own:<uuid>}. */
public record TagChoice(String key, String name, boolean own) {
}
