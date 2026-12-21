package org.ngplatform.platform.errors;

import io.opentelemetry.api.trace.Span;
import io.quarkus.hibernate.validator.runtime.jaxrs.ResteasyReactiveViolationException;
import io.quarkus.security.AuthenticationFailedException;
import io.quarkus.security.ForbiddenException;
import io.quarkus.security.UnauthorizedException;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.UriInfo;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;
import org.jboss.resteasy.reactive.RestResponse;
import org.jboss.resteasy.reactive.server.ServerExceptionMapper;
import org.ngplatform.platform.i18n.I18nConfig;
import org.ngplatform.platform.i18n.LocaleResolver;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Turns every exception that leaves a resource into RFC 9457 problem details (LLD 9).
 * Unexpected exceptions become INTERNAL_ERROR with no detail; the trace ID links the response to the logs.
 */
@ApplicationScoped
public class ProblemMappers {

    private static final Logger LOG = Logger.getLogger(ProblemMappers.class);

    private final ProblemFactory factory;
    private final LocaleResolver locales;

    @Inject
    public ProblemMappers(@ConfigProperty(name = "platform.errors.type-base",
                                          defaultValue = "https://errors.example.org/") String typeBase,
                          @ConfigProperty(name = "platform.context") List<String> contexts,
                          I18nConfig i18n) {
        this.factory = new ProblemFactory(typeBase, contexts);
        this.locales = LocaleResolver.of(i18n.supportedLocales(), i18n.defaultLocale());
    }

    @ServerExceptionMapper
    public RestResponse<ProblemDetails> platform(PlatformException e, UriInfo uri, HttpHeaders headers) {
        if (e.status() >= 500) {
            LOG.errorf(e, "%s on %s", e.code(), uri.getPath());
        }
        return respond(e, uri, headers);
    }

    @ServerExceptionMapper
    public RestResponse<ProblemDetails> validation(ConstraintViolationException e, UriInfo uri, HttpHeaders headers) {
        boolean missingIfMatch = e.getConstraintViolations().stream().anyMatch(v ->
                v.getPropertyPath().toString().endsWith(".ifMatch")
                        && "NotNull".equals(v.getConstraintDescriptor().getAnnotation().annotationType().getSimpleName()));
        if (missingIfMatch) {
            return respond(new PlatformException(SharedErrorCodes.PRECONDITION_REQUIRED, 428, "If-Match is required"),
                    uri, headers);
        }
        List<FieldError> fields = e.getConstraintViolations().stream()
                .sorted(Comparator.comparing(v -> v.getPropertyPath().toString()))
                .map(ProblemMappers::fieldError)
                .toList();
        return respond(Errors.validation(fields), uri, headers);
    }

    /** Quarkus raises this subclass for invalid resource parameters and bodies; keep our problem format. */
    @ServerExceptionMapper
    public RestResponse<ProblemDetails> resteasyValidation(ResteasyReactiveViolationException e, UriInfo uri,
                                                           HttpHeaders headers) {
        return validation(e, uri, headers);
    }

    @ServerExceptionMapper({UnauthorizedException.class, AuthenticationFailedException.class})
    public RestResponse<ProblemDetails> unauthenticated(RuntimeException e, UriInfo uri, HttpHeaders headers) {
        return respond(new PlatformException(SharedErrorCodes.UNAUTHENTICATED, 401, null), uri, headers);
    }

    @ServerExceptionMapper
    public RestResponse<ProblemDetails> forbidden(ForbiddenException e, UriInfo uri, HttpHeaders headers) {
        return respond(new PlatformException(SharedErrorCodes.FORBIDDEN, 403, null), uri, headers);
    }

    @ServerExceptionMapper
    public RestResponse<ProblemDetails> web(WebApplicationException e, UriInfo uri, HttpHeaders headers) {
        int status = e.getResponse() != null ? e.getResponse().getStatus() : 500;
        String code = switch (status) {
            case 400, 415 -> SharedErrorCodes.VALIDATION_FAILED;
            case 401 -> SharedErrorCodes.UNAUTHENTICATED;
            case 403 -> SharedErrorCodes.FORBIDDEN;
            case 404, 405 -> SharedErrorCodes.NOT_FOUND;
            case 409 -> SharedErrorCodes.CONFLICT;
            case 412 -> SharedErrorCodes.PRECONDITION_FAILED;
            case 428 -> SharedErrorCodes.PRECONDITION_REQUIRED;
            case 429 -> SharedErrorCodes.RATE_LIMITED;
            case 503 -> SharedErrorCodes.DEPENDENCY_UNAVAILABLE;
            default -> SharedErrorCodes.INTERNAL_ERROR;
        };
        int mapped = SharedErrorCodes.INTERNAL_ERROR.equals(code) ? 500 : (status == 415 ? 400 : (status == 405 ? 404 : status));
        if (mapped >= 500) {
            LOG.errorf(e, "Unexpected %d on %s", status, uri.getPath());
        }
        return respond(new PlatformException(code, mapped, null), uri, headers);
    }

    @ServerExceptionMapper(priority = 6000)
    public RestResponse<ProblemDetails> unexpected(Throwable e, UriInfo uri, HttpHeaders headers) {
        LOG.errorf(e, "Unexpected error on %s", uri.getPath());
        return respond(new PlatformException(SharedErrorCodes.INTERNAL_ERROR, 500, null), uri, headers);
    }

    private RestResponse<ProblemDetails> respond(PlatformException e, UriInfo uri, HttpHeaders headers) {
        Locale locale = locales.resolve(headers.getHeaderString(HttpHeaders.ACCEPT_LANGUAGE));
        ProblemDetails problem = factory.from(e, locale, uri.getPath(), traceId());
        RestResponse.ResponseBuilder<ProblemDetails> response = RestResponse.ResponseBuilder
                .<ProblemDetails>create(e.status())
                .entity(problem)
                .type(ProblemDetails.MEDIA_TYPE);
        if (e.retryAfterSeconds() != null) {
            response.header("Retry-After", e.retryAfterSeconds());
        }
        return response.build();
    }

    private static FieldError fieldError(ConstraintViolation<?> v) {
        String path = v.getPropertyPath().toString();
        // drop the method and argument prefix Hibernate Validator adds for resource parameters
        String[] parts = path.split("\\.");
        String field = parts.length > 2 ? String.join(".", List.of(parts).subList(2, parts.length)) : path;
        String constraint = v.getConstraintDescriptor().getAnnotation().annotationType().getSimpleName();
        return new FieldError(field, constraint.toUpperCase(Locale.ROOT), v.getMessage());
    }

    private static String traceId() {
        String id = Span.current().getSpanContext().getTraceId();
        return id == null || id.chars().allMatch(c -> c == '0') ? "none" : id;
    }
}
