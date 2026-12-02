package ch.barbulescu.archtests;

import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

/**
 * The shortest way to use the rules, as the README shows it: ArchUnit's JUnit 5 engine imports the classes once and
 * checks every {@code @ArchTest} field. A project adds {@code importOptions = ImportOption.DoNotIncludeTests.class};
 * here the fixtures are test classes themselves.
 */
@AnalyzeClasses(packages = "ch.barbulescu.archtests.fixtures.layers.valid")
class ArchTestUsageTest {

    @ArchTest
    static final ArchRule architecture = PresetRules.springLayeredApplication("ch.barbulescu.archtests.fixtures.layers.valid");
}
