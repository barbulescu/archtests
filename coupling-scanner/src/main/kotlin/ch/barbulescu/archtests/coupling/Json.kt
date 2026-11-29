package ch.barbulescu.archtests.coupling

/** Writes a [ScanResult] as JSON. Hand-written, so the scanner has no dependency besides ArchUnit. */
object Json {

    fun write(result: ScanResult): String = StringBuilder().also { value(it, result.toJson(), 0) }.append('\n').toString()

    private fun ScanResult.toJson() = mapOf(
        "schemaVersion" to schemaVersion,
        "inputs" to inputs,
        "classCount" to classCount,
        "roots" to roots.map { it.toJson() },
    )

    private fun RootResult.toJson() = mapOf(
        "root" to root,
        "classCount" to classCount,
        "nccd" to nccd,
        "levels" to levels.map { it.toJson() },
        "slices" to slices.map { it.toJson() },
        "hubs" to hubs.map { mapOf("className" to it.className, "fanIn" to it.fanIn, "fanOut" to it.fanOut) },
    )

    private fun LevelResult.toJson() = mapOf(
        "level" to level.name,
        "sliceCount" to sliceCount,
        "slicesInTangles" to slicesInTangles,
        "tangles" to tangles.map { mapOf("slices" to it.slices, "edges" to it.edges.map { e -> e.toJson() }, "cut" to it.cut.map { e -> e.toJson() }) },
    )

    private fun Edge.toJson() = mapOf(
        "from" to from,
        "to" to to,
        "weight" to weight,
        "evidence" to evidence.map {
            mapOf(
                "originClass" to it.originClass,
                "targetClass" to it.targetClass,
                "description" to it.description,
                "sourceFile" to it.sourceFile,
                "line" to it.line,
            )
        },
    )

    private fun SliceMetrics.toJson() = mapOf(
        "slice" to slice,
        "classCount" to classCount,
        "afferent" to afferent,
        "efferent" to efferent,
        "instability" to instability,
        "abstractness" to abstractness,
        "distance" to distance,
    )

    private fun value(out: StringBuilder, v: Any?, indent: Int) {
        when (v) {
            null -> out.append("null")
            is String -> string(out, v)
            is Boolean, is Int, is Long -> out.append(v)
            is Double -> out.append(if (v.isFinite()) "%.4f".format(java.util.Locale.ROOT, v).trimEnd('0').trimEnd('.') else "null")
            is Map<*, *> -> block(out, '{', '}', v.entries.toList(), indent) { e ->
                string(out, e.key as String)
                out.append(": ")
                value(out, e.value, indent + 1)
            }
            is List<*> -> block(out, '[', ']', v, indent) { value(out, it, indent + 1) }
            else -> error("Can't write ${v::class} as JSON")
        }
    }

    private fun <T> block(out: StringBuilder, open: Char, close: Char, items: List<T>, indent: Int, item: (T) -> Unit) {
        if (items.isEmpty()) {
            out.append(open).append(close)
            return
        }
        out.append(open).append('\n')
        items.forEachIndexed { i, it ->
            out.append("  ".repeat(indent + 1))
            item(it)
            if (i < items.lastIndex) out.append(',')
            out.append('\n')
        }
        out.append("  ".repeat(indent)).append(close)
    }

    private fun string(out: StringBuilder, s: String) {
        out.append('"')
        for (c in s) {
            when {
                c == '"' -> out.append("\\\"")
                c == '\\' -> out.append("\\\\")
                c == '\n' -> out.append("\\n")
                c == '\r' -> out.append("\\r")
                c == '\t' -> out.append("\\t")
                c < ' ' -> out.append("\\u%04x".format(c.code))
                else -> out.append(c)
            }
        }
        out.append('"')
    }
}
