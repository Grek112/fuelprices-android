
package com.example.degvielascenas

data class PriceRequestDto(
    val price: Double,
    val latitude: Double?,
    val longitude: Double?,
    val accuracyMeters: Double?,
    val stationId: Long,
    val confirmed: Boolean
)
