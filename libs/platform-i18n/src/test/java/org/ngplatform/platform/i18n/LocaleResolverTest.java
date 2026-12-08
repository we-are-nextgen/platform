package org.ngplatform.platform.i18n;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LocaleResolverTest {

    private final LocaleResolver englishOnly = LocaleResolver.of(List.of("en"), "en");
    private final LocaleResolver later = LocaleResolver.of(List.of("en", "ar", "nl"), "en");

    @Test
    void missingOrInvalidHeaderFallsBack() {
        assertEquals(Locale.ENGLISH, englishOnly.resolve(null));
        assertEquals(Locale.ENGLISH, englishOnly.resolve(" "));
        assertEquals(Locale.ENGLISH, englishOnly.resolve(";;;q=abc"));
    }

    @Test
    void unsupportedLanguageFallsBack() {
        assertEquals(Locale.ENGLISH, englishOnly.resolve("nl-NL,nl;q=0.9"));
    }

    @Test
    void picksBestSupportedMatch() {
        assertEquals(Locale.forLanguageTag("nl"), later.resolve("nl-BE,nl;q=0.9,en;q=0.5"));
        assertEquals(Locale.forLanguageTag("ar"), later.resolve("fr;q=0.9,ar;q=0.8"));
    }

    @Test
    void knowsRightToLeftLanguages() {
        assertTrue(LocaleResolver.isRightToLeft(Locale.forLanguageTag("ar")));
        assertFalse(LocaleResolver.isRightToLeft(Locale.ENGLISH));
    }
}
