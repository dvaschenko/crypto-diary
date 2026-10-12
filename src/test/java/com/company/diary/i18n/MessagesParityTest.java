package com.company.diary.i18n;

import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;

class MessagesParityTest {

    private Properties load(String locale) throws Exception {
        Properties p = new Properties();
        try (InputStream in = getClass().getResourceAsStream(
                "/com/company/diary/messages_" + locale + ".properties")) {
            p.load(new InputStreamReader(in, StandardCharsets.UTF_8));
        }
        return p;
    }

    @Test
    void ruAndEnHaveSameKeys() throws Exception {
        assertThat(load("ru").stringPropertyNames()).isEqualTo(load("en").stringPropertyNames());
    }

    @Test
    void noEmptyValues() throws Exception {
        for (String locale : new String[]{"ru", "en"}) {
            Properties p = load(locale);
            assertThat(p.stringPropertyNames()).allSatisfy(k -> assertThat(p.getProperty(k)).isNotBlank());
        }
    }

    @Test
    void builtInPracticesTranslated() throws Exception {
        Properties ru = load("ru");
        for (String key : new String[]{"warmup.name", "morning-pages.name", "gratitude.name", "life-wheel.name",
                "warmup.want", "life-wheel.improve"}) {
            assertThat(ru.getProperty("com.company.diary.practice/" + key)).isNotBlank();
        }
    }
}
