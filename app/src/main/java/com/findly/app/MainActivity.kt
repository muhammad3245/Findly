package com.findly.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.findly.app.designsystem.FindlyTheme
import com.findly.app.designsystem.LocalFindlyPalette
import com.findly.app.features.bluetooth.BluetoothDetectorScreen
import com.findly.app.features.compatibility.HardwareCompatibilityScreen
import com.findly.app.features.dashboard.DashboardScreen
import com.findly.app.features.devices.DeviceDetailsScreen
import com.findly.app.features.devices.DeviceSelectionScreen
import com.findly.app.features.discovery.ConnectionTimelineScreen
import com.findly.app.features.discovery.DiscoveryHistoryScreen
import com.findly.app.features.discovery.FindNearbyScreen
import com.findly.app.features.discovery.MultiTechPanelScreen
import com.findly.app.features.location.CloudRelayScreen
import com.findly.app.features.location.LocationMapScreen
import com.findly.app.features.onboarding.AccountSetupScreen
import com.findly.app.features.onboarding.OnboardingScreen
import com.findly.app.features.pairing.NfcPairingHelper
import com.findly.app.features.pairing.PairingScreen
import com.findly.app.features.settings.AppSettingsScreen
import com.findly.app.features.settings.BatteryProfilesScreen
import com.findly.app.features.settings.NotificationSettingsScreen
import com.findly.app.features.settings.PermissionsScreen
import com.findly.app.features.settings.PrivacyDashboardScreen
import com.findly.app.features.wifi.RoomCalibrationScreen
import com.findly.app.navigation.FindlyRoutes
import com.findly.app.services.FindlyWidgetProvider
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val launchRoute = intent?.getStringExtra(FindlyWidgetProvider.EXTRA_START_ROUTE)
        val nfcUri = NfcPairingHelper.extractPairingUriFromIntent(intent)

        setContent {
            val vm: FindlyViewModel = viewModel()
            val settings by vm.settings.collectAsStateWithLifecycle()

            LaunchedEffect(nfcUri) {
                if (nfcUri != null) {
                    vm.showBanner("NFC pairing tag detected — open Pair Device to confirm")
                }
            }

            FindlyTheme(
                themeId = settings.themeId,
                appearanceMode = settings.appearanceMode,
                fontScale = settings.fontScale
            ) {
                FindlyRootApp(vm = vm, initialShortcutRoute = launchRoute)
            }
        }
    }
}

