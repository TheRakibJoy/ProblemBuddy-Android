package com.rakibjoy.problembuddy.feature.settings

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rakibjoy.problembuddy.BuildConfig
import com.rakibjoy.problembuddy.core.ui.components.AppTopBar
import com.rakibjoy.problembuddy.core.ui.components.GradientSurface
import com.rakibjoy.problembuddy.core.ui.theme.AppShapes
import com.rakibjoy.problembuddy.core.ui.theme.ProblemBuddyTheme
import com.rakibjoy.problembuddy.core.ui.theme.Spacing
import com.rakibjoy.problembuddy.core.ui.theme.appExtras
import com.rakibjoy.problembuddy.domain.model.ThemeMode

@Composable
fun SettingsScreen(
    onNavigateToOnboarding: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        viewModel.effects.collect { effect ->
            when (effect) {
                SettingsEffect.NavigateToOnboarding -> onNavigateToOnboarding()
                is SettingsEffect.ShowToast -> Toast.makeText(
                    context,
                    effect.message,
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }
    SettingsScreen(state = state, onIntent = viewModel::onIntent)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    state: SettingsState,
    onIntent: (SettingsIntent) -> Unit,
) {
    GradientSurface {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                val back = androidx.activity.compose.LocalOnBackPressedDispatcherOwner.current
                AppTopBar { TextButton(onClick = { back?.onBackPressedDispatcher?.onBackPressed() }) { Text("Done") } }
            },
        ) { padding ->
            Column(
                modifier = Modifier
                    .padding(padding)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                AppearanceGroup(theme = state.theme, onIntent = onIntent)
                RecommendationsGroup(
                    recsPerLoad = state.recsPerLoad,
                    difficultyOffset = state.difficultyOffset,
                    onIntent = onIntent,
                )
                GoalsGroup(
                    weeklyGoal = state.weeklyGoal,
                    onIntent = onIntent,
                )
                NotificationsGroup(
                    enabled = state.dailyNotificationEnabled,
                    hour = state.dailyNotificationHour,
                    minute = state.dailyNotificationMinute,
                    onIntent = onIntent,
                )
                DataGroup(
                    resetCorpusBusy = state.resetCorpusBusy,
                    onIntent = onIntent,
                )
                AboutGroup()
                Spacer(Modifier.height(Spacing.lg))
            }
        }
    }

    if (state.showResetCorpusConfirm) {
        AlertDialog(
            onDismissRequest = { onIntent(SettingsIntent.DismissResetCorpusConfirm) },
            shape = AppShapes.large,
            icon = {
                // decorative
                Icon(Icons.Default.RestartAlt, contentDescription = null)
            },
            title = { Text("Reset problem library?") },
            text = { Text("Remove all mentors and imported problems? Your saved lists, notes and handle will stay.") },
            confirmButton = {
                TextButton(onClick = { onIntent(SettingsIntent.ConfirmResetCorpus) }) {
                    Text("Reset")
                }
            },
            dismissButton = {
                TextButton(onClick = { onIntent(SettingsIntent.DismissResetCorpusConfirm) }) {
                    Text("Cancel")
                }
            },
        )
    }

    if (state.showDeleteAllConfirm) {
        AlertDialog(
            onDismissRequest = { onIntent(SettingsIntent.DismissDeleteAllConfirm) },
            shape = AppShapes.large,
            icon = {
                // decorative
                Icon(
                    Icons.Default.DeleteForever,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                )
            },
            title = { Text("Delete everything?") },
            text = { Text("This wipes your handle, library, and interactions. You'll go back to onboarding.") },
            confirmButton = {
                TextButton(onClick = { onIntent(SettingsIntent.ConfirmDeleteAll) }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { onIntent(SettingsIntent.DismissDeleteAllConfirm) }) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun SettingsGroup(
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    val extras = MaterialTheme.appExtras
    Column(Modifier.fillMaxWidth()) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall,
            letterSpacing = 1.0.sp,
            color = extras.textTertiary,
            modifier = Modifier.padding(bottom = 6.dp),
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(extras.surfaceElevated)
                .border(0.5.dp, extras.borderSubtle, RoundedCornerShape(10.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            content = content,
        )
    }
}

@Composable
private fun SettingsRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    iconTint: Color = MaterialTheme.appExtras.textSecondary,
    trailing: @Composable (() -> Unit)? = null,
    belowContent: @Composable (() -> Unit)? = null,
) {
    val extras = MaterialTheme.appExtras
    Column(
        Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {},
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 40.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // decorative
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.size(Spacing.md))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = extras.textTertiary,
                    )
                }
            }
            if (trailing != null) {
                Spacer(Modifier.size(Spacing.sm))
                trailing()
            }
        }
        if (belowContent != null) {
            Spacer(Modifier.height(Spacing.sm))
            belowContent()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppearanceGroup(
    theme: ThemeMode,
    onIntent: (SettingsIntent) -> Unit,
) {
    SettingsGroup(title = "APPEARANCE") {
        SettingsRow(
            icon = Icons.Outlined.Palette,
            title = "theme",
            subtitle = "follow your device or lock to light / dark.",
            belowContent = {
                val modes = listOf(ThemeMode.SYSTEM, ThemeMode.LIGHT, ThemeMode.DARK)
                val labels = listOf("system", "light", "dark")
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    modes.forEachIndexed { index, mode ->
                        SegmentedButton(
                            selected = theme == mode,
                            onClick = { onIntent(SettingsIntent.SetTheme(mode)) },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = modes.size,
                            ),
                        ) {
                            Text(labels[index])
                        }
                    }
                }
            },
        )
    }
}

