package io.github.makolay322.prayer.domain

import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Great-circle direction and distance to the Kaaba. */
object Qibla {
    const val KAABA_LAT = 21.422487
    const val KAABA_LON = 39.826206
    private const val EARTH_KM = 6371.0088

    /** Initial bearing from (lat, lon) to the Kaaba, degrees clockwise from true north, in [0, 360). */
    fun bearing(lat: Double, lon: Double): Double {
        val p1 = Math.toRadians(lat)
        val p2 = Math.toRadians(KAABA_LAT)
        val dl = Math.toRadians(KAABA_LON - lon)
        val y = sin(dl) * cos(p2)
        val x = cos(p1) * sin(p2) - sin(p1) * cos(p2) * cos(dl)
        return norm(Math.toDegrees(atan2(y, x)))
    }

    fun distanceKm(lat: Double, lon: Double): Double {
        val p1 = Math.toRadians(lat)
        val p2 = Math.toRadians(KAABA_LAT)
        val dp = p2 - p1
        val dl = Math.toRadians(KAABA_LON - lon)
        val a = sin(dp / 2) * sin(dp / 2) + cos(p1) * cos(p2) * sin(dl / 2) * sin(dl / 2)
        return 2 * EARTH_KM * asin(min(1.0, sqrt(a)))
    }

    fun norm(deg: Double): Double {
        val d = deg % 360
        return if (d < 0) d + 360 else d
    }

    /** Signed smallest turn from [from] to [to]; positive means clockwise (turn right). */
    fun turn(from: Double, to: Double): Double {
        val d = norm(to - from)
        return if (d > 180) d - 360 else d
    }
}
