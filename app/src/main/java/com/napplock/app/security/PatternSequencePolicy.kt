package com.napplock.app.security

/** Pure 3x3 pattern sequencing rules shared by touch handling and unit tests. */
object PatternSequencePolicy {
    /**
     * Appends [node] and any skipped grid nodes between it and the previous
     * selection. Invalid, repeated, or over-capacity input leaves the sequence
     * unchanged.
     */
    fun append(current: List<Int>, node: Int): List<Int> {
        if (node !in 1..9 || node in current || current.size >= 9) return current
        val result = current.toMutableList()
        val previous = result.lastOrNull()
        if (previous != null) {
            if (previous !in 1..9) return current
            val rowDelta = (node - 1) / 3 - (previous - 1) / 3
            val columnDelta = (node - 1) % 3 - (previous - 1) % 3
            val divisor = gcd(kotlin.math.abs(rowDelta), kotlin.math.abs(columnDelta))
            if (divisor > 1) {
                for (step in 1 until divisor) {
                    val row = (previous - 1) / 3 + (rowDelta / divisor) * step
                    val column = (previous - 1) % 3 + (columnDelta / divisor) * step
                    val intermediate = row * 3 + column + 1
                    if (intermediate !in result && result.size < 9) result.add(intermediate)
                }
            }
        }
        if (result.size < 9) result.add(node)
        return result
    }

    private fun gcd(a: Int, b: Int): Int = if (b == 0) a else gcd(b, a % b)
}
