package org.ghostsinthelab.app.phahtaibundroid.dictbuilder

import jdk.jfr.Recording
import jdk.jfr.consumer.RecordedEvent
import jdk.jfr.consumer.RecordingFile
import java.io.File
import java.time.Duration

/**
 * Shows where the input engine spends its time and what makes it allocate memory, measured with
 * the Java Flight Recorder while the [Workload]'s words are typed. Prints Markdown tables; the
 * recording itself can be opened in JDK Mission Control or IntelliJ IDEA.
 *
 * It runs on a desktop JVM: use it to find what is worth improving, and a phone for the figures.
 */
object Profile {
    private const val PACKAGE = "org.ghostsinthelab.app.phahtaibundroid.core."
    private const val WARM_UP_SECONDS = 4
    private const val SECONDS = 15
    private const val ROWS = 15

    @JvmStatic
    fun main(args: Array<String>) {
        require(args.size == 2) { "usage: Profile <lexicon.tsv> <recording.jfr>" }
        val workload = Workload(File(args[0]))
        fun type(seconds: Int): Int {
            val end = System.nanoTime() + seconds * 1_000_000_000L
            var keys = 0
            while (System.nanoTime() < end) keys += workload.typeEverything()
            return keys
        }
        type(WARM_UP_SECONDS)
        val file = File(args[1])
        val keys = Recording().use { recording ->
            recording.enable("jdk.ExecutionSample").withPeriod(Duration.ofMillis(10))
            recording.enable("jdk.ObjectAllocationSample").with("throttle", "1000/s")
            recording.start()
            type(SECONDS).also {
                recording.stop()
                recording.dump(file.toPath())
            }
        }
        val events = RecordingFile.readAllEvents(file.toPath()).filter { methods(it).isNotEmpty() }
        val (samples, allocations) = events.partition { it.eventType.name == "jdk.ExecutionSample" }
        println("$keys keys typed in $SECONDS s; ${samples.size} time samples, ${allocations.size} allocation samples.\n")
        table("Time", "with what it calls", samples, { 1 }) { methods(it).distinct() }
        table("Time", "itself, with library calls", samples, { 1 }) { methods(it).take(1) }
        table("Memory allocated", "itself, with library calls", allocations, { it.getLong("weight") }) { methods(it).take(1) }
        table("Memory allocated", "by class", allocations, { it.getLong("weight") }) { listOf(it.getClass("objectClass").name) }
    }

    /** The engine's methods on the stack of [event], innermost first; lambdas count as their method. */
    private fun methods(event: RecordedEvent): List<String> = event.stackTrace?.frames.orEmpty()
        .map { it.method }
        .filter { it.type.name.startsWith(PACKAGE) }
        .map { "${it.type.name.substringAfterLast('.').substringBefore('$')}.${it.name.substringBefore('$')}" }

    private fun table(
        what: String,
        how: String,
        events: List<RecordedEvent>,
        weight: (RecordedEvent) -> Long,
        names: (RecordedEvent) -> List<String>,
    ) {
        val total = events.sumOf(weight).coerceAtLeast(1)
        val shares = HashMap<String, Long>()
        for (event in events) for (name in names(event)) shares.merge(name, weight(event), Long::plus)
        println("| $what: $how | Share |\n|---|---:|")
        for ((name, share) in shares.entries.sortedByDescending { it.value }.take(ROWS)) {
            println("| `$name` | ${"%.1f".format(java.util.Locale.ROOT, 100.0 * share / total)}% |")
        }
        println()
    }
}
