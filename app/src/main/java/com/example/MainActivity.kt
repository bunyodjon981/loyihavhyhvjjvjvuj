package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.ManageAccounts
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.ManageAccounts
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.text.style.TextOverflow
import com.example.ui.MainViewModel
import com.example.ui.components.CyberBackdrop
import com.example.ui.screens.AccountsScreen
import com.example.ui.screens.ControlScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.LivePlayerScreen
import com.example.ui.screens.LogsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.DeepObsidian
import com.example.ui.theme.GlassNavy
import com.example.ui.theme.MilliydamanMonitorTheme
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.TextSecondary

private object Routes {
    const val CONTROL = "boshqaruv"
    const val ACCOUNTS = "akkaunt"
    const val HISTORY = "tarix"
    const val LOGS = "loglar"
    const val SETTINGS = "sozlamalar"
    const val LIVE = "live"
}

private data class BottomTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MilliydamanMonitorTheme {
                MonitorRootApp()
            }
        }
    }
}

@Composable
fun MonitorRootApp(
    viewModel: MainViewModel = viewModel()
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    val runtimeState by viewModel.runtimeState.collectAsStateWithLifecycle()
    val accounts by viewModel.accounts.collectAsStateWithLifecycle()
    val selectedAccountId by viewModel.selectedAccountIdForAuth.collectAsStateWithLifecycle()
    val authErrorMessage by viewModel.authErrorMessage.collectAsStateWithLifecycle()
    val logs by viewModel.logs.collectAsStateWithLifecycle()
    val sentCodes by viewModel.sentCodes.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()

    var isBatteryIgnored by remember { mutableStateOf(viewModel.isBatteryOptimizationIgnored()) }
    val checkNotificationsAllowed: () -> Boolean = {
        val systemEnabled = NotificationManagerCompat.from(context).areNotificationsEnabled()
        val runtimeGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        systemEnabled && runtimeGranted
    }
    var isNotificationAllowed by remember { mutableStateOf(checkNotificationsAllowed()) }

    var pendingActionAfterNotif by remember { mutableStateOf<(() -> Unit)?>(null) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        isNotificationAllowed = checkNotificationsAllowed()
        pendingActionAfterNotif?.invoke()
        pendingActionAfterNotif = null
    }

    val runWithNotificationPermission: (action: () -> Unit) -> Unit = { action ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (granted) {
                isNotificationAllowed = checkNotificationsAllowed()
                action()
            } else {
                pendingActionAfterNotif = action
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        } else {
            action()
        }
    }

    val startServiceWithPermissionCheck: () -> Unit = {
        runWithNotificationPermission {
            viewModel.startMonitorService()
        }
    }

    val handleToggleAccount: (Long, Boolean) -> Unit = { accountId, active ->
        if (active) {
            runWithNotificationPermission {
                viewModel.toggleAccountActive(accountId, true)
            }
        } else {
            viewModel.toggleAccountActive(accountId, false)
        }
    }

    val handleToggleAllAccounts: (Boolean) -> Unit = { active ->
        if (active) {
            runWithNotificationPermission {
                viewModel.toggleAllAccounts(true)
            }
        } else {
            viewModel.toggleAllAccounts(false)
        }
    }

    val openNotificationSettings: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            }
            runCatching { context.startActivity(intent) }
        }
    }

    val openBatteryOptimizationSettings: () -> Unit = {
        val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:${context.packageName}")
        }
        val fallbackIntent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        runCatching {
            context.startActivity(intent)
        }.onFailure {
            runCatching { context.startActivity(fallbackIntent) }
        }
    }

    var autoCheckedLaunch by remember { mutableStateOf(false) }
    LaunchedEffect(accounts) {
        if (!autoCheckedLaunch && accounts.isNotEmpty()) {
            autoCheckedLaunch = true
            val hasActiveAccount = accounts.any {
                it.status == com.example.data.db.AccountStatus.CONNECTED && it.isActive
            }
            if (hasActiveAccount && !runtimeState.isServiceRunning) {
                startServiceWithPermissionCheck()
            }
        }
    }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED &&
            pendingActionAfterNotif == null
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        viewModel.toastEvents.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isBatteryIgnored = viewModel.isBatteryOptimizationIgnored()
                isNotificationAllowed = checkNotificationsAllowed()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val tabs = remember {
        listOf(
            BottomTab(Routes.CONTROL, "Boshqaruv", Icons.Filled.Dashboard, Icons.Outlined.Dashboard, "tab_boshqaruv"),
            BottomTab(Routes.ACCOUNTS, "Akkaunt", Icons.Filled.ManageAccounts, Icons.Outlined.ManageAccounts, "tab_akkaunt"),
            BottomTab(Routes.HISTORY, "Tarix", Icons.Filled.History, Icons.Outlined.History, "tab_tarix"),
            BottomTab(Routes.LOGS, "Loglar", Icons.Filled.Terminal, Icons.Outlined.Terminal, "tab_loglar"),
            BottomTab(Routes.SETTINGS, "Sozlama", Icons.Filled.Settings, Icons.Outlined.Settings, "tab_sozlamalar")
        )
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: Routes.CONTROL
    val showNavigation = currentRoute != Routes.LIVE
    val isExpandedWidth = LocalConfiguration.current.screenWidthDp >= 720

    CyberBackdrop {
        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (showNavigation && !isExpandedWidth) {
                    NavigationBar(
                        containerColor = GlassNavy.copy(alpha = 0.94f),
                        tonalElevation = 0.dp
                    ) {
                        tabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(tab.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = {
                                    Text(
                                        text = tab.label,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = DeepObsidian,
                                    selectedTextColor = NeonCyan,
                                    indicatorColor = NeonCyan,
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary
                                ),
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (showNavigation && isExpandedWidth) {
                    NavigationRail(
                        containerColor = GlassNavy.copy(alpha = 0.94f)
                    ) {
                        tabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(tab.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = DeepObsidian,
                                    selectedTextColor = NeonCyan,
                                    indicatorColor = NeonCyan,
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary
                                )
                            )
                        }
                    }
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    NavHost(
                        navController = navController,
                        startDestination = Routes.CONTROL
                    ) {
                        composable(Routes.CONTROL) {
                            ControlScreen(
                                runtimeState = runtimeState,
                                accounts = accounts,
                                settings = settings,
                                isBatteryIgnored = isBatteryIgnored,
                                isNotificationAllowed = isNotificationAllowed,
                                isBusy = isBusy,
                                onStartService = startServiceWithPermissionCheck,
                                onStopService = viewModel::stopMonitorService,
                                onToggleAccountActive = handleToggleAccount,
                                onToggleAllAccounts = handleToggleAllAccounts,
                                onSendManualCode = viewModel::sendManualCode,
                                onCheckBotLive = viewModel::checkBotLive,
                                onOpenLiveScreen = { navController.navigate(Routes.LIVE) },
                                onRefreshFrame = viewModel::captureSingleFrameNow,
                                onOpenBatterySettings = openBatteryOptimizationSettings,
                                onRequestNotificationPermission = openNotificationSettings
                            )
                        }
                        composable(Routes.ACCOUNTS) {
                            AccountsScreen(
                                accounts = accounts,
                                selectedAccountId = selectedAccountId,
                                authErrorMessage = authErrorMessage,
                                isBusy = isBusy,
                                onRequestCode = viewModel::requestTelegramCode,
                                onSelectAccountForAuth = viewModel::selectAccountForAuth,
                                onConnectAccount = viewModel::connectWithCode,
                                onReconnectAccount = viewModel::reconnectAccount,
                                onDisconnectAccount = viewModel::disconnectAccount,
                                onDeleteAccount = viewModel::deleteAccount,
                                onToggleAccountActive = handleToggleAccount
                            )
                        }
                        composable(Routes.HISTORY) {
                            HistoryScreen(
                                sentCodes = sentCodes,
                                onResendCode = viewModel::sendManualCode,
                                onClearHistory = viewModel::clearHistory
                            )
                        }
                        composable(Routes.LOGS) {
                            LogsScreen(
                                logs = logs,
                                sentCodes = sentCodes,
                                isBatteryIgnored = isBatteryIgnored,
                                onOpenBatterySettings = openBatteryOptimizationSettings,
                                onClearLogs = viewModel::clearLogs
                            )
                        }
                        composable(Routes.SETTINGS) {
                            SettingsScreen(
                                settings = settings,
                                accountsCount = accounts.size,
                                isBatteryIgnored = isBatteryIgnored,
                                onSaveApiCredentials = viewModel::saveApiCredentials,
                                onSavePollInterval = viewModel::savePollInterval,
                                onOpenBatterySettings = openBatteryOptimizationSettings
                            )
                        }
                        composable(Routes.LIVE) {
                            LivePlayerScreen(
                                streamUrl = settings.streamUrl,
                                runtimeState = runtimeState,
                                onBack = { navController.popBackStack() },
                                onAnalyzeLiveFrame = viewModel::analyzeLivePlayerBitmap
                            )
                        }
                    }
                }
            }
        }
    }
}
