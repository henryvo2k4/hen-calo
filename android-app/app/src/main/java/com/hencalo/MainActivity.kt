package com.hencalo

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsRun
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.RestaurantMenu
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.hencalo.tracking.HealthConnectManager
import com.hencalo.tracking.StepCounterManager
import com.hencalo.ui.MainViewModel
import com.hencalo.ui.dashboard.DashboardScreen
import com.hencalo.ui.foodsearch.FoodSearchScreen
import com.hencalo.ui.onboarding.OnboardingScreen
import com.hencalo.ui.progress.ProgressScreen
import com.hencalo.ui.scanner.AiFoodScannerScreen
import com.hencalo.ui.settings.SettingsScreen
import com.hencalo.ui.theme.HenCaloTheme
import com.hencalo.ui.theme.NeuColors
import com.hencalo.ui.theme.NeuIconButton
import com.hencalo.ui.theme.neuInset
import com.hencalo.ui.theme.neuRaised
import com.hencalo.ui.workout.WorkoutScreen

enum class AppTab(val label: String, val icon: ImageVector) {
    DASHBOARD("Home", Icons.Rounded.Dashboard),
    WORKOUT("Workout", Icons.AutoMirrored.Rounded.DirectionsRun),
    SCANNER("AI Scan", Icons.Rounded.CameraAlt),
    PROGRESS("Progress", Icons.Rounded.Insights),
    FOOD_DB("Food DB", Icons.Rounded.RestaurantMenu),
    SETTINGS("Settings", Icons.Rounded.Settings),
}

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels {
        MainViewModel.factory((application as HenCaloApplication).repository)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val hcManager = (application as HenCaloApplication).healthConnectManager
        setContent {
            HenCaloTheme {
                HenCaloAppRoot(
                    viewModel = viewModel,
                    healthConnectManager = hcManager,
                )
            }
        }
    }
}

