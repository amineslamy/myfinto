package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.*
import androidx.core.content.ContextCompat
import com.example.ui.theme.Typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.animation.core.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(
                colorScheme = lightColorScheme(
                    primary = Color(0xFF00B0FF),      // Vibrant Blue from Vivid Palette
                    secondary = Color(0xFF00E5FF),    // Neon Cyan-Blue
                    background = Color(0xFFF7F9FC),
                    surface = Color.White,
                    error = Color(0xFFEF5350)
                ),
                typography = Typography
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    TimeTrackerApp()
                }
            }
        }
    }
}

@Composable
fun TimeTrackerApp(viewModel: TimeTrackingViewModel = viewModel()) {
    val context = LocalContext.current
    val activeRecord by viewModel.activeRecord.collectAsStateWithLifecycle()
    val allRecords by viewModel.allRecords.collectAsStateWithLifecycle()
    val currentMonthTarget by viewModel.currentMonthObligatoryHours.collectAsStateWithLifecycle()

    var activeTab by remember { mutableIntStateOf(0) }
    var showCloudSettings by remember { mutableStateOf(false) }

    // مجوز نوتیفیکیشن برای یادآورهای ورود/خروج (اندروید ۱۳ به بالا)
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { }
    LaunchedEffect(Unit) {
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // Enforce Right-to-Left (RTL) Layout Direction strictly for Persian (Farsi) UI
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        if (showCloudSettings) {
            CloudSettingsDialog(onDismiss = { showCloudSettings = false })
        }
        Scaffold(
            topBar = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFFF7F9FC))
                        .statusBarsPadding()
                        .padding(vertical = 12.dp, horizontal = 20.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .background(Color(0xFF00B0FF), shape = RoundedCornerShape(12.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("🕒", fontSize = 20.sp, color = Color(0xFF1F2937))
                            }
                            Text(
                                text = "ساعت‌زن کارکرد",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Black,
                                color = Color(0xFF1F2937)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .background(Color(0xFF1F2937), shape = RoundedCornerShape(50))
                                .border(BorderStroke(1.dp, Color(0xFF1F2937).copy(alpha = 0.1f)), RoundedCornerShape(50))
                                .clickable { showCloudSettings = true },
                            contentAlignment = Alignment.Center
                        ) {
                            Text("⚙️", fontSize = 16.sp)
                        }
                    }
                }
            },
            bottomBar = {
                NavigationBar(
                    containerColor = Color.White,
                    modifier = Modifier
                        .navigationBarsPadding()
                        .drawWithContent {
                            drawContent()
                            drawLine(
                                color = Color(0xFF1F2937).copy(alpha = 0.05f),
                                start = Offset(0f, 0f),
                                end = Offset(size.width, 0f),
                                strokeWidth = 3f
                            )
                        }
                ) {
                    NavigationBarItem(
                        selected = activeTab == 0,
                        onClick = { activeTab = 0 },
                        icon = { Text("🕒", fontSize = 20.sp) },
                        label = { Text("ثبت زمان", fontSize = 12.sp, fontWeight = FontWeight.Bold) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = Color(0xFF00B0FF),
                            selectedTextColor = Color(0xFF00B0FF),
                            indicatorColor = Color(0xFF00B0FF).copy(alpha = 0.12f),
                            unselectedIconColor = Color(0xFF64748B),
                            unselectedTextColor = Color(0xFF64748B)
                        )
                    )
                    NavigationBarItem(
                        selected = activeTab == 1,
                        onClick = { activeTab = 1 },
                        icon = { Text("🌴", fontSize = 20.sp) },
                        label = { Text("مرخصی", fontSize = 12.sp, fontWeight = FontWeight.Bold) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = Color(0xFF00B0FF),
                            selectedTextColor = Color(0xFF00B0FF),
                            indicatorColor = Color(0xFF00B0FF).copy(alpha = 0.12f),
                            unselectedIconColor = Color(0xFF64748B),
                            unselectedTextColor = Color(0xFF64748B)
                        )
                    )
                    NavigationBarItem(
                        selected = activeTab == 2,
                        onClick = { activeTab = 2 },
                        icon = { Text("📊", fontSize = 20.sp) },
                        label = { Text("گزارشات و خروجی", fontSize = 12.sp, fontWeight = FontWeight.Bold) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = Color(0xFF00B0FF),
                            selectedTextColor = Color(0xFF00B0FF),
                            indicatorColor = Color(0xFF00B0FF).copy(alpha = 0.12f),
                            unselectedIconColor = Color(0xFF64748B),
                            unselectedTextColor = Color(0xFF64748B)
                        )
                    )
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 16.dp)
            ) {
                when (activeTab) {
                    0 -> TimeRegistrationTab(viewModel, activeRecord, allRecords, currentMonthTarget)
                    1 -> LeaveTab(viewModel)
                    else -> ReportsTab(viewModel)
                }
            }
        }
    }
}

@Composable
fun TimeRegistrationTab(
    viewModel: TimeTrackingViewModel,
    activeRecord: TimeRecord?,
    allRecords: List<TimeRecord>,
    currentMonthTarget: Double
) {
    val today = JalaliCalendarHelper.fromEpochMillis(System.currentTimeMillis())
    
    var editingRecord by remember { mutableStateOf<TimeRecord?>(null) }
    var reportingRecord by remember { mutableStateOf<TimeRecord?>(null) }
    var staleDismissedId by remember { mutableStateOf<Long?>(null) }
    val allReports by viewModel.allReports.collectAsStateWithLifecycle()
    val monthlyHourlyLeave by viewModel.currentMonthHourlyLeave.collectAsStateWithLifecycle()

    // شیفت جا مانده از روز قبل: پیشنهاد ساعت خروج از روی تاریخچه
    val staleRecord = activeRecord?.takeIf {
        it.id != staleDismissedId &&
            (it.jalaliYear != today.year || it.jalaliMonth != today.month || it.jalaliDay != today.day)
    }
    if (staleRecord != null) {
        StaleShiftDialog(
            record = staleRecord,
            allRecords = allRecords,
            onDismiss = { staleDismissedId = staleRecord.id },
            onConfirm = { updated ->
                viewModel.updateRecord(updated)
                staleDismissedId = staleRecord.id
            }
        )
    }

    if (editingRecord != null) {
        EditRecordDialog(
            record = editingRecord!!,
            onDismiss = { editingRecord = null },
            onSave = { updated -> viewModel.updateRecord(updated) }
        )
    }

    if (reportingRecord != null) {
        ReportDialog(
            record = reportingRecord!!,
            viewModel = viewModel,
            onDismiss = { reportingRecord = null }
        )
    }
    val currentMonthRecords = allRecords.filter { it.jalaliYear == today.year && it.jalaliMonth == today.month }
    val currentMillis = System.currentTimeMillis()
    val activeDurationMs = if (activeRecord?.jalaliYear == today.year && activeRecord?.jalaliMonth == today.month && activeRecord?.jalaliDay == today.day) {
        currentMillis - activeRecord.startTimeMillis
    } else {
        0L
    }
    val workedMs = currentMonthRecords.sumOf { record ->
        if (record.endTimeMillis != null) {
            record.endTimeMillis - record.startTimeMillis
        } else {
            0L
        }
    } + activeDurationMs

    val totalMinutes = workedMs / (1000 * 60)
    val workedHours = totalMinutes / 60
    val workedMins = totalMinutes % 60
    val totalWorkedString = String.format(Locale.US, "%02d:%02d", workedHours, workedMins)

    val targetHoursInt = currentMonthTarget.toInt()
    val targetMinutesInt = ((currentMonthTarget - targetHoursInt) * 60).toInt()
    val targetString = String.format(Locale.US, "%d:%02d", targetHoursInt, targetMinutesInt)

    // مرخصی ساعتی ماه (سقف‌خورده) به کارکردهای ثبت‌شده اضافه می‌شود و موظفی را کم نمی‌کند.
    val effectiveWorkedMs = workedMs + (monthlyHourlyLeave * 60 * 60 * 1000).toLong()
    val workedHoursDouble = effectiveWorkedMs.toDouble() / (1000 * 60 * 60)
    val diffHours = workedHoursDouble - currentMonthTarget
    val diffAbs = kotlin.math.abs(diffHours)
    val diffHoursInt = diffAbs.toInt()
    val diffMinutesInt = ((diffAbs - diffHoursInt) * 60).toInt()
    val sign = if (diffHours >= 0) "+" else "-"
    val diffString = String.format(Locale.US, "%s%d:%02d", sign, diffHoursInt, diffMinutesInt)

    val lastRecord = allRecords.firstOrNull { it.endTimeMillis != null }
    val lastExitText = if (lastRecord != null) {
        val lastExitJalali = JalaliCalendarHelper.fromEpochMillis(lastRecord.endTimeMillis!!)
        val lastExitTime = SimpleDateFormat("HH:mm", Locale.US).format(Date(lastRecord.endTimeMillis))
        "آخرین خروج: ${lastExitJalali.day} ${JalaliCalendarHelper.getPersianMonthName(lastExitJalali.month)} در ساعت $lastExitTime"
    } else {
        "آخرین خروج: ثبت نشده"
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp)
    ) {
        item {
            // High-fidelity Summary Dashboard Card
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(BorderStroke(1.dp, Color(0xFF1F2937).copy(alpha = 0.05f)), RoundedCornerShape(24.dp)),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val monthName = JalaliCalendarHelper.getPersianMonthName(today.month)
                        Text(
                            text = "وضعیت کارکرد $monthName ${today.year}",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color(0xFF64748B)
                        )
                        val isWorking = activeRecord != null
                        Box(
                            modifier = Modifier
                                .background(
                                    color = if (isWorking) Color(0x33388E3C) else Color(0x1AEF5350),
                                    shape = RoundedCornerShape(50)
                                )
                                .border(
                                    BorderStroke(1.dp, if (isWorking) Color(0x4D388E3C) else Color(0x4DEF5350)),
                                    shape = RoundedCornerShape(50)
                                )
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = if (isWorking) "در حال ثبت کارکرد" else "متوقف",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isWorking) Color(0xFF81C784) else Color(0xFFEF5350)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.Start
                        ) {
                            Text("کارکرد کل", fontSize = 11.sp, color = Color(0xFF64748B))
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(totalWorkedString, fontSize = 20.sp, fontWeight = FontWeight.Black, color = Color(0xFF1F2937))
                        }

                        Box(
                            modifier = Modifier
                                .height(32.dp)
                                .width(1.dp)
                                .background(Color(0xFF1F2937).copy(alpha = 0.05f))
                        )

                        Column(
                            modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                            horizontalAlignment = Alignment.Start
                        ) {
                            Text("موظفی", fontSize = 11.sp, color = Color(0xFF64748B))
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(targetString, fontSize = 20.sp, fontWeight = FontWeight.Black, color = Color(0xFF1F2937))
                        }

                        Box(
                            modifier = Modifier
                                .height(32.dp)
                                .width(1.dp)
                                .background(Color(0xFF1F2937).copy(alpha = 0.05f))
                        )

                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.Start
                        ) {
                            val deltaLabel = if (diffHours >= 0) "اضافه" else "مانده"
                            Text(deltaLabel, fontSize = 11.sp, color = Color(0xFF64748B))
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = diffString,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Black,
                                color = if (diffHours >= 0) Color(0xFF81C784) else Color(0xFFEF5350)
                            )
                        }
                    }

                    val progressPercentage = if (currentMonthTarget > 0) (workedHoursDouble / currentMonthTarget).toFloat() else 0f
                    val progressClamped = progressPercentage.coerceIn(0f, 1f)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .background(Color(0xFF1F2937).copy(alpha = 0.05f), RoundedCornerShape(50))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(progressClamped)
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(Color(0xFF00E5FF), Color(0xFF00B0FF))
                                    ),
                                    RoundedCornerShape(50)
                                )
                        )
                    }
                }
            }
        }

        item {
            // Main Clock In/Out Pulsing Controller
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                val isWorking = activeRecord != null
                val infiniteTransition = rememberInfiniteTransition(label = "pulse")
                val pulseScale by infiniteTransition.animateFloat(
                    initialValue = 1.0f,
                    targetValue = 1.15f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(1200, easing = LinearEasing),
                        repeatMode = RepeatMode.Reverse
                    ),
                    label = "scale"
                )

                Box(
                    modifier = Modifier.size(240.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (isWorking) {
                        Box(
                            modifier = Modifier
                                .size(190.dp)
                                .scale(pulseScale)
                                .background(
                                    Color(0xFF00B0FF).copy(alpha = 0.08f),
                                    shape = RoundedCornerShape(100.dp)
                                )
                        )
                        Box(
                            modifier = Modifier
                                .size(215.dp)
                                .scale(pulseScale * 0.95f)
                                .background(
                                    Color(0xFF00B0FF).copy(alpha = 0.04f),
                                    shape = RoundedCornerShape(100.dp)
                                )
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(175.dp)
                            .border(8.dp, Color(0xFFF7F9FC), RoundedCornerShape(100.dp))
                            .clip(RoundedCornerShape(100.dp))
                            .background(
                                Brush.linearGradient(
                                    colors = if (isWorking) {
                                        listOf(Color(0xFFEF5350), Color(0xFFC62828))
                                    } else {
                                        listOf(Color(0xFF00B0FF), Color(0xFF0081CB))
                                    }
                                )
                            )
                            .clickable { viewModel.toggleShift() },
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = if (isWorking) "اتمام کار" else "شروع کار",
                                fontSize = 24.sp,
                                fontWeight = FontWeight.Black,
                                color = Color(0xFF1F2937)
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = if (isWorking) "PRESS TO STOP" else "PRESS TO START",
                                fontSize = 9.sp,
                                color = Color(0xFF1F2937).copy(alpha = 0.6f),
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp
                            )
                        }
                    }
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = lastExitText,
                    color = Color(0xFF64748B),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
                val dayName = JalaliCalendarHelper.getDayOfWeekPersian(today.year, today.month, today.day)
                val monthName = JalaliCalendarHelper.getPersianMonthName(today.month)
                Text(
                    text = "$dayName ${today.day} $monthName ${today.year}",
                    color = Color(0xFF64748B),
                    fontSize = 11.sp
                )
            }
        }

        item {
            HorizontalDivider(color = Color(0xFF1F2937).copy(alpha = 0.05f), modifier = Modifier.padding(vertical = 4.dp))
        }

        item {
            ManualRecordSection(viewModel)
        }

        item {
            Text(
                text = "سوابق اخیر (۵۰ مورد آخر)",
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF1F2937),
                modifier = Modifier.padding(top = 8.dp)
            )
        }

        if (allRecords.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "هیچ سابقه ای ثبت نشده است.",
                        color = Color.Gray,
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            items(allRecords.take(50)) { record ->
                RecordItem(
                    record = record,
                    reportCount = allReports.count { it.recordId == record.id },
                    onEdit = { editingRecord = record },
                    onDelete = { viewModel.deleteRecord(record) },
                    onOpenReports = { reportingRecord = record }
                )
            }
        }
    }
}

