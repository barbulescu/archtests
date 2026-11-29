package ch.barbulescu.archtests.coupling.fixtures.kotlin.kf

import ch.barbulescu.archtests.coupling.fixtures.kotlin.ke.Formats

class Page(val own: Own3) {
    fun show(): String = Formats.short(2)
}

class Own3
