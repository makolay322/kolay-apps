package app.kolay.fit.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsRun
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.makolay322.core.ui.icons.KolayIcon
import io.github.makolay322.core.ui.icons.KolayIcons
import app.kolay.fit.data.ExerciseCatalog
import app.kolay.fit.domain.ProgramGenerator
import app.kolay.fit.model.AppState
import app.kolay.fit.model.Exercise
import app.kolay.fit.model.FocusArea
import app.kolay.fit.model.ProgramTemplate
import app.kolay.fit.model.WorkoutDayPlan
import app.kolay.fit.ui.components.FitCard
import app.kolay.fit.ui.components.SelectableChip
import app.kolay.fit.ui.i18n.LocalLang
import app.kolay.fit.ui.i18n.LocalStrings
import app.kolay.fit.ui.i18n.label
import app.kolay.fit.ui.theme.LocalFitColors
import app.kolay.fit.ui.theme.tabular

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkoutsScreen(
    state: AppState,
    templates: List<ProgramTemplate>,
    onStartDay: (WorkoutDayPlan) -> Unit,
    onStartCardio: (Int) -> Unit,
    onSelectTemplate: (String) -> Unit,
    onRegeneratePlan: () -> Unit,
    onToggleExcludeExercise: (String) -> Unit
) {
    val s = LocalStrings.current
    val lang = LocalLang.current
    val colors = LocalFitColors.current

    var selectedTab by remember { mutableIntStateOf(0) }
    var showTemplatesSheet by remember { mutableStateOf(false) }
    var selectedExerciseDetail by remember { mutableStateOf<Exercise?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SelectableChip(
                label = s.tabMyProgram,
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                modifier = Modifier.weight(1f)
            )
            SelectableChip(
                label = s.tabExercises,
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                modifier = Modifier.weight(1f)
            )
        }

        if (selectedTab == 0) {
            ProgramTabContent(
                state = state,
                onStartDay = onStartDay,
                onStartCardio = onStartCardio,
                onOpenTemplates = { showTemplatesSheet = true },
                onRegeneratePlan = onRegeneratePlan,
                onInspectExercise = { selectedExerciseDetail = it }
            )
        } else {
            ExercisesLibraryTab(
                state = state,
                onInspectExercise = { selectedExerciseDetail = it }
            )
        }
    }

    if (showTemplatesSheet) {
        ModalBottomSheet(
            onDismissRequest = { showTemplatesSheet = false },
            containerColor = colors.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(s.programTemplatesTitle, style = MaterialTheme.typography.headlineSmall, color = colors.ink)
                templates.forEach { tpl ->
                    val active = state.activeProgram?.templateKey == tpl.key
                    FitCard(
                        highlighted = active,
                        onClick = {
                            onSelectTemplate(tpl.key)
                            showTemplatesSheet = false
                        }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(tpl.title.text(lang), style = MaterialTheme.typography.titleMedium, color = colors.ink)
                            Text(
                                text = "${tpl.defaultWeeks} ${s.weeksOptionSuffix}",
                                style = MaterialTheme.typography.labelMedium.tabular(),
                                color = colors.accent
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(tpl.description.text(lang), style = MaterialTheme.typography.bodySmall, color = colors.ink2)
                    }
                }
            }
        }
    }

    selectedExerciseDetail?.let { ex ->
        val isExcluded = ex.id in state.profile.excludedExerciseIds
        ModalBottomSheet(
            onDismissRequest = { selectedExerciseDetail = null },
            containerColor = colors.surface
        ) {
            ExerciseDetailSheet(
                exercise = ex,
                isExcluded = isExcluded,
                onToggleExclude = {
                    onToggleExcludeExercise(ex.id)
                },
                onNavigateTo = { targetId ->
                    ExerciseCatalog.findById(targetId)?.let { selectedExerciseDetail = it }
                }
            )
        }
    }
}

