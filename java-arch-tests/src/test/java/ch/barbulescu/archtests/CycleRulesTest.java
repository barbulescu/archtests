package ch.barbulescu.archtests;

import org.junit.jupiter.api.Test;

import static ch.barbulescu.archtests.Fixtures.assertPasses;
import static ch.barbulescu.archtests.Fixtures.assertViolates;
import static ch.barbulescu.archtests.Fixtures.classes;
import static ch.barbulescu.archtests.Fixtures.pkg;

class CycleRulesTest {

    @Test
    void one_way_dependency_passes() {
        assertPasses(CycleRules.noCyclesBetweenTopLevelPackages(pkg("cycles", "valid")), classes("cycles", "valid"));
    }

    @Test
    void two_packages_depending_on_each_other_fail() {
        assertViolates(CycleRules.noCyclesBetweenTopLevelPackages(pkg("cycles", "invalid")), classes("cycles", "invalid"),
                "Cycle detected: Slice a -> \n                Slice b -> \n                Slice a");
    }

    @Test
    void cycles_outside_the_root_package_are_ignored() {
        assertPasses(CycleRules.noCyclesBetweenTopLevelPackages(pkg("cycles", "valid")), classes("cycles"));
    }
}
