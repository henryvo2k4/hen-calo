package com.hencalo

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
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
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Dashboard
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hencalo.ui.MainViewModel
import com.hencalo.ui.dashboard.DashboardScreen
import com.hencalo.ui.foodsearch.FoodSearchScreen
import com.hencalo.ui.onboarding.OnboardingScreen
import com.hencalo.ui.scanner.AiFoodScannerScreen
import com.hencalo.ui.settings.SettingsScreen
import com.hencalo.ui.theme.HenCaloTheme
import com.hencalo.ui.theme.NeuColors
import com.hencalo.ui.theme.NeuIconButton
import com.hencalo.ui.theme.neuInset
import com.hencalo.ui.theme.neuRaised

enum class AppTab(val label: String, val icon: ImageVector) {
    DASHBOARD("Dashboard", Icons.Rounded.Dashboard),
    SCANNER("AI Scan", Icons.Rounded.CameraAlt),
    FOOD_DB("Food DB", Icons.Rounded.RestaurantMenu),
    SETTINGS("Settings", Icons.Rounded.Settings),
}

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels {
        MainViewModel.factory((application as HenCaloApplication).repository)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            HenCaloTheme {
                HenCaloAppRoot(viewModel = viewModel)
            }
        }
    }
}

@Composable
private fun HenCaloAppRoot(viewModel: MainViewModel) {
    val dashboardState by viewModel.dashboardState.collectAsState()
    val scannerState by viewModel.scannerState.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val selectedCategory by viewModel.selectedCategory.collectAsState()
    val searchResults by viewModel.searchResults.collectAsState()
    val coachSuggestion by viewModel.coachSuggestion.collectAsState()
    val statusMessage by viewModel.statusMessage.collectAsState()

    var currentTab by remember { mutableStateOf(AppTab.DASHBOARD) }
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
                            onPreviousDay = viewModel::previousDay,
                            onNextDay = viewModel::nextDay,
                            onResetToday = viewModel::resetToToday,
                            onOpenScanner = { currentTab = AppTab.SCANNER },
                            onOpenFoodSearch = { currentTab = AppTab.FOOD_DB },
                            onAddWater = viewModel::addWater,
                            onUndoWater = viewModel::undoWater,
                            onLogWeight = viewModel::logWeight,
                            onLogQuickWorkout = viewModel::logQuickWorkout,
                            onDeleteMeal = viewModel::deleteMeal,
                            onDeleteActivity = viewModel::deleteActivity,
                            onRequestAiSuggestion = viewModel::requestQuickAiMealSuggestion,
                        )

                        AppTab.SCANNER -> AiFoodScannerScreen(
                            scannerState = scannerState,
                            hasApiKey = dashboardState.aiSettings.geminiApiKey.isNotBlank(),
                            onAnalyzePhoto = viewModel::analyzeMealPhoto,
                            onUpdateMultiplier = viewModel::updateScannedItemMultiplier,
                            onRemoveItem = viewModel::removeScannedItem,
                            onSelectMealSlot = viewModel::updateScannedMealSlot,
                            onSaveMeal = {
                                viewModel.saveScannedMeal {
                                    currentTab = AppTab.DASHBOARD
                                }
                            },
                            onReset = viewModel::resetScanner,
                            onOpenSettings = { currentTab = AppTab.SETTINGS },
                        )

                        AppTab.FOOD_DB -> FoodSearchScreen(
                            query = searchQuery,
                            selectedCategory = selectedCategory,
                            results = searchResults,
                            onQueryChange = viewModel::onSearchQueryChanged,
                            onCategorySelect = viewModel::onCategorySelected,
                            onLogCatalogItem = viewModel::logCatalogFood,
                            onLogManualFood = viewModel::logManualFood,
                        )

                        AppTab.SETTINGS -> SettingsScreen(
                            profile = dashboardState.profile,
                            aiSettings = dashboardState.aiSettings,
                            rustCoreVersion = viewModel.rustCoreVersion,
                            onSaveAiSettings = viewModel::saveGeminiSettings,
                            onEditProfile = { isEditingProfile = true },
                        )
                    }

                    // Sculpted Floating Neumorphic Bottom Navigation Dock
                    NeuBottomDock(
                        currentTab = currentTab,
                        onSelectTab = { currentTab = it },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = 20.dp, vertical = 14.dp),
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
            .neuRaised(cornerRadius = 28.dp, elevation = 8.dp, blurRadius = 14.dp)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceAround,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DockTabItem(
            tab = AppTab.DASHBOARD,
            selected = currentTab == AppTab.DASHBOARD,
            onClick = { onSelectTab(AppTab.DASHBOARD) },
        )
        DockTabItem(
            tab = AppTab.FOOD_DB,
            selected = currentTab == AppTab.FOOD_DB,
            onClick = { onSelectTab(AppTab.FOOD_DB) },
        )
        // Center Raised Emerald AI Scan Button
        NeuIconButton(
            icon = Icons.Rounded.CameraAlt,
            contentDescription = "AI Food Scanner",
            size = 54.dp,
            accent = true,
            onClick = { onSelectTab(AppTab.SCANNER) },
        )
        DockTabItem(
            tab = AppTab.SETTINGS,
            selected = currentTab == AppTab.SETTINGS,
            onClick = { onSelectTab(AppTab.SETTINGS) },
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
        Modifier.neuInset(cornerRadius = 16.dp, depth = 3.dp, blurRadius = 6.dp)
    } else {
        Modifier
    }

    Column(
        modifier = Modifier
            .then(bgMod)
            .clip(RoundedCornerShape(16.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = tab.icon,
            contentDescription = tab.label,
            tint = if (selected) NeuColors.EmeraldDark else NeuColors.TextMuted,
            modifier = Modifier.size(22.dp),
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
