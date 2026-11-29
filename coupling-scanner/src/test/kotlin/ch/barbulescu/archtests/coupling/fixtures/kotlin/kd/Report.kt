package ch.barbulescu.archtests.coupling.fixtures.kotlin.kd

import ch.barbulescu.archtests.coupling.fixtures.kotlin.kc.format

class Report(val own: Own2) {
    fun show(): String = when (own.kind) {
        Kind.SHORT -> format(1)
        Kind.LONG -> format(2)
    }
}

class Own2(val kind: Kind)

enum class Kind { SHORT, LONG }
