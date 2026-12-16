package com.example.degvielascenas

import org.junit.Assert.*
import org.junit.Test

class StationSearchTest {
    private val station = StationDto(10, "Straujupīte Deglava", "Straujupīte", "Jenotu iela 19, Rīga", 56.9, 24.1)

    @Test fun emptyQueryMatches() { assertTrue(matchesStationSearch(station, "  ")) }
    @Test fun ignoresCaseAndDiacritics() { assertTrue(matchesStationSearch(station, "STRAUJUPITE")) }
    @Test fun findsAddress() { assertTrue(matchesStationSearch(station, "jenotu 19 riga")) }
    @Test fun matchesAllWords() { assertFalse(matchesStationSearch(station, "Deglava 999")) }
    @Test fun missingAddressIsSafe() { assertFalse(matchesStationSearch(station.copy(address = null), "Jenotu")) }
}
