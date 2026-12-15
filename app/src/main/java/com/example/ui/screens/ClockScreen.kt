package com.example.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.components.ClockBottomTabBar
import com.example.ui.components.ClockTab
import com.example.ui.components.rememberDefaultClockTabs
import com.example.ui.i18n.appStr
import com.example.ui.theme.ClockAccentOrange
import com.example.ui.theme.ClockActionGreen
import com.example.ui.theme.ClockCardSurface
import com.example.ui.theme.ClockDangerRed
import com.example.ui.theme.ClockScreenBackground
import com.example.ui.theme.ClockTabBarBorder
import com.example.ui.theme.ClockTextPrimary
import com.example.ui.theme.ClockTextSecondary
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

data class AlarmItem(
    val id: String = UUID.randomUUID().toString(),
    val hour: Int,
    val minute: Int,
    val label: String,
    val isEnabled: Boolean = true
) {
    val formattedTime: String
        get() = String.format(Locale.getDefault(), "%02d:%02d", hour, minute)
}

private data class WorldCitySpec(
    val nameRes: Int,
    val timeZoneId: String
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ClockScreen(
    secretUnlockHour: Int,
    secretUnlockMinute: Int,
    onUnlockSafeHer: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTab by rememberSaveable { mutableStateOf(ClockTab.ALARMS) }
    var currentTimeMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }

    // Alarms state
    val defaultAlarmLabel = appStr(R.string.clock_alarm_default_label)
    var alarms by remember {
        mutableStateOf(
            listOf(
                AlarmItem(hour = 7, minute = 0, label = "Wake up", isEnabled = true),
                AlarmItem(hour = 8, minute = 30, label = "Work", isEnabled = true)
            )
        )
    }
    var showAddAlarmDialog by remember { mutableStateOf(false) }
    var selectedHour by remember { mutableIntStateOf(7) }
    var selectedMinute by remember { mutableIntStateOf(15) }
    var alarmLabel by remember { mutableStateOf(defaultAlarmLabel) }

    // Stopwatch state
    var stopwatchRunning by rememberSaveable { mutableStateOf(false) }
    var stopwatchElapsedMs by rememberSaveable { mutableLongStateOf(0L) }
    var stopwatchLaps by remember { mutableStateOf<List<Long>>(emptyList()) }

    // Timers state
    var timerDurationSec by rememberSaveable { mutableIntStateOf(300) }
    var timerRemainingSec by rememberSaveable { mutableIntStateOf(300) }
    var timerRunning by rememberSaveable { mutableStateOf(false) }
    var timerFinished by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        while (true) {
            currentTimeMillis = System.currentTimeMillis()
            delay(1000L)
        }
    }

    LaunchedEffect(stopwatchRunning) {
        if (stopwatchRunning) {
            var lastTick = System.currentTimeMillis()
            while (stopwatchRunning) {
                delay(50L)
                val now = System.currentTimeMillis()
                stopwatchElapsedMs += (now - lastTick).coerceAtLeast(0L)
                lastTick = now
            }
        }
    }

    LaunchedEffect(timerRunning) {
        if (timerRunning) {
            while (timerRunning && timerRemainingSec > 0) {
                delay(1000L)
                if (timerRunning && timerRemainingSec > 0) {
                    timerRemainingSec -= 1
                    if (timerRemainingSec == 0) {
                        timerRunning = false
                        timerFinished = true
                    }
                }
            }
        }
    }

    val clockTabs = rememberDefaultClockTabs()
    val headerTitle = when (selectedTab) {
        ClockTab.WORLD_CLOCK -> appStr(R.string.clock_tab_world_clock)
        ClockTab.ALARMS -> appStr(R.string.clock_screen_title)
        ClockTab.STOPWATCH -> appStr(R.string.clock_tab_stopwatch)
        ClockTab.TIMERS -> appStr(R.string.clock_tab_timers)
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = ClockScreenBackground,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = ClockScreenBackground,
                    titleContentColor = ClockTextPrimary,
                    actionIconContentColor = ClockAccentOrange
                ),
                title = {
                    Text(
                        text = headerTitle,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .combinedClickable(
                                onClick = { /* standard clock header */ },
                                onLongClick = {
                                    if (selectedTab == ClockTab.ALARMS) {
                                        onUnlockSafeHer()
                                    }
                                }
                            )
                            .testTag("clock_title")
                    )
                },
                actions = {
                    IconButton(
                        onClick = { /* Standard clock preferences placeholder */ },
                        modifier = Modifier.testTag("clock_settings_btn")
                    ) {
                        Icon(
                            Icons.Filled.Settings,
                            contentDescription = appStr(R.string.clock_settings_cd),
                            tint = ClockAccentOrange
                        )
                    }
                }
            )
        },
        bottomBar = {
            ClockBottomTabBar(
                tabs = clockTabs,
                selectedTab = selectedTab,
                onSelectTab = { selectedTab = it }
            )
        },
        floatingActionButton = {
            if (selectedTab == ClockTab.ALARMS) {
                FloatingActionButton(
                    onClick = {
                        alarmLabel = defaultAlarmLabel
                        showAddAlarmDialog = true
                    },
                    containerColor = ClockAccentOrange,
                    contentColor = ClockScreenBackground,
                    modifier = Modifier.testTag("add_alarm_fab")
                ) {
                    Icon(
                        Icons.Filled.Add,
                        contentDescription = appStr(R.string.clock_add_alarm_cd)
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            when (selectedTab) {
                ClockTab.ALARMS -> AlarmsTabContent(
                    currentTimeMillis = currentTimeMillis,
                    alarms = alarms,
                    onToggleAlarm = { id, enabled ->
                        alarms = alarms.map {
                            if (it.id == id) it.copy(isEnabled = enabled) else it
                        }
                    },
                    onDeleteAlarm = { id ->
                        alarms = alarms.filter { it.id != id }
                    },
                    onUnlockTrigger = onUnlockSafeHer
                )

                ClockTab.WORLD_CLOCK -> WorldClockTabContent(
                    currentTimeMillis = currentTimeMillis
                )

                ClockTab.STOPWATCH -> StopwatchTabContent(
                    elapsedMs = stopwatchElapsedMs,
                    isRunning = stopwatchRunning,
                    laps = stopwatchLaps,
                    onStartPause = { stopwatchRunning = !stopwatchRunning },
                    onLap = { stopwatchLaps = listOf(stopwatchElapsedMs) + stopwatchLaps },
                    onReset = {
                        stopwatchRunning = false
                        stopwatchElapsedMs = 0L
                        stopwatchLaps = emptyList()
                    }
                )

                ClockTab.TIMERS -> TimersTabContent(
                    durationSec = timerDurationSec,
                    remainingSec = timerRemainingSec,
                    isRunning = timerRunning,
                    isFinished = timerFinished,
                    onSelectDuration = { sec ->
                        timerRunning = false
                        timerFinished = false
                        timerDurationSec = sec.coerceIn(60, 3600)
                        timerRemainingSec = timerDurationSec
                    },
                    onStartPause = {
                        if (timerRemainingSec == 0) {
                            timerRemainingSec = timerDurationSec
                        }
                        timerFinished = false
                        timerRunning = !timerRunning
                    },
                    onReset = {
                        timerRunning = false
                        timerFinished = false
                        timerRemainingSec = timerDurationSec
                    }
                )
            }
        }
    }

    if (showAddAlarmDialog && selectedTab == ClockTab.ALARMS) {
        AlertDialog(
            onDismissRequest = { showAddAlarmDialog = false },
            containerColor = ClockCardSurface,
            titleContentColor = ClockTextPrimary,
            textContentColor = ClockTextPrimary,
            title = { Text(appStr(R.string.clock_set_alarm_title)) },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text(
                        text = appStr(R.string.clock_select_alarm_time),
                        color = ClockTextSecondary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = selectedHour.toString(),
                            onValueChange = { selectedHour = it.toIntOrNull()?.coerceIn(0, 23) ?: 0 },
                            label = { Text(appStr(R.string.clock_hour_label)) },
                            modifier = Modifier
                                .width(110.dp)
                                .testTag("alarm_hour_input")
                        )
                        Text(
                            text = ":",
                            style = MaterialTheme.typography.headlineMedium,
                            color = ClockTextPrimary
                        )
                        OutlinedTextField(
                            value = selectedMinute.toString(),
                            onValueChange = { selectedMinute = it.toIntOrNull()?.coerceIn(0, 59) ?: 0 },
                            label = { Text(appStr(R.string.clock_minute_label)) },
                            modifier = Modifier
                                .width(110.dp)
                                .testTag("alarm_minute_input")
                        )
                    }
                    OutlinedTextField(
                        value = alarmLabel,
                        onValueChange = { alarmLabel = it },
                        label = { Text(appStr(R.string.clock_alarm_label_hint)) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("alarm_label_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showAddAlarmDialog = false
                        // Secret Trigger Check (active only inside Alarms tab)
                        if (selectedHour == secretUnlockHour && selectedMinute == secretUnlockMinute) {
                            onUnlockSafeHer()
                        } else {
                            alarms = alarms + AlarmItem(
                                hour = selectedHour,
                                minute = selectedMinute,
                                label = alarmLabel.ifBlank { defaultAlarmLabel },
                                isEnabled = true
                            )
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ClockAccentOrange,
                        contentColor = ClockScreenBackground
                    ),
                    modifier = Modifier.testTag("alarm_save_btn")
                ) {
                    Text(appStr(R.string.clock_alarm_set_btn))
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddAlarmDialog = false }) {
                    Text(appStr(R.string.btn_cancel), color = ClockTextSecondary)
                }
            }
        )
    }
}

