package org.ghostsinthelab.app.phahtaibundroid.dictbuilder

import com.sun.management.ThreadMXBean
import java.io.File
import java.lang.management.ManagementFactory

/**
 * Measures what the input engine costs, as `name<TAB>value` lines. The figures of one computer
 * say little by themselves; scripts/compare-performance.sh compares two versions on the same one.
 */
object Benchmark {
    private const val WARM_UP_ROUNDS = 150
    private const val ROUNDS = 60
    private const val LOADS = 25

    @JvmStatic
    fun main(args: Array<String>) {
        require(args.size == 1) { "usage: Benchmark <lexicon.tsv>" }
        val workload = Workload(File(args[0]))
        report("dictionary file (KB)", workload.file.size / 1024.0)
        val loads = List(LOADS) { milliseconds { workload.load() } }
        val before = usedMemory()
        val engine = workload.load()
        report("dictionary in memory (KB)", (usedMemory() - before) / 1024.0)
        check(engine.candidates("a").isNotEmpty()) // also keeps it in memory until here
        report("loading allocates (KB)", allocated { workload.load() } / 1024.0)
        report("time to load (ms)", median(loads.drop(LOADS / 2)))

        for ((name, words) in Workload.INPUTS) {
            val keys = words.sumOf { it.length }
            repeat(WARM_UP_ROUNDS) { workload.type(words) }
            report("$name: allocated per key (KB)", allocated { workload.type(words) } / 1024.0 / keys)
            report("$name: time per key (ms)", median(List(ROUNDS) { milliseconds { workload.type(words) } / keys }))
        }
    }

    private fun report(name: String, value: Double) = println("$name\t${"%.4f".format(java.util.Locale.ROOT, value)}")

    private fun median(values: List<Double>) = values.sorted()[values.size / 2]

    private inline fun milliseconds(run: () -> Unit): Double {
        val start = System.nanoTime()
        run()
        return (System.nanoTime() - start) / 1e6
    }

    private inline fun allocated(run: () -> Unit): Long {
        val threads = ManagementFactory.getThreadMXBean() as ThreadMXBean
        val thread = Thread.currentThread().id
        val start = threads.getThreadAllocatedBytes(thread)
        run()
        return threads.getThreadAllocatedBytes(thread) - start
    }

    private fun usedMemory(): Long {
        repeat(3) {
            System.gc()
            Thread.sleep(50)
        }
        return Runtime.getRuntime().run { totalMemory() - freeMemory() }
    }
}
