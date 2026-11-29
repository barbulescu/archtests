package ch.barbulescu.archtests.coupling.fixtures.kotlin.kc

import ch.barbulescu.archtests.coupling.fixtures.kotlin.kd.Own2

// Top-level functions: compiled into the file facade FormatKt, a class with static methods only.
fun format(value: Int): String = "#$value"

class A1(val own: Own2) {
    fun show(): String = format(1)
}

class A2(val own: Own2)
