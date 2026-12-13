package app.kolay.fit.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.makolay322.core.ui.icons.KolayIcon
import io.github.makolay322.core.ui.icons.KolayIcons
import app.kolay.fit.domain.NutritionTargets
import app.kolay.fit.domain.StatsCalculator
import app.kolay.fit.model.AppState
import app.kolay.fit.ui.components.FitCard
import app.kolay.fit.ui.components.ProgressRingCanvas
import app.kolay.fit.ui.components.SelectableChip
import app.kolay.fit.ui.components.WeeklyBarChart
import app.kolay.fit.ui.i18n.LocalLang
import app.kolay.fit.ui.i18n.LocalStrings
import app.kolay.fit.ui.theme.LocalFitColors
import app.kolay.fit.ui.theme.tabular
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

@Composable
fun NutritionScreen(
    state: AppState,
    targets: NutritionTargets,
    todayIso: String,
    onAddEntry: (Int, Int, String) -> Unit,
    onDeleteEntry: (String) -> Unit,
    onUpdateTargets: (Int?, Int?) -> Unit
) {
    val s = LocalStrings.current
    val lang = LocalLang.current
    val colors = LocalFitColors.current

    var calInput by remember { mutableStateOf("") }
    var proteinInput by remember { mutableStateOf("") }
    var noteInput by remember { mutableStateOf("") }
    var autoKcalFromProtein by remember { mutableStateOf(false) }
    var chartMode by remember { mutableIntStateOf(0) } // 0 = calories, 1 = protein
    var chartDays by remember { mutableIntStateOf(7) }  // 7 or 30
    var showEditTargets by remember { mutableStateOf(false) }

    val todayEntries = remember(state.calorieEntries, todayIso) {
        state.calorieEntries.filter { it.dateIso == todayIso }.sortedByDescending { it.timestampEpochMs }
    }
    val todayCal = todayEntries.sumOf { it.calories }
    val todayPro = todayEntries.sumOf { it.proteinGrams }

    val calDiff = targets.calorieTarget - todayCal
    val proDiff = targets.proteinGrams - todayPro

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .imePadding(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(s.nutritionTitle, style = MaterialTheme.typography.headlineSmall, color = colors.ink)
        }

        // Dual Hero Progress Rings
        item {
            FitCard(highlighted = true) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        ProgressRingCanvas(
                            progress = todayCal.toFloat() / targets.calorieTarget.coerceAtLeast(1),
                            ringColor = if (calDiff >= 0) colors.accent else colors.warn,
                            trackColor = colors.well,
                            centerTitle = "$todayCal",
                            centerSubtitle = "/ ${targets.calorieTarget}",
                            size = 122.dp,
                            strokeWidth = 10.dp
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(s.caloriesLabel, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                        Text(
                            text = if (calDiff >= 0) "${s.remainingLabel}: $calDiff kcal" else "${s.overTargetLabel}: ${-calDiff} kcal",
                            style = MaterialTheme.typography.bodySmall.tabular(),
                            color = if (calDiff >= 0) colors.ink2 else colors.warn
                        )
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        ProgressRingCanvas(
                            progress = todayPro.toFloat() / targets.proteinGrams.coerceAtLeast(1),
                            ringColor = colors.ok,
                            trackColor = colors.well,
                            centerTitle = "${todayPro}g",
                            centerSubtitle = "/ ${targets.proteinGrams}g",
                            size = 122.dp,
                            strokeWidth = 10.dp
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(s.proteinLabel, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                        Text(
                            text = if (proDiff > 0) "${s.remainingLabel}: ${proDiff}g" else s.targetMetLabel,
                            style = MaterialTheme.typography.bodySmall.tabular(),
                            color = if (proDiff > 0) colors.ink2 else colors.ok
                        )
                    }
                }
            }
        }

        // Flexible Quick Add (No forced multiples of 25!)
        item {
            FitCard {
                Text(s.quickAddTitle, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                Spacer(Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(50, 100, 250, 500).forEach { kcal ->
                        SelectableChip(
                            label = "+$kcal",
                            selected = false,
                            onClick = { onAddEntry(kcal, 0, "") },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(5, 10, 15, 20, 30).forEach { g ->
                        SelectableChip(
                            label = "+${g}g",
                            selected = false,
                            onClick = {
                                val kcal = if (autoKcalFromProtein) g * 4 else 0
                                onAddEntry(kcal, g, "")
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = calInput,
                        onValueChange = { v -> calInput = v.filter { it.isDigit() }.take(4) },
                        label = { Text(s.customCaloriesHint) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = proteinInput,
                        onValueChange = { v -> proteinInput = v.filter { it.isDigit() }.take(3) },
                        label = { Text(s.customProteinHint) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = s.autoKcalFromProteinToggle,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.ink2,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = autoKcalFromProtein,
                        onCheckedChange = { autoKcalFromProtein = it }
                    )
                }
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = noteInput,
                        onValueChange = { if (it.length <= 40) noteInput = it },
                        placeholder = { Text(s.optionalNoteHint) },
                        singleLine = true,
                        modifier = Modifier.weight(1.4f)
                    )
                    Button(
                        onClick = {
                            val rawCal = calInput.toIntOrNull() ?: 0
                            val pro = proteinInput.toIntOrNull() ?: 0
                            val finalCal = if (rawCal == 0 && autoKcalFromProtein && pro > 0) pro * 4 else rawCal
                            if (finalCal > 0 || pro > 0) {
                                onAddEntry(finalCal, pro, noteInput)
                                calInput = ""
                                proteinInput = ""
                                noteInput = ""
                            }
                        },
                        modifier = Modifier.height(54.dp),
                        shape = RoundedCornerShape(colors.buttonRadius),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.accent,
                            contentColor = colors.onAccent
                        )
                    ) {
                        Text(s.addEntryBtn, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Today's Entries
        item {
            FitCard {
                Text(s.todaysEntriesTitle, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                Spacer(Modifier.height(8.dp))
                if (todayEntries.isEmpty()) {
                    Text(s.noEntriesToday, style = MaterialTheme.typography.bodyMedium, color = colors.ink2)
                }
            }
        }
        items(todayEntries, key = { it.id }) { entry ->
            val timeStr = remember(entry.timestampEpochMs) {
                Instant.ofEpochMilli(entry.timestampEpochMs)
                    .atZone(ZoneId.systemDefault())
                    .toLocalTime()
                    .format(DateTimeFormatter.ofPattern("HH:mm"))
            }
            FitCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        val parts = buildList {
                            if (entry.calories > 0) add("${entry.calories} kcal")
                            if (entry.proteinGrams > 0) add("${entry.proteinGrams}g protein")
                        }.joinToString(" · ")
                        Text(parts, style = MaterialTheme.typography.titleMedium.tabular(), color = colors.ink)
                        val meta = if (entry.note.isNotBlank()) "$timeStr · ${entry.note}" else timeStr
                        Text(meta, style = MaterialTheme.typography.bodySmall, color = colors.ink2)
                    }
                    IconButton(onClick = { onDeleteEntry(entry.id) }) {
                        KolayIcon(
                            spec = KolayIcons.Delete,
                            contentDescription = s.cdDeleteEntry,
                            size = 20.dp,
                            tint = colors.ink3
                        )
                    }
                }
            }
        }

        // 7-Day / 30-Day History Chart
        item {
            val series = remember(state.calorieEntries, chartDays, chartMode, todayIso, lang) {
                StatsCalculator.nutritionSeries(
                    state = state,
                    days = chartDays,
                    proteinMode = chartMode == 1,
                    todayIso = todayIso,
                    lang = lang
                )
            }
            val nonZero = series.filter { it.second > 0 }
            val avg = if (nonZero.isEmpty()) 0 else (nonZero.sumOf { it.second }.toFloat() / nonZero.size).roundToInt()

            FitCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(s.weeklyHistoryTitle, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                        Text(
                            text = "${s.periodAvgLabel}: $avg ${if (chartMode == 0) "kcal" else "g"}",
                            style = MaterialTheme.typography.bodySmall.tabular(),
                            color = colors.ink2
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        SelectableChip(label = "7G", selected = chartDays == 7, onClick = { chartDays = 7 })
                        SelectableChip(label = "30G", selected = chartDays == 30, onClick = { chartDays = 30 })
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SelectableChip(label = "kcal", selected = chartMode == 0, onClick = { chartMode = 0 }, modifier = Modifier.weight(1f))
                    SelectableChip(label = "Protein", selected = chartMode == 1, onClick = { chartMode = 1 }, modifier = Modifier.weight(1f))
                }
                Spacer(Modifier.height(12.dp))
                WeeklyBarChart(
                    values = series,
                    targetValue = if (chartMode == 0) targets.calorieTarget else targets.proteinGrams,
                    barColor = if (chartMode == 0) colors.accent else colors.ok
                )
            }
        }

        // Daily Needs Breakdown
        item {
            FitCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(s.dailyNeedsTitle, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                    TextButton(onClick = { showEditTargets = true }) {
                        KolayIcon(KolayIcons.Edit, contentDescription = null, size = 16.dp, tint = colors.accent)
                        Spacer(Modifier.width(4.dp))
                        Text(s.editTargetsBtn)
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(s.bmrLabel, style = MaterialTheme.typography.bodyMedium, color = colors.ink2)
                    Text("${targets.bmr} kcal", style = MaterialTheme.typography.bodyMedium.tabular(), color = colors.ink)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(s.tdeeLabel, style = MaterialTheme.typography.bodyMedium, color = colors.ink2)
                    Text("${targets.tdee} kcal", style = MaterialTheme.typography.bodyMedium.tabular(), color = colors.ink)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(s.bmiLabel, style = MaterialTheme.typography.bodyMedium, color = colors.ink2)
                    Text(
                        "%.1f (%s)".format(targets.bmi, targets.bmiCategory.text(lang)),
                        style = MaterialTheme.typography.bodyMedium.tabular(),
                        color = colors.ink
                    )
                }
                if (targets.isCalorieCustom || targets.isProteinCustom) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = s.customOverrideBadge,
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.info,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(colors.well)
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }

    if (showEditTargets) {
        var editCal by remember { mutableStateOf(targets.calorieTarget.toString()) }
        var editPro by remember { mutableStateOf(targets.proteinGrams.toString()) }

        AlertDialog(
            onDismissRequest = { showEditTargets = false },
            containerColor = colors.surface,
            title = { Text(s.editTargetsBtn, color = colors.ink) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = editCal,
                        onValueChange = { editCal = it.filter { ch -> ch.isDigit() }.take(4) },
                        label = { Text(s.customCaloriesHint) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = editPro,
                        onValueChange = { editPro = it.filter { ch -> ch.isDigit() }.take(3) },
                        label = { Text(s.customProteinHint) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true
                    )
                    OutlinedButton(
                        onClick = {
                            onUpdateTargets(null, null)
                            showEditTargets = false
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(s.autoTargetsBtn)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onUpdateTargets(editCal.toIntOrNull(), editPro.toIntOrNull())
                    showEditTargets = false
                }) {
                    Text(s.saveBtn, color = colors.accent)
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditTargets = false }) {
                    Text(s.cancelBtn, color = colors.ink2)
                }
            }
        )
    }
}
