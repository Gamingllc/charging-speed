package com.example.chargingspeed

import android.annotation.SuppressLint
import android.content.*
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.time.Duration.Companion.seconds

private const val HISTORY_PREFS_NAME = "history"
private const val HISTORY_KEY_POINTS = "points"
private const val MAX_HISTORY_POINTS = 200
private const val ROLLING_WINDOW_SIZE = 10

private fun <T> SnapshotStateList<T>.trimOldestToMax(maxSize: Int) {
    val overflow = size - maxSize
    if (overflow > 0) {
        repeat(overflow) { removeAt(0) }
    }
}

private fun loadHistoryPoints(prefs: SharedPreferences): List<Int> {
    val raw = prefs.getString(HISTORY_KEY_POINTS, null).orEmpty()
    if (raw.isBlank()) return emptyList()
    return raw.split(",")
        .mapNotNull { it.trim().toIntOrNull()?.coerceIn(0, 100) }
        .takeLast(MAX_HISTORY_POINTS)
}

private fun saveHistoryPoints(prefs: SharedPreferences, points: List<Int>) {
    val serialized = points.takeLast(MAX_HISTORY_POINTS).joinToString(",")
    prefs.edit { putString(HISTORY_KEY_POINTS, serialized) }
}

private fun loadTimes(prefs: SharedPreferences): List<Long> =
    prefs.getString("times", "").orEmpty()
        .split(",")
        .mapNotNull { it.toLongOrNull() }

private fun recordHistorySample(
    prefs: SharedPreferences,
    history: SnapshotStateList<Int>,
    sample: Int
) {
    val clamped = sample.coerceIn(0, 100)
    // Keep at least two points so a line renders even before a 1% level change
    val shouldAppend = history.size < 2 || history.lastOrNull() != clamped
    if (shouldAppend) {
        history.add(clamped)
        history.trimOldestToMax(MAX_HISTORY_POINTS)
        saveHistoryPoints(prefs, history)
        val old = loadTimes(prefs).takeLast(history.size - 1)
        val padding = List(history.size - 1 - old.size) { 0L } // unknown times
        val times = padding + old + System.currentTimeMillis()
        prefs.edit { putString("times", times.joinToString(",")) }
    }
}

private fun formatPowerSource(plugged: Int): String {
    if (plugged == 0) return "Battery"
    val sources = buildList {
        if (plugged and BatteryManager.BATTERY_PLUGGED_AC != 0) add("AC")
        if (plugged and BatteryManager.BATTERY_PLUGGED_USB != 0) add("USB")
        if (plugged and BatteryManager.BATTERY_PLUGGED_WIRELESS != 0) add("Wireless")
        if (plugged and BatteryManager.BATTERY_PLUGGED_DOCK != 0) add("Dock")
    }
    return if (sources.isNotEmpty()) sources.joinToString(" + ") else "Unknown"
}

private fun formatDeviceName(): String {
    val manufacturer = Build.MANUFACTURER?.trim().orEmpty()
    val model = Build.MODEL?.trim().orEmpty()
    val formattedManufacturer = manufacturer.replaceFirstChar { ch ->
        if (ch.isLowerCase()) ch.titlecase(Locale.getDefault()) else ch.toString()
    }
    return when {
        formattedManufacturer.isEmpty() -> model.ifEmpty { "Unknown" }
        model.startsWith(formattedManufacturer, ignoreCase = true) -> model
        else -> "$formattedManufacturer $model".trim()
    }
}

@SuppressLint("PrivateApi")
private fun readDesignCapacityMah(context: Context): Int? {
    return try {
        val powerProfileClass = Class.forName("com.android.internal.os.PowerProfile")
        val constructor = powerProfileClass.getConstructor(Context::class.java)
        val profile = constructor.newInstance(context)
        val getBatteryCapacity = powerProfileClass.getMethod("getBatteryCapacity")
        val capacity = getBatteryCapacity.invoke(profile) as? Double
        capacity?.takeIf { it > 0.0 }?.toInt()
    } catch (_: Throwable) {
        null
    }
}

class Session {
    var peakWatts by mutableFloatStateOf(0f)
    val recentWatts = mutableStateListOf<Float>()
    val sessionWatts = mutableStateListOf<Float>()
    var showDetails by mutableStateOf(false)

    fun reset() {
        peakWatts = 0f
        recentWatts.clear()
        sessionWatts.clear()
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { App() }
    }
}

