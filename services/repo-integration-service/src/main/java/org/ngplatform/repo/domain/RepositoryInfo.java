package org.ngplatform.repo.domain;

/** A repository as GitHub describes it to an installation. */
public record RepositoryInfo(long externalRepoId, String fullName, String defaultBranch, boolean privateRepository) {
}
