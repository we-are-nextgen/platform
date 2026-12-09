package org.ngplatform.profile.api;

import io.quarkus.security.Authenticated;
import jakarta.inject.Inject;
import jakarta.ws.rs.core.Response;
import org.ngplatform.platform.rest.ResponseMeta;
import org.ngplatform.profile.api.generated.model.Block;
import org.ngplatform.profile.api.generated.model.BlockCreate;
import org.ngplatform.profile.api.generated.resources.BlocksResource;
import org.ngplatform.profile.application.ContactService;

import java.net.URI;
import java.util.UUID;

/** /api/v1/blocks/** (x-protection: signed-in; delete only your own). */
@Authenticated
public class BlocksResourceImpl implements BlocksResource {

    @Inject
    ContactService contacts;
    @Inject
    Callers callers;
    @Inject
    ApiMapper mapper;
    @Inject
    ResponseMeta meta;

    @Override
    public Block createBlock(BlockCreate blockCreate, String acceptLanguage) {
        var block = contacts.block(callers.required(), blockCreate.getPersonId(), blockCreate.getOrganisationId());
        meta.created(URI.create("/api/v1/blocks/" + block.id()));
        return mapper.block(block);
    }

    @Override
    public Response deleteBlock(UUID blockId, String acceptLanguage) {
        contacts.unblock(callers.required(), blockId);
        return Response.noContent().build();
    }
}
