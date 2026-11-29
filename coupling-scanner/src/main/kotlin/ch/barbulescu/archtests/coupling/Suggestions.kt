package ch.barbulescu.archtests.coupling

import com.tngtech.archunit.core.domain.JavaClass
import com.tngtech.archunit.core.domain.JavaModifier

/**
 * Who uses whom among the top-level classes of one root. Nested classes count with their top-level class,
 * because that is the unit a developer moves or changes.
 */
internal class ClassIndex(classes: List<JavaClass>, pairs: Collection<Pair<String, String>>) {

    private val byName: Map<String, JavaClass> = classes.filter { outer(it.name) == it.name }.associateBy { it.name }
    private val dependencies: Map<String, Set<String>> = pairs.groupBy({ it.first }, { it.second }).mapValues { it.value.toSet() }
    private val users: Map<String, Set<String>> = pairs.groupBy({ it.second }, { it.first }).mapValues { it.value.toSet() }

    fun usersOf(className: String): Set<String> = users[className].orEmpty()

    fun dependenciesOf(className: String): Set<String> = dependencies[className].orEmpty()

    fun isInterface(className: String): Boolean = byName[className]?.isInterface == true

    /**
     * Enums, records, exceptions, annotations, classes with nothing but fields, constructors and accessors, and
     * utility classes with static methods only: things to share rather than to hide behind an interface.
     */
    fun dataKind(className: String): String? {
        val javaClass = byName[className] ?: return null
        return when {
            javaClass.isAnnotation -> "annotation"
            javaClass.isEnum -> "enum"
            javaClass.isRecord -> "record"
            isThrowable(javaClass) -> "exception"
            javaClass.isInterface || JavaModifier.ABSTRACT in javaClass.modifiers -> null
            javaClass.methods.all { JavaModifier.SYNTHETIC in it.modifiers || JavaModifier.BRIDGE in it.modifiers || ACCESSOR.matches(it.name) } -> "data class"
            javaClass.methods.any { JavaModifier.STATIC !in it.modifiers && JavaModifier.SYNTHETIC !in it.modifiers }.not() &&
                javaClass.fields.none { JavaModifier.STATIC !in it.modifiers } -> "static utility"
            isKotlinObject(javaClass) && javaClass.fields.none { JavaModifier.STATIC !in it.modifiers } -> "static utility"
            else -> null
        }
    }

    /**
     * Walks the superclass names: JDK and library classes are not imported, so their own superclasses are unknown.
     * A superclass chain that leaves the import at a class named `...Exception` or `...Error` counts too.
     */
    private fun isThrowable(javaClass: JavaClass): Boolean {
        var current: JavaClass? = javaClass
        while (current != null) {
            if (current.name in THROWABLES) return true
            val superclass = current.rawSuperclass.orElse(null)
            if (superclass == null && current !== javaClass) return current.simpleName.endsWith("Exception") || current.simpleName.endsWith("Error")
            current = superclass
        }
        return false
    }

    /** A Kotlin `object`: its single instance sits in a static field `INSTANCE` of its own type. */
    private fun isKotlinObject(javaClass: JavaClass): Boolean =
        javaClass.fields.any { it.name == "INSTANCE" && JavaModifier.STATIC in it.modifiers && it.rawType == javaClass }

    companion object {
        private val THROWABLES = setOf("java.lang.Throwable", "java.lang.Exception", "java.lang.RuntimeException", "java.lang.Error")

        /** Getters, setters, withers, and what Kotlin data classes and Java records generate. */
        private val ACCESSOR = Regex("""(get|is|set|has|with)[A-Z_].*|component\d+|copy(\${"$"}default)?|equals|hashCode|toString|values|valueOf|entries""")

        fun outer(className: String): String = className.substringBefore('$')
    }
}

internal object Suggestions {

    private class Candidate(val kind: SuggestionKind, val changed: List<String>, val covers: Set<Pair<String, String>>, val reason: String)

