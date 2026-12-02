package ch.barbulescu.archtests;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static ch.barbulescu.archtests.Fixtures.assertPasses;
import static ch.barbulescu.archtests.Fixtures.assertViolates;
import static ch.barbulescu.archtests.Fixtures.classes;
import static ch.barbulescu.archtests.Fixtures.pkg;

class PresetRulesTest {

    private static final Map<String, String> ADAPTERS =
            Map.of("rest", "adapter.rest", "persistence", "adapter.persistence");

    @Test
    void layered_application_passes_where_its_rules_pass() {
        assertPasses(PresetRules.layeredApplication(pkg("layers", "valid")), classes("layers", "valid"));
        assertPasses(PresetRules.springLayeredApplication(pkg("layers", "valid")), classes("layers", "valid"));
    }

    @Test
    void layered_application_reports_layer_violations() {
        assertViolates(PresetRules.layeredApplication(pkg("layers", "invalid")), classes("layers", "invalid"),
                "InMemoryOrders");
    }

    @Test
    void layered_application_reports_coding_violations() {
        assertViolates(PresetRules.layeredApplication(pkg("presets", "invalid")), classes("presets", "invalid"),
                "OrderController.show()> gets field <java.lang.System.out>");
    }

    @Test
    void spring_layered_application_adds_the_spring_rules() {
        assertViolates(PresetRules.springLayeredApplication(pkg("presets", "invalid")), classes("presets", "invalid"),
                "OrderController.show()> gets field <java.lang.System.out>",
                "Field <ch.barbulescu.archtests.fixtures.presets.invalid.web.OrderController.placeOrder> is annotated with",
                "Class <ch.barbulescu.archtests.fixtures.presets.invalid.infrastructure.OrderTable>");
    }

    @Test
    void hexagonal_application_passes_where_its_rules_pass() {
        assertPasses(PresetRules.hexagonalApplication(pkg("hexagonal", "valid"), ADAPTERS), classes("hexagonal", "valid"));
        assertPasses(PresetRules.springHexagonalApplication(pkg("hexagonal", "valid"), ADAPTERS),
                classes("hexagonal", "valid"));
    }

    @Test
    void hexagonal_application_reports_hexagonal_violations() {
        assertViolates(PresetRules.hexagonalApplication(pkg("hexagonal", "invalid"), ADAPTERS),
                classes("hexagonal", "invalid"), "OrderResource");
    }

    @Test
    void violations_outside_the_root_package_are_ignored() {
        assertPasses(PresetRules.springLayeredApplication(pkg("layers", "valid")), classes("layers"));
    }
}
