package org.ngplatform.platform.test;

import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.library.Architectures;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * Architecture rules every service runs in its architecture test package (LLD 1, 11, 17). Services call
 * them from plain JUnit tests (the ArchUnit JUnit engine is not used), for example:
 *
 * <pre>{@code
 * class ArchitectureTest {
 *     static final JavaClasses CLASSES = new ClassFileImporter()
 *             .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS).importPackages("org.ngplatform.project");
 *
 *     @Test void layers() { PlatformArchitectureRules.layers("org.ngplatform.project").check(CLASSES); }
 * }
 * }</pre>
 */
public final class PlatformArchitectureRules {

    private PlatformArchitectureRules() {
    }

    /** api calls application, application calls domain and ports; infrastructure implements ports. */
    public static ArchRule layers(String servicePackage) {
        return Architectures.layeredArchitecture()
                .consideringOnlyDependenciesInLayers()
                .layer("api").definedBy(servicePackage + ".api..")
                .layer("application").definedBy(servicePackage + ".application..")
                .layer("domain").definedBy(servicePackage + ".domain..")
                .layer("infrastructure").definedBy(servicePackage + ".infrastructure..")
                .whereLayer("api").mayNotBeAccessedByAnyLayer()
                .whereLayer("application").mayOnlyBeAccessedByLayers("api", "infrastructure")
                .whereLayer("domain").mayOnlyBeAccessedByLayers("api", "application", "infrastructure")
                .whereLayer("infrastructure").mayNotBeAccessedByAnyLayer()
                .allowEmptyShould(true);
    }

    /** The domain has no framework types: no REST, persistence, messaging or Quarkus classes. */
    public static ArchRule domainIsPlain(String servicePackage) {
        return noClasses().that().resideInAPackage(servicePackage + ".domain..")
                .should().dependOnClassesThat().resideInAnyPackage(
                        "jakarta.ws.rs..", "jakarta.persistence..", "io.quarkus..", "io.smallrye..",
                        "org.eclipse.microprofile..", "org.hibernate..")
                .allowEmptyShould(true);
    }

    /** A service never imports another service's code; it uses its contract (REST client or events). */
    public static ArchRule noOtherServices(String servicePackage) {
        return noClasses().that().resideInAPackage(servicePackage + "..")
                .should().dependOnClassesThat(
                        com.tngtech.archunit.base.DescribedPredicate.describe("belong to another service",
                                c -> c.getPackageName().startsWith("org.ngplatform.")
                                        && !c.getPackageName().startsWith("org.ngplatform.platform.")
                                        && !c.getPackageName().startsWith(servicePackage)))
                .allowEmptyShould(true);
    }
}
