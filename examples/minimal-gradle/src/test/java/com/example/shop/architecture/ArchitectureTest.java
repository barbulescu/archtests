package com.example.shop.architecture;

import ch.barbulescu.archtests.CodingRules;
import ch.barbulescu.archtests.CycleRules;
import ch.barbulescu.archtests.LayeredArchitectureRules;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

/** ArchUnit imports the production classes below the root package once and checks every {@code @ArchTest} field. */
@AnalyzeClasses(packages = ArchitectureTest.ROOT_PACKAGE, importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    static final String ROOT_PACKAGE = "com.example.shop";

    @ArchTest
    static final ArchRule layers_are_respected = LayeredArchitectureRules.webApplicationDomainInfrastructure(
            ROOT_PACKAGE, "web", "application", "domain", "infrastructure");

    @ArchTest
    static final ArchRule no_package_cycles = CycleRules.noCyclesBetweenTopLevelPackages(ROOT_PACKAGE);

    @ArchTest
    static final ArchRule no_printing_to_the_console = CodingRules.noStandardStreams(ROOT_PACKAGE);
}
