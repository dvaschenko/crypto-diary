package com.company.diary.practice;

/**
 * A user template that cannot be saved; {@link #getMessageKey()} is a key in
 * the {@code com.company.diary.practice} message group.
 */
public class PracticeTemplateInvalidException extends RuntimeException {

    private final String messageKey;

    public PracticeTemplateInvalidException(final String messageKey) {
        super("Invalid practice template: " + messageKey);
        this.messageKey = messageKey;
    }

    public String getMessageKey() {
        return messageKey;
    }
}
