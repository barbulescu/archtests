package ch.barbulescu.archtests.coupling

import ch.barbulescu.archtests.coupling.fixtures.suggest.ma.A
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Each pair of slices in fixtures/suggest is one tangle whose cut edge calls for one kind of change. */
class SuggestionsTest {

    private val root = "ch.barbulescu.archtests.coupling.fixtures.suggest"
    private val classesDir: Path = Path.of(A::class.java.protectionDomain.codeSource.location.toURI())
    private val result = CouplingScanner.scan(listOf(classesDir), ScanConfig(roots = listOf(root))).roots.single()
    private val cuts = result.levels.single { it.level == Level.TOP_LEVEL }.tangles.associate { tangle ->
        tangle.slices.joinToString(",") { it.removePrefix("$root.") } to tangle.cut.single()
    }

    private fun suggestion(tangle: String) = cuts.getValue(tangle).suggestions.single()

    @Test
    fun `every tangle is cut at its light edge`() {
        assertEquals(
            mapOf("ea,eb" to "ea->eb", "ia,ib" to "ia->ib", "ma,mb" to "ma->mb", "oa,ob" to "oa->ob", "va,vb" to "va->vb", "xa,xb" to "xa->xb"),
            cuts.mapValues { (_, edge) -> "${edge.from.removePrefix("$root.")}->${edge.to.removePrefix("$root.")}" },
        )
    }

    @Test
    fun `a target used only from the source moves there`() {
        val s = suggestion("ma,mb")
        assertEquals(SuggestionKind.MOVE_TARGET, s.kind)
        assertEquals(listOf("$root.mb.Helper"), s.classes)
        assertEquals("Helper is used only from ma and uses nothing else in mb: move it to ma.", s.reason)
    }

    @Test
    fun `an origin that belongs to the target moves there, in one change instead of one per target`() {
        val s = suggestion("oa,ob")
        assertEquals(SuggestionKind.MOVE_ORIGIN, s.kind)
        assertEquals(listOf("$root.oa.Misplaced"), s.classes)
        assertEquals(2, s.removes)
    }

    @Test
    fun `an interface moves to the side that uses it`() {
        val s = suggestion("ia,ib")
        assertEquals(SuggestionKind.MOVE_INTERFACE, s.kind)
        assertEquals(listOf("$root.ib.Port"), s.classes)
    }

    @Test
    fun `shared plain data is extracted`() {
        val s = suggestion("ea,eb")
        assertEquals(SuggestionKind.EXTRACT, s.kind)
        assertTrue(s.reason.contains("(enum)"))
    }

    @Test
    fun `an exception is shared data, though the import knows its JDK superclasses only by name`() {
        val s = suggestion("xa,xb")
        assertEquals(SuggestionKind.EXTRACT, s.kind)
        assertEquals(listOf("$root.xb.OrderFailed"), s.classes)
        assertTrue(s.reason.contains("(exception)"), s.reason)
    }

    @Test
    fun `a call into behaviour is inverted`() {
        val s = suggestion("va,vb")
        assertEquals(SuggestionKind.INVERT, s.kind)
        assertEquals(listOf("$root.va.I", "$root.vb.Engine"), s.classes)
    }

    @Test
    fun `suggestions together remove every class pair of the edge`() {
        cuts.values.forEach { edge -> assertEquals(edge.weight, edge.suggestions.sumOf { it.removes }, "${edge.from} -> ${edge.to}") }
    }
}
