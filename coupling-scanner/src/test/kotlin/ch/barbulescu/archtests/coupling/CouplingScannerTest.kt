package ch.barbulescu.archtests.coupling

import ch.barbulescu.archtests.coupling.fixtures.shop.App
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import java.util.jar.JarEntry
import java.util.jar.JarOutputStream
import kotlin.io.path.invariantSeparatorsPathString
import kotlin.io.path.outputStream
import kotlin.io.path.readBytes
import kotlin.io.path.relativeTo
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CouplingScannerTest {

    private val fixtures = "ch.barbulescu.archtests.coupling.fixtures"
    private val root = "$fixtures.shop"
    private val config = ScanConfig(roots = listOf(root))

    /** The directory the fixture classes were compiled to. */
    private val classesDir: Path = Path.of(App::class.java.protectionDomain.codeSource.location.toURI())

    /** Compiled fixture classes by their path inside a class directory, e.g. `ch/.../shop/App.class`. */
    private val fixtureClasses: Map<String, ByteArray> = Files.walk(classesDir).use { paths ->
        paths.filter { it.toString().endsWith(".class") }
            .toList()
            .associate { it.relativeTo(classesDir).invariantSeparatorsPathString to it.readBytes() }
    }

    private val shopClassCount = fixtureClasses.keys.count { it.contains("/fixtures/shop/") }

    private fun scanDir() = CouplingScanner.scan(listOf(classesDir), config).roots.single()

    private fun RootResult.level(level: Level) = levels.single { it.level == level }

    @Test
    fun `top-level tangle with the single dependency that closes it as cut`() {
        val top = scanDir().level(Level.TOP_LEVEL)
        assertEquals(3, top.sliceCount) // catalog, orders, billing; App sits in the root itself
        val tangle = top.tangles.single()
        assertEquals(listOf("$root.billing", "$root.orders"), tangle.slices)
        assertEquals(mapOf("$root.billing->$root.orders" to 1, "$root.orders->$root.billing" to 2), tangle.edges.associate { "${it.from}->${it.to}" to it.weight })
        val cut = tangle.cut.single()
        assertEquals("$root.billing" to "$root.orders", cut.from to cut.to)
        val evidence = cut.evidence.first()
        assertEquals("$root.billing.InvoiceService", evidence.originClass)
        assertEquals("$root.orders.Order", evidence.targetClass)
        assertEquals("InvoiceService.java", evidence.sourceFile)
        // Order has fields only, so it is plain data that both sides can share.
        assertEquals(SuggestionKind.EXTRACT, cut.suggestions.single().kind)
    }

    @Test
    fun `summary gives the headline numbers`() {
        val summary = scanDir().summary
        assertEquals(1, summary.topLevelTangles)
        assertEquals(2, summary.topLevelSlicesInTangles)
        assertEquals(3, summary.topLevelSlices)
        assertEquals(2, summary.packageTangles)
        assertEquals(1, summary.classPairsToCut)
    }

    @Test
    fun `markdown names the change and where to make it`() {
        val markdown = Markdown.write(CouplingScanner.scan(listOf(classesDir), config))
        assertTrue(markdown.contains("# Coupling in `$root`"), markdown)
        assertTrue(markdown.contains("2 of 3 top-level slices are in 1 tangle."), markdown)
        assertTrue(markdown.contains("- **`billing` → `orders`** (1 class pair)"), markdown)
        assertTrue(markdown.contains("  - **Extract**: Order is plain data (data class) used on both sides"), markdown)
        assertTrue(markdown.contains("    - `InvoiceService.java` Method <billing.InvoiceService.bill(orders.Order)> has parameter of type <orders.Order>"), markdown)
        // The package-level tangle that matches a top-level one is not repeated.
        assertTrue(markdown.contains("### 1. `orders.api`, `orders.internal`"), markdown)
    }

    @Test
    fun `package level also finds tangles inside a top-level slice`() {
        val packages = scanDir().level(Level.PACKAGE)
        assertEquals(
            setOf(listOf("$root.billing", "$root.orders"), listOf("$root.orders.api", "$root.orders.internal")),
            packages.tangles.map { it.slices }.toSet(),
        )
        assertEquals(4, packages.slicesInTangles)
    }

    @Test
    fun `dependencies leaving the root are ignored`() {
        val result = scanDir()
        val allEdges = result.levels.flatMap { it.tangles }.flatMap { it.edges }
        assertTrue(allEdges.none { it.from.contains(".other") || it.to.contains(".other") })
        assertEquals(shopClassCount, result.classCount)
    }

    @Test
    fun `martin metrics per top-level slice`() {
        val catalog = scanDir().slices.single { it.slice == "$root.catalog" }
        assertEquals(2, catalog.classCount)
        assertEquals(2, catalog.afferent) // Order and OrderService
        assertEquals(0, catalog.efferent)
        assertEquals(0.0, catalog.instability)
        assertEquals(0.5, catalog.abstractness) // ProductRepository is an interface
        assertEquals(0.5, catalog.distance)
    }

    @Test
    fun `hubs are classes that are both used and using`() {
        val top = scanDir().hubs.first()
        assertEquals(Hub("$root.orders.Order", fanIn = 2, fanOut = 2, usedBySlices = mapOf("$root.billing" to 1, "$root.orders" to 1)), top)
        assertTrue(scanDir().nccd!! > 0)
    }

    @Test
    fun `excluded packages are not the project's code`() {
        val result = CouplingScanner.scan(listOf(classesDir), config.copy(excludes = listOf("$root.billing"))).roots.single()
        assertEquals(shopClassCount - 2, result.classCount)
        assertTrue(result.levels.all { it.tangles.none { t -> "$root.billing" in t.slices } })
    }

    @Test
    fun `a root whose classes all sit in one sub-package is analysed from there`() {
        val nested = ScanConfig(roots = listOf(fixtures), excludes = listOf("$fixtures.other", "$fixtures.suggest", "$fixtures.kotlin"))
        val result = CouplingScanner.scan(listOf(classesDir), nested).roots.single()
        assertEquals(fixtures, result.root)
        assertEquals(root, result.analyzedRoot) // shop holds App itself, so the descent stops there
        assertEquals(listOf("$root.billing", "$root.orders"), result.level(Level.TOP_LEVEL).tangles.single().slices)
    }

    @Test
    fun `the result records how it was made`() {
        val result = CouplingScanner.scan(listOf(classesDir), config)
        assertEquals(config, result.scanner.config)
        assertEquals("1.5.1", result.scanner.archunitVersion)
        assertTrue(result.scanner.version.matches(Regex("""\d+\.\d+\.\d+.*""")), result.scanner.version)
    }

    @Test
    fun `inputs are listed by name, and unreadable ones are reported without stopping the scan`(@TempDir dir: Path) {
        val notAJar = dir.resolve("broken.jar").also { Files.writeString(it, "not a zip") }
        val missing = dir.resolve("missing.jar")
        val result = CouplingScanner.scan(listOf(classesDir, notAJar, missing), config)
        assertEquals(listOf(classesDir.fileName.toString(), "broken.jar", "missing.jar"), result.inputs.map { it.name })
        assertEquals(fixtureClasses.size, result.inputs[0].classCount)
        assertEquals(null, result.inputs[0].error)
        assertTrue(result.inputs[1].error!!.isNotBlank())
        assertTrue(result.inputs[2].error!!.contains("No such file"), result.inputs[2].error)
        assertEquals(shopClassCount, result.roots.single().classCount)
    }

    @Test
    fun `roots are detected from a prefix`() {
        val result = CouplingScanner.scan(listOf(classesDir), ScanConfig(rootPrefix = fixtures))
        assertEquals(listOf("$fixtures.other", root, "$fixtures.suggest"), result.roots.map { it.root })
    }

    @Test
    fun `spring boot fat jar reads its own classes, not nested jars or multi-release copies`(@TempDir dir: Path) {
        val isCatalog = { path: String -> path.contains("/shop/catalog/") }
        val nested = dir.resolve("catalog.jar").also { jar(it, fixtureClasses.filterKeys(isCatalog)) }
        val fatJar = dir.resolve("app.jar")
        jar(
            fatJar,
            fixtureClasses.filterKeys { !isCatalog(it) }.mapKeys { "BOOT-INF/classes/${it.key}" } +
                mapOf("BOOT-INF/lib/catalog.jar" to nested.readBytes()) +
                fixtureClasses.filterKeys(isCatalog).mapKeys { "META-INF/versions/21/${it.key}" },
        )
        val result = CouplingScanner.scan(listOf(fatJar), config).roots.single()
        assertEquals(shopClassCount - 2, result.classCount)
        assertTrue(result.slices.none { it.slice == "$root.catalog" })
        assertEquals(listOf("$root.billing", "$root.orders"), result.level(Level.TOP_LEVEL).tangles.single().slices)
    }

    @Test
    fun `war reads WEB-INF classes`(@TempDir dir: Path) {
        val war = dir.resolve("app.war").also { jar(it, fixtureClasses.mapKeys { (path, _) -> "WEB-INF/classes/$path" }) }
        assertEquals(shopClassCount, CouplingScanner.scan(listOf(war), config).roots.single().classCount)
    }

    @Test
    fun `class files from Java 8 to Java 25 are read`(@TempDir dir: Path) {
        val invoice = fixtureClasses.filterKeys { it.endsWith("/shop/billing/Invoice.class") }.entries.single()
        val product = fixtureClasses.filterKeys { it.endsWith("/shop/catalog/Product.class") }.entries.single()
        val jar = dir.resolve("versions.jar")
        jar(jar, mapOf(invoice.key to withMajorVersion(invoice.value, 52), product.key to withMajorVersion(product.value, 69)))
        assertEquals(2, CouplingScanner.scan(listOf(jar), config).roots.single().classCount)
    }

    private fun withMajorVersion(classFile: ByteArray, major: Int) = classFile.copyOf().also {
        it[6] = (major shr 8).toByte()
        it[7] = major.toByte()
    }

    private fun jar(path: Path, entries: Map<String, ByteArray>) {
        JarOutputStream(path.outputStream()).use { out ->
            entries.forEach { (name, bytes) ->
                out.putNextEntry(JarEntry(name))
                out.write(bytes)
                out.closeEntry()
            }
        }
    }
}
