package org.ngplatform.platform.errors;

import org.ngplatform.platform.i18n.Messages;

import java.util.Locale;

/**
 * Builds problem details from a {@link PlatformException}. The title uses the message keys of errors.yaml:
 * {@code errors.<context>.<code in lower case>} in the service's bundle {@code messages/errors}, then
 * {@code errors.common.<code in lower case>} in the shared bundle {@code messages/platform-errors};
 * when neither has it, the code itself is the title.
 * Detail is only included for 4xx errors, never for 5xx.
 */
public final class ProblemFactory {

    public static final String SERVICE_BUNDLE = "messages/errors";
    public static final String SHARED_BUNDLE = "messages/platform-errors";

    private final String typeBase;
    private final String context;

    /**
     * @param typeBase base URL of the problem type, for example https://errors.example.org/
     * @param context  the service's event and message context, for example "project"
     */
    public ProblemFactory(String typeBase, String context) {
        this.typeBase = typeBase.endsWith("/") ? typeBase : typeBase + "/";
        this.context = context;
    }

    public ProblemDetails from(PlatformException e, Locale locale, String instance, String traceId) {
        String detail = e.status() >= 500 ? null : e.getMessage();
        if (e.code().equals(detail)) {
            detail = null;
        }
        return new ProblemDetails(
                typeBase + e.code(),
                title(e.code(), locale, e.messageArgs()),
                e.status(),
                detail,
                instance,
                e.code(),
                traceId,
                e.fieldErrors());
    }

    public String title(String code, Locale locale, Object... args) {
        String suffix = code.toLowerCase(Locale.ROOT);
        return Messages.find(SERVICE_BUNDLE, "errors." + context + "." + suffix, locale, args)
                .or(() -> Messages.find(SHARED_BUNDLE, "errors.common." + suffix, locale, args))
                .orElse(code);
    }
}
