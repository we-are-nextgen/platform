package org.ngplatform.repo.api;

import jakarta.inject.Inject;
import jakarta.ws.rs.ext.Provider;
import jakarta.ws.rs.ext.ReaderInterceptor;
import jakarta.ws.rs.ext.ReaderInterceptorContext;

import java.io.ByteArrayInputStream;
import java.io.IOException;

/**
 * The generated webhook endpoint receives the body already parsed, but GitHub signs the exact bytes it sent. This
 * interceptor keeps those bytes for requests that carry a GitHub signature, then lets the body be parsed as usual.
 */
@Provider
public class WebhookBodyCapture implements ReaderInterceptor {

    static final String SIGNATURE_HEADER = "X-Hub-Signature-256";

    @Inject
    WebhookBody body;

    @Override
    public Object aroundReadFrom(ReaderInterceptorContext context) throws IOException {
        if (context.getHeaders().containsKey(SIGNATURE_HEADER)) {
            byte[] bytes = context.getInputStream().readAllBytes();
            body.set(bytes);
            context.setInputStream(new ByteArrayInputStream(bytes));
        }
        return context.proceed();
    }
}
