"""Wave 1 service data, transcribed from LLD section 23 (23.1 to 23.6 and 23.8).

op(method, path, operationId, protection, response, **options)
  protection: public | signed-in | contributor | org:<roles> | project:<roles> | staff:<role> | service | webhook
              suffix '+self' notes an extra ownership check done in code (documented in x-protection)
  response:   schema name, None (204), or 'Accepted' (202, no body)
  options:    req, status, page, ifmatch, idem, stepup, err, query, summary, etag, nostore
"""


def op(method, path, op_id, prot, resp, **kw):
    d = dict(method=method, path=path, id=op_id, prot=prot, resp=resp)
    d.update(kw)
    return d


ROLES_ORG = "enum:OWNER|MEMBER|RECRUITER|MAINTAINER"
REWARD_TYPES = "enum:VOUCHER|TRAINING|EVENT|CASH|OTHER"
CONTRIB_TYPES = "enum:CODE|REVIEW|DOCS_TESTS|DESIGN_PRODUCT|DELIVERY|TEACHING_MENTORING|CHALLENGE"
SKILL_LEVELS = "enum:DECLARED|DEMONSTRATED|ESTABLISHED|RECOGNISED"
PROJECT_STATES = "enum:DRAFT|IN_REVIEW|OPEN|IN_PROGRESS|PAUSED|COMPLETED|ABANDONED"
CONTRIB_STATES = "enum:SUBMITTED|CHANGES_REQUESTED|VERIFIED|REJECTED|DISPUTED|WITHDRAWN"
REWARD_STATES = "enum:EARNED|HELD|DELIVERED|FULFILLED|PROBLEM|WITHDRAWN|EXPIRED"

# --------------------------------------------------------------------------------------------
# Events owned by services outside this set. Their full contracts come with those services;
# the payloads here are what the wave 1 consumers rely on.
# --------------------------------------------------------------------------------------------
FOREIGN_EVENTS = {
    "achievement": {
        "service": "achievement-service",
        "events": {
            "StageCompleted": "personId:uuid, journeyId:uuid, stageId:uuid, stageName:str, completedAt:ts",
            "BadgeAwarded": "personId:uuid, badgeId:uuid, badgeName:str, awardType:enum:AUTO|MANUAL, awardedAt:ts",
        },
    },
    "lab": {
        "service": "learning-lab-service",
        "events": {
            "DomainPublished": "domainId:uuid, code:str, names:map, trackIds:[uuid], version:int",
        },
    },
}

SERVICES = []

# ============================================================================================
# 23.1 profile-service
# ============================================================================================
SERVICES.append(dict(
    name="profile-service", context="profile", title="Profile service",
    description="People, consents and preferences, organisations and memberships, access levels, "
                "contact requests and blocks (LLD 23.1). Source of the person context used by every service.",
    tags=["Me", "People", "Organisations", "Members", "Access levels", "Contact requests", "Blocks", "Internal"],
    schemas={
        "Me": "^id:uuid, displayName:str, headline:str?, bio:text?, country:str(2)?, city:str?, photoUrl:uri?, "
              "locale:str(10), timeZone:str(64), persona:Persona, domainId:uuid?, jobRoleIds:[uuid], "
              "adultDeclaredAt:ts?, termsVersion:str?, termsAcceptedAt:ts?, ^status:PersonStatus, "
              "^profileCompletedAt:ts?, ^consents:[Consent], ^roles:[str], ^organisations:[MembershipSummary], ^version:long",
        "MeUpdate": "displayName:str(1..80)?, headline:str(120)?, bio:text?, country:str(2)?, city:str?, photoUrl:uri?, "
                    "locale:str(10)?, timeZone:str(64)?, persona:Persona?, domainId:uuid?, jobRoleIds:[uuid]?, "
                    "adultDeclared:bool?, termsVersion:str?",
        "Persona": "enum:IT_PROFESSIONAL|RECRUITER|STARTUP|OPEN_SOURCE",
        "PersonStatus": "enum:ACTIVE|SUSPENDED|ERASED",
        "ConsentType": "enum:RECRUITER_VISIBILITY|PUBLIC_PROFILE|PUBLIC_BADGES|PRODUCT_EMAIL",
        "Consent": "type:ConsentType, granted:bool, changedAt:ts",
        "ConsentChange": "type:ConsentType, granted:bool",
        "ConsentsUpdate": "consents:[ConsentChange]",
        "ConsentList": "consents:[Consent]",
        "PublicPerson": "id:uuid, displayName:str, headline:str?, bio:text?, country:str?, city:str?, photoUrl:uri?, "
                        "domainId:uuid?, jobRoleIds:[uuid], currentStage:str?, badgeCount:int?",
        "OrganisationType": "enum:STARTUP|RECRUITER_COMPANY|OPEN_SOURCE_PROJECT",
        "OrganisationStatus": "enum:PENDING_VETTING|VETTED|REJECTED|SUSPENDED",
        "AccessLevel": "enum:BASE|FUNDED",
        "Organisation": "^id:uuid, name:str, type:OrganisationType, registrationNumber:str?, country:str(2)?, website:uri?, "
                        "description:text?, ^status:OrganisationStatus, ^vettedAt:ts?, ^accessLevel:AccessLevel?, ^version:long?",
        "OrganisationCreate": "name:str(2..120), type:OrganisationType, registrationNumber:str?, country:str(2), "
                              "website:uri?, description:text?",
        "OrganisationUpdate": "name:str(2..120)?, registrationNumber:str?, country:str(2)?, website:uri?, description:text?",
        "MemberRole": ROLES_ORG,
        "Membership": "id:uuid, organisationId:uuid, personId:uuid?, invitedEmail:email?, role:MemberRole, "
                      "status:enum:INVITED|ACTIVE|REMOVED, invitedBy:uuid?, createdAt:ts",
        "MembershipSummary": "membershipId:uuid, organisationId:uuid, organisationName:str, role:MemberRole, "
                             "status:enum:INVITED|ACTIVE|REMOVED",
        "MemberInvite": "personId:uuid?, email:email?, role:MemberRole",
        "AccessLevelChange": "level:AccessLevel, reason:str(3..500), validUntil:ts?",
        "AccessLevelGrant": "id:uuid, organisationId:uuid, level:AccessLevel, source:enum:MANUAL, grantedBy:uuid, "
                            "reason:str, validFrom:ts, validUntil:ts?",
        "ContactStatus": "enum:PENDING|ACCEPTED|DECLINED|WITHDRAWN|EXPIRED",
        "ContactRequestCreate": "personId:uuid, organisationId:uuid, message:str(20..2000)",
        "ContactRequest": "id:uuid, recruiterId:uuid, organisationId:uuid, organisationName:str, personId:uuid, "
                          "message:text, status:ContactStatus, releasedEmail:email?, releasedLinks:[uri]?, "
                          "decidedAt:ts?, expiresAt:ts, createdAt:ts, version:long",
        "ContactAccept": "shareEmail:bool, links:[uri]?",
        "ContactDecline": "reason:str(500)?",
        "BlockCreate": "personId:uuid?, organisationId:uuid?",
        "Block": "id:uuid, blockedPersonId:uuid?, blockedOrganisationId:uuid?, createdAt:ts",
        "OrganisationAccess": "organisationId:uuid, role:MemberRole, level:AccessLevel, vetted:bool",
        "PersonContext": "personId:uuid, keycloakSubject:str, status:PersonStatus, locale:str, "
                         "consents:[Consent], organisations:[OrganisationAccess]",
    },
    ops=[
        op("get", "/api/v1/me", "getMe", "signed-in", "Me", tag="Me", etag=True,
           summary="Get my profile; creates it from the token on first sign-in"),
        op("patch", "/api/v1/me", "updateMe", "signed-in", "Me", tag="Me", req="MeUpdate", ifmatch=True,
           summary="Update my profile"),
        op("delete", "/api/v1/me", "eraseMe", "signed-in", "Accepted", tag="Me", stepup=True,
           summary="Erase my account (personal fields removed, records anonymised)"),
        op("put", "/api/v1/me/consents", "updateConsents", "signed-in", "ConsentList", tag="Me", req="ConsentsUpdate",
           summary="Grant or withdraw consents (private by default)"),
        op("get", "/api/v1/people/{personId}", "getPerson", "public", "PublicPerson", tag="People",
           err=["PROFILE_NOT_FOUND"], summary="Public profile, filtered by the PUBLIC_PROFILE consent"),
        op("post", "/api/v1/organisations", "createOrganisation", "contributor", "Organisation", tag="Organisations",
           req="OrganisationCreate", status=201, idem=True,
           summary="Register an organisation; the caller becomes OWNER and a vetting case opens"),
        op("get", "/api/v1/organisations/{orgId}", "getOrganisation", "public", "Organisation", tag="Organisations",
           etag=True, err=["ORGANISATION_NOT_FOUND"],
           summary="Organisation; public summary for visitors, full record for members"),
        op("patch", "/api/v1/organisations/{orgId}", "updateOrganisation", "org:OWNER", "Organisation",
           tag="Organisations", req="OrganisationUpdate", ifmatch=True, err=["ORGANISATION_NOT_FOUND"]),
        op("get", "/api/v1/me/organisations", "listMyOrganisations", "signed-in", "MembershipSummary",
           tag="Organisations", page=True),
        op("get", "/api/v1/organisations/{orgId}/members", "listMembers", "org:OWNER|MEMBER|RECRUITER|MAINTAINER",
           "Membership", tag="Members", page=True, err=["ORGANISATION_NOT_FOUND"]),
        op("post", "/api/v1/organisations/{orgId}/members", "inviteMember", "org:OWNER", "Membership", tag="Members",
           req="MemberInvite", status=201, err=["ORGANISATION_NOT_FOUND", "MEMBERSHIP_EXISTS"],
           summary="Invite by person ID or email"),
        op("delete", "/api/v1/organisations/{orgId}/members/{personId}", "removeMember", "org:OWNER", None,
           tag="Members", err=["ORGANISATION_NOT_FOUND", "MEMBERSHIP_NOT_FOUND", "LAST_OWNER"]),
        op("post", "/api/v1/me/invitations/{membershipId}/accept", "acceptInvitation", "signed-in+self", "Membership",
           tag="Members", err=["INVITATION_NOT_FOUND"]),
        op("post", "/api/v1/me/invitations/{membershipId}/decline", "declineInvitation", "signed-in+self", None,
           tag="Members", err=["INVITATION_NOT_FOUND"]),
        op("put", "/api/v1/organisations/{orgId}/access-level", "setAccessLevel", "staff:platform-admin",
           "AccessLevelGrant", tag="Access levels", req="AccessLevelChange", stepup=True,
           err=["ORGANISATION_NOT_FOUND", "ORGANISATION_NOT_VETTED"], summary="Grant an access level by hand (D17)"),
        op("get", "/api/v1/organisations/{orgId}/access-levels", "listAccessLevelGrants",
           "org:OWNER", "AccessLevelGrant", tag="Access levels", page=True, err=["ORGANISATION_NOT_FOUND"],
           summary="Access level history (also open to staff)"),
        op("post", "/api/v1/contact-requests", "createContactRequest", "org:RECRUITER", "ContactRequest",
           tag="Contact requests", req="ContactRequestCreate", status=201, idem=True,
           err=["ORGANISATION_NOT_VETTED", "PROFILE_NOT_FOUND", "CONTACT_NOT_ALLOWED", "BLOCKED",
                "CONTACT_ALREADY_PENDING", "CONTACT_COOLDOWN", "CONTACT_WEEKLY_LIMIT"],
           summary="Send a contact request; all checks of LLD 23.1 apply"),
        op("get", "/api/v1/me/contact-requests", "listMyContactRequests", "signed-in", "ContactRequest",
           tag="Contact requests", page=True, query="direction:enum:SENT|RECEIVED?, status:ContactStatus?"),
        op("get", "/api/v1/contact-requests/{contactRequestId}", "getContactRequest", "signed-in+self",
           "ContactRequest", tag="Contact requests", err=["CONTACT_REQUEST_NOT_FOUND"]),
        op("post", "/api/v1/contact-requests/{contactRequestId}/accept", "acceptContactRequest", "signed-in+self",
           "ContactRequest", tag="Contact requests", req="ContactAccept",
           err=["CONTACT_REQUEST_NOT_FOUND", "INVALID_CONTACT_REQUEST_STATE"]),
        op("post", "/api/v1/contact-requests/{contactRequestId}/decline", "declineContactRequest", "signed-in+self",
           "ContactRequest", tag="Contact requests", req="ContactDecline",
           err=["CONTACT_REQUEST_NOT_FOUND", "INVALID_CONTACT_REQUEST_STATE"]),
        op("post", "/api/v1/contact-requests/{contactRequestId}/withdraw", "withdrawContactRequest",
           "org:RECRUITER+self", "ContactRequest", tag="Contact requests",
           err=["CONTACT_REQUEST_NOT_FOUND", "INVALID_CONTACT_REQUEST_STATE"]),
        op("post", "/api/v1/blocks", "createBlock", "signed-in", "Block", tag="Blocks", req="BlockCreate", status=201),
        op("get", "/api/v1/me/blocks", "listMyBlocks", "signed-in", "Block", tag="Blocks", page=True),
        op("delete", "/api/v1/blocks/{blockId}", "deleteBlock", "signed-in+self", None, tag="Blocks",
           err=["BLOCK_NOT_FOUND"]),
        op("get", "/internal/v1/people/{personId}/context", "getPersonContext", "service", "PersonContext",
           tag="Internal", err=["PROFILE_NOT_FOUND"], summary="Person context for PlatformIdentityAugmentor (LLD 4)"),
    ],
    errors=[
        ("PROFILE_NOT_FOUND", 404, "No person with this ID, or the profile is not public"),
        ("ORGANISATION_NOT_FOUND", 404, "No organisation with this ID"),
        ("MEMBERSHIP_NOT_FOUND", 404, "The person is not a member of the organisation"),
        ("INVITATION_NOT_FOUND", 404, "No open invitation with this ID for the caller"),
        ("CONTACT_REQUEST_NOT_FOUND", 404, "No contact request with this ID for the caller"),
        ("BLOCK_NOT_FOUND", 404, "No block with this ID for the caller"),
        ("ORGANISATION_NOT_VETTED", 409, "The organisation is not vetted yet"),
        ("LAST_OWNER", 409, "The last owner of an organisation cannot be removed"),
        ("MEMBERSHIP_EXISTS", 409, "The person is already a member or invited"),
        ("INVALID_CONTACT_REQUEST_STATE", 409, "The contact request is no longer pending"),
        ("CONTACT_NOT_ALLOWED", 403, "The person has not opted in to recruiter contact"),
        ("BLOCKED", 403, "One party has blocked the other"),
        ("CONTACT_ALREADY_PENDING", 409, "A contact request to this person is already pending"),
        ("CONTACT_COOLDOWN", 429, "The person declined a request from you in the last 90 days"),
        ("CONTACT_WEEKLY_LIMIT", 429, "You have sent the maximum number of contact requests this week"),
    ],
    publishes={
        "PersonRegistered": "personId:uuid, persona:enum:IT_PROFESSIONAL|RECRUITER|STARTUP|OPEN_SOURCE, locale:str, registeredAt:ts",
        "ProfileCompleted": "personId:uuid, domainId:uuid?, jobRoleIds:[uuid], completedAt:ts",
        "ConsentChanged": "personId:uuid, type:enum:RECRUITER_VISIBILITY|PUBLIC_PROFILE|PUBLIC_BADGES|PRODUCT_EMAIL, granted:bool, changedAt:ts",
        "OrganisationRegistered": "organisationId:uuid, name:str, type:enum:STARTUP|RECRUITER_COMPANY|OPEN_SOURCE_PROJECT, "
                                  "country:str?, website:uri?, registeredBy:uuid",
        "OrganisationChanged": "organisationId:uuid, name:str, type:enum:STARTUP|RECRUITER_COMPANY|OPEN_SOURCE_PROJECT, "
                               "status:enum:PENDING_VETTING|VETTED|REJECTED|SUSPENDED",
        "MembershipChanged": "organisationId:uuid, personId:uuid, role:" + ROLES_ORG + ", status:enum:INVITED|ACTIVE|REMOVED",
        "AccessLevelChanged": "organisationId:uuid, level:enum:BASE|FUNDED, validUntil:ts?, grantedBy:uuid",
        "ContactRequested": "contactRequestId:uuid, organisationId:uuid, recruiterId:uuid, personId:uuid, expiresAt:ts",
        "ContactRequestAccepted": "contactRequestId:uuid, organisationId:uuid, recruiterId:uuid, personId:uuid",
        "ContactRequestDeclined": "contactRequestId:uuid, organisationId:uuid, recruiterId:uuid, personId:uuid",
        "PersonErased": "personId:uuid, erasedAt:ts",
    },
    consumes=["OrganisationVetted", "SanctionApplied", "StageCompleted", "BadgeAwarded"],
))

