package io.github.makolay322.prayer.ui

import android.content.Context
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Surface
import android.view.WindowManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.makolay322.core.ui.components.KolayCard
import io.github.makolay322.core.ui.components.KolayEmptyState
import io.github.makolay322.core.ui.icons.KolayIcons
import io.github.makolay322.core.ui.theme.KolayThemeTokens
import io.github.makolay322.prayer.R
import io.github.makolay322.prayer.data.Place
import io.github.makolay322.prayer.domain.Qibla
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

data class CompassReading(
    /** Degrees from true north the top of the phone points to; null until the sensor reports. */
    val heading: Float?,
    val needsCalibration: Boolean = false,
    val available: Boolean = true,
)

@Composable
fun QiblaScreen(place: Place?, onBack: () -> Unit, onChooseLocation: () -> Unit, modifier: Modifier = Modifier) {
    if (place == null) {
        Page(title = stringResource(R.string.qibla_title), modifier = modifier, onBack = onBack) {
            KolayEmptyState(
                icon = KolayIcons.Pin,
                title = stringResource(R.string.location_needed_title),
                message = stringResource(R.string.location_needed_body),
                actionLabel = stringResource(R.string.location_choose_city),
                onAction = onChooseLocation,
            )
        }
        return
    }
    val declination = remember(place) {
        GeomagneticField(place.lat.toFloat(), place.lon.toFloat(), 0f, System.currentTimeMillis()).declination
    }
    val reading = rememberCompass(declination)
    QiblaContent(place, declination, reading, onBack, modifier)
}

/** Heading from the rotation-vector sensor (or accelerometer + magnetometer), only while the screen is resumed. */
@Composable
private fun rememberCompass(declination: Float): CompassReading {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val manager = remember { context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager }
    val rotation = remember { manager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) }
    val accelerometer = remember { manager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) }
    val magnetometer = remember { manager?.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD) }
    val available = rotation != null || (accelerometer != null && magnetometer != null)
    var heading by remember { mutableStateOf<Float?>(null) }
    var accuracy by remember { mutableFloatStateOf(SensorManager.SENSOR_STATUS_ACCURACY_HIGH.toFloat()) }

    DisposableEffect(owner, declination) {
        val gravity = FloatArray(3)
        val magnetic = FloatArray(3)
        var haveGravity = false
        var haveMagnetic = false
        val raw = FloatArray(9)
        val remapped = FloatArray(9)
        val orientation = FloatArray(3)
        var sx = 0.0
        var sy = 0.0
        val listener = object : SensorEventListener {
            override fun onAccuracyChanged(sensor: Sensor, value: Int) {
                if (sensor.type == Sensor.TYPE_MAGNETIC_FIELD) accuracy = value.toFloat()
            }

            override fun onSensorChanged(event: SensorEvent) {
                val type = event.sensor.type
                if (type == Sensor.TYPE_ROTATION_VECTOR) {
                    SensorManager.getRotationMatrixFromVector(raw, event.values)
                } else if (rotation == null) {
                    if (type == Sensor.TYPE_ACCELEROMETER) {
                        event.values.copyInto(gravity, 0, 0, 3)
                        haveGravity = true
                    } else {
                        event.values.copyInto(magnetic, 0, 0, 3)
                        haveMagnetic = true
                    }
                    if (!haveGravity || !haveMagnetic || !SensorManager.getRotationMatrix(raw, null, gravity, magnetic)) return
                } else {
                    return // magnetometer alongside the rotation vector: accuracy reports only
                }
                val (x, y) = when (displayRotation(context)) {
                    Surface.ROTATION_90 -> SensorManager.AXIS_Y to SensorManager.AXIS_MINUS_X
                    Surface.ROTATION_180 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Y
                    Surface.ROTATION_270 -> SensorManager.AXIS_MINUS_Y to SensorManager.AXIS_X
                    else -> SensorManager.AXIS_X to SensorManager.AXIS_Y
                }
                SensorManager.remapCoordinateSystem(raw, x, y, remapped)
                SensorManager.getOrientation(remapped, orientation)
                val degrees = Qibla.norm(Math.toDegrees(orientation[0].toDouble()) + declination)
                val hx = cos(Math.toRadians(degrees))
                val hy = sin(Math.toRadians(degrees))
                // Low-pass on the unit vector avoids the jump between 359 and 0.
                if (sx == 0.0 && sy == 0.0) {
                    sx = hx
                    sy = hy
                } else {
                    sx += (hx - sx) * 0.18
                    sy += (hy - sy) * 0.18
                }
                heading = Qibla.norm(Math.toDegrees(atan2(sy, sx))).toFloat()
            }
        }

        fun start() {
            val sm = manager ?: return
            if (rotation != null) {
                sm.registerListener(listener, rotation, SensorManager.SENSOR_DELAY_UI)
                magnetometer?.let { sm.registerListener(listener, it, SensorManager.SENSOR_DELAY_NORMAL) }
            } else if (accelerometer != null && magnetometer != null) {
                sm.registerListener(listener, accelerometer, SensorManager.SENSOR_DELAY_UI)
                sm.registerListener(listener, magnetometer, SensorManager.SENSOR_DELAY_UI)
            }
        }

        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) start()
            if (event == Lifecycle.Event.ON_PAUSE) manager?.unregisterListener(listener)
        }
        owner.lifecycle.addObserver(observer)
        onDispose {
            owner.lifecycle.removeObserver(observer)
            manager?.unregisterListener(listener)
        }
    }

    return CompassReading(
        heading = heading,
        needsCalibration = accuracy < SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM,
        available = available,
    )
}

