package org.ngplatform.contribution.domain;

import org.ngplatform.platform.errors.Errors;
import org.ngplatform.platform.errors.FieldError;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** One evidence item as the contributor gives it. */
public record EvidenceDraft(EvidenceKind kind, String externalRef, String url, UUID repositoryId) {

    /**
     * Repository kinds name the linked repository and the item in it, so they can be fetched; links and files
     * need a URL; an issue needs a reference or a URL. {@code field} is the item's JSON pointer for errors.
     */
    public List<FieldError> problems(String field) {
        List<FieldError> errors = new ArrayList<>();
        if (kind == null) {
            errors.add(new FieldError(field + "/kind", "REQUIRED", "The kind of evidence is required"));
            return errors;
        }
        if (kind.fromRepository()) {
            if (repositoryId == null) {
                errors.add(new FieldError(field + "/repositoryId", "REQUIRED", "Name the linked repository"));
            }
            if (blank(externalRef)) {
                errors.add(new FieldError(field + "/externalRef", "REQUIRED",
                        "Name the pull request, review or commit range"));
            }
        } else if (kind == EvidenceKind.ISSUE) {
            if (blank(externalRef) && blank(url)) {
                errors.add(new FieldError(field + "/externalRef", "REQUIRED", "Give the issue reference or its URL"));
            }
        } else if (blank(url)) {
            errors.add(new FieldError(field + "/url", "REQUIRED", "Give the URL"));
        }
        return errors;
    }

    public static void check(List<EvidenceDraft> items, String field) {
        List<FieldError> errors = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) {
            errors.addAll(items.get(i).problems(field + "/" + i));
        }
        if (!errors.isEmpty()) {
            throw Errors.validation(errors);
        }
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }
}
