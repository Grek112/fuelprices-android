package com.example.degvielascenas

data class PromotionDto(
    val id: Long,
    val brand: String,
    val title: String,
    val description: String?,
    val category: String,
    val validUntil: String?,
    val imageName: String?,
    val active: Boolean
)