@Suppress("DEPRECATION")
private fun displayRotation(context: Context): Int =
    (context.getSystemService(Context.WINDOW_SERVICE) as WindowManager).defaultDisplay.rotation

@Composable
fun QiblaContent(
    place: Place,
    declination: Float,
    reading: CompassReading,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val k = KolayThemeTokens.colors
    val locale = currentLocale()
    val haptic = LocalHapticFeedback.current
    val bearing = Qibla.bearing(place.lat, place.lon)
    val turn = reading.heading?.let { Qibla.turn(it.toDouble(), bearing) }
    val aligned = turn != null && abs(turn) <= 3
    DisposableEffect(aligned) {
        if (aligned) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        onDispose { }
    }
    val status = when {
        !reading.available -> stringResource(R.string.qibla_no_sensor, bearing.roundToInt())
        turn == null -> stringResource(R.string.qibla_starting)
        aligned -> stringResource(R.string.qibla_aligned)
        turn > 0 -> stringResource(R.string.qibla_turn_right, abs(turn).roundToInt())
        else -> stringResource(R.string.qibla_turn_left, abs(turn).roundToInt())
    }

    Page(title = stringResource(R.string.qibla_title), modifier = modifier, onBack = onBack) {
        KolayCard {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                // The dial turns with the phone; the fixed mark on top is where the phone points.
                val heading = reading.heading ?: 0f
                val ring = k.surface2
                val ink = k.ink3
                val north = k.ink
                val target = if (aligned) k.ok else k.accent
                val pointer = k.primary
                Canvas(
                    Modifier
                        .widthIn(max = 320.dp)
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .semantics { contentDescription = status },
                ) {
                    val r = size.minDimension / 2f
                    val c = center
                    val body = r * 0.16f
                    drawCircle(ring, radius = r - body, center = c, style = Stroke(body))
                    rotate(-heading, c) {
                        for (i in 0 until 12) {
                            rotate(i * 30f, c) {
                                drawCircle(if (i == 0) north else ink, radius = if (i == 0) body * 0.32f else body * 0.12f, center = Offset(c.x, c.y - r + body))
                            }
                        }
                        rotate(bearing.toFloat(), c) {
                            // A bar from the centre to a square on the ring: the Kaaba.
                            drawRoundRect(target, Offset(c.x - r * 0.035f, c.y - r * 0.62f), Size(r * 0.07f, r * 0.62f))
                            val s = r * 0.26f
                            drawRoundRect(target, Offset(c.x - s / 2, c.y - r + body - s / 2), Size(s, s), CornerRadius(s * 0.18f))
                        }
                    }
                    drawCircle(pointer, radius = r * 0.09f, center = c)
                    val tip = Path().apply {
                        moveTo(c.x - r * 0.09f, 0f)
                        lineTo(c.x + r * 0.09f, 0f)
                        lineTo(c.x, r * 0.12f)
                        close()
                    }
                    drawPath(tip, pointer)
                }
                Text(
                    status,
                    style = MaterialTheme.typography.titleLarge,
                    color = if (aligned) k.ok else k.ink,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 12.dp),
                )
            }
        }
        if (reading.needsCalibration) {
            Notice(stringResource(R.string.qibla_calibrate), icon = KolayIcons.Warning, warning = true)
        }
        KolayCard {
            InfoLine(stringResource(R.string.qibla_bearing), String.format(locale, "%.1f°", bearing))
            InfoLine(stringResource(R.string.qibla_distance), String.format(locale, "%,d km", Qibla.distanceKm(place.lat, place.lon).roundToInt()))
            InfoLine(stringResource(R.string.qibla_declination), String.format(locale, "%+.1f°", declination))
        }
        Notice(stringResource(R.string.qibla_tip))
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    val k = KolayThemeTokens.colors
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyLarge, color = k.ink2, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyLarge, color = k.ink)
    }
}