@Composable
fun App() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("settings", Context.MODE_PRIVATE) }
    var theme by remember { mutableStateOf(prefs.getString("theme", "System")!!) }
    var fahrenheit by remember { mutableStateOf(prefs.getBoolean("fahrenheit", false)) }
    var keepOn by remember { mutableStateOf(prefs.getBoolean("keepOn", false)) }
    val session = remember { Session() }
    var showSettings by remember { mutableStateOf(false) }

    val dark = when (theme) {
        "Dark" -> true
        "Light" -> false
        else -> isSystemInDarkTheme()
    }
    val view = LocalView.current

    SideEffect {
        view.keepScreenOn = keepOn
        val clear = android.graphics.Color.TRANSPARENT
        val bars = SystemBarStyle.auto(clear, clear) { dark }
        (context as ComponentActivity).enableEdgeToEdge(bars, bars)
    }

    val colors = if (dark) darkColorScheme(
        primary = Color.White, onPrimary = Color.Black,
        background = Color.Black, surface = Color.Black, onSurface = Color.White,
        secondaryContainer = Color(0xFF222222), onSecondaryContainer = Color.White
    ) else lightColorScheme(
        primary = Color.Black, onPrimary = Color.White,
        background = Color.White, surface = Color.White, onSurface = Color.Black,
        secondaryContainer = Color(0xFFEEEEEE), onSecondaryContainer = Color.Black
    )

    MaterialTheme(colorScheme = colors) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            AnimatedContent(
                targetState = showSettings,
                label = "screenTransition",
                transitionSpec = {
                    val forward = targetState
                    val slideSpec = spring<IntOffset>(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    )
                    val fadeInSpec = tween<Float>(durationMillis = 180)
                    val fadeOutSpec = tween<Float>(durationMillis = 140)

                    if (forward) {
                        (slideInHorizontally(animationSpec = slideSpec) { fullWidth -> fullWidth / 4 } +
                                fadeIn(animationSpec = fadeInSpec)) togetherWith
                                (slideOutHorizontally(animationSpec = slideSpec) { fullWidth -> -fullWidth / 6 } +
                                        fadeOut(animationSpec = fadeOutSpec))
                    } else {
                        (slideInHorizontally(animationSpec = slideSpec) { fullWidth -> -fullWidth / 4 } +
                                fadeIn(animationSpec = fadeInSpec)) togetherWith
                                (slideOutHorizontally(animationSpec = slideSpec) { fullWidth -> fullWidth / 6 } +
                                        fadeOut(animationSpec = fadeOutSpec))
                    }
                }
            ) { isSettings ->
                if (!isSettings) {
                    MeterScreen(
                        fahrenheit = fahrenheit,
                        session = session,
                        onSettings = { showSettings = true }
                    )
                } else {
                    SettingsScreen(
                        theme = theme,
                        onThemeChange = {
                            theme = it
                            prefs.edit { putString("theme", it) }
                        },
                        fahrenheit = fahrenheit,
                        onFahrenheitChange = {
                            fahrenheit = it
                            prefs.edit { putBoolean("fahrenheit", it) }
                        },
                        keepOn = keepOn,
                        onKeepOnChange = {
                            keepOn = it
                            prefs.edit { putBoolean("keepOn", it) }
                        },
                        onClearHistory = {
                            context.getSharedPreferences(HISTORY_PREFS_NAME, Context.MODE_PRIVATE)
                                .edit { clear() }
                        },
                        onBack = { showSettings = false }
                    )
                }
            }
        }
    }
}

