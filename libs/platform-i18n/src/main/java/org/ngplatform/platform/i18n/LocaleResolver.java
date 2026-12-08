package org.ngplatform.platform.i18n;

import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Picks the response language from an Accept-Language header and the supported locales.
 * English only at launch (D38); Arabic and Dutch are added through configuration.
 */
public final class LocaleResolver {

    private final List<Locale> supported;
    private final Locale fallback;

    public LocaleResolver(List<Locale> supported, Locale fallback) {
        if (supported == null || supported.isEmpty()) {
            throw new IllegalArgumentException("at least one supported locale is required");
        }
        this.supported = List.copyOf(supported);
        this.fallback = Objects.requireNonNull(fallback, "fallback");
    }

    public static LocaleResolver of(List<String> supportedTags, String fallbackTag) {
        return new LocaleResolver(
                supportedTags.stream().map(Locale::forLanguageTag).toList(),
                Locale.forLanguageTag(fallbackTag));
    }

    /** Best supported match for the header, or the fallback when the header is missing, invalid or unmatched. */
    public Locale resolve(String acceptLanguage) {
        if (acceptLanguage == null || acceptLanguage.isBlank()) {
            return fallback;
        }
        try {
            Locale match = Locale.lookup(Locale.LanguageRange.parse(acceptLanguage), supported);
            return match != null ? match : fallback;
        } catch (IllegalArgumentException invalidHeader) {
            return fallback;
        }
    }

    public List<Locale> supported() {
        return supported;
    }

    public Locale fallback() {
        return fallback;
    }

    /** True when the locale is written right to left. Layouts are RTL-ready from the start (D38). */
    public static boolean isRightToLeft(Locale locale) {
        return switch (locale.getLanguage()) {
            case "ar", "fa", "he", "ur" -> true;
            default -> false;
        };
    }
}
