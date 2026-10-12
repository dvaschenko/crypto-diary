package com.company.diary.entity;

import io.jmix.core.metamodel.datatype.EnumClass;
import org.springframework.lang.Nullable;

public enum EntryKind implements EnumClass<String> {

    FREE("FREE"),
    PRACTICE("PRACTICE");

    private final String id;

    EntryKind(final String id) {
        this.id = id;
    }

    @Override
    public String getId() {
        return id;
    }

    @Nullable
    public static EntryKind fromId(final String id) {
        for (EntryKind at : EntryKind.values()) {
            if (at.getId().equals(id)) {
                return at;
            }
        }
        return null;
    }
}
