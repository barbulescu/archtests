package com.example.shop.architecture

import com.example.shop.architecture.rules.FrameworkFreeRules
import com.example.shop.architecture.rules.ImmutabilityRules
import com.lemonappdev.konsist.api.Konsist
import org.junit.jupiter.api.Test

/**
 * Rules about how the Kotlin code is written, which only a source-level tool can check. Dependencies between
 * packages, Java and Kotlin alike, are checked by the ArchUnit rules in ArchitectureTest.
 *
 * Existing offenders can be marked with @Suppress("konsist.<rule id>"), e.g. @Suppress("konsist.kotlin-immutability").
 * The id is the rule's, not the test's: renaming a test keeps its suppressions.
 */
class KotlinArchitectureTest {

    private val rootPackage = "com.example.shop"
    private val production = Konsist.scopeFromProduction()

    @Test
    fun `domain objects are immutable`() {
        ImmutabilityRules.assertImmutable(production, rootPackage, "domain")
    }

    @Test
    fun `domain does not know about frameworks`() {
        FrameworkFreeRules.assertNoImports(production, rootPackage, "domain")
    }
}