@Composable
private fun RecommendationsGroup(
    recsPerLoad: Int,
    difficultyOffset: Int,
    onIntent: (SettingsIntent) -> Unit,
) {
    SettingsGroup(title = "RECOMMENDATIONS") {
        SettingsRow(
            icon = Icons.Outlined.Tune,
            title = "problems per load",
            subtitle = "how many problems recommend shows at once.",
            trailing = {
                Text(
                    text = "$recsPerLoad",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.appExtras.accentVioletSoft,
                )
            },
            belowContent = {
                Slider(
                    value = recsPerLoad.toFloat(),
                    onValueChange = { onIntent(SettingsIntent.SetRecsPerLoad(it.toInt())) },
                    valueRange = 1f..30f,
                    steps = 28,
                    colors = SliderDefaults.colors(
                        thumbColor = MaterialTheme.colorScheme.primary,
                        activeTrackColor = MaterialTheme.colorScheme.primary,
                    ),
                )
            },
        )
        SettingsRow(
            icon = Icons.AutoMirrored.Outlined.TrendingUp,
            title = "difficulty offset",
            subtitle = "shift target problem rating up or down from your own.",
            trailing = {
                val signed = when {
                    difficultyOffset > 0 -> "+$difficultyOffset"
                    difficultyOffset < 0 -> "$difficultyOffset"
                    else -> "\u00B10"
                }
                Text(
                    text = signed,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.appExtras.accentVioletSoft,
                )
            },
            belowContent = {
                Slider(
                    value = difficultyOffset.toFloat(),
                    onValueChange = { onIntent(SettingsIntent.SetDifficultyOffset(it.toInt())) },
                    valueRange = -400f..400f,
                    steps = 7,
                    colors = SliderDefaults.colors(
                        thumbColor = MaterialTheme.colorScheme.primary,
                        activeTrackColor = MaterialTheme.colorScheme.primary,
                    ),
                )
            },
        )
    }
}

@Composable
private fun DataGroup(
    resetCorpusBusy: Boolean,
    onIntent: (SettingsIntent) -> Unit,
) {
    SettingsGroup(title = "DATA") {
        SettingsRow(
            icon = Icons.Default.RestartAlt,
            title = "reset library",
            subtitle = "Removes mentors and imported problems.",
            trailing = {
                TextButton(
                    onClick = { onIntent(SettingsIntent.RequestResetCorpus) },
                    enabled = !resetCorpusBusy,
                ) {
                    if (resetCorpusBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Text("reset")
                    }
                }
            },
        )
        SettingsRow(
            icon = Icons.Default.DeleteForever,
            iconTint = MaterialTheme.colorScheme.error,
            title = "delete all data",
            subtitle = "wipes handle, library, settings, and interactions. sends you back to onboarding.",
            trailing = {
                Button(
                    onClick = { onIntent(SettingsIntent.RequestDeleteAll) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    ),
                    shape = RoundedCornerShape(8.dp),
                ) {
                    Text("delete")
                }
            },
        )
    }
}

@Composable
private fun GoalsGroup(
    weeklyGoal: Int,
    onIntent: (SettingsIntent) -> Unit,
) {
    SettingsGroup(title = "GOALS") {
        SettingsRow(
            icon = Icons.Outlined.Flag,
            title = "weekly solve goal",
            subtitle = "target problems solved per week. tracked on home.",
            trailing = {
                Text(
                    text = "$weeklyGoal",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.appExtras.accentVioletSoft,
                )
            },
            belowContent = {
                Slider(
                    value = weeklyGoal.toFloat(),
                    onValueChange = { onIntent(SettingsIntent.SetWeeklyGoal(it.toInt())) },
                    valueRange = 1f..50f,
                    steps = 48,
                    colors = SliderDefaults.colors(
                        thumbColor = MaterialTheme.colorScheme.primary,
                        activeTrackColor = MaterialTheme.colorScheme.primary,
                    ),
                )
            },
        )
    }
}


