package ch.barbulescu.archtests;

import com.tngtech.archunit.lang.ArchRule;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static ch.barbulescu.archtests.Fixtures.assertPasses;
import static ch.barbulescu.archtests.Fixtures.assertViolates;
import static ch.barbulescu.archtests.Fixtures.classes;
import static ch.barbulescu.archtests.Fixtures.pkg;
import static org.junit.jupiter.api.Assertions.assertEquals;

class HexagonalArchitectureRulesTest {

    private static final Map<String, String> ADAPTERS =
            Map.of("rest", "adapter.rest", "persistence", "adapter.persistence");

    private static ArchRule rule(String rootPackage) {
        return HexagonalArchitectureRules.hexagonal(rootPackage, "domain.model", "domain.service", "application", ADAPTERS);
    }

    @Test
    void adapters_depending_inwards_pass() {
        assertPasses(rule(pkg("hexagonal", "valid")), classes("hexagonal", "valid"));
    }

    @Test
    void adapter_depending_on_another_adapter_fails() {
        assertViolates(rule(pkg("hexagonal", "invalid")), classes("hexagonal", "invalid"), "OrderTable.resource", "OrderResource");
    }

    @Test
    void violations_outside_the_root_package_are_ignored() {
        assertPasses(rule(pkg("hexagonal", "valid")), classes("hexagonal"));
    }

    @Test
    void conventional_package_names_are_the_default() {
        assertEquals(rule("com.acme.shop").getDescription(),
                HexagonalArchitectureRules.hexagonal("com.acme.shop", ADAPTERS).getDescription());
        assertViolates(HexagonalArchitectureRules.hexagonal(pkg("hexagonal", "invalid"), ADAPTERS),
                classes("hexagonal", "invalid"), "OrderResource");
    }
}
