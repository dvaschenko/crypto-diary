package com.company.diary.vault;

import org.junit.jupiter.api.Test;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class PassphraseServiceTest {

    private final PassphraseService service = new PassphraseService();

    private static Set<String> words(String file) throws Exception {
        try (BufferedReader r = new BufferedReader(new InputStreamReader(Objects.requireNonNull(
                PassphraseServiceTest.class.getResourceAsStream("/com/company/diary/passphrase/" + file)),
                StandardCharsets.UTF_8))) {
            return new HashSet<>(r.lines().toList());
        }
    }

    @Test
    void sixWordsFromTheListOfTheLanguage() throws Exception {
        Set<String> ru = words("ru_words.txt");
        Set<String> en = words("en_words.txt");
        assertThat(ru).hasSize(7776);
        assertThat(en).hasSize(7776);
        List<String> ruPhrase = List.of(service.generate(Locale.forLanguageTag("ru")).split("-"));
        assertThat(ruPhrase).hasSize(6).allMatch(ru::contains);
        List<String> enPhrase = List.of(service.generate(Locale.ENGLISH).split("-"));
        assertThat(enPhrase).hasSize(6).allMatch(en::contains);
    }

    @Test
    void phrasesDiffer() {
        assertThat(service.generate(Locale.ENGLISH)).isNotEqualTo(service.generate(Locale.ENGLISH));
    }

    @Test
    void weakOwnPasswordsRejectedStrongAccepted() {
        assertThat(service.check("password123", Locale.ENGLISH).strongEnough()).isFalse();
        assertThat(service.check("qwerty2024!", Locale.ENGLISH).strongEnough()).isFalse();
        assertThat(service.check("Пароль2024", Locale.ENGLISH).strongEnough()).isFalse();
        PasswordCheck strong = service.check("Kx7#vQ2!mZp9@Lw4&rT", Locale.ENGLISH);
        assertThat(strong.strongEnough()).isTrue();
        assertThat(strong.entropyBits()).isGreaterThanOrEqualTo(PassphraseService.MIN_BITS);
    }

    @Test
    void weakPasswordComesWithAHint() {
        PasswordCheck weak = service.check("password", Locale.ENGLISH);
        assertThat(weak.hint()).isNotBlank();
    }
}
