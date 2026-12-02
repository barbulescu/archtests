package ch.barbulescu.archtests;

import com.tngtech.archunit.lang.ArchRule;
import org.junit.jupiter.api.Test;

import static ch.barbulescu.archtests.Fixtures.assertPasses;
import static ch.barbulescu.archtests.Fixtures.assertViolates;
import static ch.barbulescu.archtests.Fixtures.classes;
import static ch.barbulescu.archtests.Fixtures.pkg;
import static org.junit.jupiter.api.Assertions.assertEquals;

class LayeredArchitectureRulesTest {

    private static ArchRule rule(String rootPackage) {
        return LayeredArchitectureRules.webApplicationDomainInfrastructure(
                rootPackage, "web", "application", "domain", "infrastructure");
    }

    @Test
    void web_through_use_cases_and_infrastructure_wired_by_the_composition_root_passes() {
        assertPasses(rule(pkg("layers", "valid")), classes("layers", "valid"));
    }

    @Test
    void web_reaching_into_infrastructure_fails() {
        assertViolates(rule(pkg("layers", "invalid")), classes("layers", "invalid"),
                "Field <ch.barbulescu.archtests.fixtures.layers.invalid.web.OrderController.orders>",
                "InMemoryOrders");
    }

    @Test
    void violations_outside_the_root_package_are_ignored() {
        assertPasses(rule(pkg("layers", "valid")), classes("layers"));
    }

    @Test
    void conventional_package_names_are_the_default() {
        assertEquals(rule("com.acme.shop").getDescription(),
                LayeredArchitectureRules.webApplicationDomainInfrastructure("com.acme.shop").getDescription());
        assertViolates(LayeredArchitectureRules.webApplicationDomainInfrastructure(pkg("layers", "invalid")),
                classes("layers", "invalid"), "InMemoryOrders");
    }

    /** Projects freeze this rule, and the freeze store is keyed by the rule text: changing it resets every baseline. */
    @Test
    void rule_text_is_stable() {
        assertEquals("""
                Layered architecture considering only dependencies in layers, consisting of
                layer 'Web' ('com.acme.shop.web..')
                layer 'Application' ('com.acme.shop.application..')
                layer 'Domain' ('com.acme.shop.domain..')
                layer 'Infrastructure' ('com.acme.shop.infrastructure..')
                where layer 'Web' may not be accessed by any layer
                where layer 'Application' may only be accessed by layers ['Web']
                where layer 'Domain' may only be accessed by layers ['Application', 'Infrastructure', 'Web']
                where layer 'Infrastructure' may not be accessed by any layer, \
                because the web layer talks to use cases, and only the composition root wires in infrastructure""",
                rule("com.acme.shop").getDescription());
    }
}
