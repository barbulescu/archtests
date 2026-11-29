package ch.barbulescu.archtests.coupling

/**
 * A Copilot prompt file that explains every field of the JSON and the views to build from it. It matches this
 * scanner's [ScanResult.schemaVersion]: publish it next to the results so the templates are built against the same
 * schema.
 */
object Prompt {

    fun visualization(): String =
        Prompt::class.java.getResource("coupling-report.prompt.md")?.readText()
            ?: error("coupling-report.prompt.md is missing from the scanner jar")
}