# ============================================================================================
# 23.2 project-service
# ============================================================================================
SERVICES.append(dict(
    name="project-service", context="project", title="Project service",
    description="Projects, their milestones and reward offers, applications and members (LLD 23.2). "
                "State machine: DRAFT, IN_REVIEW, OPEN, IN_PROGRESS, PAUSED, COMPLETED, ABANDONED.",
    tags=["Projects", "Lifecycle", "Moderation", "Milestones", "Reward offers", "Applications", "Members"],
    schemas={
        "ProjectStatus": PROJECT_STATES,
        "RewardType": REWARD_TYPES,
        "Project": "^id:uuid, organisationId:uuid, ^ownerId:uuid, title:str, summary:str(500), description:text?, "
                   "domainId:uuid?, skillIds:[uuid], capacity:int(1..50), ^memberCount:int, paymentTerms:text?, "
                   "agreementTemplateVersion:str?, startsOn:date?, endsOn:date?, ^status:ProjectStatus, "
                   "^pauseReason:str?, ^lastActivityAt:ts?, ^milestones:[ProjectMilestone], "
                   "^rewardOffers:[RewardOffer], ^createdAt:ts, ^version:long",
        "ProjectSummary": "id:uuid, organisationId:uuid, organisationName:str?, title:str, summary:str(500), "
                          "domainId:uuid?, skillIds:[uuid], capacity:int, memberCount:int, status:ProjectStatus, "
                          "rewardTypes:[RewardType]",
        "ProjectCreate": "organisationId:uuid, title:str(5..120), summary:str(20..500), description:text?, "
                         "domainId:uuid?, skillIds:[uuid], capacity:int(1..50), paymentTerms:text?, "
                         "startsOn:date?, endsOn:date?",
        "ProjectUpdate": "title:str(5..120)?, summary:str(20..500)?, description:text?, domainId:uuid?, "
                         "skillIds:[uuid]?, capacity:int(1..50)?, paymentTerms:text?, startsOn:date?, endsOn:date?",
        "PauseRequest": "reason:str(3..500)",
        "ReturnRequest": "reasons:str(3..2000)",
        "AbandonRequest": "reason:str(500)?",
        "MilestoneStatus": "enum:PLANNED|IN_PROGRESS|SIGNED_OFF",
        "ProjectMilestone": "id:uuid, position:int, title:str, description:text?, dueOn:date?, weight:int, "
                            "status:MilestoneStatus, signedOffBy:uuid?, signedOffAt:ts?",
        "MilestoneCreate": "title:str(3..120), description:text?, dueOn:date?, weight:int(1..100)?, position:int?",
        "MilestoneUpdate": "title:str(3..120)?, description:text?, dueOn:date?, weight:int(1..100)?, position:int?, "
                           "status:enum:PLANNED|IN_PROGRESS?",
        "RewardOffer": "id:uuid, milestoneId:uuid?, type:RewardType, funderOrganisationId:uuid, approxValue:num?, "
                       "currency:str(3)?, quantity:int, status:enum:OFFERED|COMMITTED|WITHDRAWN",
        "RewardOfferCreate": "milestoneId:uuid?, type:RewardType, funderOrganisationId:uuid, approxValue:num?, "
                             "currency:str(3)?, quantity:int(1..1000)",
        "ApplicationStatus": "enum:SUBMITTED|ACCEPTED|DECLINED|WITHDRAWN",
        "Application": "id:uuid, projectId:uuid, personId:uuid, motivation:text, skillIds:[uuid], "
                       "status:ApplicationStatus, decidedBy:uuid?, reason:str?, createdAt:ts, version:long",
        "ApplicationCreate": "motivation:str(20..4000), skillIds:[uuid]",
        "ApplicationDecision": "reason:str(500)?",
        "ProjectMember": "personId:uuid, role:enum:OWNER|MEMBER|MAINTAINER, joinedAt:ts, leftAt:ts?",
    },
    ops=[
        op("get", "/api/v1/projects", "searchProjects", "public", "ProjectSummary", tag="Projects", page=True,
           query="q:str?, domainId:uuid?, skillId:[uuid]?, status:enum:OPEN|IN_PROGRESS?",
           summary="Search projects that are OPEN (default) or IN_PROGRESS"),
        op("post", "/api/v1/projects", "createProject", "org:OWNER|MEMBER", "Project", tag="Projects",
           req="ProjectCreate", status=201, idem=True, err=["ORGANISATION_NOT_VETTED"]),
        op("get", "/api/v1/projects/{projectId}", "getProject", "public", "Project", tag="Projects", etag=True,
           err=["PROJECT_NOT_FOUND"], summary="Public once OPEN; owner and members always"),
        op("patch", "/api/v1/projects/{projectId}", "updateProject", "project:OWNER", "Project", tag="Projects",
           req="ProjectUpdate", ifmatch=True, err=["PROJECT_NOT_FOUND", "INVALID_PROJECT_STATE"]),
        op("post", "/api/v1/projects/{projectId}/submit", "submitProject", "project:OWNER", "Project", tag="Lifecycle",
           err=["PROJECT_NOT_FOUND", "INVALID_PROJECT_STATE", "PROJECT_INCOMPLETE", "ORGANISATION_NOT_VETTED"],
           summary="DRAFT to IN_REVIEW"),
        op("post", "/api/v1/projects/{projectId}/open", "openProject", "staff:moderator", "Project", tag="Moderation",
           err=["PROJECT_NOT_FOUND", "INVALID_PROJECT_STATE", "PROJECT_NOT_FUNDED"],
           summary="IN_REVIEW to OPEN; every reward offer must be COMMITTED"),
        op("post", "/api/v1/projects/{projectId}/return", "returnProject", "staff:moderator", "Project",
           tag="Moderation", req="ReturnRequest", err=["PROJECT_NOT_FOUND", "INVALID_PROJECT_STATE"],
           summary="IN_REVIEW back to DRAFT with reasons"),
        op("post", "/api/v1/projects/{projectId}/start", "startProject", "project:OWNER", "Project", tag="Lifecycle",
           err=["PROJECT_NOT_FOUND", "INVALID_PROJECT_STATE"], summary="OPEN to IN_PROGRESS"),
        op("post", "/api/v1/projects/{projectId}/pause", "pauseProject", "project:OWNER", "Project", tag="Lifecycle",
           req="PauseRequest", err=["PROJECT_NOT_FOUND", "INVALID_PROJECT_STATE"]),
        op("post", "/api/v1/projects/{projectId}/resume", "resumeProject", "project:OWNER", "Project", tag="Lifecycle",
           err=["PROJECT_NOT_FOUND", "INVALID_PROJECT_STATE"]),
        op("post", "/api/v1/projects/{projectId}/complete", "completeProject", "project:OWNER", "Project",
           tag="Lifecycle", err=["PROJECT_NOT_FOUND", "INVALID_PROJECT_STATE", "MILESTONES_OPEN"]),
        op("post", "/api/v1/projects/{projectId}/abandon", "abandonProject", "project:OWNER", "Project",
           tag="Lifecycle", req="AbandonRequest", err=["PROJECT_NOT_FOUND", "INVALID_PROJECT_STATE"]),
        op("post", "/api/v1/projects/{projectId}/milestones", "createMilestone", "project:OWNER", "ProjectMilestone",
           tag="Milestones", req="MilestoneCreate", status=201, err=["PROJECT_NOT_FOUND", "INVALID_PROJECT_STATE"]),
        op("patch", "/api/v1/projects/{projectId}/milestones/{milestoneId}", "updateMilestone", "project:OWNER",
           "ProjectMilestone", tag="Milestones", req="MilestoneUpdate",
           err=["PROJECT_NOT_FOUND", "MILESTONE_NOT_FOUND", "INVALID_PROJECT_STATE"]),
        op("post", "/api/v1/projects/{projectId}/milestones/{milestoneId}/sign-off", "signOffMilestone",
           "project:OWNER", "ProjectMilestone", tag="Milestones",
           err=["PROJECT_NOT_FOUND", "MILESTONE_NOT_FOUND", "INVALID_PROJECT_STATE"]),
        op("post", "/api/v1/projects/{projectId}/reward-offers", "createRewardOffer", "project:OWNER", "RewardOffer",
           tag="Reward offers", req="RewardOfferCreate", status=201,
           err=["PROJECT_NOT_FOUND", "INVALID_PROJECT_STATE", "MILESTONE_NOT_FOUND"], summary="Only before OPEN"),
        op("delete", "/api/v1/projects/{projectId}/reward-offers/{offerId}", "deleteRewardOffer", "project:OWNER",
           None, tag="Reward offers", err=["PROJECT_NOT_FOUND", "REWARD_OFFER_NOT_FOUND", "INVALID_PROJECT_STATE"]),
        op("post", "/api/v1/projects/{projectId}/applications", "applyToProject", "contributor", "Application",
           tag="Applications", req="ApplicationCreate", status=201, idem=True,
           err=["PROJECT_NOT_FOUND", "INVALID_PROJECT_STATE", "PROJECT_FULL", "APPLICATION_EXISTS"]),
        op("get", "/api/v1/projects/{projectId}/applications", "listApplications", "project:OWNER", "Application",
           tag="Applications", page=True, query="status:ApplicationStatus?", err=["PROJECT_NOT_FOUND"]),
        op("post", "/api/v1/projects/{projectId}/applications/{applicationId}/accept", "acceptApplication",
           "project:OWNER", "Application", tag="Applications", req="ApplicationDecision",
           err=["PROJECT_NOT_FOUND", "APPLICATION_NOT_FOUND", "INVALID_APPLICATION_STATE", "PROJECT_FULL"]),
        op("post", "/api/v1/projects/{projectId}/applications/{applicationId}/decline", "declineApplication",
           "project:OWNER", "Application", tag="Applications", req="ApplicationDecision",
           err=["PROJECT_NOT_FOUND", "APPLICATION_NOT_FOUND", "INVALID_APPLICATION_STATE"]),
        op("post", "/api/v1/projects/{projectId}/applications/{applicationId}/withdraw", "withdrawApplication",
           "contributor+self", "Application", tag="Applications",
           err=["PROJECT_NOT_FOUND", "APPLICATION_NOT_FOUND", "INVALID_APPLICATION_STATE"]),
        op("get", "/api/v1/projects/{projectId}/members", "listMembers", "project:OWNER|MAINTAINER|MEMBER",
           "ProjectMember", tag="Members", page=True, err=["PROJECT_NOT_FOUND"]),
        op("delete", "/api/v1/projects/{projectId}/members/{personId}", "removeMember", "project:OWNER", None,
           tag="Members", err=["PROJECT_NOT_FOUND", "MEMBER_NOT_FOUND"]),
        op("get", "/api/v1/me/projects", "listMyProjects", "signed-in", "ProjectSummary", tag="Projects", page=True,
           query="status:ProjectStatus?"),
        op("get", "/api/v1/me/applications", "listMyApplications", "signed-in", "Application", tag="Applications",
           page=True, query="status:ApplicationStatus?"),
    ],
    errors=[
        ("PROJECT_NOT_FOUND", 404, "No project with this ID, or it is not visible to the caller"),
        ("MILESTONE_NOT_FOUND", 404, "No milestone with this ID in the project"),
        ("REWARD_OFFER_NOT_FOUND", 404, "No reward offer with this ID in the project"),
        ("APPLICATION_NOT_FOUND", 404, "No application with this ID in the project"),
        ("MEMBER_NOT_FOUND", 404, "The person is not a member of the project"),
        ("PROJECT_INCOMPLETE", 409, "A milestone, a skill, payment terms and a reward offer are needed before review"),
        ("PROJECT_NOT_FUNDED", 409, "Every reward offer must be committed before the project opens"),
        ("INVALID_PROJECT_STATE", 409, "The action is not allowed in the project's current state"),
        ("INVALID_APPLICATION_STATE", 409, "The application is no longer open"),
        ("PROJECT_FULL", 409, "The project has reached its capacity"),
        ("APPLICATION_EXISTS", 409, "You already have an open application to this project"),
        ("MILESTONES_OPEN", 409, "Every milestone must be signed off before the project completes"),
        ("ORGANISATION_NOT_VETTED", 409, "The organisation is not vetted yet"),
    ],
    publishes={
        "ProjectOpened": "projectId:uuid, organisationId:uuid, title:str, domainId:uuid?, skillIds:[uuid], capacity:int, openedAt:ts",
        "ProjectStateChanged": "projectId:uuid, organisationId:uuid, from:" + PROJECT_STATES + ", to:" + PROJECT_STATES
                               + ", reason:str?, changedBy:uuid?",
        "ProjectMilestoneSignedOff": "projectId:uuid, milestoneId:uuid, signedOffBy:uuid, signedOffAt:ts",
        "ProjectMemberAdded": "projectId:uuid, organisationId:uuid, personId:uuid, role:enum:OWNER|MEMBER|MAINTAINER",
        "ProjectMemberRemoved": "projectId:uuid, personId:uuid, reason:str?",
        "ApplicationSubmitted": "applicationId:uuid, projectId:uuid, personId:uuid, ownerId:uuid",
        "ApplicationDecided": "applicationId:uuid, projectId:uuid, personId:uuid, decision:enum:ACCEPTED|DECLINED",
    },
    consumes=["RewardCommitted", "RewardCommitmentWithdrawn", "OrganisationChanged", "MembershipChanged",
              "SanctionApplied", "ContributionSubmitted", "ContributionAttested"],
))

