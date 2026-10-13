package com.company.diary.mood;

/**
 * A check-in or a tag that cannot be saved: score outside 1..5, blank, too long or taken tag name.
 */
public class MoodInvalidException extends RuntimeException {

    public MoodInvalidException(final String message) {
        super(message);
    }
}
