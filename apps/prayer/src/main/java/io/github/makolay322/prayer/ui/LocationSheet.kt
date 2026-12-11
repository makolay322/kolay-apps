package io.github.makolay322.prayer.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.makolay322.core.ui.components.KolayTextField
import io.github.makolay322.core.ui.components.KolayTonalButton
import io.github.makolay322.core.ui.icons.KolayIcons
import io.github.makolay322.core.ui.theme.KolayThemeTokens
import io.github.makolay322.prayer.R
import io.github.makolay322.prayer.data.AssetData
import io.github.makolay322.prayer.data.Place
import io.github.makolay322.prayer.domain.Cities
import io.github.makolay322.prayer.domain.City
import java.util.Locale

/** Device position, offline city search, or typed coordinates. */
@Composable
fun LocationSheet(
    locating: Boolean,
    onUseMine: () -> Unit,
    onPick: (Place) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val locale = currentLocale()
    val k = KolayThemeTokens.colors
    var query by remember { mutableStateOf("") }
    var manual by remember { mutableStateOf(false) }
    var lat by remember { mutableStateOf("") }
    var lon by remember { mutableStateOf("") }
    val cities by produceState(emptyList<City>()) { value = AssetData.cities(context) }
    val results = remember(cities, query) { Cities.search(cities, query, limit = 20) }

    ChoiceSheet(stringResource(R.string.location_title), onDismiss) {
        KolayTonalButton(
            text = stringResource(if (locating) R.string.location_searching else R.string.location_use_mine),
            icon = KolayIcons.Pin,
            enabled = !locating,
            onClick = onUseMine,
            modifier = Modifier.fillMaxWidth(),
        )
        KolayTonalButton(
            text = stringResource(R.string.location_manual),
            icon = KolayIcons.Edit,
            onClick = { manual = !manual },
            modifier = Modifier.fillMaxWidth(),
        )
        if (manual) {
            KolayTextField(lat, { lat = it }, label = stringResource(R.string.location_latitude), placeholder = "41.01")
            KolayTextField(lon, { lon = it }, label = stringResource(R.string.location_longitude), placeholder = "28.98")
            val a = parseCoordinate(lat, 90.0)
            val o = parseCoordinate(lon, 180.0)
            KolayTonalButton(
                text = stringResource(R.string.action_save),
                enabled = a != null && o != null,
                onClick = { if (a != null && o != null) onPick(Place(a, o)) },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        KolayTextField(query, { query = it }, label = stringResource(R.string.location_search_city))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (cities.isNotEmpty() && results.isEmpty()) {
                Text(stringResource(R.string.location_no_match), style = MaterialTheme.typography.bodyMedium, color = k.ink3)
            }
            results.forEach { city ->
                val name = city.displayName(locale.language)
                ChoiceRow(
                    label = name,
                    detail = Locale("", city.country).getDisplayCountry(locale),
                    selected = false,
                    onClick = { onPick(Place(city.lat, city.lon, name, city.country, city.zone)) },
                )
            }
        }
    }
}

/** Accepts a decimal comma and non-Latin digits. */
fun parseCoordinate(text: String, limit: Double): Double? {
    val ascii = text.trim().map { ch ->
        when {
            ch.isDigit() -> Character.digit(ch, 10).toString()
            ch == ',' || ch == '٫' -> "."
            else -> ch.toString()
        }
    }.joinToString("")
    return ascii.toDoubleOrNull()?.takeIf { it >= -limit && it <= limit }
}
