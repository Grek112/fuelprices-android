package com.example.degvielascenas

data class StationDto(
    val id: Long,
    val name: String,
    val brand: String?,
    val address: String?,
    val latitude: Double,
    val longitude: Double
)