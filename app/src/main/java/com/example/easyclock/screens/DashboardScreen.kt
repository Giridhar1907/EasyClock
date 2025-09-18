package com.example.easyclock.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.example.easyclock.ClockOutWorker
import com.example.easyclock.UserManager
import com.example.easyclock.data.AttendanceDbHelper
import com.example.easyclock.data.AttendanceLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.*
import java.util.concurrent.TimeUnit

// Helper functions (scheduleReminder, cancelReminder, etc.) remain the same...
private fun scheduleReminder(context: Context, hours: Long) {
    if (hours <= 0) return

    val workManager = WorkManager.getInstance(context)
    val reminderRequest = OneTimeWorkRequestBuilder<ClockOutWorker>()
        .setInitialDelay(hours, TimeUnit.HOURS)
        .build()

    workManager.enqueueUniqueWork(
        ClockOutWorker.WORK_NAME,
        ExistingWorkPolicy.REPLACE, // Replace any existing reminder
        reminderRequest
    )
}

private fun cancelReminder(context: Context) {
    WorkManager.getInstance(context).cancelUniqueWork(ClockOutWorker.WORK_NAME)
}


@RequiresApi(Build.VERSION_CODES.O)
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    userManager: UserManager,
    dbHelper: AttendanceDbHelper,
    onLogout: () -> Unit
) {
    val name = userManager.getUser().first ?: ""
    var status by remember { mutableStateOf("Logged Out") } // Default status
    var logs by remember { mutableStateOf(listOf<AttendanceLog>()) }
    var currentTime by remember { mutableStateOf("") }

    // --- NEW: State for real-time duration display ---
    var displayedWorkDuration by remember { mutableStateOf(0L) }
    var displayedBreakDuration by remember { mutableStateOf(0L) }

    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    var showLogoutDialog by remember { mutableStateOf(false) }
    var showReminderDialog by remember { mutableStateOf(false) }

    val sharedPrefs = remember {
        context.getSharedPreferences("app_settings", Context.MODE_PRIVATE)
    }
    var reminderHours by rememberSaveable {
        mutableStateOf(sharedPrefs.getLong("reminder_hours", 8L).toString())
    }

    var hasNotificationPermission by remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            mutableStateOf(
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            )
        } else {
            mutableStateOf(true)
        }
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { isGranted ->
            hasNotificationPermission = isGranted
            if (!isGranted) {
                Toast.makeText(context, "Reminder notifications will not be shown.", Toast.LENGTH_LONG).show()
            }
        }
    )

    val csvFileCreator = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv"),
        onResult = { uri: Uri? ->
            uri?.let {
                scope.launch(Dispatchers.IO) {
                    try {
                        context.contentResolver.openOutputStream(it)?.use { outputStream ->
                            val csvContent = createCsvContent(logs)
                            outputStream.write(csvContent.toByteArray())
                        }
                        withContext(Dispatchers.Main) {
                            Toast.makeText(context, "Export successful!", Toast.LENGTH_SHORT).show()
                        }
                    } catch (e: IOException) {
                        e.printStackTrace()
                        withContext(Dispatchers.Main) {
                            Toast.makeText(context, "Export failed: ${e.message}", Toast.LENGTH_LONG).show()
                        }
                    }
                }
            }
        }
    )

    val groupedLogs = remember(logs) {
        logs.sortedByDescending { it.timestamp }
            .groupBy { log ->
                Instant.ofEpochMilli(log.timestamp).atZone(ZoneId.systemDefault()).toLocalDate()
            }
    }

    // This calculates the duration of COMPLETED sessions only.
    val (baseWorkDuration, baseBreakDuration) = remember(logs) { calculateDurations(logs) }

    // --- Initial Load & Status Check ---
    LaunchedEffect(Unit) {
        logs = dbHelper.getAllLogs()
        // Set initial status based on the last log entry
        val lastLog = dbHelper.getLastLog()
        status = when (lastLog?.action) {
            "Clock In", "Break Out" -> "Working"
            "Break In" -> "On Break"
            else -> "Logged Out"
        }

        while (true) {
            currentTime = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
            delay(1000)
        }
    }

    // --- NEW: Real-time duration ticker ---
    LaunchedEffect(logs, status) {
        val lastLog = dbHelper.getLastLog()
        val lastLogTime = lastLog?.timestamp ?: System.currentTimeMillis()

        while (true) {
            val elapsedTime = System.currentTimeMillis() - lastLogTime

            when (status) {
                "Working" -> {
                    displayedWorkDuration = baseWorkDuration + elapsedTime
                    displayedBreakDuration = baseBreakDuration // Keep break time static
                }
                "On Break" -> {
                    displayedBreakDuration = baseBreakDuration + elapsedTime
                    displayedWorkDuration = baseWorkDuration // Keep work time static
                }
                else -> { // Logged Out
                    displayedWorkDuration = baseWorkDuration
                    displayedBreakDuration = baseBreakDuration
                }
            }
            delay(1000) // Update every second
        }
    }


    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet {
                // ... (No changes in here)
                Spacer(Modifier.height(12.dp))
                NavigationDrawerItem(
                    icon = { Icon(Icons.Default.Settings, contentDescription = "Set Reminder") },
                    label = { Text("Set Clock-Out Reminder") },
                    selected = false,
                    onClick = {
                        scope.launch { drawerState.close() }
                        showReminderDialog = true
                    }
                )
                NavigationDrawerItem(
                    icon = { Icon(Icons.Default.Share, contentDescription = "Export") },
                    label = { Text("Export Attendance to CSV") },
                    selected = false,
                    onClick = {
                        scope.launch { drawerState.close() }
                        val today = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
                        csvFileCreator.launch("attendance_logs_$today.csv")
                    }
                )
                NavigationDrawerItem(
                    icon = { Icon(Icons.Default.Logout, contentDescription = "Logout") },
                    label = { Text("Logout") },
                    selected = false,
                    onClick = {
                        scope.launch { drawerState.close() }
                        showLogoutDialog = true
                    }
                )
            }
        }
    ) {
        Scaffold(
            topBar = {
                // ... (No changes in here)
                TopAppBar(
                    title = { Text("Dashboard") },
                    navigationIcon = {
                        IconButton(onClick = { scope.launch { drawerState.open() } }) {
                            Icon(imageVector = Icons.Default.Menu, contentDescription = "Menu")
                        }
                    }
                )
            }
        ) { paddingValues ->
            if (showLogoutDialog) {
                AlertDialog(
                    onDismissRequest = { showLogoutDialog = false },
                    title = { Text("Confirm Logout") },
                    text = { Text("Are you sure you want to log out?") },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                showLogoutDialog = false
                                userManager.logout()
                                cancelReminder(context)
                                onLogout()
                            }
                        ) { Text("OK") }
                    },
                    dismissButton = {
                        TextButton(onClick = { showLogoutDialog = false }) { Text("Cancel") }
                    }
                )
            }

            if (showReminderDialog) {
                AlertDialog(
                    onDismissRequest = { showReminderDialog = false },
                    title = { Text("Set Reminder Time") },
                    text = {
                        Column {
                            Text("Remind you to clock out after how many hours of work?")
                            OutlinedTextField(
                                value = reminderHours,
                                onValueChange = { reminderHours = it.filter { char -> char.isDigit() } },
                                label = { Text("Hours") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.padding(top = 16.dp)
                            )
                        }
                    },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                val hours = reminderHours.toLongOrNull() ?: 0L
                                sharedPrefs.edit().putLong("reminder_hours", hours).apply()
                                Toast.makeText(context, "Reminder set to $hours hours.", Toast.LENGTH_SHORT).show()
                                showReminderDialog = false
                                scope.launch {
                                    if(dbHelper.getLastLog()?.action == "Clock In"){
                                        scheduleReminder(context, hours)
                                    }
                                }
                            }
                        ) { Text("Save") }
                    },
                    dismissButton = {
                        TextButton(onClick = { showReminderDialog = false }) { Text("Cancel") }
                    }
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Welcome, $name", style = MaterialTheme.typography.headlineSmall)
                        Text(
                            "Status: $status",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Text(
                        currentTime,
                        fontSize = 32.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                // --- UI UPDATE: Use the new displayed duration variables ---
                Card(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceAround
                    ) {
                        DurationDisplay("Total Work Time", displayedWorkDuration)
                        DurationDisplay("Total Break Time", displayedBreakDuration)
                    }
                }

                Card(modifier = Modifier.fillMaxWidth()) {
                    // ... (Button logic remains the same)
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceAround
                        ) {
                            Button(modifier = Modifier.weight(1f), onClick = {
                                status = "Working"
                                scope.launch {
                                    dbHelper.insertLog("Clock In", System.currentTimeMillis())
                                    logs = dbHelper.getAllLogs()
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                    if(hasNotificationPermission){
                                        val hours = sharedPrefs.getLong("reminder_hours", 0L)
                                        scheduleReminder(context, hours)
                                    }
                                }
                            }) { Text("Clock In") }
                            Spacer(modifier = Modifier.width(16.dp))
                            Button(modifier = Modifier.weight(1f), onClick = {
                                status = "On Break"
                                scope.launch {
                                    dbHelper.insertLog("Break In", System.currentTimeMillis())
                                    logs = dbHelper.getAllLogs()
                                    cancelReminder(context)
                                }
                            }) { Text("Break In") }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceAround
                        ) {
                            Button(modifier = Modifier.weight(1f), onClick = {
                                status = "Working"
                                scope.launch {
                                    dbHelper.insertLog("Break Out", System.currentTimeMillis())
                                    logs = dbHelper.getAllLogs()
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                    if(hasNotificationPermission){
                                        val hours = sharedPrefs.getLong("reminder_hours", 0L)
                                        scheduleReminder(context, hours)
                                    }
                                }
                            }) { Text("Break Out") }
                            Spacer(modifier = Modifier.width(16.dp))
                            Button(modifier = Modifier.weight(1f), onClick = {
                                status = "Logged Out"
                                scope.launch {
                                    dbHelper.insertLog("Clock Out", System.currentTimeMillis())
                                    logs = dbHelper.getAllLogs()
                                    cancelReminder(context)
                                }
                            }) { Text("Clock Out") }
                        }
                    }
                }
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    // ... (No changes in here)
                    Column(modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp)) {
                        Text(
                            "Attendance History",
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                        LazyColumn {
                            groupedLogs.forEach { (date, logsForDate) ->
                                item {
                                    Text(
                                        text = formatDate(date),
                                        style = MaterialTheme.typography.titleMedium,
                                        modifier = Modifier.padding(vertical = 8.dp)
                                    )
                                }
                                items(logsForDate) { log ->
                                    val time = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(log.timestamp))
                                    Text(
                                        text = "• ${log.action} at $time",
                                        modifier = Modifier.padding(start = 8.dp, top = 4.dp, bottom = 4.dp)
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

// All other helper functions (createCsvContent, DurationDisplay, calculateDurations, etc.) remain unchanged.
// ... (paste the other helper functions from the previous answer here)
private fun createCsvContent(logs: List<AttendanceLog>): String {
    val header = "Action,Timestamp (ms),Date,Time\n"
    val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
    val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.getDefault())

    return logs.joinToString(separator = "\n", prefix = header) { log ->
        val date = dateFormat.format(Date(log.timestamp))
        val time = timeFormat.format(Date(log.timestamp))
        "${log.action},${log.timestamp},$date,$time"
    }
}

@Composable
private fun DurationDisplay(label: String, durationMillis: Long) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelMedium)
        Text(
            text = formatDuration(durationMillis),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
    }
}

private fun calculateDurations(logs: List<AttendanceLog>): Pair<Long, Long> {
    var workMillis: Long = 0
    var breakMillis: Long = 0
    val sortedLogs = logs.sortedBy { it.timestamp }

    var clockInTime: Long? = null
    var breakInTime: Long? = null

    for (log in sortedLogs) {
        when (log.action) {
            "Clock In" -> clockInTime = log.timestamp
            "Break In" -> {
                if (clockInTime != null) {
                    workMillis += log.timestamp - clockInTime
                    clockInTime = null
                }
                breakInTime = log.timestamp
            }
            "Break Out" -> {
                if (breakInTime != null) {
                    breakMillis += log.timestamp - breakInTime
                    breakInTime = null
                }
                clockInTime = log.timestamp
            }
            "Clock Out" -> {
                if (clockInTime != null) {
                    workMillis += log.timestamp - clockInTime
                    clockInTime = null
                }
                breakInTime = null
            }
        }
    }
    return Pair(workMillis, breakMillis)
}

private fun formatDuration(millis: Long): String {
    val hours = TimeUnit.MILLISECONDS.toHours(millis)
    val minutes = TimeUnit.MILLISECONDS.toMinutes(millis) % 60
    val seconds = TimeUnit.MILLISECONDS.toSeconds(millis) % 60
    return String.format("%02d:%02d:%02d", hours, minutes, seconds)
}

@RequiresApi(Build.VERSION_CODES.O)
private fun formatDate(date: LocalDate): String {
    val today = LocalDate.now()
    val yesterday = today.minusDays(1)
    return when (date) {
        today -> "Today"
        yesterday -> "Yesterday"
        else -> date.format(DateTimeFormatter.ofPattern("EEEE, dd MMMM"))
    }
}