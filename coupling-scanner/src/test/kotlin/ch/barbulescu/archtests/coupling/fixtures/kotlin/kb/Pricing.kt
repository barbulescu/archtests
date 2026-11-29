package ch.barbulescu.archtests.coupling.fixtures.kotlin.kb

import ch.barbulescu.archtests.coupling.fixtures.kotlin.ka.Own

class Pricing(val own: Own, val line: Line)

class Other(val own: Own)
