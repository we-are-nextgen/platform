package org.ngplatform.skill.domain;

/** Levels of LLD 23.4, lowest first: DECLARED needs no evidence and is never shown to recruiters. */
public enum SkillLevel {
    DECLARED, DEMONSTRATED, ESTABLISHED, RECOGNISED;

    public boolean atLeast(SkillLevel other) {
        return compareTo(other) >= 0;
    }
}