@Composable
fun MeterScreen(
    fahrenheit: Boolean,
    session: Session,
    onSettings: () -> Unit
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val historyPrefs = remember(context) {
        context.getSharedPreferences(HISTORY_PREFS_NAME, Context.MODE_PRIVATE)
    }
    val deviceName = remember { formatDeviceName() }
    val androidVersion = remember { "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})" }
    val batteryCapacityMah = remember(context) { readDesignCapacityMah(context) }

    var level by remember { mutableIntStateOf(0) }
    var charging by remember { mutableStateOf(false) }
    var full by remember { mutableStateOf(false) }
    var powerSource by remember { mutableStateOf("Battery") }
    var temp by remember { mutableFloatStateOf(0f) }
    var volts by remember { mutableFloatStateOf(0f) }
    var health by remember { mutableStateOf("Unknown") }
    var type by remember { mutableStateOf("Unknown") }
    var cycleCount by remember { mutableStateOf<Int?>(null) }
    var current by remember { mutableStateOf<Int?>(null) }      // in mA
    var remaining by remember { mutableStateOf<Int?>(null) }    // in mAh
    var timeLeft by remember { mutableStateOf<Long?>(null) }     // in minutes
    val history = remember { mutableStateListOf<Int>() }

    LaunchedEffect(historyPrefs) {
        history.clear()
        history.addAll(loadHistoryPoints(historyPrefs))
    }

    DisposableEffect(Unit) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                val raw = i.getIntExtra(BatteryManager.EXTRA_LEVEL, 0)
                val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
                val computedLevel = if (scale > 0) (raw * 100) / scale else 0
                level = computedLevel
                recordHistorySample(historyPrefs, history, computedLevel)

                val status = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
                charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                        status == BatteryManager.BATTERY_STATUS_FULL
                full = status == BatteryManager.BATTERY_STATUS_FULL

                val plugged = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
                powerSource = formatPowerSource(plugged)

                temp = i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f
                volts = i.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) / 1000f
                type = i.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY) ?: "Unknown"
                health = when (i.getIntExtra(BatteryManager.EXTRA_HEALTH, 0)) {
                    BatteryManager.BATTERY_HEALTH_GOOD -> "Good"
                    BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Overheating"
                    BatteryManager.BATTERY_HEALTH_COLD -> "Cold"
                    BatteryManager.BATTERY_HEALTH_DEAD -> "Dead"
                    BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "Over voltage"
                    else -> "Unknown"
                }

                cycleCount = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    val cycles = i.getIntExtra(BatteryManager.EXTRA_CYCLE_COUNT, -1)
                    if (cycles >= 0) cycles else null
                } else {
                    null
                }
            }
        }
        context.registerReceiver(receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        onDispose { context.unregisterReceiver(receiver) }
    }

    LaunchedEffect(Unit) {
        val manager = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        var usesMicroAmps = false
        while (true) {
            val raw = manager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
            current = if (raw == 0 || raw == Int.MIN_VALUE) null else {
                val size = abs(raw)
                if (size > 20_000) usesMicroAmps = true
                if (usesMicroAmps) size / 1000 else size
            }

            val counter = manager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)
            remaining = if (counter <= 0) null
            else if (counter > 100000) counter / 1000 else counter

            timeLeft = if (Build.VERSION.SDK_INT >= 28) {
                val ms = manager.computeChargeTimeRemaining()
                if (ms > 0) ms / 60000 else null
            } else null

            if (history.size < 2) {
                val capPct = manager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
                val sample = if (capPct in 0..100) capPct else level
                recordHistorySample(historyPrefs, history, sample)
            }

            delay(1.seconds)
        }
    }

    val signedWatts = ((current ?: 0) * volts / 1000f).let { w ->
        if (charging) abs(w) else -abs(w)
    }

    val latestWatts by rememberUpdatedState(
        if (current == null || volts == 0f) null else signedWatts
    )

    LaunchedEffect(session) {
        while (true) {
            delay(1.seconds)
            val watts = latestWatts ?: continue

            // Peak means fastest charging, so ignore discharge
            if (watts > 0f) session.peakWatts = max(session.peakWatts, watts)

            session.recentWatts.add(watts)
            session.recentWatts.trimOldestToMax(ROLLING_WINDOW_SIZE)

            session.sessionWatts.add(watts)
            session.sessionWatts.trimOldestToMax(3600) // last hour
        }
    }

    val rollingAvgWatts = if (session.recentWatts.isNotEmpty()) {
        session.recentWatts.average().toFloat()
    } else {
        signedWatts
    }

    val sessionAvgWatts = if (session.sessionWatts.isNotEmpty()) {
        session.sessionWatts.average().toFloat()
    } else {
        signedWatts
    }

    val tempLabel = if (fahrenheit) {
        "%.1f °F".format(temp * 9f / 5f + 32f)
    } else {
        "%.1f °C".format(temp)
    }

    val avgPowerItem = MetricItem(
        icon = R.drawable.ic_bolt,
        label = "Avg power (${session.recentWatts.size}s)",
        value = "%+.1f W".format(rollingAvgWatts),
        accent = when {
            rollingAvgWatts > 0.05f -> Green
            rollingAvgWatts < -0.05f -> Red
            else -> null
        }
    )

    val topMetrics = buildList {
        add(
            MetricItem(
                icon = R.drawable.ic_bolt,
                label = "Current",
                value = current?.let { "$it mA" } ?: "—"
            )
        )
        add(
            MetricItem(
                icon = R.drawable.ic_volt,
                label = "Voltage",
                value = "%.2f V".format(volts)
            )
        )
        add(
            MetricItem(
                icon = R.drawable.ic_temp,
                label = "Temperature",
                value = tempLabel,
                accent = if (temp >= 40f) Red else null
            )
        )
        add(
            MetricItem(
                icon = R.drawable.ic_battery,
                label = "Charge left",
                value = remaining?.let { "$it mAh" } ?: "—"
            )
        )
    }

    val ink = MaterialTheme.colorScheme.onSurface

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp)
                .animateContentSize(
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    )
                ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Charging Speed",
                        fontSize = 22.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.5).sp
                    )
                    Text(
                        text = "Live telemetry",
                        fontSize = 12.sp,
                        color = ink.copy(alpha = 0.5f)
                    )
                }

                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .border(1.dp, ink.copy(alpha = 0.14f), CircleShape)
                        .clickable {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSettings()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_settings),
                        contentDescription = "Settings",
                        modifier = Modifier.size(18.dp),
                        tint = ink.copy(alpha = 0.85f)
                    )
                }
            }

            SpeedGauge(
                watts = signedWatts,
                level = level,
                charging = charging,
                full = full
            )

            MetricGrid(items = topMetrics)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Tile(
                    item = avgPowerItem,
                    modifier = Modifier.weight(1f)
                )
                if (charging && !full) {
                    Tile(
                        item = MetricItem(
                            icon = R.drawable.ic_bolt,
                            label = "Full in",
                            value = timeLeft?.let { "${it / 60}h ${it % 60}m" } ?: "Calculating"
                        ),
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            val points = history.toList()
            val spanMinutes = remember(points) {
                val times = loadTimes(historyPrefs)
                val first = times.firstOrNull() ?: 0L
                if (first > 0L) (times.last() - first) / 60_000 else null
            }

            HistoryGraph(
                points = points,
                spanMinutes = spanMinutes,
                modifier = Modifier.fillMaxWidth()
            )

            AboutPhone(
                deviceName = deviceName,
                androidVersion = androidVersion,
                batteryCapacityMah = batteryCapacityMah,
                health = health,
                type = type,

                powerSource = powerSource,
                cycleCount = cycleCount,
                peakWatts = session.peakWatts,
                avgWatts = sessionAvgWatts,
                expanded = session.showDetails,
                onToggle = { session.showDetails = !session.showDetails },
                onResetPeak = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    session.reset()
                }
            )
        }
    }
}

