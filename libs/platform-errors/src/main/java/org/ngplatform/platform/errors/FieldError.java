package org.ngplatform.platform.errors;

/** One invalid field or parameter in a VALIDATION_FAILED problem. */
public record FieldError(String field, String code, String message) {
}
