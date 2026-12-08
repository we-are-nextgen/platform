package org.ngplatform.platform.events;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The routing keys must match the addresses in the asyncapi.yaml files (LLD 23.9). */
class EventTypesTest {

    @ParameterizedTest
    @CsvSource({
            "contribution, ContributionAttested,      platform.contribution.attested.v1",
            "contribution, IntegrityFlagRaised,       platform.contribution.integrity-flag-raised.v1",
            "project,      ProjectStateChanged,       platform.project.state-changed.v1",
            "project,      ApplicationSubmitted,      platform.project.application-submitted.v1",
            "reward,       RewardCodePoolLow,         platform.reward.code-pool-low.v1",
            "repo,         RepositoryEvidenceFetched, platform.repo.evidence-fetched.v1",
            "skill,        SkillLevelChanged,         platform.skill.level-changed.v1",
            "profile,      PersonRegistered,          platform.profile.person-registered.v1",
            "trust-safety, IdentityCheckPassed,       platform.trust-safety.identity-check-passed.v1",
    })
    void typesMatchTheContracts(String context, String event, String expected) {
        assertEquals(expected, EventTypes.type(context, event));
        assertTrue(EventTypes.isValid(expected));
    }

    @Test
    void namesForExchangesQueuesAndSources() {
        assertEquals("platform.contribution", EventTypes.exchange("contribution"));
        assertEquals("reward.contribution", EventTypes.queue("reward", "contribution"));
        assertEquals("/platform/reward-service", EventTypes.source("reward-service"));
        assertEquals("trust-safety", EventTypes.contextOf("platform.trust-safety.case-resolved.v1"));
    }

    @Test
    void rejectsForeignTypes() {
        assertFalse(EventTypes.isValid("com.example.Thing"));
        assertThrows(IllegalArgumentException.class, () -> EventTypes.contextOf("nope"));
    }
}