# ============================================================================================
# 23.3 contribution-service
# ============================================================================================
SERVICES.append(dict(
    name="contribution-service", context="contribution", title="Contribution service",
    description="Contribution records (append-only versions), evidence, attestations, disputes and integrity "
                "checks (LLD 23.3). Levels: 0 Claimed, 1 Machine-verified, 2 Attested, 3 Outcome-verified.",
    tags=["Contributions", "Evidence", "Attestation", "Disputes", "Integrity", "People", "Internal"],
    schemas={
        "ContributionType": CONTRIB_TYPES,
        "ContributionStatus": CONTRIB_STATES,
        "Visibility": "enum:PRIVATE|PROJECT|RECRUITERS|PUBLIC",
        "EvidenceKind": "enum:PULL_REQUEST|REVIEW|COMMIT_RANGE|ISSUE|LINK|FILE",
        "Contribution": "id:uuid, contributorId:uuid, projectId:uuid, milestoneId:uuid?, type:ContributionType, "
                        "level:int(0..3), status:ContributionStatus, visibility:Visibility, "
                        "currentVersion:ContributionVersion, versionCount:int, evidence:[Evidence], "
                        "attestation:Attestation?, openFlags:[IntegrityFlag]?, submittedAt:ts, verifiedAt:ts?, version:long",
        "ContributionVersion": "number:int, title:str, scope:text, skillIds:[uuid], outcome:text?, "
                               "startedOn:date?, endedOn:date?, createdBy:uuid, createdAt:ts",
        "ContributionCreate": "projectId:uuid, milestoneId:uuid?, type:ContributionType, title:str(5..120), "
                              "scope:str(10..8000), skillIds:[uuid], outcome:str(4000)?, startedOn:date?, endedOn:date?, "
                              "evidence:[EvidenceCreate]?, visibility:Visibility?",
        "VersionCreate": "title:str(5..120), scope:str(10..8000), skillIds:[uuid], outcome:str(4000)?, "
                         "startedOn:date?, endedOn:date?",
        "Evidence": "id:uuid, versionNumber:int, kind:EvidenceKind, externalRef:str?, url:uri?, repositoryId:uuid?, "
                    "matchedAccount:str?, machineVerified:bool, fetchedAt:ts?",
        "EvidenceCreate": "kind:EvidenceKind, externalRef:str?, url:uri?, repositoryId:uuid?",
        "VisibilityUpdate": "visibility:Visibility",
        "AttestationDecision": "enum:ATTEST|REJECT|REQUEST_CHANGES",
        "AttestationCreate": "decision:AttestationDecision, confirmedSkillIds:[uuid]?, level:int(2..3)?, comment:str(2000)?",
        "Attestation": "id:uuid, versionNumber:int, verifierId:uuid, decision:AttestationDecision, "
                       "confirmedSkillIds:[uuid], levelGranted:int?, comment:text?, createdAt:ts",
        "DisputeCreate": "reason:str(10..4000)",
        "Dispute": "id:uuid, contributionId:uuid, raisedBy:uuid, reason:text, status:enum:OPEN|UPHELD|DISMISSED, "
                   "caseId:uuid?, resolvedAt:ts?, createdAt:ts",
        "IntegrityFlagKind": "enum:RECIPROCITY|VERIFIER_QUOTA|SINGLE_MEMBER_PROJECT|ACCOUNT_MISMATCH",
        "IntegrityFlag": "id:uuid, contributionId:uuid, kind:IntegrityFlagKind, detail:json?, "
                         "status:enum:OPEN|CLEARED|CONFIRMED, createdAt:ts",
        "FlagResolution": "decision:enum:CLEARED|CONFIRMED, comment:str(2000)?",
        "AttestationQueueItem": "contributionId:uuid, projectId:uuid, contributorId:uuid, type:ContributionType, "
                                "title:str, level:int, status:ContributionStatus, submittedAt:ts",
        "PublicContribution": "id:uuid, contributorId:uuid, projectId:uuid, type:ContributionType, level:int, "
                              "title:str, skillIds:[uuid], outcome:text?, verifiedAt:ts",
        "ContributionSummary": "personId:uuid, verifiedCount:int, level2Count:int, level3Count:int, "
                               "projectCount:int, lastVerifiedAt:ts?",
    },
    ops=[
        op("post", "/api/v1/contributions", "submitContribution", "contributor", "Contribution", tag="Contributions",
           req="ContributionCreate", status=201, idem=True,
           err=["NOT_PROJECT_MEMBER", "PROJECT_NOT_ACTIVE", "TOO_MANY_SKILLS", "SUBMISSION_RATE_LIMITED"],
           summary="Submit a contribution to a project you are a member of"),
        op("get", "/api/v1/contributions/{contributionId}", "getContribution", "signed-in", "Contribution",
           tag="Contributions", etag=True, err=["CONTRIBUTION_NOT_FOUND"],
           summary="Contributor, project members and verifier; others by visibility"),
        op("post", "/api/v1/contributions/{contributionId}/versions", "addVersion", "contributor+self", "Contribution",
           tag="Contributions", req="VersionCreate", ifmatch=True,
           err=["CONTRIBUTION_NOT_FOUND", "INVALID_CONTRIBUTION_STATE", "TOO_MANY_SKILLS"],
           summary="New version while SUBMITTED or CHANGES_REQUESTED"),
        op("post", "/api/v1/contributions/{contributionId}/evidence", "addEvidence", "contributor+self", "Evidence",
           tag="Evidence", req="EvidenceCreate", status=201,
           err=["CONTRIBUTION_NOT_FOUND", "INVALID_CONTRIBUTION_STATE"]),
        op("put", "/api/v1/contributions/{contributionId}/visibility", "setVisibility", "contributor+self",
           "Contribution", tag="Contributions", req="VisibilityUpdate", err=["CONTRIBUTION_NOT_FOUND"]),
        op("post", "/api/v1/contributions/{contributionId}/withdraw", "withdrawContribution", "contributor+self",
           "Contribution", tag="Contributions",
           err=["CONTRIBUTION_NOT_FOUND", "INVALID_CONTRIBUTION_STATE", "REWARD_ALREADY_DELIVERED"]),
        op("get", "/api/v1/me/contributions", "listMyContributions", "signed-in", "Contribution", tag="Contributions",
           page=True, query="status:ContributionStatus?, projectId:uuid?"),
        op("get", "/api/v1/projects/{projectId}/contributions", "listProjectContributions",
           "project:OWNER|MAINTAINER|MEMBER", "Contribution", tag="Contributions", page=True,
           query="status:ContributionStatus?"),
        op("get", "/api/v1/me/attestation-queue", "getAttestationQueue", "signed-in", "AttestationQueueItem",
           tag="Attestation", page=True, summary="Contributions the caller is eligible to attest"),
        op("post", "/api/v1/contributions/{contributionId}/attestations", "attestContribution",
           "project:OWNER|MAINTAINER", "Attestation", tag="Attestation", req="AttestationCreate", status=201,
           stepup=True, idem=True,
           err=["CONTRIBUTION_NOT_FOUND", "INVALID_CONTRIBUTION_STATE", "VERIFIER_NOT_ELIGIBLE", "SELF_ATTESTATION",
                "VERIFIER_QUOTA_REACHED", "EVIDENCE_REQUIRED", "OUTCOME_EVIDENCE_REQUIRED"],
           summary="Attest, reject or request changes"),
        op("post", "/api/v1/contributions/{contributionId}/disputes", "raiseDispute",
           "project:OWNER|MAINTAINER|MEMBER", "Dispute", tag="Disputes", req="DisputeCreate", status=201,
           err=["CONTRIBUTION_NOT_FOUND", "INVALID_CONTRIBUTION_STATE", "DISPUTE_EXISTS"],
           summary="Project members, the verifier or a moderator"),
        op("get", "/api/v1/integrity-flags", "listIntegrityFlags", "staff:moderator", "IntegrityFlag",
           tag="Integrity", page=True, query="status:enum:OPEN|CLEARED|CONFIRMED?, kind:IntegrityFlagKind?"),
        op("post", "/api/v1/integrity-flags/{flagId}/resolve", "resolveIntegrityFlag", "staff:moderator",
           "IntegrityFlag", tag="Integrity", req="FlagResolution", err=["INTEGRITY_FLAG_NOT_FOUND"],
           summary="Clear or confirm a flag; CLEARED publishes IntegrityFlagCleared"),
        op("get", "/api/v1/people/{personId}/contributions", "listPublicContributions", "public",
           "PublicContribution", tag="People", page=True,
           summary="VERIFIED with visibility PUBLIC; recruiters also see RECRUITERS when the person consented"),
        op("get", "/internal/v1/people/{personId}/contribution-summary", "getContributionSummary", "service",
           "ContributionSummary", tag="Internal"),
    ],
    errors=[
        ("CONTRIBUTION_NOT_FOUND", 404, "No contribution with this ID, or it is not visible to the caller"),
        ("INTEGRITY_FLAG_NOT_FOUND", 404, "No integrity flag with this ID"),
        ("NOT_PROJECT_MEMBER", 403, "You are not a member of this project"),
        ("PROJECT_NOT_ACTIVE", 409, "The project does not accept contributions in its current state"),
        ("INVALID_CONTRIBUTION_STATE", 409, "The action is not allowed in the contribution's current state"),
        ("TOO_MANY_SKILLS", 422, "A contribution carries at most 5 skill tags"),
        ("VERIFIER_NOT_ELIGIBLE", 403, "You are not eligible to attest this contribution"),
        ("SELF_ATTESTATION", 403, "You cannot attest your own contribution"),
        ("VERIFIER_QUOTA_REACHED", 429, "You have reached the attestation limit for this quarter"),
        ("EVIDENCE_REQUIRED", 422, "Level 2 needs at least one evidence item and a sufficient scope"),
        ("OUTCOME_EVIDENCE_REQUIRED", 422, "Level 3 needs an outcome and outcome evidence"),
        ("REWARD_ALREADY_DELIVERED", 409, "A reward for this contribution was already delivered"),
        ("SUBMISSION_RATE_LIMITED", 429, "Too many submissions today"),
        ("DISPUTE_EXISTS", 409, "An open dispute already exists for this contribution"),
    ],
    publishes={
        "ContributionSubmitted": "contributionId:uuid, contributorId:uuid, projectId:uuid, type:" + CONTRIB_TYPES
                                 + ", versionNumber:int, skillIds:[uuid], evidence:[EvidenceRef]",
        "ContributionMachineVerified": "contributionId:uuid, contributorId:uuid, projectId:uuid",
        "ContributionAttested": "contributionId:uuid, contributorId:uuid, projectId:uuid, milestoneId:uuid?, "
                                "verifierId:uuid, type:" + CONTRIB_TYPES + ", level:int(2..3), "
                                "confirmedSkillIds:[uuid], hasOutcome:bool, countsForSkills:bool, attestedAt:ts",
        "ContributionRejected": "contributionId:uuid, contributorId:uuid, projectId:uuid, verifierId:uuid?, reason:str?",
        "ContributionDisputed": "contributionId:uuid, contributorId:uuid, projectId:uuid, disputeId:uuid, raisedBy:uuid",
        "ContributionDisputeResolved": "contributionId:uuid, contributorId:uuid, disputeId:uuid, "
                                       "outcome:enum:UPHELD|DISMISSED, status:" + CONTRIB_STATES,
        "ContributionWithdrawn": "contributionId:uuid, contributorId:uuid, projectId:uuid",
        "IntegrityFlagRaised": "flagId:uuid, contributionId:uuid, contributorId:uuid, verifierId:uuid?, "
                               "kind:enum:RECIPROCITY|VERIFIER_QUOTA|SINGLE_MEMBER_PROJECT|ACCOUNT_MISMATCH",
        "IntegrityFlagCleared": "flagId:uuid, contributionId:uuid, contributorId:uuid",
    },
    event_schemas={"EvidenceRef": "evidenceId:uuid, kind:enum:PULL_REQUEST|REVIEW|COMMIT_RANGE|ISSUE|LINK|FILE, "
                                  "externalRef:str?, repositoryId:uuid?"},
    consumes=["RepositoryEvidenceFetched", "ProjectMemberAdded", "ProjectMemberRemoved", "ProjectStateChanged",
              "SkillLevelChanged", "DisputeResolved", "SanctionApplied", "PersonErased"],
))

