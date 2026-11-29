package ch.barbulescu.archtests.coupling.fixtures.kotlin.ke

import ch.barbulescu.archtests.coupling.fixtures.kotlin.kf.Own3

// A Kotlin object: a singleton whose methods are instance methods, used like a static utility.
object Formats {
    fun short(value: Int): String = "#$value"
}

class B1(val own: Own3) {
    fun show(): String = Formats.short(1)
}

class B2(val own: Own3)