@Composable
fun ManualRecordSection(viewModel: TimeTrackingViewModel) {
    val context = LocalContext.current
    
    // Get current Persian year/month/day as defaults
    val today = JalaliCalendarHelper.fromEpochMillis(System.currentTimeMillis())
    
    var year by remember { mutableStateOf(today.year.toString()) }
    var month by remember { mutableStateOf(today.month.toString()) }
    var day by remember { mutableStateOf(today.day.toString()) }
    var startHour by remember { mutableStateOf("07") }
    var startMinute by remember { mutableStateOf("00") }
    var endHour by remember { mutableStateOf("14") }
    var endMinute by remember { mutableStateOf("00") }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .border(BorderStroke(1.dp, Color(0xFF1F2937).copy(alpha = 0.05f)), RoundedCornerShape(20.dp)),
        colors = CardDefaults.cardColors(containerColor = Color.White)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "افزودن دستی کارکرد (اصلاحات)",
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF00B0FF)
            )

            // Date Selection Inputs
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = year,
                    onValueChange = { year = it },
                    label = { Text("سال", fontSize = 11.sp, color = Color(0xFF64748B)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1.2f),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color(0xFF00B0FF),
                        unfocusedBorderColor = Color(0xFF1F2937).copy(alpha = 0.1f)
                    )
                )
                OutlinedTextField(
                    value = month,
                    onValueChange = { month = it },
                    label = { Text("ماه", fontSize = 11.sp, color = Color(0xFF64748B)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color(0xFF00B0FF),
                        unfocusedBorderColor = Color(0xFF1F2937).copy(alpha = 0.1f)
                    )
                )
                OutlinedTextField(
                    value = day,
                    onValueChange = { day = it },
                    label = { Text("روز", fontSize = 11.sp, color = Color(0xFF64748B)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color(0xFF00B0FF),
                        unfocusedBorderColor = Color(0xFF1F2937).copy(alpha = 0.1f)
                    )
                )
            }

            // Time Selection Inputs
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Start
                OutlinedTextField(
                    value = startHour,
                    onValueChange = { startHour = it },
                    label = { Text("ساعت شروع", fontSize = 10.sp, color = Color(0xFF64748B)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color(0xFF00B0FF),
                        unfocusedBorderColor = Color(0xFF1F2937).copy(alpha = 0.1f)
                    )
                )
                OutlinedTextField(
                    value = startMinute,
                    onValueChange = { startMinute = it },
                    label = { Text("دقیقه شروع", fontSize = 10.sp, color = Color(0xFF64748B)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color(0xFF00B0FF),
                        unfocusedBorderColor = Color(0xFF1F2937).copy(alpha = 0.1f)
                    )
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // End
                OutlinedTextField(
                    value = endHour,
                    onValueChange = { endHour = it },
                    label = { Text("ساعت پایان", fontSize = 10.sp, color = Color(0xFF64748B)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color(0xFF00B0FF),
                        unfocusedBorderColor = Color(0xFF1F2937).copy(alpha = 0.1f)
                    )
                )
                OutlinedTextField(
                    value = endMinute,
                    onValueChange = { endMinute = it },
                    label = { Text("دقیقه پایان", fontSize = 10.sp, color = Color(0xFF64748B)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color(0xFF00B0FF),
                        unfocusedBorderColor = Color(0xFF1F2937).copy(alpha = 0.1f)
                    )
                )
            }

            // Save Manual Entry Button
            Button(
                onClick = {
                    val y = year.toIntOrNull() ?: today.year
                    val m = month.toIntOrNull() ?: today.month
                    val d = day.toIntOrNull() ?: today.day
                    val sh = startHour.toIntOrNull() ?: 7
                    val sm = startMinute.toIntOrNull() ?: 0
                    val eh = endHour.toIntOrNull() ?: 14
                    val em = endMinute.toIntOrNull() ?: 0

                    if (m < 1 || m > 12 || d < 1 || d > JalaliCalendarHelper.getDaysInMonth(y, m)) {
                        Toast.makeText(context, "تاریخ وارد شده نامعتبر است", Toast.LENGTH_LONG).show()
                    } else if (sh < 0 || sh > 23 || sm < 0 || sm > 59 || eh < 0 || eh > 23 || em < 0 || em > 59) {
                        Toast.makeText(context, "ساعت وارد شده نامعتبر است", Toast.LENGTH_LONG).show()
                    } else {
                        viewModel.addManualRecord(y, m, d, sh, sm, eh, em)
                        Toast.makeText(context, "سابقه کارکرد با موفقیت ثبت شد", Toast.LENGTH_SHORT).show()
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00B0FF))
            ) {
                Text("ثبت کارکرد دستی", fontWeight = FontWeight.Bold, color = Color(0xFF1F2937))
            }
        }
    }
}

@Composable
fun RecordItem(
    record: TimeRecord,
    reportCount: Int = 0,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onOpenReports: (() -> Unit)? = null
) {
    val dayOfWeek = JalaliCalendarHelper.getDayOfWeekPersian(record.jalaliYear, record.jalaliMonth, record.jalaliDay)
    val startTime = SimpleDateFormat("HH:mm", Locale.US).format(Date(record.startTimeMillis))
    val endTime = if (record.endTimeMillis != null) {
        SimpleDateFormat("HH:mm", Locale.US).format(Date(record.endTimeMillis))
    } else {
        "در حال ثبت"
    }

    val durationText = if (record.endTimeMillis != null) {
        val diffMs = record.endTimeMillis - record.startTimeMillis
        val hours = diffMs / (1000 * 60 * 60)
        val mins = (diffMs % (1000 * 60 * 60)) / (1000 * 60)
        String.format(Locale.US, "%d ساعت و %d دقیقه", hours, mins)
    } else {
        "نامشخص"
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .border(BorderStroke(1.dp, Color(0xFF1F2937).copy(alpha = 0.05f)), RoundedCornerShape(16.dp)),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "$dayOfWeek ${record.jalaliYear}/${record.jalaliMonth}/${record.jalaliDay}" +
                            if (record.isManual) " (ثبت دستی)" else "",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF1F2937)
                )
                Text(
                    text = "ساعت حضور: $startTime الی $endTime",
                    fontSize = 13.sp,
                    color = Color.LightGray
                )
                Text(
                    text = "مدت کارکرد: $durationText",
                    fontSize = 12.sp,
                    color = Color(0xFF00B0FF),
                    fontWeight = FontWeight.SemiBold
                )
                if (onOpenReports != null) {
                    TextButton(
                        onClick = onOpenReports,
                        contentPadding = PaddingValues(horizontal = 0.dp, vertical = 0.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = null,
                            tint = Color(0xFF00B0FF),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (reportCount > 0) "گزارش‌ها ($reportCount)" else "افزودن گزارش",
                            fontSize = 12.sp,
                            color = Color(0xFF00B0FF),
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconButton(onClick = onEdit) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = "ویرایش سابقه",
                        tint = Color(0xFF00B0FF)
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "حذف سابقه",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

@Composable
fun ReportsTab(viewModel: TimeTrackingViewModel) {
    val context = LocalContext.current
    val today = JalaliCalendarHelper.fromEpochMillis(System.currentTimeMillis())

    val allRecords by viewModel.allRecords.collectAsStateWithLifecycle()
    val currentMonthTarget by viewModel.currentMonthObligatoryHours.collectAsStateWithLifecycle()
    var autoCalculating by remember { mutableStateOf(false) }

    var editingRecordInReports by remember { mutableStateOf<TimeRecord?>(null) }

    if (editingRecordInReports != null) {
        EditRecordDialog(
            record = editingRecordInReports!!,
            onDismiss = { editingRecordInReports = null },
            onSave = { updated -> viewModel.updateRecord(updated) }
        )
    }

    // Month Obligatory Settings State
    var targetYear by remember { mutableStateOf(today.year.toString()) }
    var targetMonth by remember { mutableStateOf(today.month.toString()) }
    var targetHoursInput by remember { mutableStateOf("170") }

    // Date Range Report Query State
    var startY by remember { mutableStateOf(today.year.toString()) }
    var startM by remember { mutableStateOf(today.month.toString()) }
    var startD by remember { mutableStateOf("1") }

    var endY by remember { mutableStateOf(today.year.toString()) }
    var endM by remember { mutableStateOf(today.month.toString()) }
    var endD by remember { mutableStateOf(JalaliCalendarHelper.getDaysInMonth(today.year, today.month).toString()) }

    val reportWorkedHours by viewModel.reportWorkedHours.collectAsStateWithLifecycle()
    val reportObligatoryHours by viewModel.reportObligatoryHours.collectAsStateWithLifecycle()
    val reportLeaves by viewModel.reportLeaveDays.collectAsStateWithLifecycle()
    val reportHourlyLeave by viewModel.reportHourlyLeave.collectAsStateWithLifecycle()
    val reportHolidays by viewModel.reportHolidayDays.collectAsStateWithLifecycle()

    // Excel Export State
    var exportYear by remember { mutableStateOf(today.year.toString()) }
    var exportMonth by remember { mutableStateOf(today.month.toString()) }

    // Range Records View State
    var viewRangeSY by remember { mutableStateOf(today.year.toString()) }
    var viewRangeSM by remember { mutableStateOf(today.month.toString()) }
    var viewRangeSD by remember { mutableStateOf("1") }
    var viewRangeEY by remember { mutableStateOf(today.year.toString()) }
    var viewRangeEM by remember { mutableStateOf(today.month.toString()) }
    var viewRangeED by remember { mutableStateOf(JalaliCalendarHelper.getDaysInMonth(today.year, today.month).toString()) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp)
    ) {
        // Section 1: Monthly Obligatory Setting
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(BorderStroke(1.dp, Color(0xFF1F2937).copy(alpha = 0.05f)), RoundedCornerShape(20.dp)),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "تعیین ساعت موظفی ماهانه",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF00B0FF)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = targetYear,
                            onValueChange = { targetYear = it },
                            label = { Text("سال", color = Color(0xFF64748B), fontSize = 11.sp) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color(0xFF00B0FF),
                                unfocusedBorderColor = Color(0xFF1F2937).copy(alpha = 0.1f)
                            )
                        )
                        OutlinedTextField(
                            value = targetMonth,
                            onValueChange = { targetMonth = it },
                            label = { Text("ماه", color = Color(0xFF64748B), fontSize = 11.sp) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color(0xFF00B0FF),
                                unfocusedBorderColor = Color(0xFF1F2937).copy(alpha = 0.1f)
                            )
                        )
                        OutlinedTextField(
                            value = targetHoursInput,
                            onValueChange = { targetHoursInput = it },
                            label = { Text("ساعت موظفی", color = Color(0xFF64748B), fontSize = 11.sp) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1.5f),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color(0xFF00B0FF),
                                unfocusedBorderColor = Color(0xFF1F2937).copy(alpha = 0.1f)
                            )
                        )
                    }

                    Button(
                        onClick = {
                            val y = targetYear.toIntOrNull() ?: today.year
                            val m = targetMonth.toIntOrNull() ?: today.month
                            val h = targetHoursInput.toDoubleOrNull() ?: 170.0
                            if (m in 1..12) {
                                viewModel.saveObligatoryHours(y, m, h)
                                Toast.makeText(context, "ساعت موظفی با موفقیت ثبت شد", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(context, "ماه نامعتبر است", Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00B0FF))
                    ) {
                        Text("ثبت موظفی ماه", fontWeight = FontWeight.Bold, color = Color(0xFF1F2937))
                    }

                    HorizontalDivider(color = Color(0xFF1F2937).copy(alpha = 0.08f))

                    Text(
                        text = "می‌توانید ساعت موظفی را با دریافت خودکار تعطیلات رسمی ماه از باحساب تنظیم کنید: روزهای شنبه‌تاچهارشنبه ۷ ساعت، پنجشنبه ۵ ساعت و جمعه و تعطیلات رسمی کسر می‌شوند.",
                        fontSize = 11.sp,
                        color = Color(0xFF64748B)
                    )

                    Button(
                        enabled = !autoCalculating,
                        onClick = {
                            val y = targetYear.toIntOrNull() ?: today.year
                            val m = targetMonth.toIntOrNull() ?: today.month
                            if (m < 1 || m > 12) {
                                Toast.makeText(context, "ماه نامعتبر است", Toast.LENGTH_SHORT).show()
                                return@Button
                            }
                            autoCalculating = true
                            viewModel.fetchOfficialHolidays(y, m) { result ->
                                autoCalculating = false
                                result.fold(
                                    onSuccess = { count ->
                                        val standard = viewModel.standardMonthlyHours(y, m)
                                        Toast.makeText(
                                            context,
                                            "$count تعطیلی رسمی ثبت شد؛ ساعت موظفی ماه بر اساس تقویم تنظیم گردید (پایهٔ استاندارد ${String.format(Locale.US, "%.0f", standard)} ساعت).",
                                            Toast.LENGTH_LONG
                                        ).show()
                                    },
                                    onFailure = { error ->
                                        Toast.makeText(context, "خطا در دریافت: ${error.message}", Toast.LENGTH_LONG).show()
                                    }
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E5FF))
                    ) {
                        Text(
                            text = if (autoCalculating) "در حال محاسبه..." else "محاسبهٔ خودکار ساعت موظفی (باحساب)",
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF1F2937)
                        )
                    }
                }
            }
        }

        // Section 2: Flexible Reporting Screen (Selecting Custom Range)
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(BorderStroke(1.dp, Color(0xFF1F2937).copy(alpha = 0.05f)), RoundedCornerShape(20.dp)),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "تنظیم بازه گزارش کارکرد",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF00B0FF)
                    )

                    Text("تاریخ شروع بازه شمسی:", fontSize = 12.sp, color = Color(0xFF64748B))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = startY,
                            onValueChange = { startY = it },
                            label = { Text("سال", color = Color(0xFF64748B), fontSize = 11.sp) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color(0xFF00B0FF),
                                unfocusedBorderColor = Color(0xFF1F2937).copy(alpha = 0.1f)
                            )
                        )
                        OutlinedTextField(
                            value = startM,
                            onValueChange = { startM = it },
                            label = { Text("ماه", color = Color(0xFF64748B), fontSize = 11.sp) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color(0xFF00B0FF),
                                unfocusedBorderColor = Color(0xFF1F2937).copy(alpha = 0.1f)
                            )
                        )
                        OutlinedTextField(
                            value = startD,
                            onValueChange = { startD = it },
                            label = { Text("روز", color = Color(0xFF64748B), fontSize = 11.sp) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color(0xFF00B0FF),
                                unfocusedBorderColor = Color(0xFF1F2937).copy(alpha = 0.1f)
                            )
                        )
                    }

                    Text("تاریخ پایان بازه شمسی:", fontSize = 12.sp, color = Color(0xFF64748B))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = endY,
                            onValueChange = { endY = it },
                            label = { Text("سال", color = Color(0xFF64748B), fontSize = 11.sp) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color(0xFF00B0FF),
                                unfocusedBorderColor = Color(0xFF1F2937).copy(alpha = 0.1f)
                            )
                        )
                        OutlinedTextField(
                            value = endM,
                            onValueChange = { endM = it },
                            label = { Text("ماه", color = Color(0xFF64748B), fontSize = 11.sp) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color(0xFF00B0FF),
                                unfocusedBorderColor = Color(0xFF1F2937).copy(alpha = 0.1f)
                            )
                        )
                        OutlinedTextField(
                            value = endD,
                            onValueChange = { endD = it },
                            label = { Text("روز", color = Color(0xFF64748B), fontSize = 11.sp) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color(0xFF00B0FF),
                                unfocusedBorderColor = Color(0xFF1F2937).copy(alpha = 0.1f)
                            )
                        )
                    }

                    Button(
                        onClick = {
                            val sy = startY.toIntOrNull() ?: today.year
                            val sm = startM.toIntOrNull() ?: today.month
                            val sd = startD.toIntOrNull() ?: 1

                            val ey = endY.toIntOrNull() ?: today.year
                            val em = endM.toIntOrNull() ?: today.month
                            val ed = endD.toIntOrNull() ?: 30

                            viewModel.generateReport(sy, sm, sd, ey, em, ed)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E5FF))
                    ) {
                        Text("محاسبه گزارش کارکرد بازه", color = Color(0xFF1F2937), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Summary Results Box
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(BorderStroke(1.dp, Color(0xFF1F2937).copy(alpha = 0.05f)), RoundedCornerShape(20.dp)),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "خلاصه وضعیت کارکرد در بازه انتخابی",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF1F2937)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("کل ساعات کارکرد واقعی:", fontSize = 14.sp, color = Color(0xFF64748B))
                        Text(
                            text = String.format(Locale.US, "%.2f", reportWorkedHours) + " ساعت",
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF1F2937)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("کل ساعات موظفی این بازه:", fontSize = 14.sp, color = Color(0xFF64748B))
                        Text(
                            text = String.format(Locale.US, "%.2f", reportObligatoryHours) + " ساعت",
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF1F2937)
                        )
                    }

                    val delta = reportWorkedHours - reportObligatoryHours
                    val deltaLabel = if (delta >= 0) "اضافه کاری مابه التفاوت:" else "کسری کار مابه التفاوت:"
                    val deltaColor = if (delta >= 0) Color(0xFF81C784) else Color(0xFFEF5350)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(deltaLabel, fontSize = 14.sp, color = Color(0xFF64748B))
                        Text(
                            text = String.format(Locale.US, "%+.2f", delta) + " ساعت",
                            fontWeight = FontWeight.Bold,
                            color = deltaColor
                        )
                    }

                    if (reportHourlyLeave > 0.0 || reportHolidays.isNotEmpty()) {
                        HorizontalDivider(color = Color(0xFF1F2937).copy(alpha = 0.08f))
                    }
                    if (reportHourlyLeave > 0.0) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("مرخصی ساعتی (اضافه به کارکرد):", fontSize = 13.sp, color = Color(0xFF64748B))
                            Text(
                                text = String.format(Locale.US, "%.2f", reportHourlyLeave) + " ساعت",
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF00B0FF)
                            )
                        }
                    }
                    if (reportHolidays.isNotEmpty()) {
                        Text(
                            text = "تعطیلات رسمی این بازه: ${reportHolidays.joinToString("، ") { it.jalaliDay.toString() }}",
                            fontSize = 12.sp,
                            color = Color(0xFF64748B)
                        )
                    }

                    if (reportLeaves.isNotEmpty()) {
                        HorizontalDivider(color = Color(0xFF1F2937).copy(alpha = 0.08f))
                        Text(
                            text = "مرخصی‌های این بازه (${reportLeaves.size} روز):",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF00B0FF)
                        )
                        reportLeaves.forEach { leave ->
                            val noteText = if (leave.note.isNullOrBlank()) "" else " - ${leave.note}"
                            Text(
                                text = "• ${leave.jalaliYear}/${leave.jalaliMonth}/${leave.jalaliDay} - " +
                                    leave.leaveType + noteText,
                                fontSize = 12.sp,
                                color = Color(0xFF64748B)
                            )
                        }
                    }
                }
            }
        }

        // Section 3: New Box for Displaying Records in Selected Time Range
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(BorderStroke(1.dp, Color(0xFF1F2937).copy(alpha = 0.05f)), RoundedCornerShape(20.dp)),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "نمایش سوابق بازه انتخابی",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF00B0FF)
                    )
                    Text(
                        text = "مشاهده و مدیریت سوابق ورود و خروج ثبت شده در بازه زمانی مشخص شده",
                        fontSize = 12.sp,
                        color = Color(0xFF64748B)
                    )

                    Text("تاریخ شروع بازه:", fontSize = 12.sp, color = Color(0xFF64748B))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = viewRangeSY,
                            onValueChange = { viewRangeSY = it },
                            label = { Text("سال", color = Color(0xFF64748B), fontSize = 11.sp) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color(0xFF00B0FF),
                                unfocusedBorderColor = Color(0xFF1F2937).copy(alpha = 0.1f)
                            )
                        )
                        OutlinedTextField(
                            value = viewRangeSM,
                            onValueChange = { viewRangeSM = it },
                            label = { Text("ماه", color = Color(0xFF64748B), fontSize = 11.sp) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color(0xFF00B0FF),
                                unfocusedBorderColor = Color(0xFF1F2937).copy(alpha = 0.1f)
                            )
                        )
                        OutlinedTextField(
                            value = viewRangeSD,
                            onValueChange = { viewRangeSD = it },
                            label = { Text("روز", color = Color(0xFF64748B), fontSize = 11.sp) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color(0xFF00B0FF),
                                unfocusedBorderColor = Color(0xFF1F2937).copy(alpha = 0.1f)
                            )
                        )
                    }

                    Text("تاریخ پایان بازه:", fontSize = 12.sp, color = Color(0xFF64748B))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = viewRangeEY,
                            onValueChange = { viewRangeEY = it },
                            label = { Text("سال", color = Color(0xFF64748B), fontSize = 11.sp) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color(0xFF00B0FF),
                                unfocusedBorderColor = Color(0xFF1F2937).copy(alpha = 0.1f)
                            )
                        )
                        OutlinedTextField(
                            value = viewRangeEM,
                            onValueChange = { viewRangeEM = it },
                            label = { Text("ماه", color = Color(0xFF64748B), fontSize = 11.sp) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color(0xFF00B0FF),
                                unfocusedBorderColor = Color(0xFF1F2937).copy(alpha = 0.1f)
                            )
                        )
                        OutlinedTextField(
                            value = viewRangeED,
                            onValueChange = { viewRangeED = it },
                            label = { Text("روز", color = Color(0xFF64748B), fontSize = 11.sp) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color(0xFF00B0FF),
                                unfocusedBorderColor = Color(0xFF1F2937).copy(alpha = 0.1f)
                            )
                        )
                    }

                    val vrSY = viewRangeSY.toIntOrNull() ?: today.year
                    val vrSM = viewRangeSM.toIntOrNull() ?: today.month
                    val vrSD = viewRangeSD.toIntOrNull() ?: 1

                    val vrEY = viewRangeEY.toIntOrNull() ?: today.year
                    val vrEM = viewRangeEM.toIntOrNull() ?: today.month
                    val vrED = viewRangeED.toIntOrNull() ?: 30

                    val startMillis = JalaliCalendarHelper.toEpochMillis(vrSY, vrSM, vrSD, 0, 0)
                    val endMillis = JalaliCalendarHelper.toEpochMillis(vrEY, vrEM, vrED, 23, 59)

                    val matchedRecords = allRecords.filter { record ->
                        record.startTimeMillis in startMillis..endMillis
                    }

                    HorizontalDivider(
                        color = Color(0xFF1F2937).copy(alpha = 0.1f),
                        modifier = Modifier.padding(vertical = 4.dp)
                    )

                    Text(
                        text = "سوابق این بازه (${matchedRecords.size} مورد):",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF00E5FF)
                    )

                    if (matchedRecords.isEmpty()) {
                        Text(
                            text = "هیچ سابقه کارکردی در این بازه زمانی ثبت نشده است.",
                            fontSize = 12.sp,
                            color = Color(0xFF64748B),
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    } else {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            matchedRecords.forEach { record ->
                                RecordItem(
                                    record = record,
                                    onEdit = { editingRecordInReports = record },
                                    onDelete = { viewModel.deleteRecord(record) }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Section 4: Excel/CSV Export
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(BorderStroke(1.dp, Color(0xFF1F2937).copy(alpha = 0.05f)), RoundedCornerShape(20.dp)),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "خروجی اکسل (CSV)",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF00B0FF)
                    )
                    Text(
                        text = "گزارش ماهانه خروجی شامل ساعات ورود و خروج همپوشانی شده به صورت کاملاً فارسی و سازگار با سیستم های مالی اداری است.",
                        fontSize = 12.sp,
                        color = Color(0xFF64748B)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = exportYear,
                            onValueChange = { exportYear = it },
                            label = { Text("سال شمسی", color = Color(0xFF64748B), fontSize = 11.sp) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color(0xFF00B0FF),
                                unfocusedBorderColor = Color(0xFF1F2937).copy(alpha = 0.1f)
                            )
                        )
                        OutlinedTextField(
                            value = exportMonth,
                            onValueChange = { exportMonth = it },
                            label = { Text("ماه", color = Color(0xFF64748B), fontSize = 11.sp) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color(0xFF00B0FF),
                                unfocusedBorderColor = Color(0xFF1F2937).copy(alpha = 0.1f)
                            )
                        )
                    }

                    Button(
                        onClick = {
                            val ey = exportYear.toIntOrNull() ?: today.year
                            val em = exportMonth.toIntOrNull() ?: today.month
                            if (em in 1..12) {
                                viewModel.exportMonthCsv(context, ey, em) { uri ->
                                    if (uri != null) {
                                        Toast.makeText(
                                            context,
                                            "فایل با موفقیت صادر شد و در پوشه Downloads ذخیره گردید",
                                            Toast.LENGTH_LONG
                                        ).show()
                                    } else {
                                        Toast.makeText(context, "خطا در برون بری فایل", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            } else {
                                Toast.makeText(context, "ماه نامعتبر شمسی است", Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00B0FF))
                    ) {
                        Text("تولید و دانلود گزارش کارکرد ماه", color = Color(0xFF1F2937), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                }
            }
        }
    }
}

/**
 * شیفتی از روز قبل باز مانده: ساعت خروج پیشنهادی از روی ساعت‌های خروج
 * همان روز هفته در هفته‌های قبل پر می‌شود تا کاربر مجبور نباشد حدس بزند.
 */
@Composable
fun StaleShiftDialog(
    record: TimeRecord,
    allRecords: List<TimeRecord>,
    onDismiss: () -> Unit,
    onConfirm: (TimeRecord) -> Unit
) {
    val now = System.currentTimeMillis()
    val startMinutes = WorkPattern.minutesOfDay(record.startTimeMillis)
    val suggestedEnd = remember(record.id, allRecords.size) {
        val pattern = WorkPattern.fromRecords(
            allRecords, WorkPattern.dayOfWeekOf(record.startTimeMillis), now
        )
        if (pattern.endMinutes > startMinutes) pattern.endMinutes
        else WorkPattern.standardEndMinutes(startMinutes, WorkPattern.dayOfWeekOf(record.startTimeMillis))
    }
    var endH by remember(record.id) { mutableStateOf(String.format(Locale.US, "%02d", suggestedEnd / 60)) }
    var endM by remember(record.id) { mutableStateOf(String.format(Locale.US, "%02d", suggestedEnd % 60)) }

    val dateLabel = "${record.jalaliDay} ${JalaliCalendarHelper.getPersianMonthName(record.jalaliMonth)} ${record.jalaliYear}"
    val startTimeLabel = SimpleDateFormat("HH:mm", Locale.US).format(Date(record.startTimeMillis))

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        title = {
            Text(
                text = "شیفت $dateLabel باز مانده",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF00B0FF),
                textAlign = TextAlign.Right,
                modifier = Modifier.fillMaxWidth()
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "ورود ساعت $startTimeLabel ثبت شده ولی خروج نزده‌ای. ساعت خروج معمول تو در این روز هفته ${WorkPattern.formatMinutes(suggestedEnd)} بوده؛ اگر درست است تأیید کن، وگرنه ساعت واقعی را وارد کن.",
                    fontSize = 12.sp,
                    color = Color(0xFF64748B),
                    textAlign = TextAlign.Right,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = endH,
                        onValueChange = { endH = it },
                        label = { Text("ساعت خروج", fontSize = 10.sp, color = Color(0xFF64748B)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color(0xFF00B0FF),
                            unfocusedBorderColor = Color(0xFF1F2937).copy(alpha = 0.1f)
                        )
                    )
                    OutlinedTextField(
                        value = endM,
                        onValueChange = { endM = it },
                        label = { Text("دقیقه خروج", fontSize = 10.sp, color = Color(0xFF64748B)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color(0xFF00B0FF),
                            unfocusedBorderColor = Color(0xFF1F2937).copy(alpha = 0.1f)
                        )
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val h = endH.trim().toIntOrNull()?.coerceIn(0, 23) ?: (suggestedEnd / 60)
                val m = endM.trim().toIntOrNull()?.coerceIn(0, 59) ?: (suggestedEnd % 60)
                var endMillis = JalaliCalendarHelper.toEpochMillis(
                    record.jalaliYear, record.jalaliMonth, record.jalaliDay, h, m
                )
                if (endMillis <= record.startTimeMillis) endMillis = record.startTimeMillis + 60 * 1000
                onConfirm(record.copy(endTimeMillis = endMillis))
            }) {
                Text("بستن شیفت با این ساعت", color = Color(0xFF00B0FF), fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("بعداً", color = Color(0xFF64748B), fontSize = 13.sp)
            }
        }
    )
}

@Composable
fun EditRecordDialog(
    record: TimeRecord,
    onDismiss: () -> Unit,
    onSave: (TimeRecord) -> Unit
) {
    val context = LocalContext.current
    
    // Deconstruct start time
    val startCal = java.util.Calendar.getInstance()
    startCal.timeInMillis = record.startTimeMillis
    var startH by remember { mutableStateOf(String.format(Locale.US, "%02d", startCal.get(java.util.Calendar.HOUR_OF_DAY))) }
    var startM by remember { mutableStateOf(String.format(Locale.US, "%02d", startCal.get(java.util.Calendar.MINUTE))) }

    // Deconstruct end time
    val hasEndTime = record.endTimeMillis != null
    var endH by remember { 
        mutableStateOf(
            if (hasEndTime) {
                val endCal = java.util.Calendar.getInstance()
                endCal.timeInMillis = record.endTimeMillis!!
                String.format(Locale.US, "%02d", endCal.get(java.util.Calendar.HOUR_OF_DAY))
            } else "14"
        )
    }
    var endM by remember { 
        mutableStateOf(
            if (hasEndTime) {
                val endCal = java.util.Calendar.getInstance()
                endCal.timeInMillis = record.endTimeMillis!!
                String.format(Locale.US, "%02d", endCal.get(java.util.Calendar.MINUTE))
            } else "00"
        )
    }

    // Deconstruct Jalali Date
    var year by remember { mutableStateOf(record.jalaliYear.toString()) }
    var month by remember { mutableStateOf(record.jalaliMonth.toString()) }
    var day by remember { mutableStateOf(record.jalaliDay.toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        title = {
            Text(
                text = "ویرایش سابقه کارکرد",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF00B0FF),
                textAlign = TextAlign.Right,
                modifier = Modifier.fillMaxWidth()
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "تاریخ شمسی ثبت:",
                    fontSize = 12.sp,
                    color = Color(0xFF64748B),
                    textAlign = TextAlign.Right,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = year,
                        onValueChange = { year = it },
                        label = { Text("سال", fontSize = 11.sp, color = Color(0xFF64748B)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1.2f),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color(0xFF00B0FF),
                            unfocusedBorderColor = Color(0xFF1F2937).copy(alpha = 0.1f)
                        )
                    )
                    OutlinedTextField(
                        value = month,
                        onValueChange = { month = it },
                        label = { Text("ماه", fontSize = 11.sp, color = Color(0xFF64748B)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color(0xFF00B0FF),
                            unfocusedBorderColor = Color(0xFF1F2937).copy(alpha = 0.1f)
                        )
                    )
                    OutlinedTextField(
                        value = day,
                        onValueChange = { day = it },
                        label = { Text("روز", fontSize = 11.sp, color = Color(0xFF64748B)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color(0xFF00B0FF),
                            unfocusedBorderColor = Color(0xFF1F2937).copy(alpha = 0.1f)
                        )
                    )
                }

                Text(
                    text = "ساعت ورود:",
                    fontSize = 12.sp,
                    color = Color(0xFF64748B),
                    textAlign = TextAlign.Right,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = startH,
                        onValueChange = { startH = it },
                        label = { Text("ساعت شروع", fontSize = 10.sp, color = Color(0xFF64748B)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color(0xFF00B0FF),
                            unfocusedBorderColor = Color(0xFF1F2937).copy(alpha = 0.1f)
                        )
                    )
                    OutlinedTextField(
                        value = startM,
                        onValueChange = { startM = it },
                        label = { Text("دقیقه شروع", fontSize = 10.sp, color = Color(0xFF64748B)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color(0xFF00B0FF),
                            unfocusedBorderColor = Color(0xFF1F2937).copy(alpha = 0.1f)
                        )
                    )
                }

                Text(
                    text = if (hasEndTime) "ساعت خروج:" else "ساعت خروج (در حال ثبت):",
                    fontSize = 12.sp,
                    color = Color(0xFF64748B),
                    textAlign = TextAlign.Right,
                    modifier = Modifier.fillMaxWidth()
                )
                
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = endH,
                        onValueChange = { endH = it },
                        label = { Text("ساعت پایان", fontSize = 10.sp, color = Color(0xFF64748B)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                        enabled = hasEndTime,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color(0xFF00B0FF),
                            unfocusedBorderColor = Color(0xFF1F2937).copy(alpha = 0.1f),
                            disabledBorderColor = Color(0xFF1F2937).copy(alpha = 0.05f),
                            disabledTextColor = Color.Gray
                        )
                    )
                    OutlinedTextField(
                        value = endM,
                        onValueChange = { endM = it },
                        label = { Text("دقیقه پایان", fontSize = 10.sp, color = Color(0xFF64748B)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                        enabled = hasEndTime,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color(0xFF00B0FF),
                            unfocusedBorderColor = Color(0xFF1F2937).copy(alpha = 0.1f),
                            disabledBorderColor = Color(0xFF1F2937).copy(alpha = 0.05f),
                            disabledTextColor = Color.Gray
                        )
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val y = year.toIntOrNull() ?: record.jalaliYear
                    val m = month.toIntOrNull() ?: record.jalaliMonth
                    val d = day.toIntOrNull() ?: record.jalaliDay
                    val sh = startH.toIntOrNull() ?: 7
                    val sm = startM.toIntOrNull() ?: 0
                    val eh = endH.toIntOrNull() ?: 14
                    val em = endM.toIntOrNull() ?: 0

                    if (m < 1 || m > 12 || d < 1 || d > JalaliCalendarHelper.getDaysInMonth(y, m)) {
                        Toast.makeText(context, "تاریخ وارد شده نامعتبر است", Toast.LENGTH_LONG).show()
                    } else if (sh < 0 || sh > 23 || sm < 0 || sm > 59 || (hasEndTime && (eh < 0 || eh > 23 || em < 0 || em > 59))) {
                        Toast.makeText(context, "ساعت وارد شده نامعتبر است", Toast.LENGTH_LONG).show()
                    } else {
                        val newStartMillis = JalaliCalendarHelper.toEpochMillis(y, m, d, sh, sm)
                        val newEndMillis = if (hasEndTime) {
                            val computedEnd = JalaliCalendarHelper.toEpochMillis(y, m, d, eh, em)
                            if (computedEnd <= newStartMillis) newStartMillis + 60 * 1000 else computedEnd
                        } else null

                        val updated = record.copy(
                            jalaliYear = y,
                            jalaliMonth = m,
                            jalaliDay = d,
                            startTimeMillis = newStartMillis,
                            endTimeMillis = newEndMillis
                        )
                        onSave(updated)
                        onDismiss()
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00B0FF)),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("ذخیره تغییرات", color = Color(0xFF1F2937), fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("انصراف", color = Color(0xFF64748B), fontWeight = FontWeight.Medium)
            }
        }
    )
}

@Composable
fun LeaveItem(leave: LeaveDay, onDelete: () -> Unit) {
    val dayOfWeek = JalaliCalendarHelper.getDayOfWeekPersian(
        leave.jalaliYear,
        leave.jalaliMonth,
        leave.jalaliDay
    )

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .border(BorderStroke(1.dp, Color(0xFF1F2937).copy(alpha = 0.05f)), RoundedCornerShape(16.dp)),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "$dayOfWeek ${leave.jalaliYear}/${leave.jalaliMonth}/${leave.jalaliDay}",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF1F2937)
                )
                Text(
                    text = leave.leaveType,
                    fontSize = 13.sp,
                    color = Color(0xFF00B0FF),
                    fontWeight = FontWeight.SemiBold
                )
                if (!leave.note.isNullOrBlank()) {
                    Text(
                        text = "توضیحات: ${leave.note}",
                        fontSize = 12.sp,
                        color = Color(0xFF64748B)
                    )
                }
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = "حذف مرخصی",
                    tint = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@Composable
fun LeaveTab(viewModel: TimeTrackingViewModel) {
    val context = LocalContext.current
    val today = JalaliCalendarHelper.fromEpochMillis(System.currentTimeMillis())
    val allLeaves by viewModel.allLeaves.collectAsStateWithLifecycle()
    val allHolidays by viewModel.allHolidays.collectAsStateWithLifecycle()
    val allHourlyLeaves by viewModel.allHourlyLeaves.collectAsStateWithLifecycle()
    val monthlyHourlyLeave by viewModel.currentMonthHourlyLeave.collectAsStateWithLifecycle()
    val tourahiCount by viewModel.currentMonthTourahiCount.collectAsStateWithLifecycle()

    var year by remember { mutableStateOf(today.year.toString()) }
    var month by remember { mutableStateOf(today.month.toString()) }
    var day by remember { mutableStateOf(today.day.toString()) }
    var endDay by remember { mutableStateOf(today.day.toString()) }
    var selectedType by remember { mutableStateOf(LeaveTypes.DAILY) }
    var note by remember { mutableStateOf("") }

    // مرخصی ساعتی
    var hourlyDay by remember { mutableStateOf(today.day.toString()) }
    var hourlyHours by remember { mutableStateOf("") }
    var hourlyNote by remember { mutableStateOf("") }

    // تعطیلی رسمی دستی
    var holidayDay by remember { mutableStateOf(today.day.toString()) }
    var holidayTitle by remember { mutableStateOf("") }
    var fetchingHolidays by remember { mutableStateOf(false) }

    // ماه انتخابی برای نمایش لیست تعطیلات/ساعتی
    val selYear = year.toIntOrNull() ?: today.year
    val selMonth = month.toIntOrNull() ?: today.month
    val selMonthName = JalaliCalendarHelper.getPersianMonthName(selMonth)
    val currentMonthHolidays = allHolidays.filter {
        it.jalaliYear == selYear && it.jalaliMonth == selMonth
    }
    val currentMonthHourly = allHourlyLeaves.filter {
        it.jalaliYear == selYear && it.jalaliMonth == selMonth
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp)
    ) {
        // ---------------- مرخصی (روزانه / استعلاجی / توراهی) ----------------
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(BorderStroke(1.dp, Color(0xFF1F2937).copy(alpha = 0.05f)), RoundedCornerShape(20.dp)),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "ثبت مرخصی",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF00B0FF)
                    )
                    Text(
                        text = "روز مرخصی از ساعات موظفی همان ماه کم می‌شود. توراهی می‌تواند چندروزه باشد و هر بازه یک «بار» شمرده می‌شود (حداکثر ۳ بار در سال).",
                        fontSize = 12.sp,
                        color = Color(0xFF64748B)
                    )

                    Text("نوع مرخصی:", fontSize = 12.sp, color = Color(0xFF64748B))
                    LeaveTypes.ALL.forEach { type ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedType = type },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = selectedType == type,
                                onClick = { selectedType = type }
                            )
                            Text(type, fontSize = 13.sp, color = Color(0xFF1F2937))
                            if (type == LeaveTypes.TOURAHI) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "($tourahiCount/$TOURAHI_ANNUAL_CAP بار امسال)",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (tourahiCount >= TOURAHI_ANNUAL_CAP) Color(0xFFEF5350) else Color(0xFF81C784)
                                )
                            }
                        }
                    }

                    val isTourahi = selectedType == LeaveTypes.TOURAHI
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = year,
                            onValueChange = { year = it },
                            label = { Text("سال", fontSize = 11.sp, color = Color(0xFF64748B)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1.2f),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color(0xFF00B0FF),
                                unfocusedBorderColor = Color(0xFF1F2937).copy(alpha = 0.1f)
                            )
                        )
                        OutlinedTextField(
                            value = month,
                            onValueChange = { month = it },
                            label = { Text("ماه", fontSize = 11.sp, color = Color(0xFF64748B)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color(0xFF00B0FF),
                                unfocusedBorderColor = Color(0xFF1F2937).copy(alpha = 0.1f)
                            )
                        )
                        OutlinedTextField(
                            value = day,
                            onValueChange = { day = it },
                            label = { Text(if (isTourahi) "از روز" else "روز", fontSize = 11.sp, color = Color(0xFF64748B)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color(0xFF00B0FF),
                                unfocusedBorderColor = Color(0xFF1F2937).copy(alpha = 0.1f)
                            )
                        )
                        if (isTourahi) {
                            OutlinedTextField(
                                value = endDay,
                                onValueChange = { endDay = it },
                                label = { Text("تا روز", fontSize = 11.sp, color = Color(0xFF64748B)) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = Color(0xFF00B0FF),
                                    unfocusedBorderColor = Color(0xFF1F2937).copy(alpha = 0.1f)
                                )
                            )
                        }
                    }

                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text("توضیحات مرخصی", fontSize = 11.sp, color = Color(0xFF64748B)) },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color(0xFF00B0FF),
                            unfocusedBorderColor = Color(0xFF1F2937).copy(alpha = 0.1f)
                        )
                    )

                    Button(
                        onClick = {
                            val targetYear = year.toIntOrNull() ?: today.year
                            val targetMonth = month.toIntOrNull() ?: today.month
                            val targetDay = day.toIntOrNull() ?: today.day
                            val lastDay = JalaliCalendarHelper.getDaysInMonth(targetYear, targetMonth)
                            if (targetMonth < 1 || targetMonth > 12 ||
                                targetDay < 1 || targetDay > lastDay
                            ) {
                                Toast.makeText(context, "تاریخ وارد شده نامعتبر است", Toast.LENGTH_LONG).show()
                                return@Button
                            }
                            if (isTourahi) {
                                if (tourahiCount >= TOURAHI_ANNUAL_CAP) {
                                    Toast.makeText(context, "سقف ۳ بار مرخصی توراهی در سال پر شده است", Toast.LENGTH_LONG).show()
                                    return@Button
                                }
                                val end = endDay.toIntOrNull() ?: targetDay
                                val rangeEnd = end.coerceIn(targetDay, lastDay)
                                viewModel.saveTourahiRange(targetYear, targetMonth, targetDay, rangeEnd, note) { count ->
                                    note = ""
                                    Toast.makeText(context, "$count روز توراهی ثبت شد", Toast.LENGTH_SHORT).show()
                                }
                            } else {
                                viewModel.saveLeave(targetYear, targetMonth, targetDay, selectedType, note)
                                note = ""
                                Toast.makeText(context, "مرخصی ثبت شد", Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00B0FF))
                    ) {
                        Text("ثبت مرخصی", fontWeight = FontWeight.Bold, color = Color(0xFF1F2937))
                    }
                }
            }
        }

        // ---------------- مرخصی ساعتی ----------------
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(BorderStroke(1.dp, Color(0xFF1F2937).copy(alpha = 0.05f)), RoundedCornerShape(20.dp)),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "مرخصی ساعتی",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF00B0FF)
                        )
                        Text(
                            text = String.format(Locale.US, "%.1f/%d ساعت ماه", monthlyHourlyLeave, MONTHLY_HOURLY_LEAVE_CAP.toInt()),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (monthlyHourlyLeave >= MONTHLY_HOURLY_LEAVE_CAP) Color(0xFFEF5350) else Color(0xFF81C784)
                        )
                    }
                    Text(
                        text = "تا ۸ ساعت در ماه؛ این ساعت‌ها کسری حضور را جبران می‌کنند و از سرجمع ساعت موظفی ماه کم نمی‌شوند.",
                        fontSize = 12.sp,
                        color = Color(0xFF64748B)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = month,
                            onValueChange = { month = it },
                            label = { Text("ماه", fontSize = 11.sp, color = Color(0xFF64748B)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color(0xFF00B0FF),
                                unfocusedBorderColor = Color(0xFF1F2937).copy(alpha = 0.1f)
                            )
                        )
                        OutlinedTextField(
                            value = hourlyDay,
                            onValueChange = { hourlyDay = it },
                            label = { Text("روز", fontSize = 11.sp, color = Color(0xFF64748B)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color(0xFF00B0FF),
                                unfocusedBorderColor = Color(0xFF1F2937).copy(alpha = 0.1f)
                            )
                        )
                        OutlinedTextField(
                            value = hourlyHours,
                            onValueChange = { hourlyHours = it },
                            label = { Text("ساعت", fontSize = 11.sp, color = Color(0xFF64748B)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color(0xFF00B0FF),
                                unfocusedBorderColor = Color(0xFF1F2937).copy(alpha = 0.1f)
                            )
                        )
                    }

                    OutlinedTextField(
                        value = hourlyNote,
                        onValueChange = { hourlyNote = it },
                        label = { Text("توضیحات (اختیاری)", fontSize = 11.sp, color = Color(0xFF64748B)) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color(0xFF00B0FF),
                            unfocusedBorderColor = Color(0xFF1F2937).copy(alpha = 0.1f)
                        )
                    )

                    Button(
                        onClick = {
                            val targetMonth = month.toIntOrNull() ?: today.month
                            val d = hourlyDay.toIntOrNull() ?: today.day
                            val h = hourlyHours.toDoubleOrNull() ?: 0.0
                            if (targetMonth < 1 || targetMonth > 12 ||
                                d < 1 || d > JalaliCalendarHelper.getDaysInMonth(selYear, targetMonth)
                            ) {
                                Toast.makeText(context, "تاریخ وارد شده نامعتبر است", Toast.LENGTH_LONG).show()
                            } else {
                                viewModel.saveHourlyLeave(selYear, targetMonth, d, h, hourlyNote) { error ->
                                    if (error == null) {
                                        hourlyHours = ""
                                        hourlyNote = ""
                                        Toast.makeText(context, "مرخصی ساعتی ثبت شد", Toast.LENGTH_SHORT).show()
                                    } else {
                                        Toast.makeText(context, error, Toast.LENGTH_LONG).show()
                                    }
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00B0FF))
                    ) {
                        Text("ثبت مرخصی ساعتی", fontWeight = FontWeight.Bold, color = Color(0xFF1F2937))
                    }

                    if (currentMonthHourly.isNotEmpty()) {
                        Text(
                            text = "مرخصی‌های ساعتی $selMonthName $selYear:",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF1F2937)
                        )
                        currentMonthHourly.forEach { h ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                val noteText = if (h.note.isNullOrBlank()) "" else " - ${h.note}"
                                Text(
                                    text = "${h.jalaliDay} ${selMonthName}: ${String.format(Locale.US, "%.1f", h.hours)} ساعت$noteText",
                                    fontSize = 12.sp,
                                    color = Color(0xFF64748B),
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(onClick = { viewModel.deleteHourlyLeave(h) }) {
                                    Icon(
                                        imageVector = Icons.Default.Delete,
                                        contentDescription = "حذف",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // ---------------- تعطیلات رسمی ----------------
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(BorderStroke(1.dp, Color(0xFF1F2937).copy(alpha = 0.05f)), RoundedCornerShape(20.dp)),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "تعطیلات رسمی ماه",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF00B0FF)
                    )
                    Text(
                        text = "این روزها به‌طور خودکار از سرجمع ساعت موظفی ماه کسر می‌شوند و سهمیهٔ مرخصی شما را مصرف نمی‌کنند.",
                        fontSize = 12.sp,
                        color = Color(0xFF64748B)
                    )

                    Button(
                        enabled = !fetchingHolidays,
                        onClick = {
                            fetchingHolidays = true
                            val targetYear = year.toIntOrNull() ?: today.year
                            val targetMonth = month.toIntOrNull() ?: today.month
                            viewModel.fetchOfficialHolidays(targetYear, targetMonth) { result ->
                                fetchingHolidays = false
                                result.fold(
                                    onSuccess = { count ->
                                        Toast.makeText(
                                            context,
                                            if (count == 0) "تعطیلی رسمی برای این ماه یافت نشد"
                                            else "$count تعطیلی رسمی دریافت و ثبت شد",
                                            Toast.LENGTH_LONG
                                        ).show()
                                    },
                                    onFailure = { error ->
                                        Toast.makeText(context, "خطا: ${error.message}", Toast.LENGTH_LONG).show()
                                    }
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E5FF))
                    ) {
                        Text(
                            text = if (fetchingHolidays) "در حال دریافت از باحساب..." else "دریافت خودکار از باحساب (باحساب.ir)",
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF1F2937)
                        )
                    }

                    HorizontalDivider(color = Color(0xFF1F2937).copy(alpha = 0.08f))

                    Text("افزودن دستی تعطیلی:", fontSize = 12.sp, color = Color(0xFF64748B))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = holidayDay,
                            onValueChange = { holidayDay = it },
                            label = { Text("روز ماه", fontSize = 11.sp, color = Color(0xFF64748B)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color(0xFF00B0FF),
                                unfocusedBorderColor = Color(0xFF1F2937).copy(alpha = 0.1f)
                            )
                        )
                        OutlinedTextField(
                            value = holidayTitle,
                            onValueChange = { holidayTitle = it },
                            label = { Text("عنوان (اختیاری)", fontSize = 11.sp, color = Color(0xFF64748B)) },
                            modifier = Modifier.weight(2f),
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color(0xFF00B0FF),
                                unfocusedBorderColor = Color(0xFF1F2937).copy(alpha = 0.1f)
                            )
                        )
                    }
                    Button(
                        onClick = {
                            val targetYear = year.toIntOrNull() ?: today.year
                            val targetMonth = month.toIntOrNull() ?: today.month
                            val d = holidayDay.toIntOrNull() ?: 0
                            if (targetMonth < 1 || targetMonth > 12 ||
                                d < 1 || d > JalaliCalendarHelper.getDaysInMonth(targetYear, targetMonth)
                            ) {
                                Toast.makeText(context, "تاریخ وارد شده نامعتبر است", Toast.LENGTH_LONG).show()
                            } else {
                                viewModel.saveHoliday(targetYear, targetMonth, d, holidayTitle)
                                holidayTitle = ""
                                Toast.makeText(context, "تعطیلی رسمی ثبت شد", Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00B0FF))
                    ) {
                        Text("ثبت تعطیلی رسمی", fontWeight = FontWeight.Bold, color = Color(0xFF1F2937))
                    }

                    Text(
                        text = "تعطیلات رسمی $selMonthName $selYear (${currentMonthHolidays.size} روز):",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF1F2937)
                    )
                    if (currentMonthHolidays.isEmpty()) {
                        Text("تعطیلی رسمی ثبت نشده است.", fontSize = 12.sp, color = Color.Gray)
                    } else {
                        currentMonthHolidays.forEach { h ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${h.jalaliDay} ${selMonthName} - ${h.title ?: "تعطیل رسمی"}",
                                    fontSize = 12.sp,
                                    color = Color(0xFF64748B),
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(onClick = { viewModel.deleteHoliday(h) }) {
                                    Icon(
                                        imageVector = Icons.Default.Delete,
                                        contentDescription = "حذف",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // ---------------- لیست مرخصی‌های ثبت‌شده ----------------
        item {
            Text(
                text = "مرخصی‌های ثبت شده (${allLeaves.size} روز)",
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF1F2937),
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        if (allLeaves.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "هیچ مرخصی ثبت نشده است.",
                        color = Color.Gray,
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            items(allLeaves) { leave ->
                LeaveItem(
                    leave = leave,
                    onDelete = {
                        if (leave.leaveType == LeaveTypes.TOURAHI) {
                            viewModel.deleteTourahiOccurrence(leave)
                        } else {
                            viewModel.deleteLeave(leave)
                        }
                    }
                )
            }
        }
    }
}

@Composable
fun CloudSettingsDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val savedSettings = remember { AppSettingsStore.load(context) }

    var botToken by remember { mutableStateOf(savedSettings.telegramBotToken) }
    var chatId by remember { mutableStateOf(savedSettings.telegramChatId) }
    var driveUrl by remember { mutableStateOf(savedSettings.driveUploadUrl) }
    var driveSecret by remember { mutableStateOf(savedSettings.driveSecret) }
    var testing by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        title = {
            Text(
                text = "تنظیمات ارسال گزارش‌ها",
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF00B0FF),
                textAlign = TextAlign.Right,
                modifier = Modifier.fillMaxWidth()
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "گزارش‌های متنی در دیتابیس ذخیره می‌شوند و نسخه txt آن‌ها به گوگل داک و متن آن به تلگرام ارسال می‌شود. گزارش‌های صوتی فقط به گوگل داک و تلگرام فرستاده می‌شوند.",
                    fontSize = 11.sp,
                    color = Color(0xFF64748B)
                )

                Text("تنظیمات تلگرام:", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1F2937))
                OutlinedTextField(
                    value = botToken,
                    onValueChange = { botToken = it },
                    label = { Text("توکن ربات (Bot Token)", fontSize = 11.sp, color = Color(0xFF64748B)) },
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color(0xFF00B0FF),
                        unfocusedBorderColor = Color(0xFF1F2937).copy(alpha = 0.1f)
                    )
                )
                OutlinedTextField(
                    value = chatId,
                    onValueChange = { chatId = it },
                    label = { Text("شناسه چت (Chat ID)", fontSize = 11.sp, color = Color(0xFF64748B)) },
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color(0xFF00B0FF),
                        unfocusedBorderColor = Color(0xFF1F2937).copy(alpha = 0.1f)
                    )
                )

                Text("تنظیمات گوگل داک:", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1F2937))
                OutlinedTextField(
                    value = driveUrl,
                    onValueChange = { driveUrl = it },
                    label = { Text("آدرس وب‌اپ اسکریپت گوگل", fontSize = 11.sp, color = Color(0xFF64748B)) },
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color(0xFF00B0FF),
                        unfocusedBorderColor = Color(0xFF1F2937).copy(alpha = 0.1f)
                    )
                )
                OutlinedTextField(
                    value = driveSecret,
                    onValueChange = { driveSecret = it },
                    label = { Text("کلید امنیتی مشترک", fontSize = 11.sp, color = Color(0xFF64748B)) },
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color(0xFF00B0FF),
                        unfocusedBorderColor = Color(0xFF1F2937).copy(alpha = 0.1f)
                    )
                )

                Text(
                    text = "راهنمای ساخت ربات تلگرام و اسکریپت گوگل داک در پوشه tools پروژه قرار دارد.",
                    fontSize = 10.sp,
                    color = Color(0xFF64748B)
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    AppSettingsStore.save(context, CloudSettings(botToken, chatId, driveUrl, driveSecret))
                    Toast.makeText(context, "تنظیمات ذخیره شد", Toast.LENGTH_SHORT).show()
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00B0FF)),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("ذخیره", color = Color(0xFF1F2937), fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(
                    enabled = !testing,
                    onClick = {
                        AppSettingsStore.save(context, CloudSettings(botToken, chatId, driveUrl, driveSecret))
                        testing = true
                        scope.launch {
                            val result = withContext(Dispatchers.IO) {
                                runCatching {
                                    ReportDelivery(context).sendTextToTelegram("پیام آزمایشی از برنامه ثبت کارکرد")
                                }
                            }
                            testing = false
                            Toast.makeText(
                                context,
                                result.fold(
                                    { "اتصال تلگرام تایید شد" },
                                    { "خطا: ${it.message}" }
                                ),
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    }
                ) {
                    Text(
                        text = if (testing) "در حال بررسی..." else "تست تلگرام",
                        fontSize = 12.sp,
                        color = Color(0xFF64748B)
                    )
                }
                TextButton(onClick = onDismiss) {
                    Text("بستن", fontSize = 12.sp, color = Color(0xFF64748B))
                }
            }
        }
    )
}

