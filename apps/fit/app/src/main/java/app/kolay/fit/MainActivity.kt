package app.kolay.fit

import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.kolay.fit.domain.ProgramTemplateCatalog
import app.kolay.fit.model.AppLanguage
import app.kolay.fit.model.AppThemeMode
import app.kolay.fit.model.WorkoutDayPlan
import app.kolay.fit.ui.KolayFitViewModel
import app.kolay.fit.ui.components.AchievementMedallion
import app.kolay.fit.ui.components.ThemeBackdrop
import app.kolay.fit.ui.i18n.LocalLang
import app.kolay.fit.ui.i18n.LocalStrings
import app.kolay.fit.ui.i18n.stringsFor
import app.kolay.fit.ui.screens.HomeScreen
import app.kolay.fit.ui.screens.NutritionScreen
import app.kolay.fit.ui.screens.OnboardingScreen
import app.kolay.fit.ui.screens.PostWorkoutSummaryScreen
import app.kolay.fit.ui.screens.ProgressProfileScreen
import app.kolay.fit.ui.screens.WorkoutSessionScreen
import app.kolay.fit.ui.screens.WorkoutsScreen
import app.kolay.fit.ui.theme.KolayFitTheme
import app.kolay.fit.ui.theme.LocalFitColors
import app.kolay.fit.ui.theme.tabular
import app.kolay.fit.update.AppUpdater

class MainActivity : ComponentActivity() {

    private val viewModel: KolayFitViewModel by viewModels()

    override fun onResume() {
        super.onResume()
        foreground = true
        AppUpdater.clearNotifs(this)
        AppUpdater.check(this, force = false)
    }

    override fun onPause() {
        super.onPause()
        foreground = false
    }

