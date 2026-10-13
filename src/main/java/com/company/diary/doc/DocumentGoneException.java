package com.company.diary.doc;

/** The document was saved before but is gone now (diary erased, panic, purged): it is not recreated. */
public class DocumentGoneException extends RuntimeException {

    public DocumentGoneException() {
        super("The document no longer exists");
    }
}
