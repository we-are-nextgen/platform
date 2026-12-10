package org.ngplatform.platform.i18n;

import org.junit.jupiter.api.Test;

import java.util.Locale;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MessagesTest {

    @Test
    void formatsArgumentsAndFallsBackToEnglish() {
        assertEquals(Optional.of("Hello Mohamed"),
                Messages.find("messages/test", "greeting", Locale.ENGLISH, "Mohamed"));
        assertEquals(Optional.of("Hello Mohamed"),
                Messages.find("messages/test", "greeting", Locale.forLanguageTag("nl"), "Mohamed"));
    }

    @Test
    void missingKeyIsEmpty() {
        assertEquals(Optional.empty(), Messages.find("messages/test", "nope", Locale.ENGLISH));
        assertEquals(Optional.empty(), Messages.find("messages/absent", "greeting", Locale.ENGLISH));
    }
}
