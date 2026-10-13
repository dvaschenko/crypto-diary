package com.company.diary.doc;

import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

/**
 * JSON of a document, padded to a multiple of {@link #PAD} bytes so the ciphertext length says little
 * about the text: [4-byte length][JSON][zeros].
 */
@Component
public class DocumentCodec {

    public static final int PAD = 512;

    private final JsonMapper json = JsonMapper.builder().findAndAddModules().build();

    public byte[] encode(final DiaryDoc doc) {
        byte[] body = json.writeValueAsBytes(doc);
        int length = 4 + body.length;
        byte[] padded = new byte[(length + PAD - 1) / PAD * PAD];
        ByteBuffer.wrap(padded).putInt(body.length).put(body);
        return padded;
    }

    public DiaryDoc decode(final byte[] padded) {
        ByteBuffer buffer = ByteBuffer.wrap(padded);
        int length = buffer.getInt();
        if (length < 0 || length > padded.length - 4) {
            throw new IllegalArgumentException("Bad document length");
        }
        return json.readValue(padded, 4, length, DiaryDoc.class);
    }

    /** A deep copy, so that each screen edits its own document. */
    @SuppressWarnings("unchecked")
    public <T extends DiaryDoc> T copy(final T doc) {
        return (T) json.readValue(json.writeValueAsBytes(doc), DiaryDoc.class);
    }

    /** Binds a ciphertext to its row and owner: moved or swapped ciphertexts do not open. */
    public byte[] aad(final UUID id, final UUID ownerId) {
        return ("doc:" + id + ":" + ownerId + ":v1").getBytes(StandardCharsets.UTF_8);
    }
}
