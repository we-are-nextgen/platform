package org.ngplatform.repo.api;

import jakarta.enterprise.context.RequestScoped;

/** The exact bytes of the current request's body, kept for the webhook signature check. */
@RequestScoped
public class WebhookBody {

    private byte[] bytes;

    void set(byte[] bytes) {
        this.bytes = bytes;
    }

    /** The body as received, or null when it was not kept. */
    public byte[] bytes() {
        return bytes;
    }
}
