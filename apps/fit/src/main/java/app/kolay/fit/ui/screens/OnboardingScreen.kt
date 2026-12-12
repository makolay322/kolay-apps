package app.kolay.fit.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.dp
import app.kolay.fit.domain.NutritionCalculator
import app.kolay.fit.model.ActivityLevel
import app.kolay.fit.model.AppLanguage
import app.kolay.fit.model.AppThemeMode
import app.kolay.fit.model.Equipment
import app.kolay.fit.model.FitnessGoal
import app.kolay.fit.model.FocusArea
import app.kolay.fit.model.Gender
import app.kolay.fit.model.InjuryZone
import app.kolay.fit.model.IntensityLevel
import app.kolay.fit.model.UserProfile
import app.kolay.fit.ui.components.FitCard
import app.kolay.fit.ui.components.LanguagePill
import app.kolay.fit.ui.components.SelectableChip
import app.kolay.fit.ui.components.StreakFlameVisual
import app.kolay.fit.ui.components.ThemeSelectorRow
import app.kolay.fit.ui.i18n.LocalLang
import app.kolay.fit.ui.i18n.LocalStrings
import app.kolay.fit.ui.i18n.label
import app.kolay.fit.ui.theme.LocalFitColors
import app.kolay.fit.ui.theme.tabular
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingScreen(
    initialProfile: UserProfile,
    currentLang: AppLanguage,
    currentTheme: AppThemeMode,
    onLanguageChange: (AppLanguage) -> Unit,
    onThemeChange: (AppThemeMode) -> Unit,
    onComplete: (UserProfile) -> Unit
) {
    val s = LocalStrings.current
    val lang = LocalLang.current
    val colors = LocalFitColors.current

    var step by remember { mutableIntStateOf(0) }
    var draft by remember { mutableStateOf(initialProfile) }
    val scroll = rememberScrollState()

    val targets = remember(draft) { NutritionCalculator.calculateTargets(draft) }
    val totalSteps = 5

    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .imePadding()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                StreakFlameVisual(active = true, size = 28.dp)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = s.appName,
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.ink
                )
            }
            LanguagePill(current = currentLang, onSelect = onLanguageChange)
        }

        Spacer(Modifier.height(12.dp))
        LinearProgressIndicator(
            progress = { (step + 1) / totalSteps.toFloat() },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(999.dp)),
            color = colors.accent,
            trackColor = colors.well
        )
        Spacer(Modifier.height(16.dp))

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(scroll),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            when (step) {
                0 -> {
                    Text(s.onboardWelcomeTitle, style = MaterialTheme.typography.headlineMedium, color = colors.ink)
                    Text(s.onboardWelcomeSubtitle, style = MaterialTheme.typography.bodyLarge, color = colors.ink2)

                    FitCard {
                        Text(s.appearanceSection, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                        Spacer(Modifier.height(10.dp))
                        ThemeSelectorRow(current = currentTheme, onSelect = onThemeChange)
                    }

                    FitCard {
                        Text(s.nameOptionalLabel, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = draft.name,
                            onValueChange = { if (it.length <= 28) draft = draft.copy(name = it) },
                            placeholder = { Text(s.namePlaceholder) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                1 -> {
                    Text(s.onboardStepBody, style = MaterialTheme.typography.headlineMedium, color = colors.ink)
                    Text(s.onboardStepBodySub, style = MaterialTheme.typography.bodyMedium, color = colors.ink2)

                    FitCard {
                        Text(s.genderLabel, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Gender.entries.forEach { g ->
                                SelectableChip(
                                    label = g.label(lang),
                                    selected = draft.gender == g,
                                    onClick = { draft = draft.copy(gender = g) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        Spacer(Modifier.height(16.dp))
                        LabeledSlider(
                            label = s.ageLabel,
                            valueDisplay = "${draft.age}",
                            value = draft.age.toFloat(),
                            range = 15f..80f,
                            onValueChange = { draft = draft.copy(age = it.roundToInt()) }
                        )

                        Spacer(Modifier.height(8.dp))
                        LabeledSlider(
                            label = s.weightKgLabel,
                            valueDisplay = "${draft.weightKg.roundToInt()} kg",
                            value = draft.weightKg,
                            range = 40f..160f,
                            onValueChange = { draft = draft.copy(weightKg = it.roundToInt().toFloat()) }
                        )

                        Spacer(Modifier.height(8.dp))
                        LabeledSlider(
                            label = s.heightCmLabel,
                            valueDisplay = "${draft.heightCm} cm",
                            value = draft.heightCm.toFloat(),
                            range = 140f..215f,
                            onValueChange = { draft = draft.copy(heightCm = it.roundToInt()) }
                        )
                    }

                    FitCard(highlighted = true) {
                        Text(s.liveEstimateTitle, style = MaterialTheme.typography.titleMedium, color = colors.ink2)
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(
                                    text = "${targets.calorieTarget}",
                                    style = MaterialTheme.typography.headlineMedium.tabular(),
                                    color = colors.accent
                                )
                                Text(s.kcalPerDayUnit, style = MaterialTheme.typography.bodySmall, color = colors.ink2)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "${targets.proteinGrams} g",
                                    style = MaterialTheme.typography.headlineMedium.tabular(),
                                    color = colors.ok
                                )
                                Text(s.proteinPerDayUnit, style = MaterialTheme.typography.bodySmall, color = colors.ink2)
                            }
                        }
                    }
                }

                2 -> {
                    Text(s.onboardStepGoal, style = MaterialTheme.typography.headlineMedium, color = colors.ink)
                    Text(s.onboardStepGoalSub, style = MaterialTheme.typography.bodyMedium, color = colors.ink2)

                    FitCard {
                        Text(s.goalLabel, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                        Spacer(Modifier.height(8.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            FitnessGoal.entries.forEach { g ->
                                SelectableChip(
                                    label = g.label(lang),
                                    selected = draft.goal == g,
                                    onClick = { draft = draft.copy(goal = g) },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }

                    FitCard {
                        Text(s.activityLabel, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                        Spacer(Modifier.height(8.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            ActivityLevel.entries.forEach { act ->
                                SelectableChip(
                                    label = act.label(lang),
                                    selected = draft.activityLevel == act,
                                    onClick = { draft = draft.copy(activityLevel = act) },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }

                    FitCard {
                        Text(s.intensityLabel, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            IntensityLevel.entries.forEach { lvl ->
                                SelectableChip(
                                    label = lvl.label(lang),
                                    selected = draft.experienceLevel == lvl,
                                    onClick = { draft = draft.copy(experienceLevel = lvl) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                3 -> {
                    Text(s.onboardStepEquip, style = MaterialTheme.typography.headlineMedium, color = colors.ink)
                    Text(s.onboardStepEquipSub, style = MaterialTheme.typography.bodyMedium, color = colors.ink2)

                    FitCard {
                        Text(s.equipmentLabel, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                        Spacer(Modifier.height(10.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Equipment.entries.forEach { eq ->
                                val selected = eq in draft.equipment
                                SelectableChip(
                                    label = eq.label(lang),
                                    selected = selected,
                                    onClick = {
                                        val next = draft.equipment.toMutableSet()
                                        if (selected && next.size > 1) {
                                            next.remove(eq)
                                        } else {
                                            next.add(eq)
                                        }
                                        draft = draft.copy(equipment = next)
                                    }
                                )
                            }
                        }
                    }

                    FitCard {
                        Text(s.focusAreasLabel, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                        Spacer(Modifier.height(10.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FocusArea.entries.forEach { focus ->
                                val selected = focus in draft.focusAreas
                                SelectableChip(
                                    label = focus.label(lang),
                                    selected = selected,
                                    onClick = {
                                        val next = draft.focusAreas.toMutableSet()
                                        if (selected && next.size > 1) {
                                            next.remove(focus)
                                        } else {
                                            next.add(focus)
                                        }
                                        draft = draft.copy(focusAreas = next)
                                    }
                                )
                            }
                        }
                    }

                    FitCard {
                        Text(s.injuryZonesLabel, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                        Spacer(Modifier.height(4.dp))
                        Text(s.injuryZonesHint, style = MaterialTheme.typography.bodySmall, color = colors.ink2)
                        Spacer(Modifier.height(10.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            InjuryZone.entries.forEach { zone ->
                                val selected = zone in draft.injuryZones
                                SelectableChip(
                                    label = zone.label(lang),
                                    selected = selected,
                                    onClick = {
                                        val next = draft.injuryZones.toMutableSet()
                                        if (selected) next.remove(zone) else next.add(zone)
                                        draft = draft.copy(injuryZones = next)
                                    }
                                )
                            }
                        }
                    }
                }

                4 -> {
                    Text(s.onboardStepSchedule, style = MaterialTheme.typography.headlineMedium, color = colors.ink)
                    Text(s.onboardStepScheduleSub, style = MaterialTheme.typography.bodyMedium, color = colors.ink2)

                    FitCard {
                        Text(s.daysPerWeekLabel, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            (2..6).forEach { days ->
                                SelectableChip(
                                    label = "$days",
                                    selected = draft.daysPerWeek == days,
                                    onClick = { draft = draft.copy(daysPerWeek = days) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        Spacer(Modifier.height(16.dp))
                        Text(s.sessionDurationLabel, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(15, 30, 45, 60).forEach { min ->
                                SelectableChip(
                                    label = "$min ${s.minutesShort}",
                                    selected = draft.sessionMinutes == min,
                                    onClick = { draft = draft.copy(sessionMinutes = min) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        Spacer(Modifier.height(16.dp))
                        Text(s.programLengthLabel, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                        Spacer(Modifier.height(8.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(4, 8, 12, 0).forEach { wks ->
                                val lbl = if (wks == 0) s.continuousOption else "$wks ${s.weeksOptionSuffix}"
                                SelectableChip(
                                    label = lbl,
                                    selected = draft.programWeeks == wks,
                                    onClick = { draft = draft.copy(programWeeks = wks) }
                                )
                            }
                        }

                        Spacer(Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = s.includeCardioToggle,
                                style = MaterialTheme.typography.bodyLarge,
                                color = colors.ink,
                                modifier = Modifier.weight(1f)
                            )
                            Switch(
                                checked = draft.includeCardio,
                                onCheckedChange = { draft = draft.copy(includeCardio = it) }
                            )
                        }
                    }

                    FitCard(highlighted = true) {
                        Text(s.liveEstimateTitle, style = MaterialTheme.typography.titleMedium, color = colors.ink2)
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                "${targets.calorieTarget} ${s.kcalPerDayUnit}",
                                style = MaterialTheme.typography.titleLarge.tabular(),
                                color = colors.accent
                            )
                            Text(
                                "${targets.proteinGrams}g / ${s.daysUnit}",
                                style = MaterialTheme.typography.titleLarge.tabular(),
                                color = colors.ok
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (step > 0) {
                OutlinedButton(
                    onClick = { step-- },
                    modifier = Modifier.weight(1f).height(50.dp),
                    shape = RoundedCornerShape(colors.buttonRadius)
                ) {
                    Text(s.back)
                }
            }
            Button(
                onClick = {
                    if (step < totalSteps - 1) step++ else onComplete(draft)
                },
                modifier = Modifier.weight(1.6f).height(50.dp),
                shape = RoundedCornerShape(colors.buttonRadius),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.accent,
                    contentColor = colors.onAccent
                )
            ) {
                Text(
                    text = if (step < totalSteps - 1) s.next else s.createMyProgram,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    valueDisplay: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    val colors = LocalFitColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, color = colors.ink)
        Text(
            text = valueDisplay,
            style = MaterialTheme.typography.titleMedium.tabular(),
            color = colors.accent,
            fontWeight = FontWeight.Bold
        )
    }
    Slider(
        value = value,
        onValueChange = onValueChange,
        valueRange = range,
        colors = SliderDefaults.colors(
            thumbColor = colors.accent,
            activeTrackColor = colors.accent,
            inactiveTrackColor = colors.well
        )
    )
}
