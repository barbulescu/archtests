package ch.barbulescu.archtests.coupling

import kotlin.test.Test
import kotlin.test.assertEquals

class GraphsTest {

    private data class E(val from: String, val to: String, val weight: Int)

    private fun cut(vararg edges: E) = Graphs.cheapestCut(edges.toList(), E::from, E::to, E::weight)

    @Test
    fun `components group nodes that reach each other`() {
        val graph = mapOf("a" to setOf("b"), "b" to setOf("a", "c"), "c" to setOf("d"), "d" to setOf("c"), "e" to setOf("a"))
        val components = Graphs.stronglyConnectedComponents(graph).filter { it.size > 1 }.map { it.toList() }.toSet()
        assertEquals(setOf(listOf("a", "b"), listOf("c", "d")), components)
    }

    @Test
    fun `components survive a long chain without recursion`() {
        val graph = (0 until 50_000).associate { "n$it" to setOf("n${it + 1}") } + mapOf("n50000" to setOf("n0"))
        assertEquals(50_001, Graphs.stronglyConnectedComponents(graph).single().size)
    }

    @Test
    fun `cut takes the light edge that all cycles share`() {
        val cut = cut(E("a", "b", 1), E("b", "a", 9), E("b", "c", 9), E("c", "a", 9))
        assertEquals(listOf(E("a", "b", 1)), cut)
    }

    @Test
    fun `cut drops edges that later removals made unnecessary`() {
        // Greedy first removes a->b (1), then b->c (2) for the b<->c cycle; b->c alone breaks both cycles.
        val cut = cut(E("a", "b", 1), E("b", "c", 2), E("c", "a", 3), E("c", "b", 2))
        assertEquals(listOf(E("b", "c", 2)), cut)
    }

    @Test
    fun `cut of an acyclic graph is empty`() {
        assertEquals(emptyList(), cut(E("a", "b", 1), E("b", "c", 1)))
    }

    @Test
    fun `cumulative component dependency counts every reachable node`() {
        val chain = mapOf("a" to setOf("b"), "b" to setOf("c"))
        assertEquals(6, Graphs.cumulativeComponentDependency(chain)) // a reaches 3, b 2, c 1
        val cycle = mapOf("a" to setOf("b"), "b" to setOf("c"), "c" to setOf("a"))
        assertEquals(9, Graphs.cumulativeComponentDependency(cycle))
    }

    @Test
    fun `normalized against a balanced binary tree`() {
        val chain = mapOf("a" to setOf("b"), "b" to setOf("c"))
        assertEquals(1.2, Graphs.normalizedCumulativeComponentDependency(chain)!!, 1e-9) // 6 / (4 * 2 - 3)
        assertEquals(null, Graphs.normalizedCumulativeComponentDependency(emptyMap()))
    }
}