@Composable
private fun AlarmsTabContent(
    currentTimeMillis: Long,
    alarms: List<AlarmItem>,
    onToggleAlarm: (String, Boolean) -> Unit,
    onDeleteAlarm: (String) -> Unit,
    onUnlockTrigger: () -> Unit
) {
    val timeFormat = remember { SimpleDateFormat("hh:mm:ss a", Locale.getDefault()) }
    val dateFormat = remember { SimpleDateFormat("EEEE, MMMM d, yyyy", Locale.getDefault()) }
    val timeString = remember(currentTimeMillis) { timeFormat.format(Date(currentTimeMillis)) }
    val dateString = remember(currentTimeMillis) { dateFormat.format(Date(currentTimeMillis)) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 720.dp)
            .padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(12.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = ClockCardSurface)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = timeString,
                    style = MaterialTheme.typography.displayMedium.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.Bold,
                    color = ClockTextPrimary,
                    modifier = Modifier.testTag("live_clock_display")
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = dateString,
                    style = MaterialTheme.typography.bodyLarge,
                    color = ClockTextSecondary
                )
            }
        }

        TextButton(
            onClick = onUnlockTrigger,
            modifier = Modifier.testTag("secret_unlock_trigger")
        ) {
            Text("•", color = ClockScreenBackground)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = appStr(R.string.clock_tab_alarms),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = ClockTextPrimary
            )
            Text(
                text = appStr(R.string.clock_alarms_active_fmt, alarms.count { it.isEnabled }),
                style = MaterialTheme.typography.bodyMedium,
                color = ClockAccentOrange
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (alarms.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = appStr(R.string.clock_alarms_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = ClockTextSecondary
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .testTag("alarm_list"),
                contentPadding = PaddingValues(bottom = 84.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(alarms, key = { it.id }) { alarm ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = ClockCardSurface)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Alarm,
                                    contentDescription = null,
                                    tint = if (alarm.isEnabled) ClockAccentOrange else ClockTextSecondary
                                )
                                Column {
                                    Text(
                                        text = alarm.formattedTime,
                                        style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"),
                                        fontWeight = FontWeight.Bold,
                                        color = if (alarm.isEnabled) ClockTextPrimary else ClockTextSecondary
                                    )
                                    if (alarm.label.isNotBlank()) {
                                        Text(
                                            text = alarm.label,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = ClockTextSecondary
                                        )
                                    }
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Switch(
                                    checked = alarm.isEnabled,
                                    onCheckedChange = { enabled -> onToggleAlarm(alarm.id, enabled) },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = ClockTextPrimary,
                                        checkedTrackColor = ClockActionGreen,
                                        uncheckedThumbColor = ClockTextSecondary,
                                        uncheckedTrackColor = ClockScreenBackground
                                    )
                                )
                                IconButton(
                                    onClick = { onDeleteAlarm(alarm.id) },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Delete,
                                        contentDescription = appStr(R.string.clock_delete_alarm_cd),
                                        tint = ClockDangerRed
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WorldClockTabContent(
    currentTimeMillis: Long
) {
    val cities = remember {
        listOf(
            WorldCitySpec(R.string.clock_world_city_addis, "Africa/Addis_Ababa"),
            WorldCitySpec(R.string.clock_world_city_nairobi, "Africa/Nairobi"),
            WorldCitySpec(R.string.clock_world_city_london, "Europe/London"),
            WorldCitySpec(R.string.clock_world_city_dubai, "Asia/Dubai"),
            WorldCitySpec(R.string.clock_world_city_new_york, "America/New_York"),
            WorldCitySpec(R.string.clock_world_city_tokyo, "Asia/Tokyo")
        )
    }
    val defaultOffsetMs = remember { TimeZone.getDefault().getOffset(currentTimeMillis) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 720.dp)
            .padding(horizontal = 20.dp)
            .testTag("world_clock_screen"),
        contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(cities, key = { it.timeZoneId }) { city ->
            val tz = remember(city.timeZoneId) { TimeZone.getTimeZone(city.timeZoneId) }
            val timeFmt = remember(city.timeZoneId) {
                SimpleDateFormat("hh:mm a", Locale.getDefault()).apply { timeZone = tz }
            }
            val dateFmt = remember(city.timeZoneId) {
                SimpleDateFormat("EEE, MMM d", Locale.getDefault()).apply { timeZone = tz }
            }
            val diffHours = (tz.getOffset(currentTimeMillis) - defaultOffsetMs) / (3600 * 1000)
            val offsetText = when {
                diffHours == 0 -> appStr(R.string.clock_world_local_tag)
                diffHours > 0 -> "+${diffHours}HRS"
                else -> "${diffHours}HRS"
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = ClockCardSurface)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "$offsetText • ${dateFmt.format(Date(currentTimeMillis))}",
                            style = MaterialTheme.typography.bodySmall,
                            color = ClockTextSecondary
                        )
                        Text(
                            text = appStr(city.nameRes),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = ClockTextPrimary
                        )
                    }
                    Text(
                        text = timeFmt.format(Date(currentTimeMillis)),
                        style = MaterialTheme.typography.headlineMedium.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.Light,
                        color = ClockTextPrimary
                    )
                }
            }
        }
    }
}

