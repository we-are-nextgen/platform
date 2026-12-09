package org.ngplatform.platform.rest;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.container.ContainerResponseContext;
import jakarta.ws.rs.core.HttpHeaders;
import org.jboss.resteasy.reactive.server.ServerResponseFilter;

/** Applies {@link ResponseMeta} to successful responses only; error responses keep the mapper's status. */
@ApplicationScoped
public class ResponseMetaFilter {

    @Inject
    ResponseMeta meta;

    @ServerResponseFilter
    public void apply(ContainerResponseContext response) {
        if (response.getStatus() >= 300) {
            return;
        }
        if (meta.status() != null) {
            response.setStatus(meta.status());
        }
        if (meta.etag() != null) {
            response.getHeaders().putSingle(HttpHeaders.ETAG, meta.etag());
        }
        if (meta.location() != null) {
            response.getHeaders().putSingle(HttpHeaders.LOCATION, meta.location());
        }
        if (meta.isNoStore()) {
            response.getHeaders().putSingle(HttpHeaders.CACHE_CONTROL, "no-store");
        }
    }
}
