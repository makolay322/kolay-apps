package io.github.makolay322.prayer

import io.github.makolay322.prayer.domain.Qibla
import org.junit.Assert.assertEquals
import org.junit.Test

class QiblaTest {
    @Test
    fun istanbulBearingIsAboutOneFiftyTwoDegrees() {
        assertEquals(151.6, Qibla.bearing(41.0082, 28.9784), 1.5)
    }

    @Test
    fun londonBearingIsAboutOneTwentyOne() {
        assertEquals(118.9, Qibla.bearing(51.5074, -0.1278), 1.5)
    }

    @Test
    fun newYorkBearingIsAboutFiftyEight() {
        assertEquals(58.5, Qibla.bearing(40.7128, -74.0060), 1.5)
    }

    @Test
    fun jakartaBearingIsAboutNinetyThree() {
        assertEquals(295.0, Qibla.bearing(-6.2088, 106.8456), 1.5)
    }

    @Test
    fun distanceIstanbulToMecca() {
        assertEquals(2_405.0, Qibla.distanceKm(41.0082, 28.9784), 40.0)
    }

    @Test
    fun normAndTurn() {
        assertEquals(350.0, Qibla.norm(-10.0), 1e-9)
        assertEquals(10.0, Qibla.turn(350.0, 0.0), 1e-9)
        assertEquals(-20.0, Qibla.turn(10.0, 350.0), 1e-9)
        assertEquals(180.0, Math.abs(Qibla.turn(0.0, 180.0)), 1e-9)
    }
}
