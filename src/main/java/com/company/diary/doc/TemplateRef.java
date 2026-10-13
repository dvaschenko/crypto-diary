package com.company.diary.doc;

import java.util.UUID;

/**
 * Which template a practice was filled from: built-in by code, shared copy or private by id.
 */
public class TemplateRef {

    private UUID id;
    private String code;
    private String name;

    public UUID getId() {
        return id;
    }

    public void setId(final UUID id) {
        this.id = id;
    }

    public String getCode() {
        return code;
    }

    public void setCode(final String code) {
        this.code = code;
    }

    public String getName() {
        return name;
    }

    public void setName(final String name) {
        this.name = name;
    }
}
