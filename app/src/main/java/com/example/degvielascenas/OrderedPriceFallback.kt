package com.example.degvielascenas

import kotlin.math.abs
import kotlin.math.min

// Pure Kotlin: intentionally independent of Android and ML Kit for unit testing.
internal data class PriceBox(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val x: Double get() = (left + right) / 2.0
    val y: Double get() = (top + bottom) / 2.0
    val h: Double get() = (bottom - top).coerceAtLeast(1).toDouble()
    val w: Double get() = (right - left).coerceAtLeast(1).toDouble()
}
internal data class BoardFuel(val key: String, val box: PriceBox)
internal data class BoardPrice(val value: String, val box: PriceBox)

// Four digits without punctuation are acceptable; three are not (could be truncated).
// An explicit separator allows two or three decimal digits. Never invent missing digits.
internal fun parseOrderedPrice(raw: String): String? {
    val token = raw.uppercase().filterNot { it.isWhitespace() }
    if (!Regex("""[0-9IL|O.,]+""").matches(token)) return null
    if (token.count { it.isDigit() } < 3) return null
    val clean = token.replace('I', '1').replace('L', '1').replace('|', '1').replace('O', '0')
    val value = when {
        Regex("""\d[.,]\d{2,3}""").matches(clean) -> clean.replace(',', '.')
        Regex("""\d{4}""").matches(clean) -> "${clean[0]}.${clean.substring(1)}"
        else -> return null
    }
    val n = value.toDoubleOrNull() ?: return null
    return value.takeIf { n in 0.40..3.50 }
}

private fun median(values: List<Double>): Double {
    val sorted = values.sorted()
    return if (sorted.size % 2 == 1) sorted[sorted.size / 2]
    else (sorted[sorted.size / 2 - 1] + sorted[sorted.size / 2]) / 2.0
}

// All visible anchors, including unsupported premium grades, participate in matching.
// A missing price is never filled by shifting the following rows up.
internal fun matchOrderedPrices(
    fuels: List<BoardFuel>, prices: List<BoardPrice>, slopeHint: Double? = null
): Map<String, String> {
    val a = fuels.sortedBy { it.box.y }
    if (a.isEmpty() || prices.isEmpty()) return emptyMap()
    val p = prices.distinct().sortedBy { it.box.y }
    val spacing = a.zipWithNext().map { (u, v) -> v.box.y - u.box.y }.filter { it > 0 }
    fun tolerance(i: Int, b: PriceBox): Double {
        val f = a[i].box
        val gap = listOfNotNull(
            if (i > 0) f.y - a[i - 1].box.y else null,
            if (i < a.lastIndex) a[i + 1].box.y - f.y else null
        ).minOrNull() ?: Double.POSITIVE_INFINITY
        return min(gap * .40, maxOf(8.0, f.h * .70, b.h * .40))
    }
    fun rightOf(i: Int, b: PriceBox): Boolean {
        val f = a[i].box
        return b.left >= f.right - f.h * .15 && b.x > f.x &&
            b.x - f.x <= maxOf(f.h, b.h) * 18
    }
    fun compatible(i: Int, b: PriceBox, slope: Double): Boolean =
        rightOf(i, b) && abs(b.y - a[i].box.y - slope * (b.x - a[i].box.x)) <= tolerance(i, b)

    val hint = slopeHint?.takeIf { it.isFinite() && abs(it) <= .27 }
    // Complete, ordered columns: estimate tilt only when every row is present,
    // and the price column and spacing are geometrically consistent.
    if (a.size >= 2 && a.size == p.size && p.indices.all { rightOf(it, p[it].box) }) {
        val slopes = p.indices.map { i ->
            (p[i].box.y - a[i].box.y) / (p[i].box.x - a[i].box.x)
        }
        val slope = median(slopes)
        val typicalGap = median(spacing.ifEmpty { listOf(1.0) })
        val typicalHeight = median(p.map { it.box.h })
        val alignedColumn = p.maxOf { it.box.x } - p.minOf { it.box.x } <= maxOf(typicalHeight * 1.6, typicalGap * .65)
        val consistentGaps = p.zipWithNext().zip(a.zipWithNext()).all { (pp, aa) ->
            val dy = pp.second.box.y - pp.first.box.y
            val expected = aa.second.box.y - aa.first.box.y + slope * ((pp.second.box.x - aa.second.box.x) - (pp.first.box.x - aa.first.box.x))
            expected > 0 && abs(dy - expected) <= typicalGap * .30
        }
        val tiltUnambiguous = hint != null || p.indices.all { i ->
            abs(slope * (p[i].box.x - a[i].box.x)) <= typicalGap * .65
        }
        if (abs(slope) <= .27 && (hint == null || abs(slope - hint) <= .12) && tiltUnambiguous && alignedColumn && consistentGaps &&
            p.indices.all { compatible(it, p[it].box, slope) }) {
            return a.indices.associate { a[it].key to p[it].value }
        }
    }
    // Partial read: use text orientation (if available), never positional zipping.
    // Only one candidate row per price and one price per row are accepted.
    val slope = hint ?: 0.0
    val pairs = p.mapNotNull { price ->
        val possible = a.indices.filter { compatible(it, price.box, slope) }
        possible.singleOrNull()?.let { it to price }
    }
    val result = linkedMapOf<String, String>()
    val unique = pairs.groupBy { it.first }.mapNotNull { (i, matches) ->
        matches.singleOrNull()?.let { i to it.second }
    }.sortedBy { it.first }
    if (unique.zipWithNext().any { (u, v) -> u.second.box.y >= v.second.box.y }) return emptyMap()
    for ((i, price) in unique) result[a[i].key] = price.value
    return result
}

// Conflicting OCR passes abstain; a single complete row is only a suggestion.
internal fun combineOrderedPasses(passes: List<Map<String, String>>): Map<String, String> {
    return passes.flatMap { it.keys }.distinct().mapNotNull { key ->
        val values = passes.mapNotNull { it[key] }.distinct()
        val canonical = values.map { v -> v.substringBefore('.') + "." + v.substringAfter('.').padEnd(3, '0') }.distinct()
        if (canonical.size == 1) values.maxByOrNull { it.length }?.let { key to it } else null
    }.toMap()
}
