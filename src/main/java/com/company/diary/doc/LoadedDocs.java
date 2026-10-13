package com.company.diary.doc;

import java.util.List;
import java.util.UUID;

/** Everything of the user that could be opened, and the ids of documents that could not (tampered, damaged). */
public record LoadedDocs(List<DiaryDoc> docs, List<UUID> broken) {
}
