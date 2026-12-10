package org.ngplatform.platform.test;

import io.quarkus.arc.DefaultBean;
import io.quarkus.arc.properties.IfBuildProperty;
import jakarta.enterprise.context.ApplicationScoped;
import org.ngplatform.platform.security.PersonContext;
import org.ngplatform.platform.security.PersonContextProvider;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Person contexts for @QuarkusTest, used when %test.platform.person-context.source=test. A test registers the
 * context for the user of its @TestSecurity: {@code TestPersonContexts.put(TestPeople.person()...build("alice"))}.
 */
@DefaultBean
@IfBuildProperty(name = PersonContextProvider.SOURCE, stringValue = "test")
@ApplicationScoped
public class TestPersonContexts implements PersonContextProvider {

    private static final Map<String, PersonContext> CONTEXTS = new ConcurrentHashMap<>();

    public static PersonContext put(PersonContext context) {
        CONTEXTS.put(context.keycloakSubject(), context);
        return context;
    }

    public static void clear() {
        CONTEXTS.clear();
    }

    @Override
    public Optional<PersonContext> findBySubject(String keycloakSubject) {
        return Optional.ofNullable(CONTEXTS.get(keycloakSubject));
    }
}