@Composable
fun AboutPhone(
    deviceName: String = formatDeviceName(),
    androidVersion: String = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
    batteryCapacityMah: Int? = null,
    health: String,
    type: String,
    powerSource: String = "Battery",
    cycleCount: Int? = null,
    peakWatts: Float = 0f,
    avgWatts: Float = 0f,
    expanded: Boolean,
    onToggle: () -> Unit,
    onResetPeak: () -> Unit = {}
) {
    val ink = MaterialTheme.colorScheme.onSurface
    Panel {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggle)
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "DIAGNOSTICS",
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 1.4.sp,
                color = ink.copy(alpha = 0.5f)
            )
            Text(
                text = if (expanded) "Hide" else "Show",
                fontSize = 12.sp,
                color = ink.copy(alpha = 0.75f)
            )
        }
        if (expanded) {
            Spacer(Modifier.height(6.dp))
            InfoRow("Device", deviceName, icon = R.drawable.ic_phone)
            HorizontalDivider(color = ink.copy(alpha = 0.06f))
            InfoRow("Android version", androidVersion, icon = R.drawable.ic_android)
            HorizontalDivider(color = ink.copy(alpha = 0.06f))
            InfoRow("Battery capacity", batteryCapacityMah?.let { "$it mAh" } ?: "—", icon = R.drawable.ic_battery)
            HorizontalDivider(color = ink.copy(alpha = 0.06f))
            InfoRow("Power source", powerSource, icon = R.drawable.ic_bolt)
            HorizontalDivider(color = ink.copy(alpha = 0.06f))
            InfoRow("Health", health, icon = R.drawable.ic_heart)
            HorizontalDivider(color = ink.copy(alpha = 0.06f))
            InfoRow("Technology", type, icon = R.drawable.ic_chip)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                HorizontalDivider(color = ink.copy(alpha = 0.06f))
                InfoRow("Cycle count", cycleCount?.toString() ?: "—", icon = R.drawable.ic_battery)
            }
            HorizontalDivider(color = ink.copy(alpha = 0.06f))
            InfoRow("Session avg", "%+.1f W".format(avgWatts), icon = R.drawable.ic_average)
            HorizontalDivider(color = ink.copy(alpha = 0.06f))





            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_peak),
                        contentDescription = "Session peak",
                        modifier = Modifier.size(15.dp),
                        tint = ink.copy(alpha = 0.5f)
                    )
                    Text(
                        text = "Session peak",
                        fontSize = 13.sp,
                        color = ink.copy(alpha = 0.55f)
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "%.1f W".format(peakWatts),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = ink,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .border(1.dp, ink.copy(alpha = 0.14f), RoundedCornerShape(8.dp))
                            .clickable(onClick = onResetPeak)
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = "Reset",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = ink.copy(alpha = 0.75f)
                        )
                    }
                }
            }
        }
    }
}