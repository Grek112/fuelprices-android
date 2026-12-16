package com.example.degvielascenas

import android.graphics.Bitmap
import kotlin.math.abs

/**
 * Conservative 7-segment LED reader. Does not use station prices or image-specific
 * numbers: it locates bright red/green digit columns and decodes segment geometry.
 * Returns null if the sequence is incomplete or ambiguous.
 *
 * Intended for a price-only crop to the RIGHT of a fuel label.
 * It complements ML Kit rather than replacing it.
 */
internal data class LedPriceReading(val price: String, val color: String)

internal fun readSevenSegmentPrice(bitmap: Bitmap): LedPriceReading? {
    val width = bitmap.width
    val height = bitmap.height
    if (width < 45 || height < 25 || width.toLong() * height > 5_000_000L) return null

    val pixels = IntArray(width * height)
    bitmap.getPixels(pixels, 0, width, 0, 0, width, height)

    val all = ArrayList<LedPriceReading>()
    for (color in listOf("red", "green")) {
        val bright = ByteArray(pixels.size)
        for (i in pixels.indices) {
            val p = pixels[i]
            val r = (p ushr 16) and 255
            val g = (p ushr 8) and 255
            val b = p and 255
            val isLit = if (color == "red") {
                r > 140 && r > g * 1.6 && r > b * 1.4 && r - g > 60
            } else {
                g > 140 && g > r * 1.35 && g > b * 1.25 && g - r > 50
            }
            if (isLit) bright[i] = 1
        }
        val components = ledColumnComponents(bright, width, height)
        for (n in listOf(5, 4)) { // 1.624 (five parts), 1.58 (four parts)
            if (components.size < n) continue
            for (start in 0..components.size - n) {
                val c = components.subList(start, start + n)
                val digitWidth = medianOf(c.drop(2).map { it.width })
                val digitHeight = medianOf(c.drop(2).map { it.height })
                if (digitWidth < 8.0 || digitHeight < 18.0) continue
                val first = c[0]
                val dot = c[1]
                // The leading digit must be read from its own geometry.
                // Keep the established narrow-1 case in this first pass.
                if (first.width >= digitWidth * .67 || first.height < digitHeight * .65) continue
                if (!(dot.width < digitWidth * 0.60 && dot.height < digitHeight * 0.36)) continue
                if (c.drop(2).any {
                        it.height < digitHeight * 0.68 || it.height > digitHeight * 1.35 ||
                        it.width < digitWidth * 0.48 || it.width > digitWidth * 1.60
                    }) continue
                if (c.zipWithNext().any { (a, b) -> b.left - a.right - 1 > digitWidth * 0.70 }) continue
                val baselineCenter = c[2].midY
                if (c.drop(2).any { abs(it.midY - baselineCenter) > digitHeight * 0.25 }) continue

                val digits = c.drop(2).map { decodeSevenSegmentDigit(bright, width, it) }
                if (digits.any { it == null }) continue
                val leading = decodeLeadingDigit(bright, width, first, digitWidth, digitHeight) ?: continue
                val price = "$leading." + digits.joinToString("")
                if (isPlausibleFuelPrice(price)) all.add(LedPriceReading(price, color))
            }
        }
    }

    // If the established segmentation found no three-decimal price, try
    // full-width leading digits and narrow digits anywhere in the price.
    if (all.none { it.price.length == 5 }) {
        for (color in listOf("red", "green")) {
            val bright = ByteArray(pixels.size)
            for (i in pixels.indices) {
                val p = pixels[i]
                val r = (p ushr 16) and 255
                val g = (p ushr 8) and 255
                val b = p and 255
                val lit = if (color == "red") r > 140 && r > g * 1.6 && r > b * 1.4 && r - g > 60
                    else g > 140 && g > r * 1.35 && g > b * 1.25 && g - r > 50
                if (lit) bright[i] = 1
            }
            val columns = ledColumnComponents(bright, width, height)
            for (n in listOf(5, 4)) {
                if (columns.size < n) continue
                for (start in 0..columns.size - n) {
                    val c = columns.subList(start, start + n)
                    val digits = listOf(c[0]) + c.drop(2)
                    val dh = medianOf(digits.map { it.height })
                    val dw = digits.maxOf { it.width }.toDouble()
                    if (dh < 18 || dw < 8 || dw > dh * 1.1) continue
                    val dot = c[1]
                    if (dot.height >= dh * .36 || dot.width >= dw * .60 ||
                        dot.midY < medianOf(digits.map { it.bottom }) - dh * .35) continue
                    if (digits.any { it.height.toDouble() !in (dh * .68)..(dh * 1.35) ||
                        abs(it.midY - digits[0].midY) > dh * .25 }) continue
                    if (c.zipWithNext().any { (a, b) -> b.left - a.right - 1 > dw * .70 }) continue
                    val decoded = digits.map { decodeLeadingDigit(bright, width, it, dw, dh) }
                    if (decoded.any { it == null }) continue
                    val value = "${decoded[0]}." + decoded.drop(1).joinToString("")
                    if (isPlausibleFuelPrice(value)) all.add(LedPriceReading(value, color))
                }
            }
        }
    }

    // If both a full three-decimal reading and its two-decimal prefix exist,
    // use the longer one. If distinct maximal candidates conflict, abstain.
    val longest = all.maxOfOrNull { it.price.length } ?: return null
    val full = all.filter { it.price.length == longest }.distinctBy { it.price }
    return full.singleOrNull()
}

