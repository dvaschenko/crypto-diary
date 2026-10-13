package com.company.diary.vault;

import me.gosimple.nbvcxz.Nbvcxz;
import me.gosimple.nbvcxz.resources.ConfigurationBuilder;
import me.gosimple.nbvcxz.resources.Feedback;
import me.gosimple.nbvcxz.scoring.Result;
import org.springframework.stereotype.Service;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Generated secret passwords (six random words: ≈77.5 bits) and the strength check for own ones.
 */
@Service
public class PassphraseService {

    /** An own password must be at least about as strong as a generated phrase. */
    public static final double MIN_BITS = 64;
    public static final int WORDS = 6;

    private static final String LISTS = "/com/company/diary/passphrase/";

    private final SecureRandom random = new SecureRandom();
    private final Map<String, List<String>> lists = new ConcurrentHashMap<>();

    public String generate(final Locale locale) {
        List<String> words = list("ru".equals(locale.getLanguage()) ? "ru" : "en");
        List<String> phrase = new ArrayList<>(WORDS);
        for (int i = 0; i < WORDS; i++) {
            phrase.add(words.get(random.nextInt(words.size())));
        }
        return String.join("-", phrase);
    }

    public PasswordCheck check(final String password, final Locale locale) {
        if (password == null || password.isEmpty()) {
            return new PasswordCheck(false, 0, "");
        }
        Nbvcxz nbvcxz = new Nbvcxz(new ConfigurationBuilder()
                .setLocale(locale)
                .setMinimumEntropy(MIN_BITS)
                .createConfiguration());
        Result result = nbvcxz.estimate(password);
        double bits = result.getEntropy();
        Feedback feedback = result.getFeedback();
        String hint = feedback.getWarning() != null ? feedback.getWarning()
                : feedback.getSuggestion().isEmpty() ? "" : String.join(" ", feedback.getSuggestion());
        return new PasswordCheck(bits >= MIN_BITS, bits, hint == null ? "" : hint);
    }

    private List<String> list(final String language) {
        return lists.computeIfAbsent(language, lang -> {
            try (InputStream in = Objects.requireNonNull(getClass().getResourceAsStream(LISTS + lang + "_words.txt"));
                 BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
                return reader.lines().filter(l -> !l.isBlank()).toList();
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });
    }
}