@Composable
private fun StopwatchTabContent(
    elapsedMs: Long,
    isRunning: Boolean,
    laps: List<Long>,
    onStartPause: () -> Unit,
    onLap: () -> Unit,
    onReset: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 720.dp)
            .padding(horizontal = 20.dp, vertical = 16.dp)
            .testTag("stopwatch_screen"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(24.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = ClockCardSurface)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 36.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = formatStopwatchMs(elapsedMs),
                    style = MaterialTheme.typography.displayLarge.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.Light,
                    color = ClockTextPrimary,
                    modifier = Modifier.testTag("stopwatch_display")
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            OutlinedButton(
                onClick = { if (isRunning) onLap() else onReset() },
                enabled = isRunning || elapsedMs > 0L,
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .testTag("stopwatch_secondary_btn"),
                shape = RoundedCornerShape(24.dp)
            ) {
                Text(
                    text = if (isRunning) {
                        appStr(R.string.clock_stopwatch_lap)
                    } else {
                        appStr(R.string.clock_stopwatch_reset)
                    },
                    color = ClockTextPrimary
                )
            }

            Button(
                onClick = onStartPause,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isRunning) ClockDangerRed else ClockActionGreen,
                    contentColor = ClockScreenBackground
                ),
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .testTag("stopwatch_primary_btn"),
                shape = RoundedCornerShape(24.dp)
            ) {
                Text(
                    text = if (isRunning) {
                        appStr(R.string.clock_stopwatch_pause)
                    } else {
                        appStr(R.string.clock_stopwatch_start)
                    },
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .testTag("stopwatch_lap_list"),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            itemsIndexed(laps) { index, lapMs ->
                val lapNumber = laps.size - index
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp, horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = appStr(R.string.clock_stopwatch_lap_fmt, lapNumber),
                        style = MaterialTheme.typography.bodyLarge,
                        color = ClockTextSecondary
                    )
                    Text(
                        text = formatStopwatchMs(lapMs),
                        style = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum"),
                        color = ClockTextPrimary
                    )
                }
                HorizontalDivider(color = ClockTabBarBorder)
            }
        }
    }
}

