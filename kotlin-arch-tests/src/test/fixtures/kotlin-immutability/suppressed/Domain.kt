package fixtures.domain

class LegacyCart {
    @Suppress("konsist.kotlin-immutability")
    var items: MutableList<String> = mutableListOf()
}
