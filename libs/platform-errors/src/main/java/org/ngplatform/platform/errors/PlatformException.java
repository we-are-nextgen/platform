package org.ngplatform.platform.errors;

import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Base of every error a service throws on purpose. The code must be registered in the service's
 * contracts/errors.yaml or in contracts/common/errors.yaml (LLD 9); the mappers turn it into problem details.
 * Code throws subclasses, never builds responses by hand.
 */
public class PlatformException extends RuntimeException {

    private static final Pattern CODE = Pattern.compile("^[A-Z][A-Z0-9_]*$");

    private final String code;
    private final int status;
    private final transient Object[] messageArgs;
    private final List<FieldError> fieldErrors;
    private final Integer retryAfterSeconds;

    public PlatformException(String code, int status, String detail, Object... messageArgs) {
        this(code, status, detail, List.of(), null, null, messageArgs);
    }

    protected PlatformException(String code, int status, String detail, List<FieldError> fieldErrors,
                                Integer retryAfterSeconds, Throwable cause, Object... messageArgs) {
        super(detail != null ? detail : code, cause);
        Objects.requireNonNull(code, "code");
        if (!CODE.matcher(code).matches()) {
            throw new IllegalArgumentException("error codes are UPPER_SNAKE_CASE: " + code);
        }
        if (status < 400 || status > 599) {
            throw new IllegalArgumentException("status must be 4xx or 5xx: " + status);
        }
        this.code = code;
        this.status = status;
        this.messageArgs = messageArgs == null ? new Object[0] : messageArgs.clone();
        this.fieldErrors = List.copyOf(fieldErrors);
        this.retryAfterSeconds = retryAfterSeconds;
    }

    public String code() {
        return code;
    }

    public int status() {
        return status;
    }

    /** Arguments for the localised title (MessageFormat placeholders {0}, {1}, ...). */
    public Object[] messageArgs() {
        return messageArgs.clone();
    }

    public List<FieldError> fieldErrors() {
        return fieldErrors;
    }

    public Integer retryAfterSeconds() {
        return retryAfterSeconds;
    }
}
