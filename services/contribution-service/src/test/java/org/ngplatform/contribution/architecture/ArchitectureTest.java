package org.ngplatform.contribution.architecture;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.Test;
import org.ngplatform.platform.test.PlatformArchitectureRules;

/** LLD 1, 17: layers, a plain domain, no other service's code. Generated API code is included. */
class ArchitectureTest {

    private static final String SERVICE = "org.ngplatform.contribution";
    private static final JavaClasses CLASSES = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages(SERVICE);

    @Test
    void layers() {
        PlatformArchitectureRules.layers(SERVICE).check(CLASSES);
    }

    @Test
    void domainIsPlain() {
        PlatformArchitectureRules.domainIsPlain(SERVICE).check(CLASSES);
    }

    @Test
    void noOtherServices() {
        PlatformArchitectureRules.noOtherServices(SERVICE).check(CLASSES);
    }
}
