package ch.barbulescu.archtests.coupling

import ch.barbulescu.archtests.coupling.fixtures.kotlin.ka.Cart
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Kotlin compiles to classes Java doesn't have: file facades, companions, lambdas, when mappings. */
class KotlinFixturesTest {

    private val root = "ch.barbulescu.archtests.coupling.fixtures.kotlin"
    private val classesDir: Path = Path.of(Cart::class.java.protectionDomain.codeSource.location.toURI())
    private val result = CouplingScanner.scan(listOf(classesDir), ScanConfig(roots = listOf(root))).roots.single()
    private val cuts = result.levels.single { it.level == Level.TOP_LEVEL }.tangles.associate { tangle ->
        tangle.slices.joinToString(",") { it.removePrefix("$root.") } to tangle.cut.single()
    }

    @Test
    fun `kotlin classes form the same tangles as java ones`() {
        assertEquals(setOf("ka,kb", "kc,kd", "ke,kf"), cuts.keys)
        assertEquals("$root.ka" to "$root.kb", cuts.getValue("ka,kb").let { it.from to it.to })
        assertEquals("$root.kd" to "$root.kc", cuts.getValue("kc,kd").let { it.from to it.to })
    }

    @Test
    fun `a kotlin data class is plain data`() {
        val suggestion = cuts.getValue("ka,kb").suggestions.single()
        assertEquals(SuggestionKind.EXTRACT, suggestion.kind)
        assertEquals(listOf("$root.kb.Line"), suggestion.classes)
        assertTrue(suggestion.reason.contains("(data class)"), suggestion.reason)
    }

    @Test
    fun `a file facade of top-level functions is a static utility`() {
        val suggestion = cuts.getValue("kc,kd").suggestions.single()
        assertEquals(SuggestionKind.EXTRACT, suggestion.kind)
        assertEquals(listOf("$root.kc.FormatKt"), suggestion.classes)
        assertTrue(suggestion.reason.contains("a static utility"), suggestion.reason)
        assertEquals("Report.kt", suggestion.evidence.single().sourceFile) // where the call is
    }

    @Test
    fun `a kotlin object is a static utility too`() {
        val suggestion = cuts.getValue("ke,kf").suggestions.single()
        assertEquals(SuggestionKind.EXTRACT, suggestion.kind)
        assertEquals(listOf("$root.ke.Formats"), suggestion.classes)
        assertTrue(suggestion.reason.contains("a static utility"), suggestion.reason)
    }

    @Test
    fun `companions, lambdas and when mappings count with their outer class`() {
        val pairs = result.levels.flatMap { it.tangles }.flatMap { it.edges }.flatMap { it.evidence }
        assertTrue(pairs.isNotEmpty())
        val classNames = result.hubs.map { it.className } + cuts.values.flatMap { e -> e.suggestions.flatMap { it.classes } }
        assertTrue(classNames.none { '$' in it }, classNames.toString())
        assertEquals(1, cuts.getValue("ka,kb").weight) // Cart and Cart$Companion are one class
    }
}
