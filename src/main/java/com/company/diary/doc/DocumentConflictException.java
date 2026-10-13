package com.company.diary.doc;

/** The document was changed elsewhere (another tab or device) after this copy was taken. */
public class DocumentConflictException extends RuntimeException {

    public DocumentConflictException() {
        super("The document was changed elsewhere");
    }
}
