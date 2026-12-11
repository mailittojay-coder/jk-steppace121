package com.steppace.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.DirectionsWalk
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.steppace.service.StepService
import com.steppace.service.hasActivityPermission
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AppEntry()
        }
    }
}

/** Shows first-run setup until it is finished, then the main app. */
@Composable
private fun AppEntry(vm: MainViewModel = viewModel()) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    StepPaceTheme(dynamicColor = settings.dynamicColors) {
        if (settings.onboarded) {
            StepPaceRoot(vm)
        } else {
            OnboardingScreen(
                settings = settings,
                onChange = vm::updateSettings,
                onFinish = { vm.updateSettings { it.copy(onboarded = true) } },
            )
        }
    }
}

private enum class Tab(val label: String) { TODAY("Today"), WALK("Walk"), HISTORY("History"), SETTINGS("Settings") }

@Composable
private fun StepPaceRoot(vm: MainViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val live by vm.live.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val session by vm.session.collectAsStateWithLifecycle()
    val summary by vm.summary.collectAsStateWithLifecycle()
    val days by vm.days.collectAsStateWithLifecycle()
    val streak by vm.streak.collectAsStateWithLifecycle()
    val walks by vm.walks.collectAsStateWithLifecycle()
    val records by vm.records.collectAsStateWithLifecycle()
    val cadence by vm.cadenceAverage.collectAsStateWithLifecycle()
    val weekSteps by vm.weekSteps.collectAsStateWithLifecycle()

    var tab by rememberSaveable { mutableIntStateOf(Tab.TODAY.ordinal) }
    var asked by rememberSaveable { mutableStateOf(false) }
    var permissionGranted by remember { mutableStateOf(hasActivityPermission(context)) }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        permissionGranted = hasActivityPermission(context)
    }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                var days = 0
                var walkCount = 0
                var skipped = 0
                var failed = 0
                for (uri in uris) {
                    try {
                        val r = vm.importCsv(uri)
                        days += r.days
                        walkCount += r.walks
                        skipped += r.skipped
                    } catch (e: Exception) {
                        failed++
                    }
                }
                val message = if (failed > 0 && days + walkCount == 0) {
                    "Could not read that file. Pick the CSV files exported by JeKe StepPace."
                } else {
                    "Imported $days days and $walkCount walks" +
                        (if (skipped > 0) " ($skipped rows skipped)" else "") +
                        (if (failed > 0) ", $failed file(s) not recognised" else "")
                }
                Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            }
        }
    }

    fun requestPermission() {
        val wanted = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) add(Manifest.permission.ACTIVITY_RECOGNITION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (wanted.isEmpty()) {
            permissionGranted = true
        } else {
            launcher.launch(wanted.toTypedArray())
        }
    }

    fun openAppSettings() {
        context.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    fun exportData() {
        scope.launch {
            val uris = runCatching { vm.exportCsv() }.getOrNull() ?: return@launch
            val send = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = "text/csv"
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
                putExtra(Intent.EXTRA_SUBJECT, "JeKe StepPace data")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(send, "Export data"))
        }
    }

    // Re-check the permission (the user may have changed it in system settings) and make sure
    // the service is alive whenever the app comes to the foreground.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        permissionGranted = hasActivityPermission(context)
        if (permissionGranted && vm.settings.value.trackingEnabled) StepService.start(context)
    }

    LaunchedEffect(Unit) {
        if (!asked && !permissionGranted) {
            asked = true
            requestPermission()
        }
    }

    LaunchedEffect(permissionGranted, settings.trackingEnabled) {
        if (!settings.trackingEnabled) {
            StepService.stop(context)
        } else if (permissionGranted) {
            StepService.start(context)
        }
    }

    // Keep the screen awake while a walk is being recorded, if the user wants that.
    val keepOn = session != null && settings.keepScreenOn
    val view = LocalView.current
    DisposableEffect(keepOn) {
        view.keepScreenOn = keepOn
        onDispose { view.keepScreenOn = false }
    }

    Scaffold(
        bottomBar = {
            NavigationBar {
                Tab.values().forEach { t ->
                    NavigationBarItem(
                        selected = tab == t.ordinal,
                        onClick = { tab = t.ordinal },
                        icon = {
                            Icon(
                                when (t) {
                                    Tab.TODAY -> Icons.Filled.Home
                                    Tab.WALK -> Icons.Filled.DirectionsWalk
                                    Tab.HISTORY -> Icons.Filled.BarChart
                                    Tab.SETTINGS -> Icons.Filled.Settings
                                },
                                contentDescription = null,
                            )
                        },
                        label = { Text(t.label) },
                    )
                }
            }
        },
    ) { inner ->
        val body = Modifier.padding(inner)
        when (Tab.values()[tab]) {
            Tab.TODAY -> HomeScreen(
                live = live,
                settings = settings,
                streak = streak,
                weekSteps = weekSteps,
                permissionGranted = permissionGranted,
                onRequestPermission = ::requestPermission,
                onOpenAppSettings = ::openAppSettings,
                onEnableTracking = { vm.updateSettings { it.copy(trackingEnabled = true) } },
                modifier = body,
            )

            Tab.WALK -> WalkScreen(
                session = session,
                live = live,
                settings = settings,
                walks = walks,
                records = records,
                summary = summary,
                onStart = {
                    if (!permissionGranted) {
                        requestPermission()
                    } else {
                        if (!settings.trackingEnabled) vm.updateSettings { it.copy(trackingEnabled = true) }
                        StepService.start(context)
                        vm.tracker.startSession()
                    }
                },
                onPause = vm.tracker::pauseSession,
                onResume = vm.tracker::resumeSession,
                onStop = vm.tracker::stopSession,
                onDeleteWalk = vm.tracker::deleteSession,
                onDismissSummary = vm.tracker::dismissSummary,
                onCalibrate = vm.tracker::calibrateStride,
                modifier = body,
            )

            Tab.HISTORY -> HistoryScreen(
                days = days,
                units = settings.units,
                defaultGoal = settings.dailyGoal,
                weeklyGoal = settings.weeklyGoal,
                streak = streak,
                cadence = cadence,
                onResetCadence = vm::resetCadenceAverage,
                records = records,
                modifier = body,
            )

            Tab.SETTINGS -> SettingsScreen(
                settings = settings,
                onChange = vm::updateSettings,
                onExport = ::exportData,
                onImport = { importLauncher.launch(arrayOf("*/*")) },
                modifier = body,
            )
        }
    }
}
