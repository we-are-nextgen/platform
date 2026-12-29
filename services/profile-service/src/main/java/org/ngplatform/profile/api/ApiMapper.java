package org.ngplatform.profile.api;

import jakarta.enterprise.context.ApplicationScoped;
import org.ngplatform.platform.security.PersonContext;
import org.ngplatform.profile.api.generated.model.AccessLevelGrantPage;
import org.ngplatform.profile.api.generated.model.ConsentList;
import org.ngplatform.profile.api.generated.model.LinkedAccountProvider;
import org.ngplatform.profile.api.generated.model.LinkedAccounts;
import org.ngplatform.profile.api.generated.model.MembershipPage;
import org.ngplatform.profile.api.generated.model.MembershipSummaryPage;
import org.ngplatform.profile.api.generated.model.OrganisationAccess;
import org.ngplatform.profile.api.generated.model.PublicPerson;
import org.ngplatform.profile.application.PersonContextService;
import org.ngplatform.profile.application.Views;
import org.ngplatform.profile.application.port.Page;
import org.ngplatform.profile.domain.AccessLevelGrant;
import org.ngplatform.profile.domain.Consent;
import org.ngplatform.profile.domain.ConsentType;
import org.ngplatform.profile.domain.LinkedAccount;
import org.ngplatform.profile.domain.Membership;
import org.ngplatform.profile.domain.OrganisationDraft;
import org.ngplatform.profile.domain.Person;
import org.ngplatform.profile.domain.ProfileUpdate;

import java.net.URI;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Maps between the generated API models and the use cases' types. Hand-written in this first service:
 * enums map by name, URIs and strings convert explicitly, and nothing is mapped implicitly.
 */
@ApplicationScoped
public class ApiMapper {

    // ---------- me and people

    public org.ngplatform.profile.api.generated.model.Me me(Views.MeView v) {
        Person p = v.person();
        var me = new org.ngplatform.profile.api.generated.model.Me();
        me.setId(p.id());
        me.setDisplayName(p.displayName());
        me.setHeadline(p.headline());
        me.setBio(p.bio());
        me.setCountry(p.country());
        me.setCity(p.city());
        me.setPhotoUrl(uri(p.photoUrl()));
        me.setLocale(p.locale());
        me.setTimeZone(p.timeZone());
        me.setPersona(org.ngplatform.profile.api.generated.model.Persona.fromString(p.persona().name()));
        me.setDomainId(p.domainId());
        me.setJobRoleIds(new ArrayList<>(p.jobRoleIds()));
        me.setAdultDeclaredAt(p.adultDeclaredAt());
        me.setTermsVersion(p.termsVersion());
        me.setTermsAcceptedAt(p.termsAcceptedAt());
        me.setStatus(org.ngplatform.profile.api.generated.model.PersonStatus.fromString(p.status().name()));
        me.setProfileCompletedAt(p.profileCompletedAt());
        me.setConsents(consents(p.consents()));
        me.setRoles(new ArrayList<>(v.roles()));
        me.setOrganisations(v.organisations().stream().map(this::membershipSummary).toList());
        me.setVersion(p.version());
        return me;
    }

    public ProfileUpdate update(org.ngplatform.profile.api.generated.model.MeUpdate u) {
        return new ProfileUpdate(u.getDisplayName(), u.getHeadline(), u.getBio(), u.getCountry(), u.getCity(),
                u.getPhotoUrl() == null ? null : u.getPhotoUrl().toString(), u.getLocale(), u.getTimeZone(),
                u.getPersona() == null ? null : org.ngplatform.profile.domain.Persona.valueOf(u.getPersona().name()),
                u.getDomainId(), u.getJobRoleIds(), u.getAdultDeclared(), u.getTermsVersion());
    }

    public Map<ConsentType, Boolean> consentDecisions(org.ngplatform.profile.api.generated.model.ConsentsUpdate u) {
        Map<ConsentType, Boolean> decisions = new EnumMap<>(ConsentType.class);
        u.getConsents().forEach(c -> decisions.put(ConsentType.valueOf(c.getType().name()), c.getGranted()));
        return decisions;
    }

    public ConsentList consentList(List<Consent> consents) {
        var list = new ConsentList();
        list.setConsents(consents(consents));
        return list;
    }

    public PublicPerson publicPerson(Person p) {
        var person = new PublicPerson();
        person.setId(p.id());
        person.setDisplayName(p.displayName());
        person.setHeadline(p.headline());
        person.setBio(p.bio());
        person.setCountry(p.country());
        person.setCity(p.city());
        person.setPhotoUrl(uri(p.photoUrl()));
        person.setDomainId(p.domainId());
        person.setJobRoleIds(new ArrayList<>(p.jobRoleIds()));
        return person;
    }

    // ---------- organisations

