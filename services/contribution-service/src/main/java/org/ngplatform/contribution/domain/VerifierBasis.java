package org.ngplatform.contribution.domain;

/**
 * Why a verifier was eligible (LLD 23.3). SKILL_LEVEL: holds Demonstrated or higher in a claimed skill.
 * VETTED_PROJECT_OWNER: the launch exception for the owner of a project of a VETTED organisation.
 */
public enum VerifierBasis {
    SKILL_LEVEL, VETTED_PROJECT_OWNER
}
