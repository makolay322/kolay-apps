package app.kolay.fit.ui.screens

import android.Manifest
import android.app.Activity
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import app.kolay.fit.domain.GamificationEngine
import app.kolay.fit.model.ActivityLevel
import app.kolay.fit.model.AppLanguage
import app.kolay.fit.model.AppState
import app.kolay.fit.model.AppThemeMode
import app.kolay.fit.model.Equipment
import app.kolay.fit.model.FitnessGoal
import app.kolay.fit.model.FocusArea
import app.kolay.fit.model.Gender
import app.kolay.fit.model.IntensityLevel
import app.kolay.fit.model.UserProfile
import app.kolay.fit.ui.components.AchievementMedallion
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
import app.kolay.fit.update.AppUpdater
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ProgressProfileScreen(
    state: AppState,
    onBuyFreeze: () -> Boolean,
    onThemeChange: (AppThemeMode) -> Unit,
    onLanguageChange: (AppLanguage) -> Unit,
    onUpdateReminders: (Boolean, Int, Int, Boolean) -> Unit,
    onSendTestNotification: () -> Boolean,
    onUpdateProfile: (UserProfile, Boolean) -> Unit
) {
    val s = LocalStrings.current
    val lang = LocalLang.current
    val colors = LocalFitColors.current
    val context = LocalContext.current

    var badgeFilter by remember { mutableIntStateOf(0) } // 0 = all, 1 = unlocked, 2 = locked
    var showProfileEditor by remember { mutableStateOf(false) }
    var notifFeedback by remember { mutableStateOf<String?>(null) }
    var updateFeedback by remember { mutableStateOf<String?>(null) }
    var checkingUpdates by remember { mutableStateOf(false) }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            onSendTestNotification()
            notifFeedback = s.feedbackSaved
        } else {
            notifFeedback = s.notifPermissionNeeded
        }
    }

    val gam = state.gamification
    val level = GamificationEngine.levelFromXp(gam.totalXp)
    val rank = GamificationEngine.rankTitle(level).text(lang)
    val xpFrac = GamificationEngine.xpProgressFraction(gam.totalXp)
    val (_, nextLevelXp) = GamificationEngine.xpBoundsForLevel(level)

    val filteredBadges = remember(badgeFilter, gam.unlockedAchievements) {
        GamificationEngine.allAchievements.filter { b ->
            val unlocked = b.id in gam.unlockedAchievements
            when (badgeFilter) {
                1 -> unlocked
                2 -> !unlocked
                else -> true
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Rank & Streak Hero Card
        item {
            FitCard(highlighted = true) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("${s.levelLabel} $level · $rank", style = MaterialTheme.typography.headlineSmall, color = colors.ink)
                        Text(
                            "${gam.totalXp} / $nextLevelXp XP",
                            style = MaterialTheme.typography.labelLarge.tabular(),
                            color = colors.accent
                        )
                    }
                    StreakFlameVisual(active = gam.currentStreak > 0, size = 38.dp)
                }
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { xpFrac },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(999.dp)),
                    color = colors.accent,
                    trackColor = colors.well
                )
                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    StatCell("${gam.currentStreak} ${s.daysUnit}", s.streakLabel)
                    StatCell("${gam.longestStreak} ${s.daysUnit}", s.bestStreakLabel)
                    StatCell("${state.workoutLogs.size}", s.totalWorkoutsLabel)
                    StatCell("${gam.streakFreezes}/3", s.freezeLabel)
                }
                Spacer(Modifier.height(12.dp))
                val canBuy = gam.streakFreezes < 3 && gam.totalXp >= 250
                OutlinedButton(
                    onClick = { onBuyFreeze() },
                    enabled = canBuy,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(colors.buttonRadius)
                ) {
                    Icon(Icons.Rounded.AcUnit, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        when {
                            gam.streakFreezes >= 3 -> s.freezeMaxReached
                            gam.totalXp < 250 -> s.freezeNotEnoughXp
                            else -> s.buyFreezeBtn
                        }
                    )
                }
            }
        }

        // Settings: Theme & Language
        item {
            FitCard {
                Text(s.appearanceSection, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                Spacer(Modifier.height(10.dp))
                ThemeSelectorRow(current = state.theme, onSelect = onThemeChange)
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(s.languageLabel, style = MaterialTheme.typography.bodyLarge, color = colors.ink)
                    LanguagePill(current = state.language, onSelect = onLanguageChange)
                }
            }
        }

        // Settings: Motivation Reminders
        item {
            val profile = state.profile
            FitCard {
                Text(s.remindersSection, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(s.dailyReminderToggle, style = MaterialTheme.typography.bodyMedium, color = colors.ink, modifier = Modifier.weight(1f))
                    Switch(
                        checked = profile.reminderEnabled,
                        onCheckedChange = {
                            onUpdateReminders(it, profile.reminderHour, profile.reminderMinute, profile.eveningStreakNudgeEnabled)
                        }
                    )
                }
                if (profile.reminderEnabled) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(s.reminderTimeLabel, style = MaterialTheme.typography.bodyMedium, color = colors.ink2)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = {
                                val nextH = (profile.reminderHour + 23) % 24
                                onUpdateReminders(true, nextH, profile.reminderMinute, profile.eveningStreakNudgeEnabled)
                            }) { Text("−", style = MaterialTheme.typography.titleLarge, color = colors.ink) }
                            Text(
                                text = "%02d:%02d".format(profile.reminderHour, profile.reminderMinute),
                                style = MaterialTheme.typography.titleMedium.tabular(),
                                color = colors.accent
                            )
                            IconButton(onClick = {
                                val nextH = (profile.reminderHour + 1) % 24
                                onUpdateReminders(true, nextH, profile.reminderMinute, profile.eveningStreakNudgeEnabled)
                            }) { Text("+", style = MaterialTheme.typography.titleLarge, color = colors.ink) }
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(s.eveningStreakNudgeToggle, style = MaterialTheme.typography.bodyMedium, color = colors.ink, modifier = Modifier.weight(1f))
                    Switch(
                        checked = profile.eveningStreakNudgeEnabled,
                        onCheckedChange = {
                            onUpdateReminders(profile.reminderEnabled, profile.reminderHour, profile.reminderMinute, it)
                        }
                    )
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                        ) {
                            permLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            val ok = onSendTestNotification()
                            notifFeedback = if (ok) s.feedbackSaved else s.notifPermissionNeeded
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(colors.buttonRadius)
                ) {
                    Icon(Icons.Rounded.NotificationsActive, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(s.sendTestNotifBtn)
                }
                notifFeedback?.let { msg ->
                    Spacer(Modifier.height(4.dp))
                    Text(msg, style = MaterialTheme.typography.bodySmall, color = colors.info)
                }
            }
        }

        // Profile & Equipment Editor Button
        item {
            FitCard {
                Text(s.profileEditSection, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "${state.profile.age} · ${state.profile.weightKg.toInt()} kg · ${state.profile.heightCm} cm · ${state.profile.goal.label(lang)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.ink2
                )
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = { showProfileEditor = true },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(colors.buttonRadius),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accent,
                        contentColor = colors.onAccent
                    )
                ) {
                    Text(s.editProfileBtn, fontWeight = FontWeight.Bold)
                }
            }
        }

        // App Updates (GitHub Releases)
        item {
            val installedVer = remember { AppUpdater.installedVersionName(context) }
            val installedVc = remember { AppUpdater.installedVersionCode(context) }
            FitCard {
                Text(s.updatesSection, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "${s.installedVersionLabel}: v$installedVer ($installedVc)",
                    style = MaterialTheme.typography.bodyMedium.tabular(),
                    color = colors.ink2
                )
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = {
                        val act = tailActivity(context) ?: return@OutlinedButton
                        checkingUpdates = true
                        updateFeedback = s.checkingUpdates
                        AppUpdater.check(act, force = true) { msg ->
                            checkingUpdates = false
                            if (msg.isNotBlank()) updateFeedback = msg
                        }
                    },
                    enabled = !checkingUpdates,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(colors.buttonRadius)
                ) {
                    Icon(Icons.Rounded.SystemUpdateAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (checkingUpdates) s.checkingUpdates else s.checkUpdatesBtn)
                }
                updateFeedback?.let { msg ->
                    Spacer(Modifier.height(6.dp))
                    Text(msg, style = MaterialTheme.typography.bodySmall, color = colors.info)
                }
            }
        }

        // Achievements Header & Filter
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(s.achievementsTitle, style = MaterialTheme.typography.titleLarge, color = colors.ink)
                    Text(
                        "${gam.unlockedAchievements.size}/${GamificationEngine.allAchievements.size}",
                        style = MaterialTheme.typography.labelLarge.tabular(),
                        color = colors.accent
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SelectableChip(s.filterAll, badgeFilter == 0, { badgeFilter = 0 }, Modifier.weight(1f))
                    SelectableChip(s.filterUnlocked, badgeFilter == 1, { badgeFilter = 1 }, Modifier.weight(1f))
                    SelectableChip(s.filterLocked, badgeFilter == 2, { badgeFilter = 2 }, Modifier.weight(1f))
                }
            }
        }

        items(filteredBadges, key = { it.id }) { badge ->
            val unlockedDate = gam.unlockedAchievements[badge.id]
            val unlocked = unlockedDate != null
            val currentVal = badge.progressProvider(state).coerceAtMost(badge.targetValue)
            val progress = (currentVal.toFloat() / badge.targetValue.coerceAtLeast(1)).coerceIn(0f, 1f)

            FitCard(highlighted = unlocked) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AchievementMedallion(category = badge.category, unlocked = unlocked, size = 50.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(badge.title.text(lang), style = MaterialTheme.typography.titleMedium, color = colors.ink)
                            Text(
                                text = "+${badge.xpReward} XP",
                                style = MaterialTheme.typography.labelMedium.tabular(),
                                color = if (unlocked) colors.ok else colors.ink3
                            )
                        }
                        Text(badge.description.text(lang), style = MaterialTheme.typography.bodySmall, color = colors.ink2)
                        Spacer(Modifier.height(6.dp))
                        if (unlocked) {
                            Text(
                                text = "${s.unlockedOnLabel}: $unlockedDate",
                                style = MaterialTheme.typography.labelMedium.tabular(),
                                color = colors.ok
                            )
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                LinearProgressIndicator(
                                    progress = { progress },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(999.dp)),
                                    color = colors.accent,
                                    trackColor = colors.well
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "$currentVal/${badge.targetValue}",
                                    style = MaterialTheme.typography.labelMedium.tabular(),
                                    color = colors.ink3
                                )
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }

    if (showProfileEditor) {
        var draft by remember(state.profile) { mutableStateOf(state.profile) }
        ModalBottomSheet(
            onDismissRequest = { showProfileEditor = false },
            containerColor = colors.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(s.editProfileBtn, style = MaterialTheme.typography.headlineSmall, color = colors.ink)

                Text("${s.ageLabel}: ${draft.age}", style = MaterialTheme.typography.bodyLarge.tabular(), color = colors.ink)
                Slider(value = draft.age.toFloat(), onValueChange = { draft = draft.copy(age = it.roundToInt()) }, valueRange = 15f..80f)

                Text("${s.weightKgLabel}: ${draft.weightKg.toInt()} kg", style = MaterialTheme.typography.bodyLarge.tabular(), color = colors.ink)
                Slider(value = draft.weightKg, onValueChange = { draft = draft.copy(weightKg = it.roundToInt().toFloat()) }, valueRange = 40f..160f)

                Text("${s.heightCmLabel}: ${draft.heightCm} cm", style = MaterialTheme.typography.bodyLarge.tabular(), color = colors.ink)
                Slider(value = draft.heightCm.toFloat(), onValueChange = { draft = draft.copy(heightCm = it.roundToInt()) }, valueRange = 140f..215f)

                Text(s.genderLabel, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Gender.entries.forEach { g ->
                        SelectableChip(g.label(lang), draft.gender == g, { draft = draft.copy(gender = g) }, Modifier.weight(1f))
                    }
                }

                Text(s.goalLabel, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    FitnessGoal.entries.forEach { g ->
                        SelectableChip(g.label(lang), draft.goal == g, { draft = draft.copy(goal = g) })
                    }
                }

                Text(s.activityLabel, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ActivityLevel.entries.forEach { act ->
                        SelectableChip(act.label(lang), draft.activityLevel == act, { draft = draft.copy(activityLevel = act) })
                    }
                }

                Text(s.intensityLabel, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    IntensityLevel.entries.forEach { lvl ->
                        SelectableChip(lvl.label(lang), draft.experienceLevel == lvl, { draft = draft.copy(experienceLevel = lvl) }, Modifier.weight(1f))
                    }
                }

                Text(s.equipmentLabel, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Equipment.entries.forEach { eq ->
                        val sel = eq in draft.equipment
                        SelectableChip(eq.label(lang), sel, {
                            val next = draft.equipment.toMutableSet()
                            if (sel && next.size > 1) next.remove(eq) else next.add(eq)
                            draft = draft.copy(equipment = next)
                        })
                    }
                }

                Text(s.focusAreasLabel, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    FocusArea.entries.forEach { f ->
                        val sel = f in draft.focusAreas
                        SelectableChip(f.label(lang), sel, {
                            val next = draft.focusAreas.toMutableSet()
                            if (sel && next.size > 1) next.remove(f) else next.add(f)
                            draft = draft.copy(focusAreas = next)
                        })
                    }
                }

                Text(s.daysPerWeekLabel, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (2..6).forEach { d ->
                        SelectableChip("$d", draft.daysPerWeek == d, { draft = draft.copy(daysPerWeek = d) }, Modifier.weight(1f))
                    }
                }

                Text(s.sessionDurationLabel, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(15, 30, 45, 60).forEach { m ->
                        SelectableChip("$m ${s.minutesShort}", draft.sessionMinutes == m, { draft = draft.copy(sessionMinutes = m) }, Modifier.weight(1f))
                    }
                }

                Text(s.programLengthLabel, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(4, 8, 12, 0).forEach { w ->
                        val lbl = if (w == 0) s.continuousOption else "$w ${s.weeksOptionSuffix}"
                        SelectableChip(lbl, draft.programWeeks == w, { draft = draft.copy(programWeeks = w) })
                    }
                }

                Spacer(Modifier.height(6.dp))
                Button(
                    onClick = {
                        onUpdateProfile(draft, true)
                        showProfileEditor = false
                    },
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(colors.buttonRadius),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accent,
                        contentColor = colors.onAccent
                    )
                ) {
                    Text(s.saveAndUpdatePlan, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun StatCell(value: String, label: String) {
    val colors = LocalFitColors.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleMedium.tabular(), color = colors.ink, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.bodySmall, color = colors.ink2)
    }
}

private tailrec fun tailActivity(context: android.content.Context): Activity? = when (context) {
    is Activity -> context
    is ContextWrapper -> tailActivity(context.baseContext)
    else -> null
}
