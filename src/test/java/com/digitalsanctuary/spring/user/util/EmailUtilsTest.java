package com.digitalsanctuary.spring.user.util;

import static org.assertj.core.api.Assertions.assertThat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Isolated;

/** Isolated because one test changes the JVM default locale, which every other test in the JVM would see. */
@Isolated
@DisplayName("EmailUtils Tests")
class EmailUtilsTest {

    @Test
    void shouldTrimAndLowercaseWhenNormalizing() {
        assertThat(EmailUtils.normalize("  Pat@Example.COM ")).isEqualTo("pat@example.com");
    }

    @Test
    void shouldReturnNullWhenNormalizingNull() {
        assertThat(EmailUtils.normalize(null)).isNull();
    }

    @Test
    void shouldLowercaseToAsciiWhenDefaultLocaleIsTurkish() {
        Locale original = Locale.getDefault();
        Locale.setDefault(Locale.forLanguageTag("tr-TR"));
        try {
            assertThat(EmailUtils.normalize("INFO@EXAMPLE.COM")).isEqualTo("info@example.com");
        } finally {
            Locale.setDefault(original);
        }
    }

    @Test
    void shouldNotTryNormalizedEmailWhenExactLookupMatches() {
        List<String> tried = new ArrayList<>();

        String found = EmailUtils.findExactThenNormalized("Pat@Example.com", email -> {
            tried.add(email);
            return email;
        });

        assertThat(found).isEqualTo("Pat@Example.com");
        assertThat(tried).containsExactly("Pat@Example.com");
    }

    @Test
    void shouldTryNormalizedEmailWhenExactLookupFindsNothing() {
        String found = EmailUtils.findExactThenNormalized("Pat@Example.com", email -> "pat@example.com".equals(email) ? "match" : null);

        assertThat(found).isEqualTo("match");
    }

    @Test
    void shouldLookUpOnceWhenEmailIsAlreadyNormalizedOrNull() {
        List<String> tried = new ArrayList<>();

        assertThat(EmailUtils.<String>findExactThenNormalized("pat@example.com", email -> {
            tried.add(email);
            return null;
        })).isNull();
        assertThat(EmailUtils.<String>findExactThenNormalized(null, email -> {
            tried.add(email);
            return null;
        })).isNull();

        assertThat(tried).containsExactly("pat@example.com", null);
    }
}