@Composable
fun ReportDialog(
    record: TimeRecord,
    viewModel: TimeTrackingViewModel,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val allReports by viewModel.allReports.collectAsStateWithLifecycle()
    val recordReports = allReports.filter { it.recordId == record.id }

    var reportMode by remember { mutableIntStateOf(0) }
    var textInput by remember { mutableStateOf("") }
    var busyMessage by remember { mutableStateOf<String?>(null) }

    val voiceRecorder = remember { VoiceRecorder(context) }
    var isRecording by remember { mutableStateOf(false) }
    var recordedFile by remember { mutableStateOf<File?>(null) }
    var elapsedMillis by remember { mutableStateOf(0L) }

    val dayOfWeek = JalaliCalendarHelper.getDayOfWeekPersian(
        record.jalaliYear,
        record.jalaliMonth,
        record.jalaliDay
    )
    val recordTitle = "$dayOfWeek ${record.jalaliYear}/${record.jalaliMonth}/${record.jalaliDay}"

    LaunchedEffect(isRecording) {
        while (isRecording) {
            elapsedMillis = voiceRecorder.elapsedMillis
            delay(500)
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val file = runCatching { voiceRecorder.start() }.getOrNull()
            if (file != null) {
                isRecording = true
                elapsedMillis = 0L
            } else {
                Toast.makeText(context, "شروع ضبط صدا ناموفق بود", Toast.LENGTH_LONG).show()
            }
        } else {
            Toast.makeText(context, "برای گزارش صوتی دسترسی میکروفون لازم است", Toast.LENGTH_LONG).show()
        }
    }

    val closeDialog = {
        if (isRecording) {
            voiceRecorder.cancel()
            isRecording = false
        }
        recordedFile?.delete()
        recordedFile = null
        onDismiss()
    }

    DisposableEffect(Unit) {
        onDispose {
            voiceRecorder.cancel()
        }
    }

    val elapsedText = String.format(
        Locale.US,
        "%02d:%02d",
        elapsedMillis / 60000,
        (elapsedMillis / 1000) % 60
    )

    AlertDialog(
        onDismissRequest = { closeDialog() },
        containerColor = Color.White,
        title = {
            Text(
                text = "گزارش‌های سابقه $recordTitle",
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF00B0FF),
                textAlign = TextAlign.Right,
                modifier = Modifier.fillMaxWidth()
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = reportMode == 0,
                        onClick = { reportMode = 0 },
                        label = { Text("گزارش متنی", fontSize = 12.sp) }
                    )
                    FilterChip(
                        selected = reportMode == 1,
                        onClick = { reportMode = 1 },
                        label = { Text("گزارش صوتی", fontSize = 12.sp) }
                    )
                }

                if (reportMode == 0) {
                    OutlinedTextField(
                        value = textInput,
                        onValueChange = { textInput = it },
                        label = { Text("متن گزارش", fontSize = 11.sp, color = Color(0xFF64748B)) },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 3,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color(0xFF00B0FF),
                            unfocusedBorderColor = Color(0xFF1F2937).copy(alpha = 0.1f)
                        )
                    )
                    Text(
                        text = "گزارش متنی در دیتابیس ذخیره می‌شود، سپس می‌توانید نسخه txt آن را به گوگل داک و متن آن را به تلگرام بفرستید.",
                        fontSize = 11.sp,
                        color = Color(0xFF64748B)
                    )
                    Button(
                        onClick = {
                            if (textInput.isBlank()) {
                                Toast.makeText(context, "متن گزارش خالی است", Toast.LENGTH_SHORT).show()
                            } else {
                                viewModel.addTextReport(record.id, textInput)
                                textInput = ""
                                Toast.makeText(context, "گزارش متنی ذخیره شد", Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00B0FF))
                    ) {
                        Text(
                            text = "ذخیره گزارش متنی در دیتابیس",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF1F2937)
                        )
                    }
                } else {
                    Text(
                        text = "گزارش صوتی در دیتابیس ذخیره نمی‌شود؛ فایل صوتی پس از ارسال موفق به گوگل داک و تلگرام از حافظه برنامه پاک می‌گردد.",
                        fontSize = 11.sp,
                        color = Color(0xFF64748B)
                    )

                    if (isRecording) {
                        Text(
                            text = "در حال ضبط: $elapsedText",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFEF5350)
                        )
                        Button(
                            onClick = {
                                val file = voiceRecorder.stop()
                                isRecording = false
                                elapsedMillis = 0L
                                if (file != null) {
                                    recordedFile = file
                                } else {
                                    Toast.makeText(context, "ضبط صدا ناموفق بود", Toast.LENGTH_LONG).show()
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(44.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF5350))
                        ) {
                            Text("توقف ضبط", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    } else {
                        val file = recordedFile
                        if (file == null) {
                            Button(
                                onClick = {
                                    val granted = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.RECORD_AUDIO
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (granted) {
                                        val startedFile = runCatching { voiceRecorder.start() }.getOrNull()
                                        if (startedFile != null) {
                                            isRecording = true
                                            elapsedMillis = 0L
                                        } else {
                                            Toast.makeText(context, "شروع ضبط صدا ناموفق بود", Toast.LENGTH_LONG).show()
                                        }
                                    } else {
                                        permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(44.dp),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1F2937))
                            ) {
                                Text(
                                    text = "شروع ضبط گزارش صوتی",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                        } else {
                            val fileSizeText = String.format(Locale.US, "%.1f", file.length() / 1024.0)
                            Text(
                                text = "فایل آماده ارسال: ${file.name} ($fileSizeText کیلوبایت)",
                                fontSize = 12.sp,
                                color = Color(0xFF1F2937)
                            )
                            Button(
                                enabled = busyMessage == null,
                                onClick = {
                                    busyMessage = "در حال ارسال گزارش صوتی به گوگل داک و تلگرام..."
                                    scope.launch {
                                        val result = viewModel.archiveVoiceReport(record, file)
                                        busyMessage = null
                                        result.fold(
                                            onSuccess = {
                                                recordedFile = null
                                                Toast.makeText(
                                                    context,
                                                    "گزارش صوتی به گوگل داک و تلگرام ارسال شد",
                                                    Toast.LENGTH_LONG
                                                ).show()
                                            },
                                            onFailure = { error ->
                                                Toast.makeText(
                                                    context,
                                                    "خطا: ${error.message}",
                                                    Toast.LENGTH_LONG
                                                ).show()
                                            }
                                        )
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(44.dp),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00B0FF))
                            ) {
                                Text(
                                    text = "ارسال به گوگل داک و تلگرام",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF1F2937)
                                )
                            }
                            TextButton(onClick = {
                                file.delete()
                                recordedFile = null
                            }) {
                                Text("حذف و ضبط مجدد", fontSize = 12.sp, color = Color(0xFF64748B))
                            }
                        }
                    }
                }

                busyMessage?.let { message ->
                    Text(message, fontSize = 12.sp, color = Color(0xFF00B0FF))
                }

                HorizontalDivider(color = Color(0xFF1F2937).copy(alpha = 0.08f))

                Text(
                    text = "گزارش‌های این سابقه (${recordReports.size} مورد):",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF1F2937)
                )

                if (recordReports.isEmpty()) {
                    Text(
                        text = "هنوز گزارشی برای این سابقه ثبت نشده است.",
                        fontSize = 12.sp,
                        color = Color(0xFF64748B)
                    )
                } else {
                    recordReports.forEach { report ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(
                                    BorderStroke(1.dp, Color(0xFF1F2937).copy(alpha = 0.08f)),
                                    RoundedCornerShape(12.dp)
                                )
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (report.isAudio) {
                                Text(
                                    text = "گزارش صوتی",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFF00B0FF)
                                )
                                Text(
                                    text = report.audioFileName.orEmpty(),
                                    fontSize = 11.sp,
                                    color = Color(0xFF64748B)
                                )
                            } else {
                                Text(
                                    text = "گزارش متنی",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFF00B0FF)
                                )
                                Text(
                                    text = report.textContent.orEmpty(),
                                    fontSize = 12.sp,
                                    color = Color(0xFF1F2937),
                                    maxLines = 4
                                )
                            }
                            val driveStatus = if (report.driveUrl.isNullOrBlank()) "ارسال نشده" else "ارسال شده"
                            val telegramStatus = if (report.telegramRef.isNullOrBlank()) "ارسال نشده" else "ارسال شده"
                            Text(
                                text = "گوگل داک: $driveStatus",
                                fontSize = 11.sp,
                                color = if (report.driveUrl.isNullOrBlank()) Color(0xFF64748B) else Color(0xFF388E3C)
                            )
                            Text(
                                text = "تلگرام: $telegramStatus",
                                fontSize = 11.sp,
                                color = if (report.telegramRef.isNullOrBlank()) Color(0xFF64748B) else Color(0xFF388E3C)
                            )
                            if (!report.isAudio) {
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    TextButton(
                                        enabled = busyMessage == null,
                                        onClick = {
                                            busyMessage = "در حال ارسال به گوگل داک..."
                                            scope.launch {
                                                val result = viewModel.sendTextReportToGoogleDrive(record, report)
                                                busyMessage = null
                                                Toast.makeText(
                                                    context,
                                                    result.fold(
                                                        { "فایل txt به گوگل داک ارسال شد" },
                                                        { "خطا: ${it.message}" }
                                                    ),
                                                    Toast.LENGTH_LONG
                                                ).show()
                                            }
                                        }
                                    ) {
                                        Text("ارسال txt به گوگل داک", fontSize = 11.sp, color = Color(0xFF00B0FF))
                                    }
                                    TextButton(
                                        enabled = busyMessage == null,
                                        onClick = {
                                            busyMessage = "در حال ارسال متن به تلگرام..."
                                            scope.launch {
                                                val result = viewModel.sendTextReportToTelegram(record, report)
                                                busyMessage = null
                                                Toast.makeText(
                                                    context,
                                                    result.fold(
                                                        { "متن گزارش به تلگرام ارسال شد" },
                                                        { "خطا: ${it.message}" }
                                                    ),
                                                    Toast.LENGTH_LONG
                                                ).show()
                                            }
                                        }
                                    ) {
                                        Text("ارسال متن به تلگرام", fontSize = 11.sp, color = Color(0xFF00B0FF))
                                    }
                                }
                            }
                            TextButton(onClick = { viewModel.deleteReport(report) }) {
                                Text("حذف گزارش", fontSize = 11.sp, color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { closeDialog() },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00B0FF)),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("بستن", color = Color(0xFF1F2937), fontWeight = FontWeight.Bold)
            }
        }
    )
}