@Composable
private fun TimersTabContent(
    durationSec: Int,
    remainingSec: Int,
    isRunning: Boolean,
    isFinished: Boolean,
    onSelectDuration: (Int) -> Unit,
    onStartPause: () -> Unit,
    onReset: () -> Unit
) {
    val presets = listOf(1, 5, 10, 15)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 720.dp)
            .padding(horizontal = 20.dp, vertical = 16.dp)
            .testTag("timers_screen"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(20.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = ClockCardSurface)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 32.dp, horizontal = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = formatTimerSeconds(remainingSec),
                    style = MaterialTheme.typography.displayLarge.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.Light,
                    color = if (isFinished) ClockAccentOrange else ClockTextPrimary,
                    modifier = Modifier.testTag("timer_display")
                )
                if (isFinished) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = appStr(R.string.clock_timers_done),
                        style = MaterialTheme.typography.titleMedium,
                        color = ClockAccentOrange
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            presets.forEach { mins ->
                val isSelectedPreset = durationSec == mins * 60 && !isRunning
                FilterChip(
                    selected = isSelectedPreset,
                    onClick = { onSelectDuration(mins * 60) },
                    label = { Text(appStr(R.string.clock_timers_preset_fmt, mins)) },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = ClockCardSurface,
                        labelColor = ClockTextPrimary,
                        selectedContainerColor = ClockAccentOrange.copy(alpha = 0.22f),
                        selectedLabelColor = ClockAccentOrange
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("timer_preset_${mins}m")
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedButton(
                onClick = { onSelectDuration((durationSec - 60).coerceAtLeast(60)) },
                enabled = !isRunning,
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
            ) {
                Text(appStr(R.string.clock_timers_sub_min), color = ClockTextPrimary)
            }
            OutlinedButton(
                onClick = { onSelectDuration((durationSec + 60).coerceAtMost(3600)) },
                enabled = !isRunning,
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
            ) {
                Text(appStr(R.string.clock_timers_add_min), color = ClockTextPrimary)
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            OutlinedButton(
                onClick = onReset,
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .testTag("timer_reset_btn"),
                shape = RoundedCornerShape(24.dp)
            ) {
                Text(appStr(R.string.clock_stopwatch_reset), color = ClockTextPrimary)
            }
            Button(
                onClick = onStartPause,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isRunning) ClockDangerRed else ClockAccentOrange,
                    contentColor = ClockScreenBackground
                ),
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .testTag("timer_start_btn"),
                shape = RoundedCornerShape(24.dp)
            ) {
                Text(
                    text = if (isRunning) {
                        appStr(R.string.clock_stopwatch_pause)
                    } else {
                        appStr(R.string.clock_stopwatch_start)
                    },
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

internal fun formatStopwatchMs(elapsedMs: Long): String {
    val totalCentis = (elapsedMs.coerceAtLeast(0L)) / 10L
    val centis = totalCentis % 100
    val totalSec = totalCentis / 100
    val sec = totalSec % 60
    val min = totalSec / 60
    return String.format(Locale.getDefault(), "%02d:%02d.%02d", min, sec, centis)
}

internal fun formatTimerSeconds(totalSec: Int): String {
    val safe = totalSec.coerceAtLeast(0)
    val min = safe / 60
    val sec = safe % 60
    return String.format(Locale.getDefault(), "%02d:%02d", min, sec)
}
