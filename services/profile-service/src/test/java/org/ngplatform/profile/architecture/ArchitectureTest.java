package org.ngplatform.profile.architecture;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import org.ngplatform.platform.test.PlatformArchitectureRules;

/** LLD 1, 17: layers, a plain domain, no other service's code. */
@AnalyzeClasses(packages = "org.ngplatform.profile", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    @ArchTest
    static final ArchRule layers = PlatformArchitectureRules.layers("org.ngplatform.profile");

    @ArchTest
    static final ArchRule domain = PlatformArchitectureRules.domainIsPlain("org.ngplatform.profile");

    @ArchTest
    static final ArchRule otherServices = PlatformArchitectureRules.noOtherServices("org.ngplatform.profile");
}
