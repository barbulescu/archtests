@file:JvmName("Main")

package ch.barbulescu.archtests.coupling

import java.nio.file.Files
import java.nio.file.Path
import kotlin.system.exitProcess

private const val USAGE = """usage: coupling-scan (--root <package> ... | --root-prefix <package> [--root-depth <n>])
                     [--exclude <package> ...] [--max-evidence <n>] [--out <file>] [--markdown <file>]
                     <jar|war|class directory>...

Prints a JSON report of package tangles and coupling metrics per root package, to --out or stdout.
--markdown also writes a report for people, with what to change to break each tangle.
--root-prefix com.acme finds the roots itself: every package one segment below the prefix, unless
--root-depth says how many segments a root has. --exclude leaves out a package and its sub-packages,
such as shaded libraries or generated code."""

/**
 * Command line entry point. Exit code 0 means the scan ran, whatever it found, even if some inputs were
 * unreadable (they are listed in the result); 1 means no input could be read; 2 means bad arguments.
 */
fun main(args: Array<String>) {
    val parsed = try {
        parse(args.toList())
    } catch (e: IllegalArgumentException) {
        System.err.println(e.message)
        System.err.println(USAGE)
        exitProcess(2)
    }
    val result = CouplingScanner.scan(parsed.inputs, parsed.config)
    val json = Json.write(result)
    if (parsed.out == null) print(json) else Files.writeString(parsed.out, json)
    parsed.markdown?.let { Files.writeString(it, Markdown.write(result)) }
    result.roots.forEach { root ->
        val top = root.levels.first { it.level == Level.TOP_LEVEL }
        System.err.println("${root.root}: ${root.classCount} classes, ${top.tangles.size} tangles (${top.slicesInTangles} of ${top.sliceCount} top-level slices)")
    }
    if (result.roots.isEmpty()) System.err.println("No root package found in ${result.classCount} classes")
    result.inputs.filter { it.error != null }.forEach { System.err.println("Skipped ${it.name}: ${it.error}") }
    if (result.inputs.all { it.error != null }) exitProcess(1)
}

internal class Arguments(val config: ScanConfig, val inputs: List<Path>, val out: Path?, val markdown: Path? = null)

internal fun parse(args: List<String>): Arguments {
    val roots = mutableListOf<String>()
    val excludes = mutableListOf<String>()
    var prefix: String? = null
    var depth: Int? = null
    var maxEvidence = ScanConfig().maxEvidence
    var out: Path? = null
    var markdown: Path? = null
    val inputs = mutableListOf<Path>()
    val remaining = ArrayDeque(args)
    fun value(option: String) = remaining.removeFirstOrNull() ?: throw IllegalArgumentException("$option needs a value")
    fun number(option: String) = value(option).toIntOrNull()?.takeIf { it > 0 } ?: throw IllegalArgumentException("$option needs a positive number")
    while (remaining.isNotEmpty()) {
        when (val arg = remaining.removeFirst()) {
            "--root" -> roots += value(arg)
            "--root-prefix" -> prefix = value(arg)
            "--exclude" -> excludes += value(arg)
            "--root-depth" -> depth = number(arg)
            "--max-evidence" -> maxEvidence = number(arg)
            "--out" -> out = Path.of(value(arg))
            "--markdown" -> markdown = Path.of(value(arg))
            else -> {
                if (arg.startsWith("--")) throw IllegalArgumentException("Unknown option $arg")
                inputs.add(Path.of(arg))
            }
        }
    }
    require(roots.isNotEmpty() || prefix != null) { "Give --root or --root-prefix" }
    require(inputs.isNotEmpty()) { "Give at least one jar, war or class directory" }
    val defaults = ScanConfig(rootPrefix = prefix)
    return Arguments(
        config = defaults.copy(roots = roots, rootDepth = depth ?: defaults.rootDepth, excludes = excludes, maxEvidence = maxEvidence),
        inputs = inputs,
        out = out,
        markdown = markdown,
    )
}
