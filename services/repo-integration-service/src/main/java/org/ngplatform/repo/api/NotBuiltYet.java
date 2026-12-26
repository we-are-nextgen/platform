package org.ngplatform.repo.api;

/** Operations whose use cases come in a later step answer 500 until then, after their protection is checked. */
final class NotBuiltYet {

    private NotBuiltYet() {
    }

    static IllegalStateException operation(String operationId) {
        return new IllegalStateException(operationId + " is not built yet");
    }
}
