package com.example.chargingspeed

import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun SettingsScreen(
    theme: String,
    onThemeChange: (String) -> Unit,
    fahrenheit: Boolean,
    onFahrenheitChange: (Boolean) -> Unit,
    keepOn: Boolean,
    onKeepOnChange: (Boolean) -> Unit,
    onClearHistory: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val ink = MaterialTheme.colorScheme.onSurface

    var showConfirmClear by remember { mutableStateOf(false) }
    var historyCleared by remember { mutableStateOf(false) }

    val versionInfo = remember(context) {
        try {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(context.packageName, 0)
            }
            val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                info.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                info.versionCode.toLong()
            }
            "${info.versionName ?: "1.0"} ($code)"
        } catch (_: Exception) {
            "1.0 (1)"
        }
    }

    BackHandler {
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onBack()
    }

    if (showConfirmClear) {
        AlertDialog(
            onDismissRequest = { showConfirmClear = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Text(
                    text = "Clear history?",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold
                )
            },
            text = {
                Text(
                    text = "Saved battery percentage samples will be removed.",
                    fontSize = 13.sp,
                    color = ink.copy(alpha = 0.65f)
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onClearHistory()
                        historyCleared = true
                        showConfirmClear = false
                    }
                ) {
                    Text("Clear", color = Red, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmClear = false }) {
                    Text("Cancel", color = ink.copy(alpha = 0.7f))
                }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Minimalist Top Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .border(1.dp, ink.copy(alpha = 0.14f), CircleShape)
                    .clickable {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onBack()
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_back),
                    contentDescription = "Back",
                    modifier = Modifier.size(18.dp),
                    tint = ink.copy(alpha = 0.85f)
                )
            }
            Spacer(Modifier.width(14.dp))
            Column {
                Text(
                    text = "Settings",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.5).sp
                )
                Text(
                    text = "Preferences & app info",
                    fontSize = 12.sp,
                    color = ink.copy(alpha = 0.5f)
                )
            }
        }

        // Appearance Card
        Panel {
            Text(
                text = "APPEARANCE",
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 1.4.sp,
                color = ink.copy(alpha = 0.5f)
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = "Theme",
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = "Follow system setting or lock light / dark",
                fontSize = 12.sp,
                color = ink.copy(alpha = 0.5f)
            )
            Spacer(Modifier.height(12.dp))
            ThemeSegmentedControl(
                options = listOf("System", "Light", "Dark"),
                selected = theme,
                onSelect = { selectedOption ->
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onThemeChange(selectedOption)
                }
            )
        }

        // Telemetry & Display Card
        Panel {
            Text(
                text = "DISPLAY",
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 1.4.sp,
                color = ink.copy(alpha = 0.5f)
            )
            Spacer(Modifier.height(4.dp))
            SwitchRow(
                label = "Fahrenheit",
                subtitle = "Show temperature in °F instead of °C",
                checked = fahrenheit,
                onChange = { next ->
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onFahrenheitChange(next)
                }
            )
            HorizontalDivider(color = ink.copy(alpha = 0.06f))
            SwitchRow(
                label = "Keep screen on",
                subtitle = "Prevent sleep while monitoring",
                checked = keepOn,
                onChange = { next ->
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onKeepOnChange(next)
                }
            )
        }

        // Data Card
        Panel {
            Text(
                text = "DATA",
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 1.4.sp,
                color = ink.copy(alpha = 0.5f)
            )
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        showConfirmClear = true
                    }
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Clear history",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = Red
                    )
                    Text(
                        text = if (historyCleared) {
                            "History cleared"
                        } else {
                            "Delete saved battery level points"
                        },
                        fontSize = 12.sp,
                        color = ink.copy(alpha = 0.5f)
                    )
                }
                Text(
                    text = if (historyCleared) "Cleared" else "Reset",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = Red
                )
            }
        }

        // About App Card
        Panel {
            Text(
                text = "ABOUT",
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 1.4.sp,
                color = ink.copy(alpha = 0.5f)
            )
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .border(1.dp, ink.copy(alpha = 0.14f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_bolt),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = Green
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Charging Speed",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Battery power & diagnostics utility",
                        fontSize = 12.sp,
                        color = ink.copy(alpha = 0.5f)
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            HorizontalDivider(color = ink.copy(alpha = 0.06f))
            InfoRow("Version", versionInfo)
        }
    }
}

@Composable
private fun ThemeSegmentedControl(
    options: List<String>,
    selected: String,
    onSelect: (String) -> Unit
) {
    val ink = MaterialTheme.colorScheme.onSurface
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(ink.copy(alpha = 0.04f))
            .border(1.dp, ink.copy(alpha = 0.09f), RoundedCornerShape(12.dp))
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        options.forEach { option ->
            val isSelected = option == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(9.dp))
                    .background(
                        if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent
                    )
                    .clickable { onSelect(option) }
                    .padding(vertical = 9.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = option,
                    fontSize = 12.sp,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        ink.copy(alpha = 0.65f)
                    }
                )
            }
        }
    }
}

@Composable
fun SwitchRow(
    label: String,
    subtitle: String? = null,
    checked: Boolean,
    onChange: (Boolean) -> Unit
) {
    val ink = MaterialTheme.colorScheme.onSurface
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .toggleable(
                value = checked,
                role = Role.Switch,
                onValueChange = onChange
            )
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium
            )
            if (subtitle != null) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    fontSize = 12.sp,
                    color = ink.copy(alpha = 0.5f)
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                checkedTrackColor = MaterialTheme.colorScheme.primary,
                checkedBorderColor = MaterialTheme.colorScheme.primary,
                uncheckedThumbColor = ink.copy(alpha = 0.5f),
                uncheckedTrackColor = Color.Transparent,
                uncheckedBorderColor = ink.copy(alpha = 0.25f)
            )
        )
    }
}