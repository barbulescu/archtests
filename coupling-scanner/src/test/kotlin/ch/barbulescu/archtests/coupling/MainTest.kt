package ch.barbulescu.archtests.coupling

import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class MainTest {

    @Test
    fun `prefix gives the default depth, one segment below it`(@TempDir dir: Path) {
        val args = parse(listOf("--root-prefix", "com.acme", dir.toString()))
        assertEquals(3, args.config.rootDepth)
        assertEquals(listOf(dir), args.inputs)
    }

    @Test
    fun `explicit roots and options`(@TempDir dir: Path) {
        val args = parse(listOf("--root", "com.acme.a", "--root", "com.acme.b", "--exclude", "com.acme.a.gen", "--max-evidence", "2", "--out", "r.json", dir.toString()))
        assertEquals(listOf("com.acme.a", "com.acme.b"), args.config.roots)
        assertEquals(listOf("com.acme.a.gen"), args.config.excludes)
        assertEquals(2, args.config.maxEvidence)
        assertEquals(Path.of("r.json"), args.out)
    }

    @Test
    fun `bad arguments are rejected`(@TempDir dir: Path) {
        assertFailsWith<IllegalArgumentException> { parse(listOf(dir.toString())) }
        assertFailsWith<IllegalArgumentException> { parse(listOf("--root", "com.acme.a")) }
        assertFailsWith<IllegalArgumentException> { parse(listOf("--root", "com.acme.a", "missing.jar")) }
        assertFailsWith<IllegalArgumentException> { parse(listOf("--root", "com.acme.a", "--max-evidence", "0", dir.toString())) }
    }

    @Test
    fun `json tree holds plain values only, for embedding in another json`() {
        val result = ScanResult(inputs = listOf("app.jar"), classCount = 3, roots = emptyList())
        val tree = Json.toMap(result)
        assertEquals(1, tree["schemaVersion"])
        assertEquals(listOf("app.jar"), tree["inputs"])
        assertEquals(emptyList<Any>(), tree["roots"])
    }

    @Test
    fun `json escapes strings and writes empty collections inline`() {
        val json = Json.write(ScanResult(inputs = listOf("a \"b\"\\c"), classCount = 0, roots = emptyList()))
        assertTrue(json.contains("\"schemaVersion\": 1"))
        assertTrue(json.contains("\"a \\\"b\\\"\\\\c\""))
        assertTrue(json.contains("\"roots\": []"))
    }
}