# ============================================================================================
# 23.4 skill-service
# ============================================================================================
SERVICES.append(dict(
    name="skill-service", context="skill", title="Skill service",
    description="Skill taxonomy (domain, track, skill area, skill), aliases, job roles, the proposal queue, "
                "and each person's skill levels derived from verified contributions (LLD 23.4).",
    tags=["Taxonomy", "Curation", "Person skills", "Internal"],
    schemas={
        "SkillType": "enum:TECHNOLOGY|PRACTICE|COLLABORATION",
        "SkillLevel": SKILL_LEVELS,
        "Skill": "id:uuid, code:str(64), areaId:uuid, type:SkillType, names:map, status:enum:ACTIVE|RETIRED, "
                 "taxonomyVersion:int, escoUri:uri?, sfiaCode:str?, aliases:[str]",
        "SkillCreate": "code:str(2..64), areaId:uuid, type:SkillType, names:map, escoUri:uri?, sfiaCode:str?, aliases:[str]?",
        "SkillUpdate": "areaId:uuid?, names:map?, escoUri:uri?, sfiaCode:str?, aliases:[str]?",
        "SkillArea": "id:uuid, trackId:uuid, code:str, names:map",
        "JobRole": "id:uuid, code:str, trackId:uuid, names:map, skillIds:[uuid]",
        "ProposalKind": "enum:NEW_SKILL|ALIAS",
        "SkillProposal": "id:uuid, proposedBy:uuid, name:str, areaId:uuid?, kind:ProposalKind, aliasOf:uuid?, "
                         "note:text?, status:enum:OPEN|ACCEPTED|MERGED|REJECTED, decidedBy:uuid?, mergedInto:uuid?, createdAt:ts",
        "ProposalCreate": "name:str(2..80), areaId:uuid?, kind:ProposalKind, aliasOf:uuid?, note:str(1000)?",
        "ProposalAccept": "code:str(2..64), type:SkillType, names:map, areaId:uuid",
        "ProposalMerge": "skillId:uuid",
        "ProposalReject": "reason:str(3..500)",
        "PersonSkill": "skillId:uuid, code:str, names:map, level:SkillLevel, declared:bool, verifiedCount:int, "
                       "distinctVerifiers:int, dated:bool, lastEvidenceAt:ts?",
        "DeclaredSkillsUpdate": "skillIds:[uuid]",
        "SkillResolveRequest": "terms:[str]",
        "ResolvedTerm": "term:str, skillId:uuid?, code:str?",
        "SkillResolveResult": "results:[ResolvedTerm]",
        "PersonSkillList": "personId:uuid, skills:[PersonSkill]",
    },
    ops=[
        op("get", "/api/v1/skills", "searchSkills", "public", "Skill", tag="Taxonomy", page=True,
           query="q:str?, areaId:uuid?, trackId:uuid?, type:SkillType?, includeRetired:bool?",
           summary="Search the taxonomy; aliases resolve to their skill"),
        op("get", "/api/v1/skills/{skillId}", "getSkill", "public", "Skill", tag="Taxonomy", etag=True,
           err=["SKILL_NOT_FOUND"]),
        op("get", "/api/v1/skill-areas", "listSkillAreas", "public", "SkillArea", tag="Taxonomy", page=True,
           query="trackId:uuid?"),
        op("get", "/api/v1/job-roles", "listJobRoles", "public", "JobRole", tag="Taxonomy", page=True,
           query="trackId:uuid?"),
        op("post", "/api/v1/skill-proposals", "proposeSkill", "contributor", "SkillProposal", tag="Curation",
           req="ProposalCreate", status=201, err=["ALIAS_EXISTS", "SKILL_NOT_FOUND"]),
        op("get", "/api/v1/skill-proposals", "listSkillProposals", "staff:taxonomy-curator", "SkillProposal",
           tag="Curation", page=True, query="status:enum:OPEN|ACCEPTED|MERGED|REJECTED?"),
        op("post", "/api/v1/skill-proposals/{proposalId}/accept", "acceptSkillProposal", "staff:taxonomy-curator",
           "Skill", tag="Curation", req="ProposalAccept",
           err=["PROPOSAL_NOT_FOUND", "INVALID_PROPOSAL_STATE", "ALIAS_EXISTS"]),
        op("post", "/api/v1/skill-proposals/{proposalId}/merge", "mergeSkillProposal", "staff:taxonomy-curator",
           "Skill", tag="Curation", req="ProposalMerge",
           err=["PROPOSAL_NOT_FOUND", "INVALID_PROPOSAL_STATE", "SKILL_NOT_FOUND", "ALIAS_EXISTS"],
           summary="Add the proposed name as an alias of an existing skill"),
        op("post", "/api/v1/skill-proposals/{proposalId}/reject", "rejectSkillProposal", "staff:taxonomy-curator",
           "SkillProposal", tag="Curation", req="ProposalReject", err=["PROPOSAL_NOT_FOUND", "INVALID_PROPOSAL_STATE"]),
        op("post", "/api/v1/skills", "createSkill", "staff:taxonomy-curator", "Skill", tag="Curation",
           req="SkillCreate", status=201, err=["ALIAS_EXISTS"]),
        op("patch", "/api/v1/skills/{skillId}", "updateSkill", "staff:taxonomy-curator", "Skill", tag="Curation",
           req="SkillUpdate", ifmatch=True, err=["SKILL_NOT_FOUND", "SKILL_RETIRED", "ALIAS_EXISTS"]),
        op("post", "/api/v1/skills/{skillId}/retire", "retireSkill", "staff:taxonomy-curator", "Skill", tag="Curation",
           err=["SKILL_NOT_FOUND", "SKILL_RETIRED"]),
        op("get", "/api/v1/me/skills", "listMySkills", "signed-in", "PersonSkillList", tag="Person skills"),
        op("put", "/api/v1/me/skills/declared", "setDeclaredSkills", "signed-in", "PersonSkillList",
           tag="Person skills", req="DeclaredSkillsUpdate",
           err=["SKILL_NOT_FOUND", "SKILL_RETIRED", "TOO_MANY_DECLARED_SKILLS"]),
        op("get", "/api/v1/people/{personId}/skills", "listPersonSkills", "public", "PersonSkillList",
           tag="Person skills", summary="Demonstrated and above, when PUBLIC_PROFILE is granted"),
        op("get", "/internal/v1/people/{personId}/skills", "getPersonSkillsInternal", "service", "PersonSkillList",
           tag="Internal", summary="All levels, for verifier eligibility and matching"),
        op("post", "/internal/v1/skills/resolve", "resolveSkills", "service", "SkillResolveResult", tag="Internal",
           req="SkillResolveRequest", summary="Resolve free-text terms and aliases to skill IDs"),
    ],
    errors=[
        ("SKILL_NOT_FOUND", 404, "No skill with this ID"),
        ("PROPOSAL_NOT_FOUND", 404, "No skill proposal with this ID"),
        ("SKILL_RETIRED", 409, "The skill is retired"),
        ("ALIAS_EXISTS", 409, "This name is already a skill or an alias"),
        ("INVALID_PROPOSAL_STATE", 409, "The proposal has already been decided"),
        ("TOO_MANY_DECLARED_SKILLS", 422, "At most 30 declared skills"),
    ],
    publishes={
        "SkillLevelChanged": "personId:uuid, skillId:uuid, from:" + SKILL_LEVELS + "?, to:" + SKILL_LEVELS
                             + ", dated:bool, verifiedCount:int, distinctVerifiers:int",
        "SkillPublished": "skillId:uuid, code:str, areaId:uuid, type:enum:TECHNOLOGY|PRACTICE|COLLABORATION, taxonomyVersion:int",
        "SkillRetired": "skillId:uuid, code:str, taxonomyVersion:int",
        "TaxonomyVersionPublished": "taxonomyVersion:int, publishedAt:ts, changedSkillIds:[uuid]",
    },
    consumes=["ContributionAttested", "ContributionRejected", "ContributionDisputeResolved", "IntegrityFlagCleared",
              "DomainPublished", "PersonErased"],
))

