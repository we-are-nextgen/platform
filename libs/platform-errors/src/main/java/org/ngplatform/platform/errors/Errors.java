package org.ngplatform.platform.errors;

import java.util.List;

/**
 * Factory methods for the common kinds of error. The status follows the code's entry in errors.yaml;
 * the suffix rules of LLD 23.8 apply (*_NOT_FOUND 404, *_STATE 409, and so on).
 */
public final class Errors {

    private Errors() {
    }

    public static PlatformException notFound(String code, String detail, Object... args) {
        return new PlatformException(code, 404, detail, args);
    }

    public static PlatformException forbidden(String code, String detail, Object... args) {
        return new PlatformException(code, 403, detail, args);
    }

    public static PlatformException conflict(String code, String detail, Object... args) {
        return new PlatformException(code, 409, detail, args);
    }

    public static PlatformException unprocessable(String code, String detail, Object... args) {
        return new PlatformException(code, 422, detail, args);
    }

    public static PlatformException rateLimited(String code, int retryAfterSeconds, String detail, Object... args) {
        return new Builder(code, 429).detail(detail).retryAfter(retryAfterSeconds).args(args).build();
    }

    public static PlatformException unavailable(String code, int retryAfterSeconds, String detail, Object... args) {
        return new Builder(code, 503).detail(detail).retryAfter(retryAfterSeconds).args(args).build();
    }

    /** VALIDATION_FAILED (400) with one entry per field. */
    public static PlatformException validation(List<FieldError> fieldErrors) {
        return new Builder(SharedErrorCodes.VALIDATION_FAILED, 400).fieldErrors(fieldErrors).build();
    }

    /** STEP_UP_REQUIRED (401): the token lacks the authentication level the operation needs. */
    public static PlatformException stepUpRequired(String requiredLevel) {
        return new Builder(SharedErrorCodes.STEP_UP_REQUIRED, 401)
                .detail("Authentication level " + requiredLevel + " is required").build();
    }

    public static final class Builder {
        private final String code;
        private final int status;
        private String detail;
        private List<FieldError> fieldErrors = List.of();
        private Integer retryAfter;
        private Throwable cause;
        private Object[] args = new Object[0];

        public Builder(String code, int status) {
            this.code = code;
            this.status = status;
        }

        public Builder detail(String detail) {
            this.detail = detail;
            return this;
        }

        public Builder fieldErrors(List<FieldError> fieldErrors) {
            this.fieldErrors = fieldErrors;
            return this;
        }

        public Builder retryAfter(int seconds) {
            this.retryAfter = seconds;
            return this;
        }

        public Builder cause(Throwable cause) {
            this.cause = cause;
            return this;
        }

        public Builder args(Object... args) {
            this.args = args;
            return this;
        }

        public PlatformException build() {
            return new PlatformException(code, status, detail, fieldErrors, retryAfter, cause, args);
        }
    }
}
