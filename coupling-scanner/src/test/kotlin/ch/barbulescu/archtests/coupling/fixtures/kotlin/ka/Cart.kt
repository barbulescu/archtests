package ch.barbulescu.archtests.coupling.fixtures.kotlin.ka

import ch.barbulescu.archtests.coupling.fixtures.kotlin.kb.Line

// Uses the data class Line from kb, the one edge that closes the ka <-> kb tangle.
class Cart(val lines: List<Line>, val own: Own) {
    fun total(): Int = lines.sumOf { it.amount }

    companion object {
        fun empty(): Cart = Cart(emptyList(), Own())
    }
}

class Own
