package ch.barbulescu.archtests.coupling

import ch.barbulescu.archtests.coupling.fixtures.shop.App
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The prompt must describe the JSON this scanner writes: a schema change without a prompt change fails here. */
class PromptTest {

    private val prompt = Prompt.visualization()

    private val json: Map<String, Any?> = run {
        val classesDir = Path.of(App::class.java.protectionDomain.codeSource.location.toURI())
        // Both fixture roots together produce every field, suggestions of every kind included.
        val roots = listOf("ch.barbulescu.archtests.coupling.fixtures.shop", "ch.barbulescu.archtests.coupling.fixtures.suggest")
        Json.toMap(CouplingScanner.scan(listOf(classesDir), ScanConfig(roots = roots)))
    }

    /** Field names, skipping the keys of usedBySlices, which are slice names rather than fields. */
    private fun keys(value: Any?): Set<String> = when (value) {
        is Map<*, *> -> value.flatMap { (key, child) ->
            listOf(key as String) + if (key == "usedBySlices") emptySet() else keys(child)
        }.toSet()
        is List<*> -> value.flatMap { keys(it) }.toSet()
        else -> emptySet()
    }

    @Test
    fun `every field is explained`() {
        val missing = keys(json).filter { "`$it`" !in prompt }
        assertEquals(emptyList(), missing, "Explain these fields in prompts/coupling-report.prompt.md")
    }

    @Test
    fun `every suggestion kind and level is explained`() {
        val missing = (SuggestionKind.entries + Level.entries).map { it.name }.filter { "`$it`" !in prompt }
        assertEquals(emptyList(), missing)
    }

    @Test
    fun `prompt states the schema version it describes`() {
        val version = json["schemaVersion"]
        assertTrue("(schemaVersion $version)" in prompt, "Update the schema version in the prompt's description")
        assertTrue("## The data (schemaVersion $version)" in prompt)
    }

    @Test
    fun `fixtures produce every suggestion kind, so the field check sees every field`() {
        fun kinds(value: Any?): Set<String> = when (value) {
            is Map<*, *> -> value.flatMap { (key, child) -> if (key == "kind") listOf(child as String) else kinds(child) }.toSet()
            is List<*> -> value.flatMap { kinds(it) }.toSet()
            else -> emptySet()
        }
        assertEquals(SuggestionKind.entries.map { it.name }.toSet(), kinds(json))
    }
}
