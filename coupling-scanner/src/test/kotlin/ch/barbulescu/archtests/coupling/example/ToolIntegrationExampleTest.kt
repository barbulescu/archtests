package ch.barbulescu.archtests.coupling.example

import ch.barbulescu.archtests.coupling.fixtures.shop.App
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.readText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ToolIntegrationExampleTest {

    private val classesDir: Path = Path.of(App::class.java.protectionDomain.codeSource.location.toURI())

    @Test
    fun `the scan lands in the project json`() {
        // The fixture classes stand in for a downloaded jar; only the shop is the project's own code.
        val fixtures = "ch.barbulescu.archtests.coupling.fixtures"
        val project = Project("shop", "ch.barbulescu.archtests", listOf(classesDir))
        val coupling = scanCoupling(project, excludes = listOf("$fixtures.other", "$fixtures.suggest", "$fixtures.kotlin"))

        val projectJson = withCoupling(JsonObject(mapOf("name" to JsonPrimitive("shop"))), coupling)
        val written = Json.parseToJsonElement(Json.encodeToString(JsonObject.serializer(), projectJson)).jsonObject

        val root = written.getValue("coupling").jsonObject.getValue("roots").jsonArray.single().jsonObject
        assertEquals("$fixtures.shop", root.getValue("analyzedRoot").jsonPrimitive.content)
        assertEquals(1, root.getValue("summary").jsonObject.getValue("topLevelTangles").jsonPrimitive.int)
    }

    @Test
    fun `a project that can't be scanned gets an error entry`(@TempDir dir: Path) {
        val broken = dir.resolve("broken.jar").also { Files.writeString(it, "not a zip") }
        val coupling = scanCoupling(Project("broken", "com.acme.broken", listOf(broken)))
        // A bad input is not an exception: it is reported in inputs, and the roots are empty.
        val input = coupling.getValue("inputs").jsonArray.single().jsonObject
        assertTrue(input.getValue("error").jsonPrimitive.content.isNotBlank())
    }

    @Test
    fun `the prompt is published next to the results`(@TempDir dir: Path) {
        publishPrompt(dir)
        assertTrue(dir.resolve("coupling-report.prompt.md").readText().contains("schemaVersion"))
    }
}
