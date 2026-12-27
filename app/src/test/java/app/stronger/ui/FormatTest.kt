package app.stronger.ui

import app.stronger.data.DistanceUnit
import org.junit.Assert.assertEquals
import org.junit.Test

class FormatTest {
    @Test fun roundingKeepsTheZerosOfWholeNumbers() {
        assertEquals(listOf("100", "1200", "0", "130", "10000"), listOf(100.4, 1199.6, 0.4, 129.6, 9999.7).map(::formatCompact))
        assertEquals("12.4k", formatCompact(12_400.0))
        assertEquals(listOf("100", "62.5", "0.25", "100"), listOf(100.0, 62.5, 0.25, 99.999).map { it.clean() })
    }

    @Test fun distancesAreKeptInKmAndShownInTheChosenUnit() {
        try {
            assertEquals("5 km", formatDistance(5.0))
            distanceUnit = DistanceUnit.MI
            assertEquals("3.11 mi", formatDistance(5.0))
            assertEquals("26.2 mi", formatDistance(42.195, 1))
            assertEquals("what's typed reads back the same", "3.1", formatDistanceNumber(DistanceUnit.MI.toKm(3.1)))
        } finally {
            distanceUnit = DistanceUnit.KM
        }
    }
}
