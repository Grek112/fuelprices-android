package com.example.degvielascenas

private val pricePattern = Regex("[0-9]+(?:[.,][0-9]{1,3})?")

internal fun parseFuelPrice(input: String): Double? {
    val text = input.trim()
    if (!pricePattern.matches(text)) return null
    return text.replace(',', '.').toDoubleOrNull()?.takeIf {
        it.isFinite() && it in 0.300..5.000
    }
}

internal const val PRICE_INPUT_ERROR = "Ievadiet cenu no 0,300 līdz 5,000 €/l (līdz 3 cipariem aiz komata)."
