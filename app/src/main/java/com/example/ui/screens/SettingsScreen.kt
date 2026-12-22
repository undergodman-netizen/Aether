package com.example.ui.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.example.data.GeminiApiClient
import com.example.ui.theme.MonoTabularSmall
import com.example.ui.theme.ThemeConfig
import com.example.util.TimeFormatters
import com.example.worker.ContinueWatchingWorker
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

const val SETTINGS_PREFS_NAME = "aether_settings"
const val KEY_DARK_THEME = "dark_theme"
const val KEY_DEFAULT_SPEED = "default_speed"
const val KEY_AUTO_PAUSE_TUTOR = "auto_pause_tutor"
const val KEY_REMINDERS_ENABLED = "reminders_enabled"
const val KEY_GEMINI_API_KEY = "gemini_api_key"
const val KEY_GEMINI_MODEL = "gemini_model"
const val KEY_GEMINI_SYSTEM_PROMPT = "gemini_system_prompt"

private val DefaultSpeedOptions = listOf(1.0f, 1.25f, 1.5f, 1.75f, 2.0f)

private val TutorPersonaPresets = listOf(
    "NEET PG Rapid" to "You are a concise NEET PG rapid-revision tutor. Focus on high-yield one-liners, clinical buzzwords, classic triads, and commonly tested exam traps.",
    "Concept Builder" to "You are an MBBS medical professor. Explain mechanisms step by step from physiology and pathology to clinical presentation and management.",
    "MCQ Drill" to "You are an exam question writer. Teach through short clinical vignettes, 4-option MCQs, and crisp explanations of why each distractor is wrong."
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val prefs = remember(context) {
        context.getSharedPreferences(SETTINGS_PREFS_NAME, Context.MODE_PRIVATE)
    }

    var isDarkTheme by remember { mutableStateOf(ThemeConfig.isDarkTheme) }
    var defaultSpeed by remember { mutableFloatStateOf(prefs.getFloat(KEY_DEFAULT_SPEED, 1.0f)) }
    var autoPauseTutor by remember { mutableStateOf(prefs.getBoolean(KEY_AUTO_PAUSE_TUTOR, true)) }
    var remindersEnabled by remember { mutableStateOf(prefs.getBoolean(KEY_REMINDERS_ENABLED, false)) }

    var selectedModel by remember {
        mutableStateOf(
            GeminiApiClient.normalizeModelId(
                prefs.getString(KEY_GEMINI_MODEL, GeminiApiClient.DEFAULT_MODEL)
            )
        )
    }
    var customPrompt by remember {
        mutableStateOf(prefs.getString(KEY_GEMINI_SYSTEM_PROMPT, "").orEmpty())
    }
    var userApiKey by remember {
        mutableStateOf(prefs.getString(KEY_GEMINI_API_KEY, "").orEmpty())
    }
    var showApiKey by remember { mutableStateOf(false) }

    fun setRemindersActive(enabled: Boolean) {
        remindersEnabled = enabled
        prefs.edit().putBoolean(KEY_REMINDERS_ENABLED, enabled).apply()
        val wm = WorkManager.getInstance(context)
        if (enabled) {
            val request = PeriodicWorkRequestBuilder<ContinueWatchingWorker>(12, TimeUnit.HOURS)
                .setInitialDelay(4, TimeUnit.HOURS)
                .build()
            wm.enqueueUniquePeriodicWork(
                ContinueWatchingWorker.WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        } else {
            wm.cancelUniqueWork(ContinueWatchingWorker.WORK_NAME)
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME &&
                remindersEnabled &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
            ) {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
                if (!granted) {
                    setRemindersActive(false)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val latestCustomPrompt by rememberUpdatedState(customPrompt)
    val latestUserApiKey by rememberUpdatedState(userApiKey)
    LaunchedEffect(customPrompt) {
        delay(350L)
        prefs.edit().putString(KEY_GEMINI_SYSTEM_PROMPT, customPrompt).apply()
    }
    LaunchedEffect(userApiKey) {
        delay(350L)
        prefs.edit().putString(KEY_GEMINI_API_KEY, userApiKey.trim()).apply()
    }
    DisposableEffect(prefs) {
        onDispose {
            prefs.edit()
                .putString(KEY_GEMINI_SYSTEM_PROMPT, latestCustomPrompt)
                .putString(KEY_GEMINI_API_KEY, latestUserApiKey.trim())
                .apply()
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            setRemindersActive(true)
            scope.launch { snackbarHostState.showSnackbar("Study reminders enabled") }
        } else {
            setRemindersActive(false)
            scope.launch { snackbarHostState.showSnackbar("Notification permission is needed for reminders") }
        }
    }

    val hasEffectiveKey = GeminiApiClient.resolveApiKey(userApiKey).isNotEmpty()

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Settings",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Appearance
            SettingsSection(title = "Appearance") {
                SettingsToggleRow(
                    title = "Dark theme",
                    subtitle = "Low-glare slate surface for late-night study",
                    checked = isDarkTheme,
                    onCheckedChange = { checked ->
                        isDarkTheme = checked
                        ThemeConfig.isDarkTheme = checked
                        prefs.edit().putBoolean(KEY_DARK_THEME, checked).apply()
                    },
                    tag = "settings_dark_theme_switch"
                )
            }

            // Playback
            SettingsSection(title = "Playback") {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = "Default playback speed",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DefaultSpeedOptions.forEach { speed ->
                            val selected = kotlin.math.abs(defaultSpeed - speed) < 0.03f
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    defaultSpeed = speed
                                    prefs.edit().putFloat(KEY_DEFAULT_SPEED, speed).apply()
                                },
                                label = {
                                    Text(
                                        text = TimeFormatters.formatPlaybackSpeed(speed),
                                        style = MonoTabularSmall
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            )
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                SettingsToggleRow(
                    title = "Auto-pause for notes & AI tutor",
                    subtitle = "Pause playback automatically when opening study sheets",
                    checked = autoPauseTutor,
                    onCheckedChange = { checked ->
                        autoPauseTutor = checked
                        prefs.edit().putBoolean(KEY_AUTO_PAUSE_TUTOR, checked).apply()
                    },
                    tag = "settings_auto_pause_switch"
                )
            }

            // Study Reminders
            SettingsSection(title = "Study reminders") {
                SettingsToggleRow(
                    title = "Continue watching reminders",
                    subtitle = "Periodic reminder to resume your latest unfinished lecture",
                    checked = remindersEnabled,
                    onCheckedChange = { wantEnabled ->
                        if (!wantEnabled) {
                            setRemindersActive(false)
                        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            val granted = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.POST_NOTIFICATIONS
                            ) == PackageManager.PERMISSION_GRANTED
                            if (granted) {
                                setRemindersActive(true)
                            } else {
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        } else {
                            setRemindersActive(true)
                        }
                    },
                    tag = "settings_reminders_switch"
                )
            }

            // AI Tutor
            SettingsSection(title = "AI Tutor") {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Model",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (hasEffectiveKey) "Ready" else "Key needed",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (hasEffectiveKey) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.error
                            }
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    GeminiApiClient.supportedModels.forEach { (modelId, label) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selectedModel = modelId
                                    prefs.edit().putString(KEY_GEMINI_MODEL, modelId).apply()
                                }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = selectedModel == modelId,
                                onClick = {
                                    selectedModel = modelId
                                    prefs.edit().putString(KEY_GEMINI_MODEL, modelId).apply()
                                }
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Tutor style presets",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TutorPersonaPresets.forEach { (label, promptText) ->
                            val selected = customPrompt.trim() == promptText
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    customPrompt = promptText
                                    prefs.edit().putString(KEY_GEMINI_SYSTEM_PROMPT, promptText).apply()
                                },
                                label = { Text(label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    OutlinedTextField(
                        value = customPrompt,
                        onValueChange = { updated -> customPrompt = updated },
                        label = { Text("Custom study instructions") },
                        placeholder = { Text("Optional tone, exam focus, or answer format") },
                        minLines = 2,
                        maxLines = 4,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_custom_prompt")
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    OutlinedTextField(
                        value = userApiKey,
                        onValueChange = { updated -> userApiKey = updated },
                        label = { Text("Custom Gemini API key (optional)") },
                        placeholder = {
                            Text(
                                if (hasEffectiveKey && userApiKey.isBlank()) {
                                    "Using configured default key"
                                } else {
                                    "Paste your Gemini API key"
                                }
                            )
                        },
                        singleLine = true,
                        visualTransformation = if (showApiKey) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        trailingIcon = {
                            IconButton(onClick = { showApiKey = !showApiKey }) {
                                Icon(
                                    imageVector = if (showApiKey) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                    contentDescription = if (showApiKey) "Hide API key" else "Show API key"
                                )
                            }
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_api_key_input")
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun SettingsSection(
    title: String,
    content: @Composable () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column {
                content()
            }
        }
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    tag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(tag)
        )
    }
}
