package org.ngplatform.platform.errors;

import org.ngplatform.platform.i18n.Messages;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Builds problem details from a {@link PlatformException}. The title uses the message keys of errors.yaml:
 * {@code errors.<context>.<code in lower case>} in the bundle {@code messages/<context>-errors} of each service
 * module in the deployment (one name per module: Qute rejects equal file names under messages/), then
 * {@code errors.common.<code in lower case>} in the shared bundle {@code messages/platform-errors};
 * when neither has it, the code itself is the title.
 * Detail is only included for 4xx errors, never for 5xx.
 */
public final class ProblemFactory {

    public static final String SHARED_BUNDLE = "messages/platform-errors";

    private final String typeBase;
    private final List<String> contexts;

    /**
     * @param typeBase base URL of the problem type, for example https://errors.example.org/
     * @param contexts the contexts of the service modules in this deployment, for example "project"
     */
    public ProblemFactory(String typeBase, List<String> contexts) {
        this.typeBase = typeBase.endsWith("/") ? typeBase : typeBase + "/";
        this.contexts = List.copyOf(contexts);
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
        return contexts.stream()
                .map(c -> Messages.find("messages/" + c + "-errors", "errors." + c + "." + suffix, locale, args))
                .flatMap(Optional::stream).findFirst()
                .or(() -> Messages.find(SHARED_BUNDLE, "errors.common." + suffix, locale, args))
                .orElse(code);
    }
}