private data class LedColumn(
    val left: Int, val right: Int, val top: Int, val bottom: Int
) {
    val width: Int get() = right - left + 1
    val height: Int get() = bottom - top + 1
    val midY: Double get() = (top + bottom) / 2.0
}

private fun medianOf(values: List<Int>): Double {
    val sorted = values.sorted()
    return if (sorted.size % 2 == 1) sorted[sorted.size / 2].toDouble()
    else (sorted[sorted.size / 2 - 1] + sorted[sorted.size / 2]) / 2.0
}

private fun ledColumnComponents(mask: ByteArray, width: Int, height: Int): List<LedColumn> {
    val count = IntArray(width)
    for (y in 0 until height) {
        val base = y * width
        for (x in 0 until width) {
            if (mask[base + x].toInt() != 0) count[x]++
        }
    }
    val litColumns = (0 until width).filter { count[it] >= 3 }
    if (litColumns.isEmpty()) return emptyList()

    val runs = ArrayList<Pair<Int, Int>>()
    var left = litColumns.first()
    var right = left
    for (x in litColumns.drop(1)) {
        if (x - right <= 3) right = x // bridge at most two blank columns
        else {
            runs.add(left to right)
            left = x
            right = x
        }
    }
    runs.add(left to right)

    val result = ArrayList<LedColumn>()
    for ((start, end) in runs) {
        if (end - start + 1 < 4) continue
        var minY = height
        var maxY = -1
        var total = 0
        for (y in 0 until height) {
            val base = y * width
            for (x in start..end) {
                if (mask[base + x].toInt() != 0) {
                    total++
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }
        if (total >= 35 && maxY >= minY) result.add(LedColumn(start, end, minY, maxY))
    }
    return result
}

/** Seven-segment bit order: a, b, c, d, e, f, g. */
private val ledDigitPatterns = mapOf(
    0b0111111 to '0', // a,b,c,d,e,f
    0b0000110 to '1', // b,c
    0b1011011 to '2', // a,b,d,e,g
    0b1001111 to '3', // a,b,c,d,g
    0b1100110 to '4', // b,c,f,g
    0b1101101 to '5', // a,c,d,f,g
    0b1111101 to '6', // a,c,d,e,f,g
    0b0000111 to '7', // a,b,c
    0b1111111 to '8', // all
    0b1101111 to '9'  // a,b,c,d,f,g
)

private fun decodeSevenSegmentDigit(mask: ByteArray, imageWidth: Int, c: LedColumn): Char? {
    // Sample the seven expected LED positions, not general printed OCR text.
    val zones = arrayOf(
        doubleArrayOf(.23, .77, .02, .20), // a: top
        doubleArrayOf(.72, .99, .20, .43), // b: upper right
        doubleArrayOf(.72, .99, .58, .82), // c: lower right
        doubleArrayOf(.23, .77, .80, .99), // d: bottom
        doubleArrayOf(.01, .28, .58, .82), // e: lower left
        doubleArrayOf(.01, .28, .20, .43), // f: upper left
        doubleArrayOf(.23, .77, .43, .58)  // g: middle
    )
    var bits = 0
    for ((bit, z) in zones.withIndex()) {
        val x0 = c.left + (z[0] * c.width).toInt()
        val x1 = (c.left + (z[1] * c.width).toInt()).coerceAtMost(c.right) + 1
        val y0 = c.top + (z[2] * c.height).toInt()
        val y1 = (c.top + (z[3] * c.height).toInt()).coerceAtMost(c.bottom) + 1
        var lit = 0
        var total = 0
        for (y in y0 until y1) {
            for (x in x0 until x1) {
                total++
                if (mask[y * imageWidth + x].toInt() != 0) lit++
            }
        }
        if (total > 0 && lit.toDouble() / total >= 0.32) bits = bits or (1 shl bit)
    }
    return ledDigitPatterns[bits]
}

// A narrow digit is 1 only when it has a tall vertical stroke. A full-width
// leading digit is decoded with the same seven-segment pattern as the rest.
private fun decodeLeadingDigit(mask: ByteArray, imageWidth: Int, c: LedColumn,
    typicalWidth: Double, typicalHeight: Double): Char? {
    if (c.width < typicalWidth * .67 && c.height > typicalHeight * .65) {
        // Require a substantial vertical stroke, rather than inserting a 1
        // without looking at the leading component.
        val middleTop = c.top + (c.height * .25).toInt()
        val middleBottom = c.top + (c.height * .75).toInt()
        var middleCount = 0
        for (y in middleTop..middleBottom) for (x in c.left..c.right) {
            if (mask[y * imageWidth + x].toInt() != 0) middleCount++
        }
        val fill = middleCount.toDouble() / ((middleBottom - middleTop + 1) * c.width)
        if (fill >= .22) return '1'
        return null
    }
    if (c.width < typicalWidth * .48 || c.width > typicalWidth * 1.60) return null
    return decodeSevenSegmentDigit(mask, imageWidth, c)
}
