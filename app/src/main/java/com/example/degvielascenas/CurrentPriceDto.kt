package com.example.degvielascenas

data class CurrentPriceDto(
    val id: Long,
    val price: Double,
    val stationFuel: StationFuelDto,
    val updatedAt: String,
    val demo: Boolean = false
)

data class StationFuelDto(
    val id: Long,
    val displayName: String,
    val station: StationDto,
    val fuelType: FuelTypeDto
)

data class FuelTypeDto(
    val id: Long,
    val code: String,
    val name: String
)