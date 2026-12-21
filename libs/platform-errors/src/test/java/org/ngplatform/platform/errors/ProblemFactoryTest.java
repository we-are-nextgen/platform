package org.ngplatform.platform.errors;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ProblemFactoryTest {

    private final ProblemFactory factory = new ProblemFactory("https://errors.example.org",
            List.of("project", "reward"));

    @Test
    void serviceCodeUsesServiceTitleWithArguments() {
        PlatformException e = Errors.notFound("PROJECT_NOT_FOUND", "No project 42", "42");
        ProblemDetails p = factory.from(e, Locale.ENGLISH, "/api/v1/projects/42", "abc");

        assertEquals("https://errors.example.org/PROJECT_NOT_FOUND", p.type());
        assertEquals("Project 42 was not found", p.title());
        assertEquals(404, p.status());
        assertEquals("No project 42", p.detail());
        assertEquals("PROJECT_NOT_FOUND", p.code());
        assertEquals("abc", p.traceId());
        assertEquals("/api/v1/projects/42", p.instance());
    }

    @Test
    void everyModuleOfTheDeploymentHasItsTitles() {
        assertEquals("The reward was not found", factory.title("REWARD_NOT_FOUND", Locale.ENGLISH));
    }

    @Test
    void sharedCodeUsesSharedTitle() {
        ProblemDetails p = factory.from(Errors.validation(List.of(new FieldError("title", "SIZE", "too short"))),
                Locale.ENGLISH, "/x", "t");
        assertEquals("The request is invalid", p.title());
        assertEquals(1, p.errors().size());
        assertEquals(400, p.status());
    }

    @Test
    void unknownCodeFallsBackToCodeAndServerErrorsHideDetail() {
        ProblemDetails p = factory.from(new PlatformException("SOMETHING_ODD", 500, "secret detail"),
                Locale.ENGLISH, "/x", "t");
        assertEquals("SOMETHING_ODD", p.title());
        assertNull(p.detail());
    }

    @Test
    void retryAfterIsKept() {
        PlatformException e = Errors.rateLimited("CONTACT_WEEKLY_LIMIT", 3600, "limit");
        assertEquals(429, e.status());
        assertEquals(3600, e.retryAfterSeconds());
    }

    @Test
    void rejectsBadCodesAndStatuses() {
        assertThrows(IllegalArgumentException.class, () -> new PlatformException("bad-code", 400, null));
        assertThrows(IllegalArgumentException.class, () -> new PlatformException("OK_CODE", 200, null));
    }
}
