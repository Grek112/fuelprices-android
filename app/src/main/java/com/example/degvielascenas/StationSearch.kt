package com.example.degvielascenas

import java.text.Normalizer
import java.util.Locale

private fun normalizeSearch(text: String): String =
    Normalizer.normalize(text, Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "")
        .lowercase(Locale.ROOT)

internal fun matchesStationSearch(station: StationDto, query: String): Boolean {
    val tokens = normalizeSearch(query).trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    val name = normalizeSearch(station.name)
    val address = normalizeSearch(station.address.orEmpty())
    return tokens.all { it in name || it in address }
}
