package com.example.degvielascenas

import org.junit.Assert.*
import org.junit.Test

class PriceStatisticsTest {
    private val station = StationDto(10, "Station", "Brand", null, 56.0, 24.0)
    private val fuel = StationFuelDto(100, "95", station, FuelTypeDto(1, "PETROL_95", "95"))
    private fun point(id: Long, value: Double, time: String, offer: StationFuelDto = fuel) =
        PriceHistoryDto(id, value, time, offer)

    @Test fun filtersOtherFuelsAndStationsAndSortsByTime() {
        val history = listOf(
            point(3, 1.8, "2026-12-10T12:00:00"),
            point(4, 4.0, "2026-12-10T12:00:00", fuel.copy(id = 101)),
            point(5, 4.5, "2026-12-10T12:00:00", fuel.copy(station = station.copy(id = 11))),
            point(1, 1.5, "2026-12-08T12:00:00"),
            point(2, 1.6, "2026-12-09T00:00:00")
        )
        val result = calculatePriceStatistics(history, 10, 100)!!
        assertEquals(listOf(1L, 2L, 3L), result.points.map { it.id })
        assertEquals(1.5, result.minimum, 0.00001)
        assertEquals(1.633, result.average, 0.00001)
        assertEquals(1.8, result.maximum, 0.00001)
        assertEquals(0.25, result.xFraction(result.points[1]), 0.00001)
    }

    @Test fun noHistoryReturnsNoStatistics() {
        assertNull(calculatePriceStatistics(emptyList(), 10, 100))
        assertNull(calculatePriceStatistics(listOf(point(1, 1.5, "2026-12-08T12:00:00")), 10, 101))
    }

    @Test fun singlePointIsNotInventedIntoALine() {
        val result = calculatePriceStatistics(listOf(point(1, 1.567, "2026-12-08T12:00:00")), 10, 100)!!
        assertEquals(1.567, result.minimum, 0.00001)
        assertEquals(result.minimum, result.average, 0.00001)
        assertEquals(result.minimum, result.maximum, 0.00001)
        assertEquals(0.5, result.xFraction(result.points.single()), 0.00001)
    }

    @Test fun sameTimestampUsesStableOrderAndNoDivisionByZero() {
        val result = calculatePriceStatistics(listOf(
            point(2, 1.501, "2026-12-08T12:00:00"),
            point(1, 1.500, "2026-12-08T12:00:00")
        ), 10, 100)!!
        assertEquals(listOf(1L, 2L), result.points.map { it.id })
        assertEquals(1.501, result.average, 0.00001)
        assertEquals(0.5, result.xFraction(result.points.first()), 0.00001)
    }
}