# ============================================================================================
# 23.5 repo-integration-service
# ============================================================================================
SERVICES.append(dict(
    name="repo-integration-service", context="repo", title="Repository integration service",
    description="GitHub App installations, linked repositories, webhook intake and evidence fetching (LLD 23.5). "
                "The only service that holds GitHub credentials.",
    tags=["Webhooks", "Installations", "Repositories", "Internal"],
    schemas={
        "Installation": "id:uuid, provider:enum:GITHUB, externalInstallationId:long, accountLogin:str, "
                        "accountType:enum:User|Organization, organisationId:uuid?, status:enum:ACTIVE|SUSPENDED|REMOVED",
        "AvailableRepository": "externalRepoId:long, fullName:str, private:bool, defaultBranch:str?, linkedProjectId:uuid?",
        "LinkedRepository": "id:uuid, installationId:uuid, projectId:uuid, externalRepoId:long, fullName:str, "
                            "defaultBranch:str?, private:bool, publicEvidence:bool, "
                            "status:enum:LINKED|UNLINKED|ACCESS_LOST",
        "RepositoryLink": "installationId:uuid, externalRepoId:long, publicEvidence:bool?",
        "EvidenceToFetch": "evidenceId:uuid, kind:enum:PULL_REQUEST|REVIEW|COMMIT_RANGE|ISSUE, externalRef:str, repositoryId:uuid",
        "EvidenceFetchRequest": "contributionId:uuid, items:[EvidenceToFetch]",
        "AccountSignals": "externalAccountId:long, login:str, accountCreatedAt:ts?, suspended:bool, publicRepos:int, fetchedAt:ts",
        "GitHubWebhookPayload": "",
    },
    ops=[
        op("post", "/webhooks/github", "receiveGitHubWebhook", "webhook", "Accepted", tag="Webhooks",
           req="GitHubWebhookPayload", err=["WEBHOOK_SIGNATURE_INVALID"],
           headers=["X-GitHub-Event", "X-GitHub-Delivery", "X-Hub-Signature-256"],
           summary="GitHub webhook; HMAC checked, stored, answered within 1 s, processed asynchronously"),
        op("get", "/api/v1/organisations/{orgId}/installations", "listInstallations", "org:OWNER", "Installation",
           tag="Installations", page=True, query="unclaimed:bool?",
           summary="Installations claimed by the organisation, or unclaimed ones the caller's GitHub account can see"),
        op("post", "/api/v1/organisations/{orgId}/installations/{installationId}/claim", "claimInstallation",
           "org:OWNER", "Installation", tag="Installations", err=["INSTALLATION_NOT_FOUND"]),
        op("get", "/api/v1/installations/{installationId}/repositories", "listInstallationRepositories",
           "org:OWNER|MEMBER", "AvailableRepository", tag="Repositories", page=True,
           err=["INSTALLATION_NOT_FOUND", "INSTALLATION_NOT_CLAIMED", "PROVIDER_RATE_LIMITED", "PROVIDER_UNAVAILABLE"]),
        op("post", "/api/v1/projects/{projectId}/repositories", "linkRepository", "project:OWNER", "LinkedRepository",
           tag="Repositories", req="RepositoryLink", status=201,
           err=["INSTALLATION_NOT_FOUND", "INSTALLATION_NOT_CLAIMED", "REPOSITORY_NOT_ACCESSIBLE",
                "REPOSITORY_ALREADY_LINKED"]),
        op("get", "/api/v1/projects/{projectId}/repositories", "listProjectRepositories",
           "project:OWNER|MAINTAINER|MEMBER", "LinkedRepository", tag="Repositories", page=True),
        op("delete", "/api/v1/projects/{projectId}/repositories/{repositoryId}", "unlinkRepository", "project:OWNER",
           None, tag="Repositories", err=["LINKED_REPOSITORY_NOT_FOUND"]),
        op("post", "/internal/v1/evidence/fetch", "fetchEvidence", "service", "Accepted", tag="Internal",
           req="EvidenceFetchRequest", summary="Results arrive as RepositoryEvidenceFetched events"),
        op("get", "/internal/v1/accounts/{externalAccountId}/signals", "getAccountSignals", "service",
           "AccountSignals", tag="Internal", err=["PROVIDER_RATE_LIMITED", "PROVIDER_UNAVAILABLE"],
           summary="Public account signals for the identity check (trust-safety-service only)"),
    ],
    errors=[
        ("INSTALLATION_NOT_FOUND", 404, "No GitHub App installation with this ID"),
        ("LINKED_REPOSITORY_NOT_FOUND", 404, "No linked repository with this ID in the project"),
        ("INSTALLATION_NOT_CLAIMED", 409, "The installation is not claimed by this organisation"),
        ("REPOSITORY_NOT_ACCESSIBLE", 409, "The installation cannot access this repository"),
        ("REPOSITORY_ALREADY_LINKED", 409, "The repository is linked to another project"),
        ("WEBHOOK_SIGNATURE_INVALID", 401, "The webhook signature does not match"),
        ("PROVIDER_RATE_LIMITED", 429, "GitHub rate limit reached; retry later"),
        ("PROVIDER_UNAVAILABLE", 503, "GitHub could not be reached"),
    ],
    publishes={
        "InstallationChanged": "installationId:uuid, externalInstallationId:long, accountLogin:str, organisationId:uuid?, "
                               "status:enum:ACTIVE|SUSPENDED|REMOVED",
        "RepositoryLinked": "linkedRepositoryId:uuid, projectId:uuid, externalRepoId:long, fullName:str",
        "RepositoryUnlinked": "linkedRepositoryId:uuid, projectId:uuid, reason:enum:MANUAL|ACCESS_LOST|PROJECT_CLOSED",
        "RepositoryEvidenceFetched": "contributionId:uuid?, evidenceId:uuid?, linkedRepositoryId:uuid, projectId:uuid, "
                                     "kind:enum:PULL_REQUEST|REVIEW|COMMIT, externalId:str, authorAccountId:long?, "
                                     "authorLogin:str?, state:enum:OPEN|MERGED|CLOSED|APPROVED|COMMITTED, url:uri, fetchedAt:ts",
    },
    consumes=["ContributionSubmitted", "ProjectStateChanged", "OrganisationChanged"],
))