@Composable
private fun HenCaloAppRoot(
    viewModel: MainViewModel,
    healthConnectManager: HealthConnectManager,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val dashboardState by viewModel.dashboardState.collectAsState()
    val scannerState by viewModel.scannerState.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val selectedCategory by viewModel.selectedCategory.collectAsState()
    val searchResults by viewModel.searchResults.collectAsState()
    val coachSuggestion by viewModel.coachSuggestion.collectAsState()
    val liveRunState by viewModel.liveRunState.collectAsState()
    val recentRuns by viewModel.recentRuns.collectAsState()
    val lastCompletedRun by viewModel.lastCompletedRun.collectAsState()
    val workoutCoachState by viewModel.workoutCoachState.collectAsState()
    val progressState by viewModel.progressState.collectAsState()
    val periodAiReportState by viewModel.periodAiReportState.collectAsState()
    val chatMessages by viewModel.chatMessages.collectAsState()
    val isChatLoading by viewModel.isChatLoading.collectAsState()
    val healthConnectState by viewModel.healthConnectState.collectAsState()
    val statusMessage by viewModel.statusMessage.collectAsState()
    val aiMemory by viewModel.aiMemory.collectAsState()
    val topFoodMemories by viewModel.topFoodMemories.collectAsState()
    val cloudAccount by viewModel.cloudAccount.collectAsState()
    val familyState by viewModel.familyState.collectAsState()
    val autoSelectFamilyOnMeal by viewModel.autoSelectFamilyOnMeal.collectAsState()

    val stepCounterManager = remember(context) {
        StepCounterManager(context) { rawCounter ->
            viewModel.recordHardwareSteps(rawCounter)
        }
    }
    var hasActivityPermission by remember {
        mutableStateOf(stepCounterManager.hasActivityPermission())
    }

    val activityPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasActivityPermission = granted || stepCounterManager.hasActivityPermission()
        if (hasActivityPermission) {
            stepCounterManager.start()
        }
    }

    val healthConnectPermissionLauncher = rememberLauncherForActivityResult(
        contract = PermissionController.createRequestPermissionResultContract(),
    ) { granted ->
        viewModel.refreshHealthConnectStatus()
        if (granted.isNotEmpty()) {
            viewModel.syncHealthConnectNow()
        }
    }

    DisposableEffect(lifecycleOwner, stepCounterManager, hasActivityPermission) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    hasActivityPermission = stepCounterManager.hasActivityPermission()
                    if (hasActivityPermission) stepCounterManager.start()
                    viewModel.refreshHealthConnectStatus()
                }
                Lifecycle.Event.ON_PAUSE -> stepCounterManager.stop()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (hasActivityPermission) stepCounterManager.start()
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            stepCounterManager.stop()
        }
    }

    var currentTab by remember { mutableStateOf(AppTab.DASHBOARD) }
    var previousTab by remember { mutableStateOf(AppTab.DASHBOARD) }
    var isEditingProfile by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(statusMessage) {
        val msg = statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.consumeStatusMessage()
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .background(NeuColors.Background)
            .statusBarsPadding()
            .navigationBarsPadding(),
        containerColor = NeuColors.Background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            when {
                !dashboardState.isLoaded -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = NeuColors.Emerald)
                    }
                }

                dashboardState.profile == null || isEditingProfile -> {
                    OnboardingScreen(
                        viewModel = viewModel,
                        existingProfile = dashboardState.profile,
                        onComplete = { isEditingProfile = false },
                    )
                }

                else -> {
                    when (currentTab) {
                        AppTab.DASHBOARD -> DashboardScreen(
                            state = dashboardState,
                            coachState = coachSuggestion,
                            familyOtherMembers = familyState.otherMembers,
                            hasStepSensor = stepCounterManager.isSensorAvailable,
                            hasActivityPermission = hasActivityPermission,
                            onRequestActivityPermission = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                    activityPermissionLauncher.launch(Manifest.permission.ACTIVITY_RECOGNITION)
                                }
                            },
                            onAddManualSteps = viewModel::addManualSteps,
                            onPreviousDay = viewModel::previousDay,
                            onNextDay = viewModel::nextDay,
                            onResetToday = viewModel::resetToToday,
                            onOpenScanner = { currentTab = AppTab.SCANNER },
                            onOpenFoodSearch = { currentTab = AppTab.FOOD_DB },
                            onOpenSettings = {
                                previousTab = currentTab
                                currentTab = AppTab.SETTINGS
                            },
                            onAddWater = viewModel::addWater,
                            onUndoWater = viewModel::undoWater,
                            onLogWeight = viewModel::logWeight,
                            onLogQuickWorkout = viewModel::logQuickWorkout,
                            onDeleteMeal = viewModel::deleteMeal,
                            onDeleteActivity = viewModel::deleteActivity,
                            onRequestAiSuggestion = viewModel::requestQuickAiMealSuggestion,
                        )

                        AppTab.WORKOUT -> WorkoutScreen(
                            userWeightKg = dashboardState.profile?.weightKg ?: 65.0,
                            liveRunState = liveRunState,
                            recentRuns = recentRuns,
                            lastCompletedRun = lastCompletedRun,
                            coachState = workoutCoachState,
                            familyOtherMembers = familyState.otherMembers,
                            onFinishGpsRun = viewModel::finishGpsRun,
                            onDismissCompletedRun = viewModel::dismissCompletedRun,
                            onDeleteRunSession = viewModel::deleteRunSession,
                            onLogQuickWorkout = viewModel::logQuickWorkout,
                            onGenerateWorkoutPlan = viewModel::generateWorkoutPlan,
                            onIncrementExerciseSet = viewModel::incrementExerciseSet,
                            onCompleteAiWorkout = viewModel::completeAiWorkout,
                            onClearWorkoutPlan = viewModel::clearWorkoutPlan,
                        )

                        AppTab.SCANNER -> AiFoodScannerScreen(
                            scannerState = scannerState,
                            hasApiKey = dashboardState.aiSettings.geminiApiKey.isNotBlank(),
                            familyOtherMembers = familyState.otherMembers,
                            onAnalyzePhoto = viewModel::analyzeMealPhoto,
                            onUpdateMultiplier = viewModel::updateScannedItemMultiplier,
                            onRemoveItem = viewModel::removeScannedItem,
                            onSelectMealSlot = viewModel::updateScannedMealSlot,
                            onToggleFamilyMember = viewModel::toggleScannedFamilyMember,
                            onToggleAllFamilyMembers = viewModel::toggleAllScannedFamilyMembers,
                            onSaveMeal = {
                                viewModel.saveScannedMeal {
                                    currentTab = AppTab.DASHBOARD
                                }
                            },
                            onReset = viewModel::resetScanner,
                            onOpenSettings = {
                                previousTab = currentTab
                                currentTab = AppTab.SETTINGS
                            },
                        )

                        AppTab.PROGRESS -> ProgressScreen(
                            state = progressState,
                            periodAiReportState = periodAiReportState,
                            chatMessages = chatMessages,
                            isChatLoading = isChatLoading,
                            onSelectPeriodType = viewModel::setReportPeriodType,
                            onPreviousPeriod = viewModel::previousReportPeriod,
                            onNextPeriod = viewModel::nextReportPeriod,
                            onResetPeriod = viewModel::resetReportPeriodToCurrent,
                            onApplyAdaptiveCalories = viewModel::applyAdaptiveCalories,
                            onRequestPeriodAiReport = viewModel::requestAiPeriodReport,
                            onSendChatMessage = viewModel::sendCoachChatMessage,
                            onClearChat = viewModel::clearCoachChat,
                        )

                        AppTab.FOOD_DB -> FoodSearchScreen(
                            query = searchQuery,
                            selectedCategory = selectedCategory,
                            results = searchResults,
                            familyOtherMembers = familyState.otherMembers,
                            autoSelectFamilyOnMeal = autoSelectFamilyOnMeal,
                            onQueryChange = viewModel::onSearchQueryChanged,
                            onCategorySelect = viewModel::onCategorySelected,
                            onLogCatalogItem = viewModel::logCatalogFood,
                            onLogManualFood = viewModel::logManualFood,
                        )

                        AppTab.SETTINGS -> SettingsScreen(
                            profile = dashboardState.profile,
                            aiSettings = dashboardState.aiSettings,
                            aiMemory = aiMemory,
                            topFoodMemories = topFoodMemories,
                            cloudAccount = cloudAccount,
                            familyState = familyState,
                            autoSelectFamilyOnMeal = autoSelectFamilyOnMeal,
                            healthConnectState = healthConnectState,
                            rustCoreVersion = viewModel.rustCoreVersion,
                            onSaveAiSettings = viewModel::saveGeminiSettings,
                            onSaveDietaryNotes = viewModel::saveDietaryNotes,
                            onClearAiMemory = viewModel::clearAiMemory,
                            onSyncNow = viewModel::syncNowToCloud,
                            onRestoreFromCloud = viewModel::restoreFromCloud,
                            onLinkEmail = viewModel::linkEmailAccount,
                            onSignInEmail = { email, pwd -> viewModel.signInEmailAccount(email, pwd) },
                            onSignOutCloud = viewModel::signOutCloud,
                            onCreateFamily = viewModel::createFamily,
                            onJoinFamily = viewModel::joinFamily,
                            onLeaveFamily = viewModel::leaveFamily,
                            onSyncFamilyNow = viewModel::syncFamilyNow,
                            onToggleAutoSelectFamily = viewModel::setAutoSelectFamilyOnMeal,
                            onRequestHealthConnectPermissions = {
                                runCatching {
                                    healthConnectPermissionLauncher.launch(
                                        HealthConnectManager.REQUIRED_PERMISSIONS
                                    )
                                }
                            },
                            onSyncHealthConnect = viewModel::syncHealthConnectNow,
                            onOpenHealthConnectApp = {
                                runCatching {
                                    context.startActivity(healthConnectManager.buildOpenHealthConnectIntent())
                                }
                            },
                            onEditProfile = { isEditingProfile = true },
                            onBack = { currentTab = previousTab },
                        )
                    }

                    // Sculpted Floating 5-Slot Neumorphic Bottom Navigation Dock
                    NeuBottomDock(
                        currentTab = currentTab,
                        onSelectTab = { tab ->
                            previousTab = currentTab
                            currentTab = tab
                        },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun NeuBottomDock(
    currentTab: AppTab,
    onSelectTab: (AppTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .neuRaised(cornerRadius = 26.dp, elevation = 8.dp, blurRadius = 16.dp)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceAround,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DockTabItem(
            tab = AppTab.DASHBOARD,
            selected = currentTab == AppTab.DASHBOARD,
            onClick = { onSelectTab(AppTab.DASHBOARD) },
        )
        DockTabItem(
            tab = AppTab.WORKOUT,
            selected = currentTab == AppTab.WORKOUT,
            onClick = { onSelectTab(AppTab.WORKOUT) },
        )
        NeuIconButton(
            icon = Icons.Rounded.CameraAlt,
            contentDescription = "AI Food Scanner",
            size = 52.dp,
            accent = true,
            onClick = { onSelectTab(AppTab.SCANNER) },
        )
        DockTabItem(
            tab = AppTab.PROGRESS,
            selected = currentTab == AppTab.PROGRESS,
            onClick = { onSelectTab(AppTab.PROGRESS) },
        )
        DockTabItem(
            tab = AppTab.FOOD_DB,
            selected = currentTab == AppTab.FOOD_DB,
            onClick = { onSelectTab(AppTab.FOOD_DB) },
        )
    }
}

@Composable
private fun DockTabItem(
    tab: AppTab,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val bgMod = if (selected) {
        Modifier.neuInset(
            cornerRadius = 14.dp,
            depth = 3.dp,
            blurRadius = 6.dp,
        )
    } else {
        Modifier
    }

    Column(
        modifier = Modifier
            .then(bgMod)
            .clip(RoundedCornerShape(14.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = tab.icon,
            contentDescription = tab.label,
            tint = if (selected) NeuColors.EmeraldDark else NeuColors.TextMuted,
            modifier = Modifier.size(21.dp),
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = tab.label,
            style = MaterialTheme.typography.bodySmall.copy(
                color = if (selected) NeuColors.EmeraldDark else NeuColors.TextMuted,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            ),
        )
    }
}
