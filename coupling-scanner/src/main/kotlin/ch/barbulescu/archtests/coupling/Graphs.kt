package ch.barbulescu.archtests.coupling

import java.util.BitSet
import kotlin.math.log2

/** Directed graph algorithms on string nodes. A graph maps each node to its direct successors. */
internal object Graphs {

    /**
     * Strongly connected components (Tarjan), iterative so deep package graphs can't overflow the stack.
     * Every node of [graph], and every successor, ends up in exactly one component, singletons included.
     */
    fun stronglyConnectedComponents(graph: Map<String, Set<String>>): List<Set<String>> {
        val nodes = (graph.keys + graph.values.flatten()).toSortedSet().toList()
        val index = HashMap<String, Int>()
        val low = HashMap<String, Int>()
        val onStack = HashSet<String>()
        val stack = ArrayDeque<String>()
        val result = mutableListOf<Set<String>>()
        var counter = 0

        for (start in nodes) {
            if (start in index) continue
            // Each frame is a node and the iterator over its remaining successors.
            val frames = ArrayDeque<Pair<String, Iterator<String>>>()
            fun open(node: String) {
                index[node] = counter
                low[node] = counter++
                stack.addLast(node)
                onStack += node
                frames.addLast(node to graph[node].orEmpty().sorted().iterator())
            }
            open(start)
            while (frames.isNotEmpty()) {
                val (node, successors) = frames.last()
                if (successors.hasNext()) {
                    val next = successors.next()
                    if (next !in index) open(next)
                    else if (next in onStack) low[node] = minOf(low.getValue(node), index.getValue(next))
                    continue
                }
                frames.removeLast()
                frames.lastOrNull()?.let { (parent, _) -> low[parent] = minOf(low.getValue(parent), low.getValue(node)) }
                if (low[node] == index[node]) {
                    val component = sortedSetOf<String>()
                    do {
                        val member = stack.removeLast()
                        onStack -= member
                        component += member
                    } while (member != node)
                    result += component
                }
            }
        }
        return result
    }

    /**
     * A small set of edges whose removal leaves [edges] free of cycles, preferring light edges: a greedy
     * approximation of the minimum weighted feedback arc set. Each round removes the lightest edge of every
     * remaining cycle group (every edge inside a strongly connected component lies on a cycle). Afterwards,
     * removed edges that are no longer needed are put back, heaviest first.
     */
    fun <E> cheapestCut(edges: List<E>, from: (E) -> String, to: (E) -> String, weight: (E) -> Int): List<E> {
        val order = compareBy<E>(weight).thenBy(from).thenBy(to)
        val remaining = edges.toMutableSet()
        val removed = mutableListOf<E>()
        while (true) {
            val graph = toGraph(remaining, from, to)
            val groups = stronglyConnectedComponents(graph).filter { it.size > 1 }
            if (groups.isEmpty()) break
            for (group in groups) {
                val lightest = remaining.filter { from(it) in group && to(it) in group }.minWith(order)
                remaining -= lightest
                removed += lightest
            }
        }
        for (edge in removed.sortedWith(order.reversed())) {
            val graph = toGraph(remaining, from, to)
            if (!reaches(graph, to(edge), from(edge))) {
                remaining += edge
            }
        }
        return removed.filter { it !in remaining }.sortedWith(order)
    }

    /**
     * Lakos's cumulative component dependency: the sum, over all nodes, of the number of nodes each one
     * reaches, itself included. Computed on the component graph with one bit set per component.
     */
    fun cumulativeComponentDependency(graph: Map<String, Set<String>>): Long {
        val components = stronglyConnectedComponents(graph)
        val componentOf = HashMap<String, Int>()
        components.forEachIndexed { i, members -> members.forEach { componentOf[it] = i } }
        val bitOf = components.flatten().withIndex().associate { (i, node) -> node to i }
        // Tarjan emits a component only after every component it reaches, so this order is reverse topological.
        val reach = arrayOfNulls<BitSet>(components.size)
        components.forEachIndexed { i, members ->
            val bits = BitSet()
            members.forEach { bits.set(bitOf.getValue(it)) }
            for (member in members) {
                for (next in graph[member].orEmpty()) {
                    val c = componentOf.getValue(next)
                    if (c != i) bits.or(reach[c]!!)
                }
            }
            reach[i] = bits
        }
        return components.indices.sumOf { i -> components[i].size.toLong() * reach[i]!!.cardinality() }
    }

    /** CCD divided by the CCD of a balanced binary tree with as many nodes; above 1 means more coupled than a tree. */
    fun normalizedCumulativeComponentDependency(graph: Map<String, Set<String>>): Double? {
        val n = (graph.keys + graph.values.flatten()).size
        if (n == 0) return null
        val balancedTree = (n + 1) * log2(n + 1.0) - n
        return cumulativeComponentDependency(graph) / balancedTree
    }

    private fun <E> toGraph(edges: Collection<E>, from: (E) -> String, to: (E) -> String): Map<String, Set<String>> =
        edges.groupBy(from).mapValues { (_, out) -> out.map(to).toSet() }

    private fun reaches(graph: Map<String, Set<String>>, start: String, target: String): Boolean {
        val seen = hashSetOf(start)
        val queue = ArrayDeque(listOf(start))
        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            if (node == target) return true
            graph[node].orEmpty().forEach { if (seen.add(it)) queue.addLast(it) }
        }
        return false
    }
}