    /**
     * The fewest suggestions that together remove every class pair behind the edge [from] -> [to].
     * [sliceOf] maps a top-level class name to its slice at the level the edge belongs to.
     */
    fun forEdge(
        from: String,
        to: String,
        pairs: Set<Pair<String, String>>,
        index: ClassIndex,
        sliceOf: (String) -> String?,
        root: String,
        evidenceOf: (Pair<String, String>) -> Evidence?,
    ): List<Suggestion> {
        val s = short(from, root)
        val t = short(to, root)
        val candidates = mutableListOf<Candidate>()

        for ((origin, covers) in pairs.groupBy({ it.first }) { it }) {
            val usedInSource = index.usersOf(origin).any { sliceOf(it) == from }
            val intoTarget = index.dependenciesOf(origin).count { sliceOf(it) == to }
            val intoSource = index.dependenciesOf(origin).count { sliceOf(it) == from }
            if (!usedInSource && intoTarget > intoSource) {
                candidates += Candidate(
                    SuggestionKind.MOVE_ORIGIN, listOf(origin), covers.toSet(),
                    "${simple(origin)} uses $t ($intoTarget classes) more than its own $s ($intoSource), and nothing in $s uses it: move it to $t.",
                )
            }
        }

        for ((target, covers) in pairs.groupBy({ it.second }) { it }) {
            val users = index.usersOf(target)
            val usedOnlyFromSource = users.none { sliceOf(it) == to } && users.all { sliceOf(it) == from }
            val usesTarget = index.dependenciesOf(target).any { sliceOf(it) == to }
            val origins = covers.map { it.first }.distinct().sorted()
            val name = simple(target)
            candidates += when {
                usedOnlyFromSource && !usesTarget -> Candidate(
                    SuggestionKind.MOVE_TARGET, listOf(target), covers.toSet(),
                    "$name is used only from $s and uses nothing else in $t: move it to $s.",
                )
                index.isInterface(target) -> Candidate(
                    SuggestionKind.MOVE_INTERFACE, listOf(target), covers.toSet(),
                    "$s depends on the interface $name: move it to $s, the side that uses it, and keep its implementations in $t.",
                )
                index.dataKind(target) != null -> Candidate(
                    SuggestionKind.EXTRACT, listOf(target), covers.toSet(),
                    "$name is ${if (index.dataKind(target) == "static utility") "a static utility" else "plain data (${index.dataKind(target)})"} " +
                        "used on both sides: move it to a package that both $s and $t can depend on.",
                )
                else -> Candidate(
                    SuggestionKind.INVERT, origins + target, covers.toSet(),
                    "${names(origins)} ${if (origins.size == 1) "uses" else "use"} $name directly: define an interface in $s for what ${if (origins.size == 1) "it needs" else "they need"}, implement it in $t, and inject it.",
                )
            }
        }

        // Greedy set cover: the candidate that removes the most remaining pairs first, cheaper kinds on ties.
        val uncovered = pairs.toMutableSet()
        val chosen = mutableListOf<Suggestion>()
        while (uncovered.isNotEmpty()) {
            val best = candidates
                .filter { it.covers.any { pair -> pair in uncovered } }
                .minWith(compareByDescending<Candidate> { it.covers.count { pair -> pair in uncovered } }.thenBy { it.kind.ordinal }.thenBy { it.changed.first() })
            val removed = best.covers.filter { it in uncovered }.sortedWith(compareBy({ it.first }, { it.second }))
            chosen += Suggestion(best.kind, best.changed, removed.size, best.reason, removed.take(MAX_EVIDENCE).mapNotNull(evidenceOf))
            uncovered -= best.covers
        }
        return chosen
    }

    fun short(slice: String, root: String): String = slice.removePrefix(root).removePrefix(".").ifEmpty { "(root)" }

    private fun simple(className: String): String = className.substringAfterLast('.')

    private const val MAX_EVIDENCE = 3
    private const val MAX_NAMES = 5

    private fun names(classes: List<String>): String =
        classes.take(MAX_NAMES).joinToString { simple(it) } + if (classes.size > MAX_NAMES) " and ${classes.size - MAX_NAMES} more" else ""
}
