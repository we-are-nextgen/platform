package org.ngplatform.profile.application;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.ngplatform.platform.events.Outbox;
import org.ngplatform.platform.events.PlatformModule;
import org.ngplatform.platform.ids.Ids;
import org.ngplatform.profile.application.events.ProfileEvents;
import org.ngplatform.profile.application.port.AccessLevelRepository;
import org.ngplatform.profile.application.port.Caller;
import org.ngplatform.profile.application.port.Cursors;
import org.ngplatform.profile.application.port.Page;
import org.ngplatform.profile.domain.AccessLevel;
import org.ngplatform.profile.domain.AccessLevelGrant;
import org.ngplatform.profile.domain.MemberRole;
import org.ngplatform.profile.domain.Organisation;
import org.ngplatform.profile.domain.Person;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.UUID;

/** Access levels granted by platform admins (D17, LLD 23.1). Grants are append-only. */
@ApplicationScoped
public class AccessLevelService {

    private final AccessLevelRepository grants;
    private final ProfileAccess access;
    private final Outbox outbox;
    private final Clock clock;

    @Inject
    public AccessLevelService(AccessLevelRepository grants, ProfileAccess access,
                              @PlatformModule("profile") Outbox outbox, Clock clock) {
        this.grants = grants;
        this.access = access;
        this.outbox = outbox;
        this.clock = clock;
    }

    /** Staff role and step-up are checked by the API layer. */
    @Transactional
    public AccessLevelGrant grant(UUID organisationId, Caller admin, AccessLevel level, String reason,
                                  OffsetDateTime validUntil) {
        Organisation organisation = access.organisation(organisationId);
        organisation.requireVetted();
        Person granter = access.activePerson(admin);
        AccessLevelGrant grant = new AccessLevelGrant(Ids.newId(), organisationId, level, AccessLevelGrant.MANUAL,
                granter.id(), reason, OffsetDateTime.now(clock), validUntil);
        grants.append(grant);
        outbox.publish("AccessLevelChanged", organisationId,
                new ProfileEvents.AccessLevelChanged(organisationId, level, validUntil, granter.id()));
        return grant;
    }

    /** History for the organisation's owners and for staff. */
    @Transactional
    public Page<AccessLevelGrant> history(UUID organisationId, Caller caller, String cursor, Integer limit) {
        access.organisation(organisationId);
        if (!ProfileAccess.isStaff(caller)) {
            access.requireRole(organisationId, access.activePerson(caller), MemberRole.OWNER);
        }
        int max = Cursors.limit(limit);
        return Cursors.page(grants.list(organisationId, Cursors.decode(cursor), max + 1), max, AccessLevelGrant::id);
    }
}
