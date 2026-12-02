package ch.barbulescu.archtests;

import com.tngtech.archunit.ArchConfiguration;
import com.tngtech.archunit.lang.ArchRule;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static ch.barbulescu.archtests.Fixtures.assertPasses;
import static ch.barbulescu.archtests.Fixtures.assertViolates;
import static ch.barbulescu.archtests.Fixtures.classes;
import static ch.barbulescu.archtests.Fixtures.pkg;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Each test configures its own store directory, in a thread-local ArchUnit configuration. */
class BaselineRulesTest {

    @TempDir
    Path store;

    @Test
    void existing_violations_are_recorded_without_an_archunit_properties_file() {
        ArchConfiguration.withThreadLocalScope(configuration -> {
            configuration.setProperty("freeze.store.default.path", store.toString());
            ArchRule rule = BaselineRules.frozen(CycleRules.noCyclesBetweenTopLevelPackages(pkg("cycles", "invalid")));

            assertPasses(rule, classes("cycles", "invalid"));
            assertTrue(Files.exists(store.resolve("stored.rules")));
            assertPasses(rule, classes("cycles", "invalid"));
        });
    }

    @Test
    void new_violations_fail() {
        ArchConfiguration.withThreadLocalScope(configuration -> {
            configuration.setProperty("freeze.store.default.path", store.toString());
            ArchRule rule = BaselineRules.frozen(CodingRules.noStandardStreams(Fixtures.ROOT + ".coding"));

            assertPasses(rule, classes("coding", "valid"));
            assertViolates(rule, classes("coding"), "Printing");
        });
    }

    @Test
    void configured_settings_win() {
        ArchConfiguration.withThreadLocalScope(configuration -> {
            configuration.setProperty("freeze.store.default.path", store.resolve("missing").toString());
            configuration.setProperty("freeze.store.default.allowStoreCreation", "false");
            ArchRule rule = BaselineRules.frozen(CycleRules.noCyclesBetweenTopLevelPackages(pkg("cycles", "invalid")));

            assertThrows(RuntimeException.class, () -> rule.evaluate(classes("cycles", "invalid")));
        });
    }
}
