package com.example.degvielascenas

import java.time.LocalDateTime
import java.time.Duration
import java.math.BigDecimal
import java.math.RoundingMode

internal data class StatisticsPoint(val id: Long, val time: LocalDateTime, val price: Double)
internal data class PriceStatistics(
    val points: List<StatisticsPoint>,
    val minimum: Double,
    val average: Double,
    val maximum: Double
) {
    // Use elapsed time rather than the index of the observation on the horizontal axis.
    fun xFraction(point: StatisticsPoint): Double {
        val first = points.first().time
        val span = Duration.between(first, points.last().time).toMillis()
        return if (span <= 0L) 0.5 else
            (Duration.between(first, point.time).toMillis().toDouble() / span).coerceIn(0.0, 1.0)
    }
}

internal fun calculatePriceStatistics(history: List<PriceHistoryDto>, stationId: Long, fuelId: Long): PriceStatistics? {
    val points = history.asSequence()
        .filter { it.stationFuel.id == fuelId && it.stationFuel.station.id == stationId }
        .map { StatisticsPoint(it.id, LocalDateTime.parse(it.recordedAt), it.price) }
        .sortedWith(compareBy<StatisticsPoint> { it.time }.thenBy { it.id })
        .toList()
    if (points.isEmpty()) return null
    val average = points.fold(BigDecimal.ZERO) { sum, point -> sum.add(BigDecimal.valueOf(point.price)) }
        .divide(BigDecimal.valueOf(points.size.toLong()), 3, RoundingMode.HALF_UP).toDouble()
    return PriceStatistics(points, points.minOf { it.price }, average, points.maxOf { it.price })
}
