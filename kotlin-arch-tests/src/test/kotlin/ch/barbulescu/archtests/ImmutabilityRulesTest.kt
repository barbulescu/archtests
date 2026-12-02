package ch.barbulescu.archtests

import com.lemonappdev.konsist.core.exception.KoAssertionFailedException
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import kotlin.test.assertContains

class ImmutabilityRulesTest {

    @Test
    fun `val properties of immutable types, and anything outside the root package, pass`() {
        ImmutabilityRules.assertImmutable(Fixtures.scope("kotlin-immutability", "valid"), "fixtures", "domain")
    }

    @Test
    fun `var and mutable collections fail`() {
        val failure = assertThrows<KoAssertionFailedException> {
            ImmutabilityRules.assertImmutable(Fixtures.scope("kotlin-immutability", "invalid"), "fixtures", "domain")
        }
        val message = failure.message.orEmpty()
        assertContains(message, "Assert 'kotlin-immutability' was violated (6 times)")
        for (name in listOf("percent", "count", "items", "size", "counter")) assertContains(message, "Property $name ")
    }

    @Test
    fun `existing offenders can be suppressed with the rule id, whatever the test is called`() {
        ImmutabilityRules.assertImmutable(Fixtures.scope("kotlin-immutability", "suppressed"), "fixtures", "domain")
    }

    @Test
    fun `an explicit test name replaces the rule id`() {
        val failure = assertThrows<KoAssertionFailedException> {
            ImmutabilityRules.assertImmutable(
                Fixtures.scope("kotlin-immutability", "suppressed"), "fixtures", "domain", testName = "domain immutability",
            )
        }
        assertContains(failure.message.orEmpty(), "Assert 'domain immutability' was violated (1 time)")
    }
}
