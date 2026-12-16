package com.example.degvielascenas

import org.junit.Assert.*
import org.junit.Test

class PriceInputValidationTest {
    @Test fun acceptsValidPrices() {
        for (text in listOf("0.300", "5.000", "1,644", "1", " 1.65 "))
            assertNotNull(text, parseFuelPrice(text))
    }
    @Test fun rejectsInvalidPrices() {
        for (text in listOf("0.299", "5.001", "1.1234", "1.6000", "NaN", "Infinity", "1e0", "-1", "", "1,2.3"))
            assertNull(text, parseFuelPrice(text))
    }
}
