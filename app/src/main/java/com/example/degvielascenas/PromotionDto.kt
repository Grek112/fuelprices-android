package com.example.degvielascenas

data class PromotionDto(
    val id: Long,
    val brand: String,
    val title: String,
    val description: String?,
    val category: String,
    val validUntil: String?,
    val imageName: String?,
    val active: Boolean,
    val stationId: Long? = null,
    val stationName: String? = null,
    val stationAddress: String? = null,
    val stationIds: List<Long>? = null
)

internal fun PromotionDto.scopedStationIds(): Set<Long> =
    (stationIds ?: listOfNotNull(stationId)).toSet()
