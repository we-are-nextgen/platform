package org.ngplatform.skill.domain;

/** Service error codes from services/skill-service/contracts/errors.yaml. */
public final class SkillErrors {

    public static final String SKILL_NOT_FOUND = "SKILL_NOT_FOUND";
    public static final String PROPOSAL_NOT_FOUND = "PROPOSAL_NOT_FOUND";
    public static final String SKILL_RETIRED = "SKILL_RETIRED";
    public static final String ALIAS_EXISTS = "ALIAS_EXISTS";
    public static final String INVALID_PROPOSAL_STATE = "INVALID_PROPOSAL_STATE";
    public static final String TOO_MANY_DECLARED_SKILLS = "TOO_MANY_DECLARED_SKILLS";
    public static final String SKILL_AREA_NOT_FOUND = "SKILL_AREA_NOT_FOUND";
    public static final String JOB_ROLE_NOT_FOUND = "JOB_ROLE_NOT_FOUND";
    public static final String CODE_EXISTS = "CODE_EXISTS";

    private SkillErrors() {
    }
}
