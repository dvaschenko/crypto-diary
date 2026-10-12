package com.company.diary.entity;

import io.jmix.core.metamodel.datatype.EnumClass;
import org.springframework.lang.Nullable;

public enum BlockType implements EnumClass<String> {

    PARAGRAPH("PARAGRAPH"),
    LIST_ITEM("LIST_ITEM"),
    CELL("CELL");

    private final String id;

    BlockType(final String id) {
        this.id = id;
    }

    @Override
    public String getId() {
        return id;
    }

    @Nullable
    public static BlockType fromId(final String id) {
        for (BlockType at : BlockType.values()) {
            if (at.getId().equals(id)) {
                return at;
            }
        }
        return null;
    }
}