# ============================================================================================
# 23.6 reward-service
# ============================================================================================
SERVICES.append(dict(
    name="reward-service", context="reward", title="Reward service",
    description="Funding commitments, code pools, rewards, fulfilment and funder obligations (LLD 23.6). "
                "Never holds or moves money. Codes are shown only through the claim endpoint.",
    tags=["Funding", "Code pools", "Rewards", "Internal"],
    schemas={
        "RewardType": REWARD_TYPES,
        "RewardState": REWARD_STATES,
        "FundingMethod": "enum:CODE_POOL|FUNDER_DELIVERS",
        "FundingCommitment": "id:uuid, projectId:uuid, rewardOfferId:uuid, funderOrganisationId:uuid, type:RewardType, "
                             "quantity:int, method:FundingMethod, status:enum:PENDING|COMMITTED|WITHDRAWN, poolId:uuid?, "
                             "acceptedBy:uuid?, acceptedAt:ts?, version:long",
        "CommitmentCreate": "rewardOfferId:uuid, funderOrganisationId:uuid, method:FundingMethod, quantity:int(1..1000)",
        "PoolCounts": "available:int, assigned:int, revoked:int, expiringSoon:int, openDemand:int",
        "CodePool": "id:uuid, commitmentId:uuid, funderOrganisationId:uuid, type:RewardType, description:text?, "
                    "minimumUsableDays:int, counts:PoolCounts",
        "CodeInput": "value:str(1..500), expiresAt:ts, valueHint:str(80)?",
        "CodeUpload": "codes:[CodeInput]",
        "CodeRejection": "index:int, code:str",
        "CodeUploadResult": "accepted:int, rejected:[CodeRejection]",
        "Reward": "id:uuid, contributionId:uuid, projectId:uuid, commitmentId:uuid, type:RewardType, state:RewardState, "
                  "holdReasons:[enum:IDENTITY|DISPUTE], dueOn:date?, deliveredAt:ts?, fulfilledAt:ts?, "
                  "problemCaseId:uuid?, createdAt:ts, version:long",
        "ClaimedReward": "rewardId:uuid, code:str, valueHint:str?, expiresAt:ts, instructions:text?",
        "ProblemReport": "reason:enum:NOT_WORKING|NOT_RECEIVED|EXPIRED|OTHER, detail:str(2000)?",
        "DeliveryReport": "deliveredAt:ts?, note:str(1000)?",
        "AllocationRequest": "personId:uuid, bootcampId:uuid, cohortId:uuid?, quantity:int(1..10)?",
        "Allocation": "allocationId:uuid, poolId:uuid, personId:uuid, rewardIds:[uuid]",
    },
    ops=[
        op("post", "/api/v1/projects/{projectId}/funding-commitments", "createFundingCommitment", "org:OWNER",
           "FundingCommitment", tag="Funding", req="CommitmentCreate", status=201, idem=True,
           err=["FUNDER_NOT_VETTED", "COMMITMENT_LOCKED"],
           summary="Owner of the funding organisation; organisation must be VETTED"),
        op("get", "/api/v1/projects/{projectId}/funding-commitments", "listFundingCommitments",
           "project:OWNER", "FundingCommitment", tag="Funding", page=True,
           summary="Project owner and funder members"),
        op("post", "/api/v1/funding-commitments/{commitmentId}/accept-obligation", "acceptObligation", "org:OWNER",
           "FundingCommitment", tag="Funding", stepup=True,
           err=["COMMITMENT_NOT_FOUND", "COMMITMENT_LOCKED"],
           summary="Funder accepts the obligation for FUNDER_DELIVERS rewards (cash or other in kind)"),
        op("post", "/api/v1/funding-commitments/{commitmentId}/withdraw", "withdrawCommitment", "org:OWNER",
           "FundingCommitment", tag="Funding", err=["COMMITMENT_NOT_FOUND", "COMMITMENT_LOCKED"],
           summary="Only while the project is not OPEN"),
        op("post", "/api/v1/code-pools/{poolId}/codes", "uploadCodes", "org:OWNER", "CodeUploadResult",
           tag="Code pools", req="CodeUpload", stepup=True, csv=True,
           err=["COMMITMENT_NOT_FOUND", "CODE_EXPIRES_TOO_SOON", "COMMITMENT_LOCKED"],
           summary="Upload up to 5,000 codes (JSON or CSV with columns value, expiresAt, valueHint)"),
        op("get", "/api/v1/code-pools/{poolId}", "getCodePool", "org:OWNER|MEMBER", "CodePool", tag="Code pools",
           err=["COMMITMENT_NOT_FOUND"], summary="Counts only; code values are never returned"),
        op("post", "/api/v1/code-pools/{poolId}/codes/{codeId}/revoke", "revokeCode", "org:OWNER", None,
           tag="Code pools", err=["COMMITMENT_NOT_FOUND"]),
        op("get", "/api/v1/me/rewards", "listMyRewards", "signed-in", "Reward", tag="Rewards", page=True,
           query="state:RewardState?"),
        op("get", "/api/v1/rewards/{rewardId}", "getReward", "signed-in+self", "Reward", tag="Rewards",
           err=["REWARD_NOT_FOUND"]),
        op("post", "/api/v1/rewards/{rewardId}/claim", "claimReward", "signed-in+self", "ClaimedReward",
           tag="Rewards", stepup=True, nostore=True,
           err=["REWARD_NOT_FOUND", "INVALID_REWARD_STATE", "REWARD_HELD", "POOL_EXHAUSTED"],
           summary="Releases and shows the code; response is never cached"),
        op("post", "/api/v1/rewards/{rewardId}/confirm", "confirmReward", "signed-in+self", "Reward", tag="Rewards",
           err=["REWARD_NOT_FOUND", "INVALID_REWARD_STATE"]),
        op("post", "/api/v1/rewards/{rewardId}/problems", "reportRewardProblem", "signed-in+self", "Reward",
           tag="Rewards", req="ProblemReport", err=["REWARD_NOT_FOUND", "INVALID_REWARD_STATE"]),
        op("post", "/api/v1/rewards/{rewardId}/delivered", "reportDelivery", "org:OWNER|MEMBER", "Reward",
           tag="Rewards", req="DeliveryReport", err=["REWARD_NOT_FOUND", "INVALID_REWARD_STATE"],
           summary="Funder members, for FUNDER_DELIVERS rewards"),
        op("post", "/internal/v1/code-pools/{poolId}/allocations", "allocateCodes", "service", "Allocation",
           tag="Internal", req="AllocationRequest", status=201, idem=True,
           err=["COMMITMENT_NOT_FOUND", "POOL_INSUFFICIENT"], summary="Sponsored bootcamp seats (bootcamp-service)"),
    ],
    errors=[
        ("REWARD_NOT_FOUND", 404, "No reward with this ID for the caller"),
        ("COMMITMENT_NOT_FOUND", 404, "No funding commitment or code pool with this ID"),
        ("INVALID_REWARD_STATE", 409, "The action is not allowed in the reward's current state"),
        ("REWARD_HELD", 409, "The reward is held until an identity check passes or a dispute closes"),
        ("POOL_INSUFFICIENT", 409, "The pool does not cover the requested quantity"),
        ("POOL_EXHAUSTED", 409, "No usable code is left in the pool; the funder has been asked to top it up"),
        ("CODE_EXPIRES_TOO_SOON", 409, "A code expires within the pool's minimum usable period"),
        ("COMMITMENT_LOCKED", 409, "The commitment cannot change in the project's current state"),
        ("FUNDER_NOT_VETTED", 409, "The funding organisation is not vetted"),
    ],
    publishes={
        "RewardCommitted": "commitmentId:uuid, projectId:uuid, rewardOfferId:uuid, funderOrganisationId:uuid, quantity:int",
        "RewardCommitmentWithdrawn": "commitmentId:uuid, projectId:uuid, rewardOfferId:uuid",
        "RewardEarned": "rewardId:uuid, contributorId:uuid, contributionId:uuid, projectId:uuid, type:" + REWARD_TYPES,
        "RewardHeld": "rewardId:uuid, contributorId:uuid, reasons:[enum:IDENTITY|DISPUTE]",
        "RewardReleased": "rewardId:uuid, contributorId:uuid",
        "RewardDelivered": "rewardId:uuid, contributorId:uuid, type:" + REWARD_TYPES + ", method:enum:CODE_POOL|FUNDER_DELIVERS",
        "RewardFulfilled": "rewardId:uuid, contributorId:uuid, confirmed:bool",
        "RewardProblemReported": "rewardId:uuid, contributorId:uuid, funderOrganisationId:uuid, "
                                 "reason:enum:NOT_WORKING|NOT_RECEIVED|EXPIRED|OTHER",
        "RewardWithdrawn": "rewardId:uuid, contributorId:uuid, reason:enum:CONTRIBUTION_REJECTED|DISPUTE_UPHELD|CONTRIBUTION_WITHDRAWN",
        "RewardCodePoolLow": "poolId:uuid, commitmentId:uuid, funderOrganisationId:uuid, projectId:uuid, "
                             "available:int, openDemand:int",
    },
    consumes=["ContributionAttested", "ContributionRejected", "ContributionDisputed", "ContributionDisputeResolved",
              "ContributionWithdrawn", "IdentityCheckPassed", "IdentityCheckFailed", "ProjectStateChanged",
              "CaseResolved", "PersonErased"],
))

