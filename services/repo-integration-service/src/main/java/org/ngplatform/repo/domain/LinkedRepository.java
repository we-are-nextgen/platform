package org.ngplatform.repo.domain;

import java.util.Objects;
import java.util.UUID;

/**
 * A GitHub repository linked to a project (LLD 23.5). There is one row per installation and repository; linking
 * it again, to the same or another project, reuses the row. A repository is LINKED to one project at a time.
 */
public final class LinkedRepository {

    private final UUID id;
    private final UUID installationId;
    private UUID projectId;
    private final long externalRepoId;
    private String fullName;
    private String defaultBranch;
    private boolean privateRepository;
    private boolean publicEvidence;
    private LinkStatus status;

    public LinkedRepository(UUID id, UUID installationId, UUID projectId, long externalRepoId, String fullName,
                            String defaultBranch, boolean privateRepository, boolean publicEvidence,
                            LinkStatus status) {
        this.id = Objects.requireNonNull(id);
        this.installationId = Objects.requireNonNull(installationId);
        this.projectId = Objects.requireNonNull(projectId);
        this.externalRepoId = externalRepoId;
        this.fullName = Objects.requireNonNull(fullName);
        this.defaultBranch = defaultBranch;
        this.privateRepository = privateRepository;
        this.publicEvidence = publicEvidence;
        this.status = Objects.requireNonNull(status);
    }

    public static LinkedRepository link(UUID id, UUID installationId, UUID projectId, RepositoryInfo info,
                                        boolean publicEvidence) {
        return new LinkedRepository(id, installationId, projectId, info.externalRepoId(), info.fullName(),
                info.defaultBranch(), info.privateRepository(), publicEvidence, LinkStatus.LINKED);
    }

    /** Links a row that is no longer linked again, to this project, with GitHub's current details. */
    public void relink(UUID project, RepositoryInfo info, boolean evidenceIsPublic) {
        if (status == LinkStatus.LINKED) {
            throw new IllegalStateException("Repository " + id + " is linked already");
        }
        projectId = Objects.requireNonNull(project);
        fullName = info.fullName();
        defaultBranch = info.defaultBranch();
        privateRepository = info.privateRepository();
        publicEvidence = evidenceIsPublic;
        status = LinkStatus.LINKED;
    }

    /** Whether the repository's evidence may be shown in full though it is private. True when it changed. */
    public boolean changePublicEvidence(boolean evidenceIsPublic) {
        boolean changed = publicEvidence != evidenceIsPublic;
        publicEvidence = evidenceIsPublic;
        return changed;
    }

    /**
     * Unlinks the repository. True when RepositoryUnlinked must be published: a repository whose access was lost
     * has been announced as unlinked already.
     */
    public boolean unlink() {
        boolean announce = status == LinkStatus.LINKED;
        status = LinkStatus.UNLINKED;
        return announce;
    }

    /** GitHub no longer gives the installation access. True when it was linked until now. */
    public boolean accessLost() {
        if (status != LinkStatus.LINKED) {
            return false;
        }
        status = LinkStatus.ACCESS_LOST;
        return true;
    }

    public UUID id() {
        return id;
    }

    public UUID installationId() {
        return installationId;
    }

    public UUID projectId() {
        return projectId;
    }

    public long externalRepoId() {
        return externalRepoId;
    }

    public String fullName() {
        return fullName;
    }

    public String defaultBranch() {
        return defaultBranch;
    }

    public boolean privateRepository() {
        return privateRepository;
    }

    public boolean publicEvidence() {
        return publicEvidence;
    }

    public LinkStatus status() {
        return status;
    }
}