    companion object {
        @Volatile
        var foreground: Boolean = false
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val state by viewModel.state.collectAsStateWithLifecycle()
            val activeSession by viewModel.activeSession.collectAsStateWithLifecycle()
            val postSummary by viewModel.postSummary.collectAsStateWithLifecycle()
            val badgePopup by viewModel.badgePopup.collectAsStateWithLifecycle()
            val pendingUpdate by AppUpdater.pendingOffer.collectAsStateWithLifecycle()

            LaunchedEffect(state.theme) {
                val style = if (state.theme == AppThemeMode.ATLAS) {
                    SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                } else {
                    SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }

            val strings = stringsFor(state.language)

            CompositionLocalProvider(
                LocalLang provides state.language,
                LocalStrings provides strings
            ) {
                KolayFitTheme(themeMode = state.theme) {
                    ThemeBackdrop {
                        when {
                            !state.profile.onboardingCompleted -> {
                                OnboardingScreen(
                                    initialProfile = state.profile,
                                    currentLang = state.language,
                                    currentTheme = state.theme,
                                    onLanguageChange = viewModel::setLanguage,
                                    onThemeChange = viewModel::setTheme,
                                    onComplete = viewModel::completeOnboarding
                                )
                            }

                            activeSession != null -> {
                                WorkoutSessionScreen(
                                    session = activeSession!!,
                                    injuryZones = state.profile.injuryZones,
                                    excludedIds = state.profile.excludedExerciseIds,
                                    onToggleSet = viewModel::toggleSetCompleted,
                                    onSelectExercise = viewModel::selectExerciseInSession,
                                    onAdjustWeight = viewModel::adjustSessionWeight,
                                    onSwapBodyweight = viewModel::swapCurrentExerciseToBodyweight,
                                    onExcludeAndReplace = viewModel::excludeAndReplaceCurrentExercise,
                                    onToggleExerciseTimer = viewModel::toggleExerciseTimer,
                                    onResetExerciseTimer = viewModel::resetExerciseTimer,
                                    onAdjustRest = viewModel::adjustRestTimer,
                                    onFinishWorkout = viewModel::finishWorkoutSession,
                                    onCancelWorkout = viewModel::cancelWorkoutSession
                                )
                            }

                            postSummary != null -> {
                                PostWorkoutSummaryScreen(
                                    summary = postSummary!!,
                                    currentStreak = state.gamification.currentStreak,
                                    onSaveWithRpe = viewModel::saveWorkoutWithRpe,
                                    onDone = viewModel::dismissPostSummary
                                )
                            }

                            else -> {
                                MainTabsContent(
                                    viewModel = viewModel,
                                    onStartWorkout = viewModel::startWorkout
                                )
                            }
                        }

                        if (badgePopup.isNotEmpty()) {
                            val colors = LocalFitColors.current
                            AlertDialog(
                                onDismissRequest = viewModel::dismissBadgePopup,
                                containerColor = colors.surface,
                                title = { Text(strings.newBadgesUnlocked, color = colors.ink) },
                                text = {
                                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        badgePopup.forEach { badge ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                AchievementMedallion(
                                                    category = badge.category,
                                                    unlocked = true,
                                                    size = 44.dp
                                                )
                                                Spacer(Modifier.width(10.dp))
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        badge.title.text(state.language),
                                                        style = MaterialTheme.typography.titleMedium,
                                                        color = colors.ink
                                                    )
                                                    Text(
                                                        badge.description.text(state.language),
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = colors.ink2
                                                    )
                                                }
                                                Text(
                                                    "+${badge.xpReward} XP",
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = colors.ok
                                                )
                                            }
                                        }
                                    }
                                },
                                confirmButton = {
                                    TextButton(onClick = viewModel::dismissBadgePopup) {
                                        Text(strings.next, color = colors.accent)
                                    }
                                }
                            )
                        }

                        pendingUpdate?.let { offer ->
                            val colors = LocalFitColors.current
                            val isTr = state.language == AppLanguage.TR
                            AlertDialog(
                                onDismissRequest = { AppUpdater.dismissPendingOffer(this@MainActivity) },
                                containerColor = colors.surface,
                                shape = RoundedCornerShape(colors.cardRadius + 4.dp),
                                icon = {
                                    Box(
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(colors.accentSoft),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.SystemUpdateAlt,
                                            contentDescription = null,
                                            tint = colors.accent,
                                            modifier = Modifier.size(26.dp)
                                        )
                                    }
                                },
                                title = {
                                    Text(
                                        text = if (isTr) "Yeni sürüm hazır" else "Update ready",
                                        style = MaterialTheme.typography.titleLarge,
                                        color = colors.ink
                                    )
                                },
                                text = {
                                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(999.dp))
                                                .background(colors.surface2)
                                                .padding(horizontal = 10.dp, vertical = 4.dp)
                                        ) {
                                            Text(
                                                text = "v${offer.versionName}",
                                                style = MaterialTheme.typography.labelMedium.tabular(),
                                                color = colors.accent,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        Text(
                                            text = if (isTr) {
                                                "Fit v${offer.versionName} indirildi ve doğrulandı. Şimdi kurulsun mu?"
                                            } else {
                                                "Fit v${offer.versionName} has been downloaded and verified. Install now?"
                                            },
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = colors.ink2
                                        )
                                    }
                                },
                                confirmButton = {
                                    Button(
                                        onClick = { AppUpdater.acceptPendingOffer(this@MainActivity) },
                                        shape = RoundedCornerShape(colors.buttonRadius),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = colors.accent,
                                            contentColor = colors.onAccent
                                        )
                                    ) {
                                        Text(
                                            text = if (isTr) "Şimdi kur" else "Install now",
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                },
                                dismissButton = {
                                    TextButton(onClick = { AppUpdater.dismissPendingOffer(this@MainActivity) }) {
                                        Text(
                                            text = if (isTr) "Sonra" else "Later",
                                            color = colors.ink2
                                        )
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MainTabsContent(
    viewModel: KolayFitViewModel,
    onStartWorkout: (WorkoutDayPlan) -> Unit
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val targets by viewModel.targets.collectAsStateWithLifecycle()
    val quests by viewModel.dailyQuests.collectAsStateWithLifecycle()

    val s = LocalStrings.current
    val colors = LocalFitColors.current
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val today = viewModel.todayIso()

    Scaffold(
        containerColor = Color.Transparent,
        bottomBar = {
            NavigationBar(
                containerColor = colors.surface,
                tonalElevation = 0.dp
            ) {
                val itemColors = NavigationBarItemDefaults.colors(
                    selectedIconColor = colors.accent,
                    selectedTextColor = colors.accent,
                    indicatorColor = colors.accentSoft,
                    unselectedIconColor = colors.ink3,
                    unselectedTextColor = colors.ink3
                )
                NavigationBarItem(
                    selected = tab == 0,
                    onClick = { tab = 0 },
                    icon = { Icon(Icons.Rounded.Home, contentDescription = s.navToday) },
                    label = { Text(s.navToday, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    colors = itemColors
                )
                NavigationBarItem(
                    selected = tab == 1,
                    onClick = { tab = 1 },
                    icon = { Icon(Icons.Rounded.FitnessCenter, contentDescription = s.navWorkouts) },
                    label = { Text(s.navWorkouts, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    colors = itemColors
                )
                NavigationBarItem(
                    selected = tab == 2,
                    onClick = { tab = 2 },
                    icon = { Icon(Icons.Rounded.LocalFireDepartment, contentDescription = s.navNutrition) },
                    label = { Text(s.navNutrition, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    colors = itemColors
                )
                NavigationBarItem(
                    selected = tab == 3,
                    onClick = { tab = 3 },
                    icon = { Icon(Icons.Rounded.EmojiEvents, contentDescription = s.navProgress) },
                    label = { Text(s.navProgress, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    colors = itemColors
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = innerPadding.calculateBottomPadding())
                .windowInsetsPadding(WindowInsets.statusBars)
        ) {
            when (tab) {
                0 -> HomeScreen(
                    state = state,
                    targets = targets,
                    quests = quests,
                    nextWorkoutDay = viewModel.nextScheduledWorkoutDay(),
                    todayIso = today,
                    onStartWorkout = onStartWorkout,
                    onStartExpress = viewModel::startExpressSession,
                    onApplyOverload = viewModel::applyProgressionSuggestion,
                    onDismissOverload = viewModel::dismissProgressionSuggestion,
                    onQuickAddNutrition = viewModel::addCalorieEntry,
                    onOpenNutritionTab = { tab = 2 },
                    onOpenProgressTab = { tab = 3 }
                )

                1 -> WorkoutsScreen(
                    state = state,
                    templates = ProgramTemplateCatalog.templates,
                    onStartDay = onStartWorkout,
                    onStartCardio = viewModel::startCardioSession,
                    onSelectTemplate = viewModel::selectProgramTemplate,
                    onRegeneratePlan = viewModel::regenerateCurrentProgram,
                    onToggleExcludeExercise = viewModel::toggleExcludeExercise
                )

                2 -> NutritionScreen(
                    state = state,
                    targets = targets,
                    todayIso = today,
                    onAddEntry = viewModel::addCalorieEntry,
                    onDeleteEntry = viewModel::deleteCalorieEntry,
                    onUpdateTargets = viewModel::updateNutritionOverrides
                )

                3 -> ProgressProfileScreen(
                    state = state,
                    todayIso = today,
                    onBuyFreeze = viewModel::buyStreakFreeze,
                    onLogWeight = viewModel::logWeight,
                    onThemeChange = viewModel::setTheme,
                    onLanguageChange = viewModel::setLanguage,
                    onUpdateReminders = viewModel::updateReminderSettings,
                    onSendTestNotification = viewModel::sendTestNotification,
                    onUpdateProfile = viewModel::updateProfileAndProgram,
                    onToggleExcludeExercise = viewModel::toggleExcludeExercise,
                    onResetWorkout = viewModel::resetWorkoutAndGamificationProgress,
                    onResetNutrition = viewModel::resetNutritionLogs,
                    onResetAll = viewModel::resetAllData
                )
            }
        }
    }
}
