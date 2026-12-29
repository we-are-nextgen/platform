package org.ngplatform.trustsafety.application;

import org.ngplatform.platform.errors.Errors;
import org.ngplatform.platform.errors.PlatformException;
import org.ngplatform.trustsafety.domain.TrustSafetyErrors;

final class Problems {

    private Problems() {
    }

    static PlatformException caseNotFound() {
        return Errors.notFound(TrustSafetyErrors.CASE_NOT_FOUND, "No case with this ID");
    }

    static PlatformException sanctionNotFound() {
        return Errors.notFound(TrustSafetyErrors.SANCTION_NOT_FOUND, "No sanction with this ID for the caller");
    }

    static PlatformException identityCheckNotFound() {
        return Errors.notFound(TrustSafetyErrors.IDENTITY_CHECK_NOT_FOUND, "You have no identity check yet");
    }
}
