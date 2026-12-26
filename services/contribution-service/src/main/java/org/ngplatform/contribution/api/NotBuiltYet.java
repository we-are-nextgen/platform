package org.ngplatform.contribution.api;

/**
 * Operations of the contract whose use cases arrive in a later pull request of the contribution-service plan: the
 * internal contribution summary (step 3d). They answer 500 INTERNAL_ERROR until then. Remove this class when the
 * last one is built.
 */
final class NotBuiltYet {

    private NotBuiltYet() {
    }

    static UnsupportedOperationException operation(String operationId) {
        return new UnsupportedOperationException(operationId + " is not built yet");
    }
}