@Composable
private fun ProgramTabContent(
    state: AppState,
    onStartDay: (WorkoutDayPlan) -> Unit,
    onStartCardio: (Int) -> Unit,
    onOpenTemplates: () -> Unit,
    onRegeneratePlan: () -> Unit,
    onInspectExercise: (Exercise) -> Unit
) {
    val s = LocalStrings.current
    val lang = LocalLang.current
    val colors = LocalFitColors.current
    val program = state.activeProgram

    var expandedDayIdx by remember { mutableIntStateOf(0) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Standalone Express Cardio / HIIT Launcher
        item {
            FitCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.AutoMirrored.Rounded.DirectionsRun, contentDescription = null, tint = colors.info, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(s.quickCardioSection, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                }
                Spacer(Modifier.height(4.dp))
                Text(s.quickCardioSub, style = MaterialTheme.typography.bodySmall, color = colors.ink2)
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(10, 20, 30).forEach { min ->
                        SelectableChip(
                            label = "$min ${s.minUnit}",
                            selected = false,
                            onClick = { onStartCardio(min) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        if (program != null) {
            item {
                val phase = ProgramGenerator.weekPhaseLabel(program.currentWeek, program.totalWeeks).text(lang)
                val weekDesc = if (program.totalWeeks > 0) {
                    "${s.weekLabel} ${program.currentWeek}/${program.totalWeeks} · $phase"
                } else {
                    "${s.weekLabel} ${program.currentWeek} · $phase"
                }

                FitCard(highlighted = true) {
                    Text(program.title.text(lang), style = MaterialTheme.typography.titleLarge, color = colors.ink)
                    Spacer(Modifier.height(4.dp))
                    Text(weekDesc, style = MaterialTheme.typography.labelLarge, color = colors.accent)
                    Spacer(Modifier.height(4.dp))
                    Text(program.description.text(lang), style = MaterialTheme.typography.bodyMedium, color = colors.ink2)
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = onOpenTemplates,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(colors.buttonRadius)
                        ) {
                            Icon(Icons.Rounded.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(s.changeTemplate, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = onRegeneratePlan,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(colors.buttonRadius)
                        ) {
                            KolayIcon(KolayIcons.Refresh, contentDescription = null, size = 18.dp, tint = colors.accent)
                            Spacer(Modifier.width(4.dp))
                            Text(s.regeneratePlan, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }

            items(program.days, key = { it.dayIndex }) { day ->
                val expanded = expandedDayIdx == day.dayIndex
                val isNext = (program.totalCompletedSessions % program.days.size.coerceAtLeast(1)) == day.dayIndex

                FitCard(
                    highlighted = isNext,
                    onClick = { expandedDayIdx = if (expanded) -1 else day.dayIndex }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(day.title.text(lang), style = MaterialTheme.typography.titleMedium, color = colors.ink)
                            Text(
                                text = "${day.exercises.size} ${s.exercisesCountLabel} · ~${day.estimatedMinutes} ${s.minUnit} · ${day.focusTag.label(lang)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.ink2
                            )
                        }
                        Icon(
                            imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            tint = colors.ink2
                        )
                    }

                    if (expanded) {
                        Spacer(Modifier.height(10.dp))
                        day.exercises.forEach { planned ->
                            val ex = ExerciseCatalog.findById(planned.exerciseId)
                            if (ex != null) {
                                val unit = if (ex.isTimeBased) s.secUnit else s.repsUnit
                                val wt = planned.weightKg?.let { " · ${it.toInt()} kg" } ?: ""
                                val uniTag = if (ex.isUnilateral) " · ${s.unilateralBadge}" else ""
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { onInspectExercise(ex) }
                                        .padding(vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(ex.name.text(lang), style = MaterialTheme.typography.bodyMedium, color = colors.ink)
                                        Text(
                                            text = "${ex.muscleGroup.label(lang)} · ${ex.requiredEquipment.label(lang)}$uniTag",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.ink3
                                        )
                                    }
                                    Text(
                                        text = "${planned.sets}×${planned.repsOrSec} $unit$wt",
                                        style = MaterialTheme.typography.labelLarge.tabular(),
                                        color = colors.accent
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Button(
                            onClick = { onStartDay(day) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(colors.buttonRadius),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.accent,
                                contentColor = colors.onAccent
                            )
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(s.startThisDay, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun ExercisesLibraryTab(
    state: AppState,
    onInspectExercise: (Exercise) -> Unit
) {
    val s = LocalStrings.current
    val lang = LocalLang.current
    val colors = LocalFitColors.current

    var query by remember { mutableStateOf("") }
    var selectedFocus by remember { mutableStateOf<FocusArea?>(null) }
    var onlyOwned by remember { mutableStateOf(false) }

    val allowedEquip = remember(state.profile.equipment) {
        ExerciseCatalog.effectiveEquipment(state.profile.equipment)
    }

    val filtered = remember(query, selectedFocus, onlyOwned, allowedEquip, lang) {
        ExerciseCatalog.allExercises.filter { ex ->
            val matchEquip = !onlyOwned || ex.requiredEquipment in allowedEquip
            val matchFocus = selectedFocus == null || ex.focusArea == selectedFocus
            val q = query.trim().lowercase()
            val matchQuery = q.isEmpty() ||
                ex.name.text(lang).lowercase().contains(q) ||
                ex.muscleGroup.label(lang).lowercase().contains(q)
            matchEquip && matchFocus && matchQuery
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
    ) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text(s.searchExercisesPlaceholder) },
            leadingIcon = { KolayIcon(KolayIcons.Search, contentDescription = null, size = 18.dp, tint = colors.ink3) },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        )
        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SelectableChip(
                label = s.compatibleOnlyFilter,
                selected = onlyOwned,
                onClick = { onlyOwned = !onlyOwned }
            )
            SelectableChip(
                label = s.allFocusFilter,
                selected = selectedFocus == null,
                onClick = { selectedFocus = null }
            )
            FocusArea.entries.forEach { focus ->
                SelectableChip(
                    label = focus.label(lang),
                    selected = selectedFocus == focus,
                    onClick = { selectedFocus = if (selectedFocus == focus) null else focus }
                )
            }
        }
        Spacer(Modifier.height(8.dp))

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(filtered, key = { it.id }) { ex ->
                val isExcluded = ex.id in state.profile.excludedExerciseIds
                FitCard(onClick = { onInspectExercise(ex) }) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(ex.name.text(lang), style = MaterialTheme.typography.titleMedium, color = colors.ink)
                            Spacer(Modifier.height(2.dp))
                            val uniStr = if (ex.isUnilateral) " · ${s.unilateralBadge}" else ""
                            Text(
                                text = "${ex.muscleGroup.label(lang)} · ${ex.requiredEquipment.label(lang)}$uniStr",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.ink2
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (isExcluded) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(colors.danger.copy(alpha = 0.2f))
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = s.excludedBadge,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = colors.danger
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(colors.accentSoft)
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = "${ex.difficultyTier}/5",
                                    style = MaterialTheme.typography.labelMedium.tabular(),
                                    color = colors.accent
                                )
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun ExerciseDetailSheet(
    exercise: Exercise,
    isExcluded: Boolean,
    onToggleExclude: () -> Unit,
    onNavigateTo: (String) -> Unit
) {
    val s = LocalStrings.current
    val lang = LocalLang.current
    val colors = LocalFitColors.current

    val unit = if (exercise.isTimeBased) s.secUnit else s.repsUnit

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(exercise.name.text(lang), style = MaterialTheme.typography.headlineSmall, color = colors.ink)
        Text(
            text = "${exercise.focusArea.label(lang)} · ${exercise.muscleGroup.label(lang)} · ${exercise.requiredEquipment.label(lang)}",
            style = MaterialTheme.typography.labelLarge,
            color = colors.accent
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "${exercise.baseSets}×${exercise.baseRepsOrSec} $unit · ${s.difficultyLabel}: ${exercise.difficultyTier}/5",
                style = MaterialTheme.typography.bodyMedium.tabular(),
                color = colors.ink2
            )
            if (exercise.isUnilateral) {
                Text(
                    text = s.unilateralBadge,
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.info,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(colors.well)
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }

        if (exercise.injuryTags.isNotEmpty()) {
            Text(
                text = exercise.injuryTags.joinToString(" · ") { it.label(lang) },
                style = MaterialTheme.typography.bodySmall,
                color = colors.warn
            )
        }

        FitCard {
            Text(s.formCuesTitle, style = MaterialTheme.typography.titleMedium, color = colors.ink)
            Spacer(Modifier.height(6.dp))
            Text(exercise.cues.text(lang), style = MaterialTheme.typography.bodyMedium, color = colors.ink2)
        }

        OutlinedButton(
            onClick = onToggleExclude,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(colors.buttonRadius)
        ) {
            Icon(Icons.Rounded.Block, contentDescription = null, modifier = Modifier.size(18.dp), tint = if (isExcluded) colors.ok else colors.danger)
            Spacer(Modifier.width(6.dp))
            Text(
                text = if (isExcluded) s.restoreExerciseBtn else s.excludeExerciseBtn,
                color = if (isExcluded) colors.ok else colors.danger
            )
        }

        val easier = exercise.easierExerciseId?.let { ExerciseCatalog.findById(it) }
        val harder = exercise.harderExerciseId?.let { ExerciseCatalog.findById(it) }
        val fallback = exercise.bodyweightFallbackId?.let { ExerciseCatalog.findById(it) }

        if (easier != null || harder != null || fallback != null) {
            Text(s.progressionChainTitle, style = MaterialTheme.typography.titleMedium, color = colors.ink)
            if (easier != null) {
                OutlinedButton(
                    onClick = { onNavigateTo(easier.id) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(colors.buttonRadius)
                ) {
                    Text("${s.easierLabel}: ${easier.name.text(lang)}")
                }
            }
            if (harder != null) {
                OutlinedButton(
                    onClick = { onNavigateTo(harder.id) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(colors.buttonRadius)
                ) {
                    Text("${s.harderLabel}: ${harder.name.text(lang)}")
                }
            }
            if (fallback != null) {
                OutlinedButton(
                    onClick = { onNavigateTo(fallback.id) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(colors.buttonRadius)
                ) {
                    Text("${s.bodyweightAltLabel}: ${fallback.name.text(lang)}")
                }
            }
        }
    }
}
