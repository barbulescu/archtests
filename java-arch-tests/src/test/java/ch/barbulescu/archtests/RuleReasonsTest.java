package ch.barbulescu.archtests;

import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.lang.ArchRule;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** A failure report is often a developer's first contact with a rule: it says why the rule exists and what to do. */
class RuleReasonsTest {

    private static final String ROOT = "com.acme.shop";

    @Test
    void every_rule_says_why_it_exists() {
        List<ArchRule> rules = List.of(
                CodingRules.noStandardStreams(ROOT),
                CodingRules.noJavaUtilLogging(ROOT),
                CodingRules.noGenericExceptions(ROOT),
                CodingRules.noJodaTime(ROOT),
                CodingRules.noFieldInjection(ROOT),
                CycleRules.noCyclesBetweenTopLevelPackages(ROOT),
                HexagonalArchitectureRules.hexagonal(ROOT, Map.of("rest", "adapter.rest")),
                LayeredArchitectureRules.webApplicationDomainInfrastructure(ROOT),
                NamingRules.classesWithSuffixResideIn(ROOT, "Controller", "web"),
                SpringRules.controllersDoNotAccessRepositories(ROOT),
                SpringRules.transactionalOnlyIn(ROOT, "service"),
                TestPresenceRules.classesHaveATestClass(ROOT, "application", "UseCase", new ClassFileImporter().importClasses()));
        for (ArchRule rule : rules) {
            assertTrue(rule.getDescription().contains(", because "), rule::getDescription);
        }
    }
}
