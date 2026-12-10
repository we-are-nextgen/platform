package org.ngplatform.platform.rest;

import jakarta.enterprise.context.RequestScoped;

import java.net.URI;

/**
 * Status and headers for a response whose body type is fixed by a generated interface (LLD 2, 11).
 * A resource sets them here; {@link ResponseMetaFilter} applies them. Example: a create operation returns
 * the created model and calls {@code meta.created(location).etag(version)}.
 */
@RequestScoped
public class ResponseMeta {

    private Integer status;
    private String etag;
    private URI location;
    private boolean noStore;

    public ResponseMeta created(URI location) {
        this.status = 201;
        this.location = location;
        return this;
    }

    public ResponseMeta status(int status) {
        this.status = status;
        return this;
    }

    /** Sets the ETag from the aggregate's version (LLD 23 conventions). */
    public ResponseMeta etag(long version) {
        this.etag = ETags.of(version);
        return this;
    }

    public ResponseMeta noStore() {
        this.noStore = true;
        return this;
    }

    Integer status() {
        return status;
    }

    String etag() {
        return etag;
    }

    URI location() {
        return location;
    }

    boolean isNoStore() {
        return noStore;
    }
}
