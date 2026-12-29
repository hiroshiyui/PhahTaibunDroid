package org.ghostsinthelab.app.phahtaibundroid.core.lexicon

/** A growable list of ints, without boxing. */
internal class IntList {
    private var values = IntArray(4)
    private var size = 0

    fun add(value: Int) {
        if (size == values.size) values = values.copyOf(size * 2)
        values[size++] = value
    }

    fun toArray(): IntArray = values.copyOf(size)
}

/** Stable merge sort of [array] by [compare], without boxing the ints. */
internal inline fun mergeSort(array: IntArray, crossinline compare: (Int, Int) -> Int) {
    var from = array
    var to = IntArray(array.size)
    var width = 1
    while (width < array.size) {
        var lo = 0
        while (lo < array.size) {
            val mid = minOf(lo + width, array.size)
            val hi = minOf(lo + 2 * width, array.size)
            var i = lo
            var j = mid
            var k = lo
            while (i < mid && j < hi) to[k++] = if (compare(from[j], from[i]) < 0) from[j++] else from[i++]
            while (i < mid) to[k++] = from[i++]
            while (j < hi) to[k++] = from[j++]
            lo += 2 * width
        }
        val swap = from
        from = to
        to = swap
        width *= 2
    }
    if (from !== array) from.copyInto(array)
}