@Composable
private fun NotificationsGroup(
    enabled: Boolean,
    hour: Int,
    minute: Int,
    onIntent: (SettingsIntent) -> Unit,
) {
    val context = LocalContext.current
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            onIntent(SettingsIntent.SetDailyNotification(true))
        } else {
            Toast.makeText(
                context,
                "allow notifications to enable daily reminders",
                Toast.LENGTH_SHORT,
            ).show()
            onIntent(SettingsIntent.SetDailyNotification(false))
        }
    }

    SettingsGroup(title = "NOTIFICATIONS") {
        SettingsRow(
            icon = Icons.Outlined.Notifications,
            title = "daily problem reminder",
            subtitle = "one problem nudged to your notifications each day.",
            trailing = {
                Switch(
                    checked = enabled,
                    onCheckedChange = { checked ->
                        if (!checked) {
                            onIntent(SettingsIntent.SetDailyNotification(false))
                        } else {
                            val needsRuntime =
                                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                            val granted = if (needsRuntime) {
                                ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.POST_NOTIFICATIONS,
                                ) == PackageManager.PERMISSION_GRANTED
                            } else {
                                true
                            }
                            if (granted) {
                                onIntent(SettingsIntent.SetDailyNotification(true))
                            } else {
                                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        }
                    },
                )
            },
        )
        if (enabled) {
            var showPicker by remember { mutableStateOf(false) }
            SettingsRow(
                icon = Icons.Outlined.Schedule,
                title = "time",
                subtitle = "tap to pick hour and minute.",
                trailing = {
                    TextButton(onClick = { showPicker = true }) {
                        Text(
                            text = formatHm(hour, minute),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.appExtras.accentVioletSoft,
                        )
                    }
                },
            )
            if (showPicker) {
                TimePickerDialog(
                    initialHour = hour,
                    initialMinute = minute,
                    onDismiss = { showPicker = false },
                    onConfirm = { h, m ->
                        onIntent(SettingsIntent.SetDailyNotificationTime(h, m))
                        showPicker = false
                    },
                )
            }
        }
    }
}

private fun formatHm(hour: Int, minute: Int): String {
    val h = hour.coerceIn(0, 23).toString().padStart(2, '0')
    val m = minute.coerceIn(0, 59).toString().padStart(2, '0')
    return "$h:$m"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimePickerDialog(
    initialHour: Int,
    initialMinute: Int,
    onDismiss: () -> Unit,
    onConfirm: (hour: Int, minute: Int) -> Unit,
) {
    val pickerState = androidx.compose.material3.rememberTimePickerState(
        initialHour = initialHour.coerceIn(0, 23),
        initialMinute = initialMinute.coerceIn(0, 59),
        is24Hour = true,
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = AppShapes.large,
        text = {
            androidx.compose.material3.TimePicker(state = pickerState)
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(pickerState.hour, pickerState.minute) }) {
                Text("set")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("cancel") }
        },
    )
}

@Composable
private fun AboutGroup() {
    val context = LocalContext.current
    SettingsGroup(title = "ABOUT") {
        SettingsRow(
            icon = Icons.Outlined.Favorite,
            title = "made by RakibJoy",
            subtitle = "tap to open his codeforces profile.",
            trailing = {
                TextButton(onClick = {
                    val intent = Intent(
                        Intent.ACTION_VIEW,
                        Uri.parse("https://codeforces.com/profile/RakibJoy"),
                    )
                    runCatching { context.startActivity(intent) }
                }) {
                    Text("CF")
                }
            },
        )
        SettingsRow(
            icon = Icons.Outlined.Info,
            title = "version",
            subtitle = "app build currently installed on your device.",
            trailing = {
                Text(
                    text = runCatching { BuildConfig.VERSION_NAME }.getOrDefault("2.0"),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.appExtras.textTertiary,
                )
            },
        )
        SettingsRow(
            icon = Icons.Outlined.Code,
            title = "view source on GitHub",
            subtitle = "open the repository in your browser.",
            trailing = {
                TextButton(onClick = {
                    val intent = Intent(
                        Intent.ACTION_VIEW,
                        Uri.parse("https://github.com/TheRakibJoy/ProblemBuddy-Android"),
                    )
                    runCatching { context.startActivity(intent) }
                }) {
                    Text("open")
                }
            },
        )
    }
}

@Preview(name = "Settings - Default")
@Composable
private fun SettingsScreenDefaultPreview() {
    ProblemBuddyTheme {
        SettingsScreen(
            state = SettingsState(),
            onIntent = {},
        )
    }
}

@Preview(name = "Settings - Reset dialog")
@Composable
private fun SettingsScreenResetConfirmPreview() {
    ProblemBuddyTheme {
        SettingsScreen(
            state = SettingsState(showResetCorpusConfirm = true),
            onIntent = {},
        )
    }
}