    public org.ngplatform.profile.api.generated.model.Organisation organisation(Views.OrganisationView v) {
        var o = v.organisation();
        var out = new org.ngplatform.profile.api.generated.model.Organisation();
        out.setId(o.id());
        out.setName(o.name());
        out.setType(org.ngplatform.profile.api.generated.model.OrganisationType.fromString(o.type().name()));
        out.setCountry(o.country());
        out.setWebsite(uri(o.website()));
        out.setDescription(o.description());
        out.setStatus(org.ngplatform.profile.api.generated.model.OrganisationStatus.fromString(o.status().name()));
        if (v.full()) {
            out.setRegistrationNumber(o.registrationNumber());
            out.setVettedAt(o.vettedAt());
            out.setAccessLevel(org.ngplatform.profile.api.generated.model.AccessLevel.fromString(v.accessLevel().name()));
            out.setVersion(o.version());
        }
        return out;
    }

    public OrganisationDraft draft(org.ngplatform.profile.api.generated.model.OrganisationCreate c) {
        return new OrganisationDraft(c.getName(),
                org.ngplatform.profile.domain.OrganisationType.valueOf(c.getType().name()),
                c.getRegistrationNumber(), c.getCountry(), c.getWebsite() == null ? null : c.getWebsite().toString(),
                c.getDescription());
    }

    public OrganisationDraft changes(org.ngplatform.profile.api.generated.model.OrganisationUpdate u) {
        return new OrganisationDraft(u.getName(), null, u.getRegistrationNumber(), u.getCountry(),
                u.getWebsite() == null ? null : u.getWebsite().toString(), u.getDescription());
    }

    public MembershipSummaryPage membershipSummaryPage(Page<Views.MembershipSummaryView> page) {
        var out = new MembershipSummaryPage();
        out.setItems(page.items().stream().map(this::membershipSummary).toList());
        out.setNextCursor(page.nextCursor());
        return out;
    }

    // ---------- members

    public org.ngplatform.profile.api.generated.model.Membership membership(Membership m) {
        var out = new org.ngplatform.profile.api.generated.model.Membership();
        out.setId(m.id());
        out.setOrganisationId(m.organisationId());
        out.setPersonId(m.personId());
        out.setInvitedEmail(m.invitedEmail());
        out.setRole(org.ngplatform.profile.api.generated.model.MemberRole.fromString(m.role().name()));
        out.setStatus(org.ngplatform.profile.api.generated.model.Membership.StatusEnum.fromString(m.status().name()));
        out.setInvitedBy(m.invitedBy());
        out.setCreatedAt(m.createdAt());
        return out;
    }

    public MembershipPage membershipPage(Page<Membership> page) {
        var out = new MembershipPage();
        out.setItems(page.items().stream().map(this::membership).toList());
        out.setNextCursor(page.nextCursor());
        return out;
    }

    public org.ngplatform.profile.domain.MemberRole role(org.ngplatform.profile.api.generated.model.MemberRole r) {
        return org.ngplatform.profile.domain.MemberRole.valueOf(r.name());
    }

    // ---------- access levels

    public org.ngplatform.profile.api.generated.model.AccessLevelGrant grant(AccessLevelGrant g) {
        var out = new org.ngplatform.profile.api.generated.model.AccessLevelGrant();
        out.setId(g.id());
        out.setOrganisationId(g.organisationId());
        out.setLevel(org.ngplatform.profile.api.generated.model.AccessLevel.fromString(g.level().name()));
        out.setSource(org.ngplatform.profile.api.generated.model.AccessLevelGrant.SourceEnum.fromString(g.source()));
        out.setGrantedBy(g.grantedBy());
        out.setReason(g.reason());
        out.setValidFrom(g.validFrom());
        out.setValidUntil(g.validUntil());
        return out;
    }

    public AccessLevelGrantPage grantPage(Page<AccessLevelGrant> page) {
        var out = new AccessLevelGrantPage();
        out.setItems(page.items().stream().map(this::grant).toList());
        out.setNextCursor(page.nextCursor());
        return out;
    }

    public org.ngplatform.profile.domain.AccessLevel level(org.ngplatform.profile.api.generated.model.AccessLevel l) {
        return org.ngplatform.profile.domain.AccessLevel.valueOf(l.name());
    }

    // ---------- contact requests and blocks

    public org.ngplatform.profile.api.generated.model.ContactRequest contactRequest(
            org.ngplatform.profile.application.ContactService.ContactRequestView v) {
        var r = v.request();
        var out = new org.ngplatform.profile.api.generated.model.ContactRequest();
        out.setId(r.id());
        out.setRecruiterId(r.recruiterId());
        out.setOrganisationId(r.organisationId());
        out.setOrganisationName(v.organisationName());
        out.setPersonId(r.personId());
        out.setMessage(r.message());
        out.setStatus(org.ngplatform.profile.api.generated.model.ContactStatus.fromString(r.status().name()));
        out.setReleasedEmail(r.releasedEmail());
        out.setReleasedLinks(r.releasedLinks().stream().map(URI::create).toList());
        out.setDecidedAt(r.decidedAt());
        out.setExpiresAt(r.expiresAt());
        out.setCreatedAt(r.createdAt());
        out.setVersion(r.version());
        return out;
    }