# ============================================================================================
# 23.7 trust-safety-service (wave 1 part), added 29 December 2026
# ============================================================================================
CASE_KINDS = "enum:VETTING|DISPUTE|REPORT|REWARD_PROBLEM|INTEGRITY|APPEAL|IDENTITY"
SANCTION_TYPES = "enum:WARNING|LEVEL_CAP|PROJECT_SUSPENSION|REMOVAL"
SANCTION_SUBJECTS = "enum:PERSON|ORGANISATION|PROJECT"
SERVICES.append(dict(
    name="trust-safety-service", context="trust-safety", title="Trust and safety service",
    description="Organisation vetting, moderation cases, disputes, sanctions and appeals, reports and the GitHub "
                "identity check (LLD 23.7, Solution Design: Identity checks). Moderators work one queue of cases.",
    tags=["Cases", "Sanctions", "Me", "Reports", "Identity checks"],
    schemas={
        "CaseKind": CASE_KINDS,
        "CaseStatus": "enum:OPEN|IN_REVIEW|RESOLVED",
        "CaseOutcome": "enum:VETTED|REJECTED|UPHELD|DISMISSED|REPLACE_CODE|NO_ACTION|ACTION_TAKEN|CLEARED|CONFIRMED|"
                       "PASSED|FAILED",
        "CasePriority": "enum:HIGH|NORMAL",
        "Case": "id:uuid, kind:CaseKind, status:CaseStatus, priority:CasePriority, subjectType:str, subjectId:uuid, "
                "assigneeId:uuid?, outcome:CaseOutcome?, reason:str?, openedAt:ts, resolvedAt:ts?, version:long",
        "CaseNote": "id:uuid, authorId:uuid, text:text, createdAt:ts",
        "CaseDetail": "id:uuid, kind:CaseKind, status:CaseStatus, priority:CasePriority, subjectType:str, "
                      "subjectId:uuid, assigneeId:uuid?, outcome:CaseOutcome?, reason:str?, openedAt:ts, "
                      "resolvedAt:ts?, version:long, details:json, notes:[CaseNote], sanctionIds:[uuid]",
        "CaseAssignment": "assigneeId:uuid?",
        "NoteCreate": "text:str(1..5000)",
        "CaseResolution": "outcome:CaseOutcome, reason:str(1..1000)",
        "SanctionType": SANCTION_TYPES,
        "SanctionSubject": SANCTION_SUBJECTS,
        "Sanction": "id:uuid, subjectType:SanctionSubject, subjectId:uuid, type:SanctionType, reason:str, until:ts?, "
                    "status:enum:ACTIVE|LIFTED|EXPIRED, appliedAt:ts, liftedAt:ts?, "
                    "appealStatus:enum:NONE|OPEN|UPHELD|DISMISSED",
        "SanctionCreate": "subjectType:SanctionSubject?, subjectId:uuid?, type:SanctionType, reason:str(1..200), "
                          "until:ts?",
        "SanctionLift": "reason:str(1..200)",
        "AppealCreate": "statement:str(20..5000)",
        "Appeal": "id:uuid, sanctionId:uuid, status:enum:OPEN|UPHELD|DISMISSED, createdAt:ts, decidedAt:ts?",
        "ReportCreate": "subjectType:enum:PERSON|ORGANISATION|PROJECT|CONTRIBUTION, subjectId:uuid, "
                        "category:enum:SCAM|HARASSMENT|SAFETY|DISCRIMINATION|DATA_MISUSE|SPAM|OTHER, "
                        "detail:str(10..5000)",
        "Report": "id:uuid, subjectType:enum:PERSON|ORGANISATION|PROJECT|CONTRIBUTION, subjectId:uuid, "
                  "category:enum:SCAM|HARASSMENT|SAFETY|DISCRIMINATION|DATA_MISUSE|SPAM|OTHER, createdAt:ts",
        "IdentityCheckReason": "enum:NO_LINKED_ACCOUNT|ACCOUNT_TOO_NEW|ACCOUNT_SUSPENDED|NO_ADULT_DECLARATION|"
                               "TERMS_NOT_ACCEPTED",
        "IdentityCheck": "id:uuid, provider:enum:GITHUB, status:enum:PASSED|FAILED|IN_REVIEW, "
                         "reasons:[IdentityCheckReason], checkedAt:ts, retryAfter:ts?",
        "IdentityCheckCreate": "provider:enum:GITHUB?",
    },
    ops=[
        op("get", "/api/v1/cases", "listCases", "staff:moderator", "Case", tag="Cases", page=True,
           query="kind:CaseKind?, status:CaseStatus?, assigneeId:uuid?, unassigned:bool?",
           summary="The moderation queue, HIGH priority first, then oldest first"),
        op("get", "/api/v1/cases/{caseId}", "getCase", "staff:moderator", "CaseDetail", tag="Cases", etag=True,
           err=["CASE_NOT_FOUND"]),
        op("post", "/api/v1/cases/{caseId}/assign", "assignCase", "staff:moderator", "Case", tag="Cases",
           req="CaseAssignment", ifmatch=True,
           err=["CASE_NOT_FOUND", "INVALID_CASE_STATE", "APPEAL_REVIEWER_NOT_ALLOWED"],
           summary="Assign to a moderator (the caller when assigneeId is left out); an OPEN case becomes IN_REVIEW"),
        op("post", "/api/v1/cases/{caseId}/notes", "addCaseNote", "staff:moderator", "CaseNote", tag="Cases",
           req="NoteCreate", status=201, err=["CASE_NOT_FOUND"], summary="Notes are never shown outside the queue"),
        op("post", "/api/v1/cases/{caseId}/resolve", "resolveCase", "staff:moderator", "Case", tag="Cases",
           req="CaseResolution", ifmatch=True, stepup=True,
           err=["CASE_NOT_FOUND", "INVALID_CASE_STATE", "INVALID_CASE_OUTCOME", "APPEAL_REVIEWER_NOT_ALLOWED"],
           summary="Outcomes by kind: VETTING VETTED or REJECTED; DISPUTE and APPEAL UPHELD or DISMISSED; "
                   "REWARD_PROBLEM REPLACE_CODE, NO_ACTION or DISMISSED; REPORT ACTION_TAKEN or DISMISSED; "
                   "INTEGRITY CLEARED or CONFIRMED; IDENTITY PASSED or FAILED"),
        op("post", "/api/v1/cases/{caseId}/sanctions", "applySanction", "staff:moderator", "Sanction",
           tag="Cases", req="SanctionCreate", status=201, idem=True, stepup=True,
           err=["CASE_NOT_FOUND", "INVALID_CASE_STATE"],
           summary="Applies a sanction within a case; the subject defaults to the case's subject"),
        op("post", "/api/v1/sanctions/{sanctionId}/lift", "liftSanction", "staff:moderator", "Sanction",
           tag="Sanctions", req="SanctionLift", stepup=True,
           err=["SANCTION_NOT_FOUND", "INVALID_SANCTION_STATE"]),
        op("post", "/api/v1/sanctions/{sanctionId}/appeals", "appealSanction", "signed-in+self", "Appeal",
           tag="Sanctions", req="AppealCreate", status=201, idem=True,
           err=["SANCTION_NOT_FOUND", "INVALID_SANCTION_STATE", "APPEAL_EXISTS"],
           summary="The sanctioned person, or an owner of the sanctioned organisation. Opens an APPEAL case that "
                   "a different moderator from the one who applied the sanction decides"),
        op("get", "/api/v1/me/sanctions", "listMySanctions", "signed-in", "Sanction", tag="Me", page=True,
           summary="Sanctions on the caller and on organisations they own"),
        op("post", "/api/v1/reports", "createReport", "signed-in", "Report", tag="Reports", req="ReportCreate",
           status=201, idem=True, err=["REPORT_RATE_LIMITED"],
           summary="Report a person, organisation, project or contribution; scams, harassment and safety go first"),
        op("post", "/api/v1/identity-checks", "startIdentityCheck", "signed-in", "IdentityCheck",
           tag="Identity checks", req="IdentityCheckCreate", status=201,
           err=["IDENTITY_CHECK_EXISTS", "IDENTITY_CHECK_COOLDOWN", "DEPENDENCY_UNAVAILABLE"],
           summary="Runs the GitHub check now; also run on RewardHeld for a person with no passed check"),
        op("get", "/api/v1/identity-checks/me", "getMyIdentityCheck", "signed-in", "IdentityCheck",
           tag="Identity checks", err=["IDENTITY_CHECK_NOT_FOUND"], summary="Status and reasons only"),
        op("post", "/api/v1/identity-checks/me/review", "requestIdentityReview", "signed-in", "IdentityCheck",
           tag="Identity checks", err=["IDENTITY_CHECK_NOT_FOUND", "INVALID_IDENTITY_CHECK_STATE"],
           summary="Asks a moderator to review a FAILED check; opens an IDENTITY case"),
    ],
    errors=[
        ("CASE_NOT_FOUND", 404, "No case with this ID"),
        ("SANCTION_NOT_FOUND", 404, "No sanction with this ID for the caller"),
        ("IDENTITY_CHECK_NOT_FOUND", 404, "You have no identity check yet"),
        ("INVALID_CASE_STATE", 409, "The action is not allowed in the case's current state"),
        ("INVALID_SANCTION_STATE", 409, "The action is not allowed in the sanction's current state"),
        ("INVALID_IDENTITY_CHECK_STATE", 409, "The action is not allowed in the identity check's current state"),
        ("APPEAL_EXISTS", 409, "This sanction already has an appeal"),
        ("IDENTITY_CHECK_EXISTS", 409, "Your identity check has already passed"),
        ("APPEAL_REVIEWER_NOT_ALLOWED", 403, "The moderator who applied the sanction cannot review its appeal"),
        ("INVALID_CASE_OUTCOME", 422, "The outcome does not apply to this kind of case"),
        ("REPORT_RATE_LIMITED", 429, "Too many reports today"),
        ("IDENTITY_CHECK_COOLDOWN", 429, "A failed check can be retried after the waiting period"),
    ],
    publishes={
        "OrganisationVetted": "organisationId:uuid, decision:enum:VETTED|REJECTED, caseId:uuid, reason:str?",
        "CaseOpened": "caseId:uuid, kind:" + CASE_KINDS + ", subjectType:str, subjectId:uuid, priority:enum:HIGH|NORMAL",
        "CaseResolved": "caseId:uuid, kind:" + CASE_KINDS + ", subjectType:str, subjectId:uuid, outcome:str",
        "DisputeResolved": "caseId:uuid, disputeId:uuid, contributionId:uuid, outcome:enum:UPHELD|DISMISSED, resolvedBy:uuid",
        "SanctionApplied": "sanctionId:uuid, subjectType:" + SANCTION_SUBJECTS + ", subjectId:uuid, "
                           "type:" + SANCTION_TYPES + ", reason:str, until:ts?",
        "SanctionLifted": "sanctionId:uuid, subjectType:" + SANCTION_SUBJECTS + ", subjectId:uuid, "
                          "type:" + SANCTION_TYPES + ", reason:str?, liftedAt:ts",
        "IdentityCheckPassed": "personId:uuid, provider:enum:GITHUB, checkedAt:ts",
        "IdentityCheckFailed": "personId:uuid, provider:enum:GITHUB, reasons:[str], checkedAt:ts",
    },
    consumes=["OrganisationRegistered", "ContributionDisputed", "IntegrityFlagRaised", "RewardHeld",
              "RewardProblemReported", "PersonErased"],
))


SHARED_ERRORS = [
    ("VALIDATION_FAILED", 400, "Request body or parameters are invalid; errors lists each field"),
    ("UNAUTHENTICATED", 401, "Missing or invalid access token"),
    ("STEP_UP_REQUIRED", 401, "This action needs a stronger sign-in"),
    ("FORBIDDEN", 403, "You are signed in but not allowed to do this"),
    ("NOT_FOUND", 404, "The resource does not exist"),
    ("CONFLICT", 409, "The request conflicts with the current state"),
    ("PRECONDITION_FAILED", 412, "The resource changed since you read it (If-Match did not match)"),
    ("PRECONDITION_REQUIRED", 428, "If-Match is required for this update"),
    ("RATE_LIMITED", 429, "Too many requests; retry after the given time"),
    ("INTERNAL_ERROR", 500, "Unexpected error"),
    ("DEPENDENCY_UNAVAILABLE", 503, "A service this request needs is unavailable; retry after the given time"),
]
