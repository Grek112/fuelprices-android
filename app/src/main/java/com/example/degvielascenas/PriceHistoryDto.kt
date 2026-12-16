package com.example.degvielascenas

data class PriceHistoryDto(
    val id: Long,
    val price: Double,
    val recordedAt: String,
    val stationFuel: StationFuelDto,
    val demo: Boolean = false
)