    public org.ngplatform.profile.api.generated.model.ContactRequestPage contactRequestPage(
            Page<org.ngplatform.profile.application.ContactService.ContactRequestView> page) {
        var out = new org.ngplatform.profile.api.generated.model.ContactRequestPage();
        out.setItems(page.items().stream().map(this::contactRequest).toList());
        out.setNextCursor(page.nextCursor());
        return out;
    }

    public org.ngplatform.profile.api.generated.model.Block block(org.ngplatform.profile.domain.Block b) {
        var out = new org.ngplatform.profile.api.generated.model.Block();
        out.setId(b.id());
        out.setBlockedPersonId(b.blockedPersonId());
        out.setBlockedOrganisationId(b.blockedOrganisationId());
        out.setCreatedAt(b.createdAt());
        return out;
    }

    public org.ngplatform.profile.api.generated.model.BlockPage blockPage(Page<org.ngplatform.profile.domain.Block> page) {
        var out = new org.ngplatform.profile.api.generated.model.BlockPage();
        out.setItems(page.items().stream().map(this::block).toList());
        out.setNextCursor(page.nextCursor());
        return out;
    }

    // ---------- internal

    public org.ngplatform.profile.api.generated.model.PersonContext personContext(PersonContextService.Internal internal) {
        var out = personContext(internal.context());
        out.setAdultDeclaredAt(internal.adultDeclaredAt());
        out.setTermsAcceptedAt(internal.termsAcceptedAt());
        return out;
    }

    public org.ngplatform.profile.api.generated.model.PersonContext personContext(PersonContext c) {
        var out = new org.ngplatform.profile.api.generated.model.PersonContext();
        out.setPersonId(c.personId());
        out.setKeycloakSubject(c.keycloakSubject());
        out.setStatus(org.ngplatform.profile.api.generated.model.PersonStatus.fromString(c.status()));
        out.setLocale(c.locale());
        List<org.ngplatform.profile.api.generated.model.Consent> consents = new ArrayList<>();
        c.grantedConsents().stream().sorted().forEach(type -> {
            var consent = new org.ngplatform.profile.api.generated.model.Consent();
            consent.setType(org.ngplatform.profile.api.generated.model.ConsentType.fromString(type));
            consent.setGranted(true);
            consents.add(consent);
        });
        out.setConsents(consents);
        out.setOrganisations(c.organisations().stream().map(o -> {
            var access = new OrganisationAccess();
            access.setOrganisationId(o.organisationId());
            access.setRole(org.ngplatform.profile.api.generated.model.MemberRole.fromString(o.role()));
            access.setLevel(org.ngplatform.profile.api.generated.model.AccessLevel.fromString(o.level()));
            access.setVetted(o.vetted());
            return access;
        }).toList());
        return out;
    }

    public LinkedAccounts linkedAccounts(UUID personId, List<LinkedAccount> accounts) {
        var out = new LinkedAccounts();
        out.setPersonId(personId);
        out.setAccounts(accounts.stream().map(a -> {
            var account = new org.ngplatform.profile.api.generated.model.LinkedAccount();
            account.setProvider(LinkedAccountProvider.fromString(a.provider().name()));
            account.setExternalAccountId(a.externalAccountId());
            account.setLogin(a.login());
            return account;
        }).toList());
        return out;
    }

    // ---------- helpers

    private org.ngplatform.profile.api.generated.model.MembershipSummary membershipSummary(Views.MembershipSummaryView v) {
        var out = new org.ngplatform.profile.api.generated.model.MembershipSummary();
        out.setMembershipId(v.membershipId());
        out.setOrganisationId(v.organisationId());
        out.setOrganisationName(v.organisationName());
        out.setRole(org.ngplatform.profile.api.generated.model.MemberRole.fromString(v.role().name()));
        out.setStatus(org.ngplatform.profile.api.generated.model.MembershipSummary.StatusEnum.fromString(v.status().name()));
        return out;
    }

    private List<org.ngplatform.profile.api.generated.model.Consent> consents(List<Consent> consents) {
        return consents.stream().map(c -> {
            var out = new org.ngplatform.profile.api.generated.model.Consent();
            out.setType(org.ngplatform.profile.api.generated.model.ConsentType.fromString(c.type().name()));
            out.setGranted(c.granted());
            out.setChangedAt(c.changedAt());
            return out;
        }).toList();
    }

    private static URI uri(String s) {
        return s == null ? null : URI.create(s);
    }
}
