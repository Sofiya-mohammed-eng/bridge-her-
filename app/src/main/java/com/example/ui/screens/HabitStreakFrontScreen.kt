package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import com.example.R
import com.example.security.BiometricAuthHelper
import com.example.security.BiometricAvailability
import com.example.security.CamouflageConfig
import com.example.security.HabitWithStreakView
import com.example.ui.i18n.appStr
import com.example.ui.theme.MutedSlateLavender
import com.example.ui.theme.RiskLowSafeColor
import com.example.ui.theme.RiskLowSafeOnContainer
import com.example.ui.theme.SubtleLavender
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Neutral Habit & Streak Tracker public front displayed when Streak Mode is enabled.
 * Contains zero visible references to SafeHer, safety alerts, or evidence vaults.
 * Secret entrance: press and hold the streak counter card for 2 seconds, then enter PIN or biometrics.
 * Wrong PIN silently dismisses the dialog back to the Habit Tracker with zero error hint.
 */
@Composable
fun HabitStreakFrontScreen(
    habits: List<HabitWithStreakView>,
    biometricEnabled: Boolean,
    hasVaultPinConfigured: Boolean,
    onToggleHabitToday: (Long) -> Unit,
    onAddHabit: (String, Int) -> Unit,
    onDeleteHabit: (Long) -> Unit,
    onVerifySecretPin: (String, (Boolean) -> Unit) -> Unit,
    onUnlockViaBiometric: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? FragmentActivity
    var biometricStatus by remember { mutableStateOf(BiometricAvailability.UNAVAILABLE) }

    LaunchedEffect(context) {
        biometricStatus = withContext(Dispatchers.Default) {
            BiometricAuthHelper.checkAvailability(context)
        }
    }

    var showAddHabitDialog by remember { mutableStateOf(false) }
    var showUnlockDialog by remember { mutableStateOf(false) }
    var isHoldingCounter by remember { mutableStateOf(false) }

    val latestLongPressTrigger by rememberUpdatedState(newValue = {
        showUnlockDialog = true
    })

    val topActiveStreak = habits.maxOfOrNull { it.currentStreakDays } ?: 0
    val bestEverStreak = habits.maxOfOrNull { it.longestStreakDays } ?: 0
    val doneTodayCount = habits.count { it.completedToday }
    val totalHabitsCount = habits.size

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddHabitDialog = true },
                containerColor = RiskLowSafeColor,
                modifier = Modifier.testTag("streak_add_habit_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = appStr(R.string.streak_add_habit_title)
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 840.dp)
                    .testTag("streak_front_list"),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.EventAvailable,
                                contentDescription = null,
                                tint = RiskLowSafeColor,
                                modifier = Modifier.size(28.dp)
                            )
                            Column {
                                Text(
                                    text = appStr(CamouflageConfig.NEUTRAL_APP_NAME_RES),
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = appStr(R.string.streak_front_subtitle),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MutedSlateLavender
                                )
                            }
                        }
                    }
                }

                // Streak Counter Hero Card — also acts as the silent 2-second secret entrance
                item {
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(
                            1.dp,
                            if (isHoldingCounter) RiskLowSafeColor else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("streak_counter_secret_trigger")
                            .pointerInput(Unit) {
                                coroutineScope {
                                    awaitEachGesture {
                                        val down = awaitFirstDown(requireUnconsumed = false)
                                        isHoldingCounter = true
                                        var triggered = false
                                        val holdJob = launch {
                                            delay(CamouflageConfig.SECRET_LONG_PRESS_MS)
                                            if (!triggered) {
                                                triggered = true
                                                isHoldingCounter = false
                                                latestLongPressTrigger()
                                            }
                                        }
                                        try {
                                            while (true) {
                                                val event = awaitPointerEvent()
                                                val pointer = event.changes.firstOrNull { it.id == down.id }
                                                val elapsed = pointer?.let { it.uptimeMillis - down.uptimeMillis } ?: 0L
                                                if (!triggered && elapsed >= CamouflageConfig.SECRET_LONG_PRESS_MS) {
                                                    triggered = true
                                                    holdJob.cancel()
                                                    isHoldingCounter = false
                                                    latestLongPressTrigger()
                                                    break
                                                }
                                                val anyPressed = event.changes.any { it.id == down.id && it.pressed }
                                                if (!anyPressed) {
                                                    break
                                                }
                                            }
                                        } finally {
                                            holdJob.cancel()
                                            isHoldingCounter = false
                                        }
                                    }
                                }
                            }
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.LocalFireDepartment,
                                        contentDescription = null,
                                        tint = RiskLowSafeColor,
                                        modifier = Modifier.size(34.dp)
                                    )
                                    Column {
                                        Text(
                                            text = appStr(R.string.streak_counter_fmt, topActiveStreak),
                                            style = MaterialTheme.typography.headlineMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = appStr(R.string.streak_best_fmt, bestEverStreak),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = SubtleLavender
                                        )
                                    }
                                }
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = RiskLowSafeColor.copy(alpha = 0.18f)
                                ) {
                                    Text(
                                        text = appStr(R.string.streak_today_done_fmt, doneTodayCount, totalHabitsCount),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = RiskLowSafeOnContainer,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                    )
                                }
                            }

                            val progress = if (totalHabitsCount == 0) 0f else (doneTodayCount.toFloat() / totalHabitsCount.toFloat())
                            LinearProgressIndicator(
                                progress = { progress.coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp),
                                color = RiskLowSafeColor
                            )
                        }
                    }
                }

                if (habits.isEmpty()) {
                    item {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(20.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = appStr(R.string.streak_empty_title),
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = appStr(R.string.streak_empty_body),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MutedSlateLavender
                                )
                            }
                        }
                    }
                } else {
                    items(habits, key = { it.habit.id }) { item ->
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(
                                1.dp,
                                if (item.completedToday) RiskLowSafeColor.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("habit_card_${item.habit.id}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                IconButton(
                                    onClick = { onToggleHabitToday(item.habit.id) },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("habit_checkin_toggle_${item.habit.id}")
                                ) {
                                    Icon(
                                        imageVector = if (item.completedToday) {
                                            Icons.Filled.CheckCircle
                                        } else {
                                            Icons.Filled.RadioButtonUnchecked
                                        },
                                        contentDescription = appStr(R.string.streak_toggle_checkin_cd),
                                        tint = if (item.completedToday) RiskLowSafeColor else MutedSlateLavender,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.habit.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = appStr(
                                            R.string.streak_item_meta_fmt,
                                            item.currentStreakDays,
                                            item.weeklyDoneCount,
                                            item.habit.targetDaysPerWeek
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MutedSlateLavender
                                    )
                                }

                                IconButton(
                                    onClick = { onDeleteHabit(item.habit.id) },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("habit_delete_${item.habit.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.DeleteOutline,
                                        contentDescription = appStr(R.string.btn_delete),
                                        tint = MutedSlateLavender
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddHabitDialog) {
        var titleInput by remember { mutableStateOf("") }
        var targetDays by remember { mutableStateOf(7) }
        AlertDialog(
            onDismissRequest = { showAddHabitDialog = false },
            title = { Text(appStr(R.string.streak_add_habit_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = titleInput,
                        onValueChange = { if (it.length <= 80) titleInput = it },
                        label = { Text(appStr(R.string.streak_add_habit_hint)) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("streak_habit_title_input")
                    )
                    Text(
                        text = appStr(R.string.streak_weekly_goal_fmt, targetDays),
                        style = MaterialTheme.typography.bodySmall,
                        color = SubtleLavender
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(3, 5, 7).forEach { days ->
                            OutlinedButton(
                                onClick = { targetDays = days },
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) {
                                Text("${days}d")
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (titleInput.isNotBlank()) {
                            onAddHabit(titleInput.trim(), targetDays)
                            showAddHabitDialog = false
                        }
                    },
                    enabled = titleInput.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = RiskLowSafeColor),
                    modifier = Modifier.testTag("streak_save_habit_button")
                ) {
                    Text(appStr(R.string.btn_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddHabitDialog = false }) {
                    Text(appStr(R.string.btn_cancel))
                }
            }
        )
    }

    if (showUnlockDialog) {
        var pinInput by remember { mutableStateOf("") }
        val canUseBiometric = biometricEnabled &&
            biometricStatus == BiometricAvailability.AVAILABLE &&
            activity != null

        val biometricTitle = appStr(R.string.streak_unlock_title)
        val biometricSubtitle = appStr(R.string.streak_unlock_biometric_subtitle)
        val biometricCancel = appStr(R.string.btn_cancel)

        AlertDialog(
            onDismissRequest = {
                pinInput = ""
                showUnlockDialog = false
            },
            modifier = Modifier.testTag("streak_unlock_dialog"),
            title = { Text(appStr(R.string.streak_unlock_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (hasVaultPinConfigured) {
                        OutlinedTextField(
                            value = pinInput,
                            onValueChange = { if (it.length <= 8 && it.all(Char::isDigit)) pinInput = it },
                            label = { Text(appStr(R.string.streak_unlock_pin_hint)) },
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("streak_unlock_pin_input")
                        )
                    }
                    if (canUseBiometric) {
                        OutlinedButton(
                            onClick = {
                                val act = activity ?: return@OutlinedButton
                                BiometricAuthHelper.authenticate(
                                    activity = act,
                                    title = biometricTitle,
                                    subtitle = biometricSubtitle,
                                    negativeButtonText = biometricCancel,
                                    onSuccess = {
                                        pinInput = ""
                                        showUnlockDialog = false
                                        onUnlockViaBiometric()
                                    },
                                    onError = {
                                        // Silent return on cancel/failure to protect camouflage
                                        pinInput = ""
                                        showUnlockDialog = false
                                    }
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("streak_unlock_biometric_button")
                        ) {
                            Icon(Icons.Filled.Fingerprint, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(appStr(R.string.streak_unlock_biometric_btn))
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val candidate = pinInput
                        pinInput = ""
                        onVerifySecretPin(candidate) { ok ->
                            // Always close dialog: if wrong, silently return to Habit Tracker with ZERO hint
                            showUnlockDialog = false
                            if (!ok) {
                                // No message, no error, stay on Habit Tracker
                            }
                        }
                    },
                    enabled = pinInput.length >= 4 || !hasVaultPinConfigured,
                    modifier = Modifier.testTag("streak_unlock_submit_button")
                ) {
                    Text(appStr(R.string.streak_unlock_confirm_btn))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        pinInput = ""
                        showUnlockDialog = false
                    },
                    modifier = Modifier.testTag("streak_unlock_cancel_button")
                ) {
                    Text(appStr(R.string.btn_cancel))
                }
            }
        )
    }
}