@Composable
private fun FindlyRootApp(
    vm: FindlyViewModel,
    initialShortcutRoute: String?
) {
    val palette = LocalFindlyPalette.current
    val settings by vm.settings.collectAsStateWithLifecycle()
    val banner by vm.statusBanner.collectAsStateWithLifecycle()
    val navController = rememberNavController()

    val startDestination = when {
        !settings.onboardingCompleted -> FindlyRoutes.ONBOARDING
        !settings.accountSetupCompleted -> FindlyRoutes.ACCOUNT_SETUP
        initialShortcutRoute == "find_nearby" -> FindlyRoutes.FIND_NEARBY
        else -> FindlyRoutes.DASHBOARD
    }

    LaunchedEffect(banner) {
        if (banner != null) {
            delay(2600)
            vm.clearBanner()
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    val topLevelTabs = listOf(
        Triple(FindlyRoutes.DASHBOARD, "Home", Icons.Rounded.Home),
        Triple(FindlyRoutes.DEVICES, "Devices", Icons.Rounded.Devices),
        Triple(FindlyRoutes.FIND_NEARBY, "Find", Icons.Rounded.Radar),
        Triple(FindlyRoutes.MULTI_TECH_PANEL, "Diagnostics", Icons.Rounded.Tune)
    )
    val showBottomBar = currentRoute in topLevelTabs.map { it.first }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = palette.bg,
            bottomBar = {
                if (showBottomBar) {
                    NavigationBar(
                        containerColor = palette.card,
                        tonalElevation = 0.dp
                    ) {
                        topLevelTabs.forEach { (route, label, icon) ->
                            val selected = currentRoute == route
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = { Icon(icon, contentDescription = label) },
                                label = { Text(label) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = palette.accent,
                                    selectedTextColor = palette.accent,
                                    indicatorColor = palette.accentSoft,
                                    unselectedIconColor = palette.textMuted,
                                    unselectedTextColor = palette.textMuted
                                )
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            NavHost(
                navController = navController,
                startDestination = startDestination,
                modifier = Modifier.padding(innerPadding)
            ) {
                composable(FindlyRoutes.ONBOARDING) {
                    OnboardingScreen(
                        onFinish = {
                            vm.completeOnboarding()
                            navController.navigate(FindlyRoutes.ACCOUNT_SETUP) {
                                popUpTo(FindlyRoutes.ONBOARDING) { inclusive = true }
                            }
                        }
                    )
                }

                composable(FindlyRoutes.ACCOUNT_SETUP) {
                    AccountSetupScreen(
                        initialOwnerName = settings.ownerName,
                        initialDeviceName = settings.localDeviceName,
                        initialRole = settings.deviceRole,
                        onSave = { owner, devName, role ->
                            vm.saveAccountSetup(owner, devName, role)
                            navController.navigate(FindlyRoutes.DASHBOARD) {
                                popUpTo(FindlyRoutes.ACCOUNT_SETUP) { inclusive = true }
                            }
                        }
                    )
                }

                composable(FindlyRoutes.DASHBOARD) {
                    DashboardScreen(
                        vm = vm,
                        onOpenFindNearby = { navController.navigate(FindlyRoutes.FIND_NEARBY) },
                        onOpenLocationMap = { navController.navigate(FindlyRoutes.LOCATION_MAP) },
                        onOpenPairing = { navController.navigate(FindlyRoutes.PAIRING) },
                        onOpenDeviceDetails = { id -> navController.navigate(FindlyRoutes.deviceDetails(id)) },
                        onOpenDiagnostics = { navController.navigate(FindlyRoutes.MULTI_TECH_PANEL) },
                        onOpenSettings = { navController.navigate(FindlyRoutes.APP_SETTINGS) },
                        onOpenNotifications = { navController.navigate(FindlyRoutes.NOTIFICATION_SETTINGS) },
                        onOpenPrivacy = { navController.navigate(FindlyRoutes.PRIVACY_DASHBOARD) },
                        onOpenPermissions = { navController.navigate(FindlyRoutes.PERMISSIONS) },
                        onOpenRoomCalibration = { navController.navigate(FindlyRoutes.ROOM_CALIBRATION) },
                        onOpenCloudRelay = { navController.navigate(FindlyRoutes.CLOUD_RELAY) }
                    )
                }

                composable(FindlyRoutes.DEVICES) {
                    DeviceSelectionScreen(
                        vm = vm,
                        onOpenPairing = { navController.navigate(FindlyRoutes.PAIRING) },
                        onOpenDeviceDetails = { id -> navController.navigate(FindlyRoutes.deviceDetails(id)) }
                    )
                }

                composable(
                    route = FindlyRoutes.DEVICE_DETAILS,
                    arguments = listOf(navArgument("deviceId") { type = NavType.StringType })
                ) { entry ->
                    val deviceId = entry.arguments?.getString("deviceId") ?: ""
                    DeviceDetailsScreen(
                        deviceId = deviceId,
                        vm = vm,
                        onBack = { navController.popBackStack() },
                        onFindNearby = { navController.navigate(FindlyRoutes.FIND_NEARBY) },
                        onViewLocation = { navController.navigate(FindlyRoutes.LOCATION_MAP) },
                        onOpenHistory = { navController.navigate(FindlyRoutes.DISCOVERY_HISTORY) }
                    )
                }

                composable(FindlyRoutes.PAIRING) {
                    PairingScreen(
                        vm = vm,
                        onBack = { navController.popBackStack() },
                        onPairedSuccess = { navController.popBackStack() }
                    )
                }

                composable(FindlyRoutes.FIND_NEARBY) {
                    FindNearbyScreen(
                        vm = vm,
                        onBack = { navController.popBackStack() },
                        onOpenBleDetector = { navController.navigate(FindlyRoutes.BLUETOOTH_DETECTOR) },
                        onOpenMultiTech = { navController.navigate(FindlyRoutes.MULTI_TECH_PANEL) }
                    )
                }

                composable(FindlyRoutes.BLUETOOTH_DETECTOR) {
                    BluetoothDetectorScreen(
                        vm = vm,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(FindlyRoutes.MULTI_TECH_PANEL) {
                    MultiTechPanelScreen(
                        vm = vm,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(FindlyRoutes.LOCATION_MAP) {
                    LocationMapScreen(
                        vm = vm,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(FindlyRoutes.DISCOVERY_HISTORY) {
                    DiscoveryHistoryScreen(
                        vm = vm,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(FindlyRoutes.CONNECTION_TIMELINE) {
                    ConnectionTimelineScreen(
                        vm = vm,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(FindlyRoutes.HARDWARE_COMPATIBILITY) {
                    HardwareCompatibilityScreen(
                        vm = vm,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(FindlyRoutes.PRIVACY_DASHBOARD) {
                    PrivacyDashboardScreen(
                        vm = vm,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(FindlyRoutes.PERMISSIONS) {
                    PermissionsScreen(
                        vm = vm,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(FindlyRoutes.NOTIFICATION_SETTINGS) {
                    NotificationSettingsScreen(
                        vm = vm,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(FindlyRoutes.APP_SETTINGS) {
                    AppSettingsScreen(
                        vm = vm,
                        onBack = { navController.popBackStack() },
                        onOpenCompatibility = { navController.navigate(FindlyRoutes.HARDWARE_COMPATIBILITY) },
                        onOpenPermissions = { navController.navigate(FindlyRoutes.PERMISSIONS) },
                        onOpenBatteryProfiles = { navController.navigate(FindlyRoutes.BATTERY_PROFILES) },
                        onOpenTimeline = { navController.navigate(FindlyRoutes.CONNECTION_TIMELINE) }
                    )
                }

                composable(FindlyRoutes.BATTERY_PROFILES) {
                    BatteryProfilesScreen(
                        vm = vm,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(FindlyRoutes.ROOM_CALIBRATION) {
                    RoomCalibrationScreen(
                        vm = vm,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(FindlyRoutes.CLOUD_RELAY) {
                    CloudRelayScreen(
                        vm = vm,
                        onBack = { navController.popBackStack() }
                    )
                }
            }
        }

        // Top Capsule Toast Banner
        AnimatedVisibility(
            visible = banner != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 48.dp)
        ) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(palette.card)
                    .border(1.dp, palette.border, CircleShape)
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Text(text = banner ?: "", color = palette.textPrimary)
            }
        }
    }
}
