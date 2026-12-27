package com.example.ui

import android.Manifest
import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.ModelTraining
import androidx.compose.material.icons.outlined.Troubleshoot
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.ModelTraining
import androidx.compose.material.icons.rounded.Troubleshoot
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.ui.components.SetupChecklistSheet
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ProbeScreen
import com.example.ui.screens.TrainScreen
import com.example.ui.screens.WriteScreen
import com.example.ui.theme.AccentCyan
import com.example.ui.theme.ObsidianCanvas
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.launch

private enum class PenRoute(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    HOME("home", R.string.nav_home, Icons.Rounded.Home, Icons.Outlined.Home),
    TRAIN("train", R.string.nav_train, Icons.Rounded.ModelTraining, Icons.Outlined.ModelTraining),
    WRITE("write", R.string.nav_write, Icons.Rounded.Edit, Icons.Outlined.Edit),
    PROBE("probe", R.string.nav_probe, Icons.Rounded.Troubleshoot, Icons.Outlined.Troubleshoot),
}

@Composable
fun PenWriteApp(viewModel: PenWriteViewModel) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val bleState by viewModel.bleState.collectAsStateWithLifecycle()
    val audioState by viewModel.audioState.collectAsStateWithLifecycle()
    val toneState by viewModel.toneState.collectAsStateWithLifecycle()
    val phoneSensors by viewModel.phoneSensorState.collectAsStateWithLifecycle()
    val allSamples by viewModel.allSamples.collectAsStateWithLifecycle()
    val recentLogs by viewModel.recentLogs.collectAsStateWithLifecycle()
    val savedTranscripts by viewModel.savedTranscripts.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        viewModel.toastEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val requiredPermissions = remember {
        buildList {
            add(Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(Manifest.permission.BLUETOOTH_SCAN)
                add(Manifest.permission.BLUETOOTH_CONNECT)
            } else {
                add(Manifest.permission.ACCESS_FINE_LOCATION)
            }
            add(Manifest.permission.ACCESS_COARSE_LOCATION)
        }.toTypedArray()
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val bleOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            grants[Manifest.permission.BLUETOOTH_SCAN] == true || viewModel.bleManager.hasBlePermissions()
        } else {
            grants[Manifest.permission.ACCESS_FINE_LOCATION] == true || viewModel.bleManager.hasBlePermissions()
        }
        val micOk = grants[Manifest.permission.RECORD_AUDIO] == true || viewModel.audioEngine.hasRecordPermission()
        if (bleOk) viewModel.startBleScan(autoConnectCmf = true)
        if (micOk && !audioState.isRunning) viewModel.startScoMic()
    }

    // SAF JSON Backup (zero storage permission needed)
    val backupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    val json = viewModel.buildBackupJson()
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(json.toByteArray(Charsets.UTF_8))
                    }
                    snackbarHostState.showSnackbar("Backup JSON saved!")
                } catch (t: Exception) {
                    snackbarHostState.showSnackbar("Backup error: ${t.message}")
                }
            }
        }
    }

    // SAF JSON Restore (zero storage permission needed)
    val restoreLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    val json = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    if (json != null) viewModel.restoreBackupJson(json)
                } catch (t: Exception) {
                    Toast.makeText(context, "Restore failed: ${t.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    fun sharePlainText(subject: String, text: String) {
        if (text.isBlank()) return
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(intent, subject))
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: PenRoute.HOME.route

    fun navigateTo(route: PenRoute) {
        navController.navigate(route.route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(Color(0xFF0E212E), ObsidianCanvas),
                    radius = 900f,
                )
            )
    ) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = ObsidianSurface,
                        contentColor = TextPrimary,
                        windowInsets = WindowInsets.navigationBars,
                    ) {
                        for (item in PenRoute.entries) {
                            val selected = currentRoute == item.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTo(item) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = stringResource(item.labelRes),
                                    )
                                },
                                label = { Text(stringResource(item.labelRes)) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = AccentCyan,
                                    selectedTextColor = AccentCyan,
                                    indicatorColor = AccentCyan.copy(alpha = 0.16f),
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary,
                                ),
                                modifier = Modifier.testTag("nav_${item.route}"),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                if (useRail) {
                    NavigationRail(
                        containerColor = ObsidianSurface,
                        modifier = Modifier.fillMaxHeight().windowInsetsPadding(WindowInsets.navigationBars),
                    ) {
                        for (item in PenRoute.entries) {
                            val selected = currentRoute == item.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTo(item) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = stringResource(item.labelRes),
                                    )
                                },
                                label = { Text(stringResource(item.labelRes)) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = AccentCyan,
                                    selectedTextColor = AccentCyan,
                                    indicatorColor = AccentCyan.copy(alpha = 0.16f),
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary,
                                ),
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    NavHost(
                        navController = navController,
                        startDestination = PenRoute.HOME.route,
                        modifier = Modifier.widthIn(max = 720.dp).fillMaxSize(),
                    ) {
                        composable(PenRoute.HOME.route) {
                            HomeScreen(
                                uiState = uiState,
                                bleState = bleState,
                                audioState = audioState,
                                sampleCount = allSamples.size,
                                onOpenSetup = { viewModel.openSetupSheet() },
                                onNavigateTrain = { navigateTo(PenRoute.TRAIN) },
                                onNavigateWrite = { navigateTo(PenRoute.WRITE) },
                                onNavigateProbe = { navigateTo(PenRoute.PROBE) },
                                onBackupJson = { backupLauncher.launch("penwrite_backup.json") },
                                onRestoreJson = { restoreLauncher.launch(arrayOf("application/json", "*/*")) },
                                onShareLogs = {
                                    scope.launch { sharePlainText("PenWrite Diagnostics", viewModel.buildLogsText()) }
                                },
                                onSwitchPhoneMic = {
                                    if (!viewModel.audioEngine.hasRecordPermission()) {
                                        permissionLauncher.launch(requiredPermissions)
                                    } else {
                                        viewModel.switchToPhoneMic()
                                    }
                                },
                            )
                        }
                        composable(PenRoute.TRAIN.route) {
                            TrainScreen(
                                uiState = uiState,
                                bleState = bleState,
                                audioState = audioState,
                                allSamples = allSamples,
                                onSelectStage = viewModel::selectStage,
                                onSelectLabel = viewModel::selectTrainLabel,
                                onRecordSample = {
                                    if (!viewModel.audioEngine.hasRecordPermission()) {
                                        permissionLauncher.launch(requiredPermissions)
                                    }
                                    viewModel.recordTrainingSample()
                                },
                                onDeleteLast = viewModel::deleteLastSample,
                                onClearLabel = viewModel::clearCurrentLabel,
                                onStartScoMic = {
                                    if (!viewModel.audioEngine.hasRecordPermission()) {
                                        permissionLauncher.launch(requiredPermissions)
                                    } else viewModel.startScoMic()
                                },
                                onSwitchPhoneMic = { viewModel.switchToPhoneMic() },
                            )
                        }
                        composable(PenRoute.WRITE.route) {
                            WriteScreen(
                                uiState = uiState,
                                audioState = audioState,
                                sampleCount = allSamples.size,
                                savedTranscripts = savedTranscripts,
                                onCaptureLetter = {
                                    if (!viewModel.audioEngine.hasRecordPermission()) {
                                        permissionLauncher.launch(requiredPermissions)
                                    }
                                    viewModel.captureAndRecognizeLetter()
                                },
                                onOverrideLastChar = viewModel::replaceLastChar,
                                onApplySuggestion = viewModel::applyWordSuggestion,
                                onSpace = viewModel::appendSpace,
                                onBackspace = viewModel::backspace,
                                onClear = viewModel::clearWrittenText,
                                onSpeak = viewModel::speakWrittenText,
                                onToggleVoicePrompts = viewModel::toggleVoicePrompts,
                                onShareText = { txt -> sharePlainText("PenWrite Text", txt) },
                                onSaveTranscript = viewModel::saveWrittenTranscript,
                                onDeleteTranscript = viewModel::deleteTranscript,
                                onGoToTrain = { navigateTo(PenRoute.TRAIN) },
                            )
                        }
                        composable(PenRoute.PROBE.route) {
                            ProbeScreen(
                                uiState = uiState,
                                bleState = bleState,
                                toneState = toneState,
                                phoneSensors = phoneSensors,
                                allSamples = allSamples,
                                logs = recentLogs,
                                onReevaluate = viewModel::triggerEvaluation,
                                onScanBle = {
                                    if (!viewModel.bleManager.hasBlePermissions()) {
                                        permissionLauncher.launch(requiredPermissions)
                                    } else viewModel.startBleScan(autoConnectCmf = false)
                                },
                                onStopScan = viewModel::stopBleScan,
                                onToggleCmfFilter = viewModel::toggleCmfFilter,
                                onConnectDevice = viewModel::connectBleDevice,
                                onDisconnect = viewModel::disconnectBle,
                                onSelectActionTag = viewModel::setVendorActionTag,
                                onClearTouchLogs = viewModel::clearTouchLogs,
                                onToggleTone17kHz = viewModel::toggleTone17kHz,
                                onShareLogs = {
                                    scope.launch { sharePlainText("PenWrite Diagnostics", viewModel.buildLogsText()) }
                                },
                                onClearLogs = viewModel::clearLogs,
                            )
                        }
                    }
                }
            }
        }
    }

    if (uiState.showSetupSheet) {
        SetupChecklistSheet(
            bluetoothEnabled = viewModel.bleManager.isBluetoothEnabled(),
            inEarOffChecked = uiState.inEarOffChecked,
            phoneSteadyChecked = uiState.phoneSteadyChecked,
            bleState = bleState,
            audioState = audioState,
            toneState = toneState,
            onToggleInEarOff = viewModel::toggleInEarOffChecked,
            onTogglePhoneSteady = viewModel::togglePhoneSteadyChecked,
            onRequestPermissionsAndScan = {
                if (!viewModel.bleManager.hasBlePermissions() || !viewModel.audioEngine.hasRecordPermission()) {
                    permissionLauncher.launch(requiredPermissions)
                } else {
                    viewModel.startBleScan(autoConnectCmf = true)
                }
            },
            onConnectDevice = viewModel::connectBleDevice,
            onStartScoMic = {
                if (!viewModel.audioEngine.hasRecordPermission()) {
                    permissionLauncher.launch(requiredPermissions)
                } else viewModel.startScoMic()
            },
            onSwitchPhoneMic = {
                if (!viewModel.audioEngine.hasRecordPermission()) {
                    permissionLauncher.launch(requiredPermissions)
                } else viewModel.switchToPhoneMic()
            },
            onRefreshVolume = viewModel::refreshVolume,
            onDismiss = viewModel::closeSetupSheet,
        )
    }
}
