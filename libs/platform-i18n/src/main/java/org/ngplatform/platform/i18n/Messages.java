package org.ngplatform.platform.i18n;

import java.text.MessageFormat;
import java.util.Locale;
import java.util.MissingResourceException;
import java.util.Optional;
import java.util.ResourceBundle;

/**
 * Message lookup in resource bundles on the classpath, for example {@code messages/project-errors_en.properties}.
 * Keys follow the message keys in each service's errors.yaml ({@code errors.<context>.<code>}).
 */
public final class Messages {

    private Messages() {
    }

    /** The formatted message, or empty when the bundle or key does not exist. */
    public static Optional<String> find(String bundle, String key, Locale locale, Object... args) {
        try {
            String pattern = ResourceBundle.getBundle(bundle, locale, ResourceBundle.Control
                    .getNoFallbackControl(ResourceBundle.Control.FORMAT_PROPERTIES)).getString(key);
            return Optional.of(args.length == 0 ? pattern : new MessageFormat(pattern, locale).format(args));
        } catch (MissingResourceException missing) {
            if (!Locale.ENGLISH.getLanguage().equals(locale.getLanguage())) {
                return find(bundle, key, Locale.ENGLISH, args);
            }
            return Optional.empty();
        }
    }
}
