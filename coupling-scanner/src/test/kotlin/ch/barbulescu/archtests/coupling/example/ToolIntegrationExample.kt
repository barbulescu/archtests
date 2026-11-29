package ch.barbulescu.archtests.coupling.example

import ch.barbulescu.archtests.coupling.CouplingScanner
import ch.barbulescu.archtests.coupling.Prompt
import ch.barbulescu.archtests.coupling.ScanConfig
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.nio.file.Files
import java.nio.file.Path
import ch.barbulescu.archtests.coupling.Json as CouplingJson

// The example in the README's "Integrating it into a tool", kept compiling and running by ToolIntegrationExampleTest.

/** What the tool already knows about a project: its Maven group and the class jars it downloaded for it. */
data class Project(val name: String, val groupId: String, val jars: List<Path>)

/**
 * Scans one project and returns the JSON to store under "coupling" in the project's file. A project that can't be
 * scanned gets an error entry instead, so one project never stops a run over all of them.
 */
fun scanCoupling(project: Project, excludes: List<String> = emptyList()): JsonObject = try {
    // The root is com.<company>.<project>: the first three segments of the group.
    val root = project.groupId.split('.').take(3).joinToString(".")
    val result = CouplingScanner.scan(project.jars, ScanConfig(roots = listOf(root), excludes = excludes))
    result.inputs.filter { it.error != null || it.classCount == 0 }.forEach {
        System.err.println("${project.name}: ${it.name}: ${it.error ?: "no classes"}")
    }
    CouplingJson.toMap(result).toJsonElement() as JsonObject
} catch (e: Exception) {
    buildJsonObject { put("error", "${e::class.java.simpleName}: ${e.message}") }
}

/** Adds the scan to the project's JSON, next to what the tool collected already. */
fun withCoupling(projectJson: JsonObject, coupling: JsonObject): JsonObject = JsonObject(projectJson + ("coupling" to coupling))

/** The prompt that explains this scanner version's JSON, published once next to the results for the page templates. */
fun publishPrompt(pagesDir: Path) {
    Files.writeString(pagesDir.resolve("coupling-report.prompt.md"), Prompt.visualization())
}

/** Json.toMap holds only maps, lists, strings, numbers, booleans and nulls. */
fun Any?.toJsonElement(): JsonElement = when (this) {
    null -> JsonNull
    is String -> JsonPrimitive(this)
    is Number -> JsonPrimitive(this)
    is Boolean -> JsonPrimitive(this)
    is Map<*, *> -> JsonObject(entries.associate { (key, value) -> key as String to value.toJsonElement() })
    is List<*> -> JsonArray(map { it.toJsonElement() })
    else -> error("Not a JSON value: ${this::class}")
}
