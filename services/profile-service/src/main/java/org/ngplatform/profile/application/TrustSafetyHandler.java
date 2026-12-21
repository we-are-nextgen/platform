package org.ngplatform.profile.application;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.jboss.logging.Logger;
import org.ngplatform.platform.events.Outbox;
import org.ngplatform.platform.events.PlatformModule;
import org.ngplatform.profile.application.events.ProfileEvents;
import org.ngplatform.profile.application.port.IdentityAdmin;
import org.ngplatform.profile.application.port.OrganisationRepository;
import org.ngplatform.profile.application.port.PersonRepository;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Reacts to trust-safety-service events (LLD 23.1). Runs inside the inbox transaction, so a redelivered
 * event is skipped and a failure rolls back with the inbox record.
 */
@ApplicationScoped
public class TrustSafetyHandler {

    private static final Logger LOG = Logger.getLogger(TrustSafetyHandler.class);

    private final OrganisationRepository organisations;
    private final PersonRepository people;
    private final OrganisationQueries queries;
    private final IdentityAdmin identity;
    private final Outbox outbox;
    private final Clock clock;

    @Inject
    public TrustSafetyHandler(OrganisationRepository organisations, PersonRepository people,
                              OrganisationQueries queries, IdentityAdmin identity,
                              @PlatformModule("profile") Outbox outbox, Clock clock) {
        this.organisations = organisations;
        this.people = people;
        this.queries = queries;
        this.identity = identity;
        this.outbox = outbox;
        this.clock = clock;
    }

    /** OrganisationVetted: decision VETTED or REJECTED. */
    public void organisationVetted(UUID organisationId, String decision) {
        organisations.findById(organisationId).ifPresentOrElse(o -> {
            if (o.applyVetting("VETTED".equals(decision), OffsetDateTime.now(clock))) {
                organisations.save(o);
                queries.evict(organisationId);
                outbox.publish("OrganisationChanged", organisationId,
                        new ProfileEvents.OrganisationChanged(organisationId, o.name(), o.type(), o.status()));
            }
        }, () -> LOG.warnf("OrganisationVetted for unknown organisation %s ignored", organisationId));
    }

    /** SanctionApplied: a REMOVAL suspends the person (and disables the account) or the organisation. */
    public void sanctionApplied(String subjectType, UUID subjectId, String type) {
        if (!"REMOVAL".equals(type)) {
            return;
        }
        if ("PERSON".equals(subjectType)) {
            people.findById(subjectId).ifPresent(p -> {
                p.suspend();
                people.save(p);
                identity.disableUser(p.keycloakSubject());
            });
        } else if ("ORGANISATION".equals(subjectType)) {
            organisations.findById(subjectId).filter(o -> o.suspend()).ifPresent(o -> {
                organisations.save(o);
                queries.evict(subjectId);
                outbox.publish("OrganisationChanged", subjectId,
                        new ProfileEvents.OrganisationChanged(subjectId, o.name(), o.type(), o.status()));
            });
        }
    }
}
