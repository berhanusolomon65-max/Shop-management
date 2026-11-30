package com.example.ui

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.AddTask
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.ManageAccounts
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.AccountStatus
import com.example.data.ActivityLog
import com.example.data.AttendanceRecord
import com.example.data.AttendanceStatus
import com.example.data.Shop
import com.example.data.StaffSession
import com.example.data.TaskPriority
import com.example.data.TaskStatus
import com.example.data.WorkerAccount
import com.example.data.WorkerTask
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.MonoFontFamily
import com.example.util.AppLabels
import com.example.util.EthiopianCalendar
import com.example.util.formatEtb

private enum class ActivitySubTab { LOGS, TASKS, ATTENDANCE, TEAM }

@Composable
fun ActivityTeamScreen(
    shop: Shop,
    activities: List<ActivityLog>,
    tasks: List<WorkerTask>,
    attendance: List<AttendanceRecord>,
    workers: List<WorkerAccount>,
    staffSession: StaffSession,
    labels: AppLabels,
    isBusy: Boolean,
    isDarkTheme: Boolean = false,
    onToggleTheme: () -> Unit = {},
    openTeamSignal: Int = 0,
    onOpenProfileSettings: () -> Unit = {},
    onOpenStaffSwitch: () -> Unit,
    onOpenJoinShop: () -> Unit,
    onUpdateShopSettings: (String, String?) -> Unit,
    onAddWorker: (fullName: String, username: String, email: String?, password: String, role: String, phone: String?, onInvite: (String) -> Unit) -> Unit,
    onToggleWorkerStatus: (WorkerAccount) -> Unit,
    onUpdateWorkerPermissions: (WorkerAccount, WorkerAccount) -> Unit,
    onDeleteWorker: (WorkerAccount) -> Unit,
    onGenerateInvite: (WorkerAccount, onCode: (String) -> Unit) -> Unit,
    onAssignTask: (title: String, desc: String?, worker: WorkerAccount, priority: TaskPriority, dueMillis: Long, onDone: () -> Unit) -> Unit,
    onUpdateTaskStatus: (WorkerTask, TaskStatus) -> Unit,
    onDeleteTask: (WorkerTask) -> Unit,
    onClockIn: (String?) -> Unit,
    onClockOut: (AttendanceRecord) -> Unit
) {
    val context = LocalContext.current
    var subTab by remember(staffSession.isAdminSession) {
        mutableStateOf(if (staffSession.isAdminSession) ActivitySubTab.LOGS else ActivitySubTab.TASKS)
    }
    var showAddWorkerDialog by remember { mutableStateOf(false) }
    var showAssignTaskDialog by remember { mutableStateOf(false) }
    var inviteDialogInfo by remember { mutableStateOf<Triple<String, String?, String>?>(null) }
    var expandedWorkerId by remember { mutableStateOf<String?>(null) }
    var pendingExpandUsername by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(staffSession.isAdminSession) {
        if (!staffSession.isAdminSession && subTab == ActivitySubTab.LOGS) {
            subTab = ActivitySubTab.TASKS
        }
    }

    LaunchedEffect(openTeamSignal) {
        if (openTeamSignal > 0) {
            subTab = ActivitySubTab.TEAM
        }
    }

    LaunchedEffect(workers, pendingExpandUsername) {
        val targetUser = pendingExpandUsername ?: return@LaunchedEffect
        val matched = workers.firstOrNull { it.username.equals(targetUser, ignoreCase = true) }
        if (matched != null) {
            expandedWorkerId = matched.id
            pendingExpandUsername = null
        }
    }

    val sortedActivities = remember(activities) { activities.sortedByDescending { it.eventEpochMillis } }
    val sortedTasks = remember(tasks) { tasks.sortedByDescending { it.dueEpochMillis } }
    val sortedAttendance = remember(attendance) { attendance.sortedByDescending { it.checkInMillis } }

    val todayKey = remember { EthiopianCalendar.today().toKey() }
    val activeShiftForSession = remember(attendance, staffSession, todayKey) {
        attendance.firstOrNull {
            it.workerId == staffSession.actorId &&
                it.dateKey == todayKey &&
                it.parsedStatus == AttendanceStatus.CLOCKED_IN
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item {
            Row(
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (staffSession.isAdminSession) {
                    FilterChip(
                        selected = subTab == ActivitySubTab.LOGS,
                        onClick = { subTab = ActivitySubTab.LOGS },
                        label = { Text(if (labels.isAmharic) "እንቅስቃሴ (Activity)" else "Activity Feed") },
                        leadingIcon = { Icon(Icons.Default.History, null, Modifier.size(16.dp)) },
                        modifier = Modifier.testTag("tab_activity_logs")
                    )
                }
                FilterChip(
                    selected = subTab == ActivitySubTab.TASKS,
                    onClick = { subTab = ActivitySubTab.TASKS },
                    label = { Text(if (labels.isAmharic) "ስራዎች (Tasks)" else "Tasks (${tasks.count { it.parsedStatus != TaskStatus.COMPLETED }})") },
                    leadingIcon = { Icon(Icons.Default.TaskAlt, null, Modifier.size(16.dp)) }
                )
                FilterChip(
                    selected = subTab == ActivitySubTab.ATTENDANCE,
                    onClick = { subTab = ActivitySubTab.ATTENDANCE },
                    label = { Text(if (labels.isAmharic) "መገኘት (Attendance)" else "Attendance") },
                    leadingIcon = { Icon(Icons.Default.AccessTime, null, Modifier.size(16.dp)) }
                )
                FilterChip(
                    selected = subTab == ActivitySubTab.TEAM,
                    onClick = { subTab = ActivitySubTab.TEAM },
                    label = {
                        Text(
                            if (staffSession.isAdminSession) {
                                if (labels.isAmharic) "ቡድን / አድሚን" else "Team & Admin"
                            } else {
                                if (labels.isAmharic) "ቅንብሮች (Settings)" else "Settings & Account"
                            }
                        )
                    },
                    leadingIcon = { Icon(Icons.Default.AdminPanelSettings, null, Modifier.size(16.dp)) },
                    modifier = Modifier.testTag("tab_team_settings")
                )
            }
        }

        when (subTab) {
            ActivitySubTab.LOGS -> {
                if (!staffSession.isAdminSession) {
                    item {
                        Card(modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth()) {
                            Text(
                                text = if (labels.isAmharic) {
                                    "የእንቅስቃሴ ዝርዝር (Activity Feed) ለአድሚን ብቻ የተገደበ ነው።"
                                } else {
                                    "Activity Feed monitoring is visible to Admin only."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                } else if (sortedActivities.isEmpty()) {
                    item {
                        Card(modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth()) {
                            Text(
                                text = "No activity recorded yet. Sales, stock changes, credits, and attendance appear here live.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                } else {
                    items(sortedActivities.take(80), key = { it.id }) { log ->
                        Card(
                            modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(log.summary, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = "${log.actorName} • ${EthiopianCalendar.formatDate(log.eventEpochMillis, labels.isAmharic)} • ${EthiopianCalendar.formatTimeWithSeconds(log.eventEpochMillis)}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (log.amount > 0.0) {
                                    Text(
                                        text = formatEtb(log.amount, labels.isAmharic),
                                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = MonoFontFamily),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            ActivitySubTab.TASKS -> {
                if (staffSession.isAdminSession) {
                    item {
                        Button(
                            onClick = { showAssignTaskDialog = true },
                            enabled = workers.isNotEmpty() && !isBusy,
                            modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth()
                        ) {
                            Icon(Icons.Default.AddTask, null, Modifier.size(18.dp))
                            Spacer(Modifier.size(6.dp))
                            Text(if (workers.isEmpty()) "Add a worker in Team tab first to assign tasks" else "Assign Task to Worker")
                        }
                    }
                }

                if (sortedTasks.isEmpty()) {
                    item {
                        Card(modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth()) {
                            Text(
                                text = "No tasks assigned yet.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                } else {
                    items(sortedTasks, key = { it.id }) { task ->
                        Card(
                            modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(task.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                    Surface(
                                        color = when (task.parsedStatus) {
                                            TaskStatus.COMPLETED -> MaterialTheme.colorScheme.primaryContainer
                                            TaskStatus.IN_PROGRESS -> MaterialTheme.colorScheme.secondaryContainer
                                            TaskStatus.PENDING -> MaterialTheme.colorScheme.surfaceVariant
                                        },
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text(
                                            text = task.status,
                                            style = MaterialTheme.typography.labelSmall,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                                task.description?.let {
                                    Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text(
                                    text = "Assigned to: ${task.assignedWorkerName} • Priority: ${task.priority} • Due: ${EthiopianCalendar.formatDate(task.dueEpochMillis, labels.isAmharic)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        if (task.parsedStatus == TaskStatus.PENDING) {
                                            OutlinedButton(
                                                onClick = { onUpdateTaskStatus(task, TaskStatus.IN_PROGRESS) },
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                            ) { Text("Start") }
                                        }
                                        if (task.parsedStatus != TaskStatus.COMPLETED) {
                                            Button(
                                                onClick = { onUpdateTaskStatus(task, TaskStatus.COMPLETED) },
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                            ) {
                                                Icon(Icons.Default.CheckCircle, null, Modifier.size(16.dp))
                                                Spacer(Modifier.size(4.dp))
                                                Text("Complete")
                                            }
                                        }
                                    }
                                    if (staffSession.isAdminSession) {
                                        IconButton(onClick = { onDeleteTask(task) }) {
                                            Icon(Icons.Default.DeleteOutline, "Delete task", tint = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            ActivitySubTab.ATTENDANCE -> {
                item {
                    Card(
                        modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Active Staff: ${staffSession.actorName}", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = EthiopianCalendar.formatDate(EthiopianCalendar.today(), labels.isAmharic),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (activeShiftForSession == null) {
                                Button(
                                    onClick = { onClockIn(null) },
                                    enabled = !isBusy
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.Login, null, Modifier.size(18.dp))
                                    Spacer(Modifier.size(6.dp))
                                    Text("Clock In")
                                }
                            } else {
                                OutlinedButton(
                                    onClick = { onClockOut(activeShiftForSession) },
                                    enabled = !isBusy
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.Logout, null, Modifier.size(18.dp))
                                    Spacer(Modifier.size(6.dp))
                                    Text("Clock Out")
                                }
                            }
                        }
                    }
                }

                if (sortedAttendance.isEmpty()) {
                    item {
                        Card(modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth()) {
                            Text(
                                text = "No attendance records yet. Tap Clock In above.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                } else {
                    items(sortedAttendance, key = { it.id }) { att ->
                        Card(
                            modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(att.workerName, style = MaterialTheme.typography.titleSmall)
                                    val inTime = EthiopianCalendar.formatTimeWithSeconds(att.checkInMillis)
                                    val outTime = if (att.checkOutMillis > 0L) EthiopianCalendar.formatTimeWithSeconds(att.checkOutMillis) else "Active"
                                    Text(
                                        text = "${EthiopianCalendar.formatDate(att.checkInMillis, labels.isAmharic)} • In: $inTime • Out: $outTime",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Surface(
                                    color = if (att.parsedStatus == AttendanceStatus.CLOCKED_IN)
                                        MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surfaceVariant,
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = if (att.parsedStatus == AttendanceStatus.CLOCKED_IN) "Present" else "Done",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (att.parsedStatus == AttendanceStatus.CLOCKED_IN) EmeraldSuccess
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            ActivitySubTab.TEAM -> {
                item {
                    Card(
                        modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = if (labels.isAmharic) "የመለያ እና የሲንክ ቁጥጥር" else "Account & Sync Controls",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = if (labels.isAmharic) {
                                    "የገቡበት መለያ: ${staffSession.actorName} (${if (staffSession.isAdminSession) labels.adminLabel else labels.workerLabel})"
                                } else {
                                    "Logged in as: ${staffSession.actorName} (${if (staffSession.isAdminSession) labels.adminLabel else labels.workerLabel})"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = onOpenStaffSwitch, modifier = Modifier.weight(1f)) {
                                    Text(if (labels.isAmharic) "መለያ ቀይር" else "Switch Account")
                                }
                                OutlinedButton(onClick = onOpenJoinShop, modifier = Modifier.weight(1f)) {
                                    Icon(Icons.Default.GroupAdd, null, Modifier.size(16.dp))
                                    Spacer(Modifier.size(4.dp))
                                    Text(if (labels.isAmharic) "ሱቅ ተቀላቀል" else "Join Shop")
                                }
                            }
                            OutlinedButton(
                                onClick = onOpenProfileSettings,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("team_open_profile_settings_button")
                            ) {
                                Icon(Icons.Default.AccountCircle, null, Modifier.size(18.dp))
                                Spacer(Modifier.size(6.dp))
                                Text(
                                    if (labels.isAmharic) "የመለያ ቅንብር እና ፓስዎርድ (Settings)"
                                    else "Open Profile & Password Settings"
                                )
                            }
                            if (staffSession.isAdminSession) {
                                Button(
                                    onClick = { showAddWorkerDialog = true },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("add_worker_button")
                                ) {
                                    Icon(Icons.Default.PersonAdd, null, Modifier.size(18.dp))
                                    Spacer(Modifier.size(6.dp))
                                    Text(
                                        if (labels.isAmharic) "አዲስ የሰራተኛ አካውንት እና ፓስዎርድ ፍጠር"
                                        else "Create Worker Account & Password"
                                    )
                                }
                            }
                        }
                    }
                }

                item {
                    ThemeSettingsCard(
                        isDarkTheme = isDarkTheme,
                        isAmharic = labels.isAmharic,
                        onToggleTheme = onToggleTheme
                    )
                }

                if (staffSession.isAdminSession) {
                    item {
                        ShopSettingsCard(
                            shop = shop,
                            isAmharic = labels.isAmharic,
                            isBusy = isBusy,
                            onSave = onUpdateShopSettings
                        )
                    }

                    item {
                        Column(
                            modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = if (labels.isAmharic) "የሰራተኞች አካውንት እና አክሰስ (${workers.size})"
                                else "Workers & Access (${workers.size})",
                                style = MaterialTheme.typography.titleMedium
                            )
                            if (workers.isNotEmpty()) {
                                Text(
                                    text = if (labels.isAmharic) "የእያንዳንዱን ሰራተኛ አክሰስ እና ፐርሚሽን (ON / OFF) ለማየት ስሙን ይንኩ።"
                                    else "Tap any worker below to expand their ON / OFF access & permissions.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    if (workers.isEmpty()) {
                        item {
                            Card(modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth()) {
                                Text(
                                    text = if (labels.isAmharic) {
                                        "ምንም ሰራተኛ አልተፈጠረም። አድሚን ከላይ 'Create Worker' በመጫን የሰራተኛ አካውንት እና ፓስዎርድ መፍጠር ይችላል።"
                                    } else {
                                        "No workers created yet. Admin can create individual worker emails & passwords above."
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        }
                    } else {
                        items(workers, key = { it.id }) { worker ->
                            val isExpanded = expandedWorkerId == worker.id
                            val isAccessOn = worker.parsedStatus == AccountStatus.ACTIVE
                            val enabledCount = listOf(
                                worker.canSell,
                                worker.canAddStock,
                                worker.canEditStock,
                                worker.canAddCredit,
                                worker.canIncreaseCredit,
                                worker.canRecordPayment,
                                worker.canDelete,
                                worker.canViewReports,
                                worker.canEditProfile
                            ).count { it }

                            Card(
                                modifier = Modifier
                                    .widthIn(max = 720.dp)
                                    .fillMaxWidth()
                                    .testTag("worker_card_${worker.id}"),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable(enabled = staffSession.isAdminSession) {
                                                expandedWorkerId = if (isExpanded) null else worker.id
                                            }
                                            .padding(vertical = 4.dp)
                                            .testTag("worker_expand_${worker.id}"),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Text(worker.fullName, style = MaterialTheme.typography.titleMedium)
                                            Text(
                                                text = "@${worker.username} • ${worker.roleTitle}",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            val contactLine = listOfNotNull(
                                                worker.email?.takeIf { it.isNotBlank() },
                                                worker.phone?.takeIf { it.isNotBlank() }
                                            ).joinToString(" • ")
                                            if (contactLine.isNotBlank()) {
                                                Text(
                                                    text = contactLine,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Surface(
                                                color = if (isAccessOn) MaterialTheme.colorScheme.primaryContainer
                                                else MaterialTheme.colorScheme.errorContainer,
                                                shape = RoundedCornerShape(8.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = if (isAccessOn) Icons.Default.LockOpen else Icons.Default.Lock,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(13.dp),
                                                        tint = if (isAccessOn) EmeraldSuccess else MaterialTheme.colorScheme.onErrorContainer
                                                    )
                                                    Text(
                                                        text = if (isAccessOn) "ON ($enabledCount/9)" else "OFF",
                                                        style = MaterialTheme.typography.labelMedium,
                                                        fontWeight = FontWeight.Bold,
                                                        color = if (isAccessOn) EmeraldSuccess else MaterialTheme.colorScheme.onErrorContainer
                                                    )
                                                }
                                            }
                                            Icon(
                                                imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                                contentDescription = if (isExpanded) "Collapse permissions" else "Expand permissions"
                                            )
                                        }
                                    }

                                if (staffSession.isAdminSession) {
                                    AnimatedVisibility(visible = isExpanded) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(top = 4.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            HorizontalDivider()
                                            Spacer(Modifier.size(2.dp))
                                            Text(
                                                text = if (labels.isAmharic) "የአክሰስ እና ፐርሚሽን ዝርዝር (ON / OFF)"
                                                else "Access & Permissions List (ON / OFF)",
                                                style = MaterialTheme.typography.titleSmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )

                                            Surface(
                                                color = if (isAccessOn) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                                else MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
                                                shape = RoundedCornerShape(10.dp),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                PermissionSwitchRow(
                                                    title = if (labels.isAmharic) "አክሰስ (Account Access)" else "Account Access (ON / OFF)",
                                                    subtitle = if (labels.isAmharic) {
                                                        if (isAccessOn) "አክሰስ በርቷል — ሰራተኛው መግባት ይችላል"
                                                        else "አክሰስ ተዘግቷል — ሰራተኛው መስራት አይችልም"
                                                    } else {
                                                        if (isAccessOn) "Access is ON — worker can use enabled features"
                                                        else "Access is OFF — worker is locked out"
                                                    },
                                                    checked = isAccessOn,
                                                    enabled = !isBusy,
                                                    testTag = "perm_${worker.id}_access",
                                                    onCheckedChange = { onToggleWorkerStatus(worker) }
                                                )
                                            }

                                            PermissionSwitchRow(
                                                title = if (labels.isAmharic) "ሽያጭ መመዝገብ (Sell Items)" else "Sell Items (POS)",
                                                subtitle = if (labels.isAmharic) "ከሱቅ ወይም ከስቶር እቃ መሸጥ" else "Record cash/credit sales from Shop or Store",
                                                checked = worker.canSell,
                                                enabled = !isBusy && isAccessOn,
                                                testTag = "perm_${worker.id}_sell",
                                                onCheckedChange = {
                                                    onUpdateWorkerPermissions(worker, worker.copy(canSell = it))
                                                }
                                            )

                                            PermissionSwitchRow(
                                                title = if (labels.isAmharic) "እቃ እና ስቶር ማከል (Add Stock)" else "Add Stock & Stores",
                                                subtitle = if (labels.isAmharic) "አዲስ እቃ ወይም ስቶር መጨመር" else "Create new stores or add new inventory items",
                                                checked = worker.canAddStock,
                                                enabled = !isBusy && isAccessOn,
                                                testTag = "perm_${worker.id}_add_stock",
                                                onCheckedChange = {
                                                    onUpdateWorkerPermissions(worker, worker.copy(canAddStock = it))
                                                }
                                            )

                                            PermissionSwitchRow(
                                                title = if (labels.isAmharic) "እቃ ማስተካከል (Edit / Transfer)" else "Edit & Transfer Stock",
                                                subtitle = if (labels.isAmharic) "የእቃ ብዛት/ዋጋ ኢዲት ማድረግ እና ማዛወር" else "Edit item details/quantities and transfer between locations",
                                                checked = worker.canEditStock,
                                                enabled = !isBusy && isAccessOn,
                                                testTag = "perm_${worker.id}_edit_stock",
                                                onCheckedChange = {
                                                    onUpdateWorkerPermissions(worker, worker.copy(canEditStock = it))
                                                }
                                            )

                                            PermissionSwitchRow(
                                                title = if (labels.isAmharic) "አዲስ ክሬዲት ማከል (Add Credit)" else "Add New Credit",
                                                subtitle = if (labels.isAmharic) "አዲስ የሰጠሁት/የተቀበልኩት ክሬዲት መመዝገብ" else "Create new Credit I Given or Credit I Received",
                                                checked = worker.canAddCredit,
                                                enabled = !isBusy && isAccessOn,
                                                testTag = "perm_${worker.id}_add_credit",
                                                onCheckedChange = {
                                                    onUpdateWorkerPermissions(worker, worker.copy(canAddCredit = it))
                                                }
                                            )

                                            PermissionSwitchRow(
                                                title = if (labels.isAmharic) "ተጨማሪ ክሬዲት መጨመር (Increase)" else "Increase / Add More Credit",
                                                subtitle = if (labels.isAmharic) "ያለው ክሬዲት ላይ ተጨማሪ ዕዳ/እቃ መጨመር" else "Use 'Add More' on existing credit records",
                                                checked = worker.canIncreaseCredit,
                                                enabled = !isBusy && isAccessOn,
                                                testTag = "perm_${worker.id}_increase_credit",
                                                onCheckedChange = {
                                                    onUpdateWorkerPermissions(worker, worker.copy(canIncreaseCredit = it))
                                                }
                                            )

                                            PermissionSwitchRow(
                                                title = if (labels.isAmharic) "የክሬዲት ክፍያ መመዝገብ (Pay)" else "Record Credit Payment",
                                                subtitle = if (labels.isAmharic) "የክሬዲት ክፍያ (Pay) መመዝገብ" else "Record partial or full payments on credits",
                                                checked = worker.canRecordPayment,
                                                enabled = !isBusy && isAccessOn,
                                                testTag = "perm_${worker.id}_record_payment",
                                                onCheckedChange = {
                                                    onUpdateWorkerPermissions(worker, worker.copy(canRecordPayment = it))
                                                }
                                            )

                                            PermissionSwitchRow(
                                                title = if (labels.isAmharic) "መደለት (Delete Records)" else "Delete Records",
                                                subtitle = if (labels.isAmharic) "እቃ፣ ስቶር፣ ሽያጭ ወይም ክሬዲት መደለት" else "Delete items, stores, sales, or credit records",
                                                checked = worker.canDelete,
                                                enabled = !isBusy && isAccessOn,
                                                testTag = "perm_${worker.id}_delete",
                                                onCheckedChange = {
                                                    onUpdateWorkerPermissions(worker, worker.copy(canDelete = it))
                                                }
                                            )

                                            PermissionSwitchRow(
                                                title = if (labels.isAmharic) "ሪፖርት እና ማውረድ (Reports)" else "View Reports & Export",
                                                subtitle = if (labels.isAmharic) "ሪፖርት ማየት እና PDF/Excel ማውረድ" else "Open Report tab and export PDF / Excel files",
                                                checked = worker.canViewReports,
                                                enabled = !isBusy && isAccessOn,
                                                testTag = "perm_${worker.id}_reports",
                                                onCheckedChange = {
                                                    onUpdateWorkerPermissions(worker, worker.copy(canViewReports = it))
                                                }
                                            )

                                            PermissionSwitchRow(
                                                title = if (labels.isAmharic) "የራስ መረጃ መቀየር (Settings)" else "Edit Own Profile & Settings",
                                                subtitle = if (labels.isAmharic) "ስም፣ ፓስዎርድ፣ ኢሜይል፣ ዩዘርኔም እና ስልክ መቀየር" else "Change own Name, Password, Email, Username & Phone",
                                                checked = worker.canEditProfile,
                                                enabled = !isBusy && isAccessOn,
                                                testTag = "perm_${worker.id}_edit_profile",
                                                onCheckedChange = {
                                                    onUpdateWorkerPermissions(worker, worker.copy(canEditProfile = it))
                                                }
                                            )

                                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                OutlinedButton(
                                                    onClick = {
                                                        onGenerateInvite(worker) { code ->
                                                            inviteDialogInfo = Triple(worker.username, worker.email, code)
                                                        }
                                                    },
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(Modifier.size(6.dp))
                                                    Text(if (labels.isAmharic) "Invite Code አጋራ" else "Share Invite")
                                                }
                                                OutlinedButton(
                                                    onClick = { onDeleteWorker(worker) },
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    Icon(
                                                        Icons.Default.DeleteOutline,
                                                        contentDescription = "Delete Worker",
                                                        tint = MaterialTheme.colorScheme.error,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                    Spacer(Modifier.size(6.dp))
                                                    Text(
                                                        text = if (labels.isAmharic) "ሰራተኛ አጥፋ" else "Delete Worker",
                                                        color = MaterialTheme.colorScheme.error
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
            }
        }
    }
    }

    if (showAddWorkerDialog) {
        AddWorkerDialog(
            isAmharic = labels.isAmharic,
            isBusy = isBusy,
            onDismiss = { showAddWorkerDialog = false },
            onCreate = { name, username, email, pass, role, phone ->
                onAddWorker(name, username, email, pass, role, phone) { code ->
                    pendingExpandUsername = username.ifBlank {
                        email?.substringBefore('@') ?: name
                    }.trim()
                    showAddWorkerDialog = false
                    inviteDialogInfo = Triple(
                        username.ifBlank { email?.substringBefore('@') ?: name },
                        email,
                        code
                    )
                }
            }
        )
    }

    if (showAssignTaskDialog) {
        AssignTaskDialog(
            workers = workers.filter { it.parsedStatus == AccountStatus.ACTIVE },
            isAmharic = labels.isAmharic,
            isBusy = isBusy,
            onDismiss = { showAssignTaskDialog = false },
            onAssign = { title, desc, worker, priority, dueMillis ->
                onAssignTask(title, desc, worker, priority, dueMillis) {
                    showAssignTaskDialog = false
                }
            }
        )
    }

    inviteDialogInfo?.let { (workerUser, workerEmail, code) ->
        AlertDialog(
            onDismissRequest = { inviteDialogInfo = null },
            title = { Text(if (labels.isAmharic) "የሰራተኛ መግቢያ ተፈጥሯል" else "Worker Account Ready") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        if (labels.isAmharic) {
                            "ሰራተኛው አፑን አውርዶ ከገባ በኋላ በኢሜይልና ፓስዎርድ (ወይም በInvite Code) የትም ቦታ ሆኖ በኢንተርኔት መገናኘት ይችላል፦"
                        } else {
                            "Your worker can install ShopLedger anywhere online and join using their Email & Password (or this Invite Code):"
                        }
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Shop: ${shop.name}", style = MaterialTheme.typography.labelMedium)
                            if (!workerEmail.isNullOrBlank()) {
                                Text("Email: $workerEmail", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                            }
                            Text("Username: $workerUser", style = MaterialTheme.typography.bodyMedium)
                            Text("Invite Code: $code", style = MaterialTheme.typography.titleMedium.copy(fontFamily = MonoFontFamily))
                            Text("(Plus the password you set)", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = { inviteDialogInfo = null }) { Text(if (labels.isAmharic) "ጨርስ" else "Done") }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = {
                        val emailPart = if (!workerEmail.isNullOrBlank()) "Email: $workerEmail\n" else ""
                        val shareText = "Join ${shop.name} on ShopLedger!\n${emailPart}Username: $workerUser\nInvite Code: $code\n(Use the password set by your Admin)"
                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, shareText)
                        }
                        context.startActivity(Intent.createChooser(sendIntent, "Share Worker Invite"))
                    }
                ) {
                    Icon(Icons.Default.Share, null, Modifier.size(16.dp))
                    Spacer(Modifier.size(4.dp))
                    Text(if (labels.isAmharic) "አጋራ" else "Share")
                }
            }
        )
    }
}

@Composable
private fun ThemeSettingsCard(
    isDarkTheme: Boolean,
    isAmharic: Boolean,
    onToggleTheme: () -> Unit
) {
    Card(
        modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 56.dp)
                .clickable { onToggleTheme() }
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f).padding(end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = if (isDarkTheme) Icons.Default.DarkMode else Icons.Default.LightMode,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = if (isAmharic) "የመተግበሪያው ቀለም (Light / Dark Mode)" else "Appearance (Dark Mode)",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = if (isDarkTheme) {
                            if (isAmharic) "ጨለማ ሞድ በርቷል — ወደ ብርሃን ሞድ ለመቀየር ይጫኑ" else "Dark Mode active — tap to switch to Light Mode"
                        } else {
                            if (isAmharic) "ብርሃን ሞድ በርቷል — ወደ ጨለማ ሞድ ለመቀየር ይጫኑ" else "Light Mode active — tap to switch to Dark Mode"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Switch(
                checked = isDarkTheme,
                onCheckedChange = { onToggleTheme() },
                modifier = Modifier.testTag("settings_theme_switch")
            )
        }
    }
}

@Composable
private fun ShopSettingsCard(
    shop: Shop,
    isAmharic: Boolean,
    isBusy: Boolean,
    onSave: (String, String?) -> Unit
) {
    var shopName by remember(shop.name) { mutableStateOf(shop.name) }
    var newAdminPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    val hasAdminPassword = shop.adminPinHash.isNotBlank()
    val passwordValid = newAdminPassword.isBlank() || newAdminPassword.length >= 4

    Card(
        modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isAmharic) "የሱቅ ቅንብሮች (Admin Only)" else "Shop Settings (Admin Only)",
                    style = MaterialTheme.typography.titleMedium
                )
                Surface(
                    color = if (hasAdminPassword) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = if (hasAdminPassword) {
                            if (isAmharic) "ፓስዎርድ ተቀምጧል ✓" else "Password Set ✓"
                        } else {
                            if (isAmharic) "ፓስዎርድ የለም" else "Password Not Set"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (hasAdminPassword) EmeraldSuccess else MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
            OutlinedTextField(
                value = shopName,
                onValueChange = { shopName = it },
                label = { Text(if (isAmharic) "የሱቅ ስም" else "Shop Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = newAdminPassword,
                onValueChange = { newAdminPassword = it },
                label = {
                    Text(
                        if (hasAdminPassword) {
                            if (isAmharic) "አዲስ የአድሚን ፓስዎርድ (ባዶ ይተዉ ለመጠበቅ)" else "New Admin Password (blank to keep)"
                        } else {
                            if (isAmharic) "የአድሚን ፓስዎርድ ያስገቡ (ቢያንስ 4 ፊደል)" else "Set Admin Password (min 4 chars)"
                        }
                    )
                },
                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                trailingIcon = {
                    IconButton(
                        onClick = { showPassword = !showPassword },
                        modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    ) {
                        Icon(
                            imageVector = if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = if (showPassword) "Hide password" else "Show password"
                        )
                    }
                },
                isError = !passwordValid,
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Button(
                onClick = {
                    onSave(shopName, newAdminPassword.takeIf { it.isNotBlank() })
                    newAdminPassword = ""
                },
                enabled = !isBusy && shopName.isNotBlank() && passwordValid
            ) {
                Text(if (isAmharic) "ቅንብር አስቀምጥ" else "Save Settings")
            }
        }
    }
}

@Composable
internal fun PermissionSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun AddWorkerDialog(
    isAmharic: Boolean,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onCreate: (name: String, username: String, email: String?, password: String, role: String, phone: String?) -> Unit
) {
    var fullName by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var usernameManuallyEdited by remember { mutableStateOf(false) }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var roleTitle by remember { mutableStateOf("Sales Staff") }
    var phone by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isAmharic) "አዲስ የሰራተኛ አካውንት" else "New Worker Account") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (isAmharic) {
                            "የሰራተኛውን ስም፣ ኢሜይል እና ፓስዎርድ ያስገቡ። ከፈጠሩ በኋላ ስሙን ነክተው አክሰስ ON/OFF ማድረግ ይችላሉ።"
                        } else {
                            "Enter the worker's Name, Email & Password. Add, Edit, Delete & Profile Edit start OFF until you turn them ON."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(10.dp)
                    )
                }
                OutlinedTextField(
                    value = fullName,
                    onValueChange = {
                        fullName = it
                        if (!usernameManuallyEdited && email.isBlank()) {
                            username = it.trim().lowercase().replace(Regex("[^a-z0-9._-]"), "")
                        }
                    },
                    label = { Text(if (isAmharic) "ስም / ሙሉ ስም" else "First / Full Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = email,
                    onValueChange = {
                        email = it.trim()
                        if (!usernameManuallyEdited && email.contains("@")) {
                            username = email.substringBefore("@").lowercase().replace(Regex("[^a-z0-9._-]"), "")
                        }
                    },
                    label = { Text(if (isAmharic) "የሰራተኛ ኢሜይል (መግቢያ)" else "Worker Email (Recommended)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text(if (isAmharic) "ፓስዎርድ (ቢያንስ 4 ፊደል)" else "Password (min 4 chars)") },
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    trailingIcon = {
                        IconButton(
                            onClick = { showPassword = !showPassword },
                            modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        ) {
                            Icon(
                                imageVector = if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = if (showPassword) "Hide password" else "Show password"
                            )
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text(if (isAmharic) "ስልክ ቁጥር (አማራጭ)" else "Phone Number (Optional)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = username,
                    onValueChange = {
                        usernameManuallyEdited = true
                        username = it.trim()
                    },
                    label = { Text(if (isAmharic) "መግቢያ Username" else "Login Username") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = roleTitle,
                    onValueChange = { roleTitle = it },
                    label = { Text(if (isAmharic) "ኃላፊነት (ለምሳሌ Sales Staff)" else "Role (e.g. Cashier / Storekeeper)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanEmail = email.trim().takeIf { it.isNotBlank() }
                    val cleanUser = username.trim().ifBlank {
                        cleanEmail?.substringBefore('@') ?: fullName.trim().lowercase().replace(Regex("[^a-z0-9]"), "")
                    }
                    onCreate(fullName, cleanUser, cleanEmail, password, roleTitle, phone.trim().takeIf { it.isNotBlank() })
                },
                enabled = !isBusy && fullName.isNotBlank() && (email.isNotBlank() || username.isNotBlank()) && password.length >= 4
            ) {
                Text(if (isAmharic) "አካውንት ፍጠር" else "Create Worker")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(if (isAmharic) "ሰርዝ" else "Cancel") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AssignTaskDialog(
    workers: List<WorkerAccount>,
    isAmharic: Boolean,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onAssign: (title: String, desc: String?, worker: WorkerAccount, priority: TaskPriority, dueMillis: Long) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }
    var selectedWorker by remember(workers) { mutableStateOf(workers.firstOrNull()) }
    var workerDropdown by remember { mutableStateOf(false) }
    var priority by remember { mutableStateOf(TaskPriority.MEDIUM) }
    var dueEcDate by remember { mutableStateOf(EthiopianCalendar.today()) }
    var showDatePicker by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Assign Worker Task") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Task Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = desc,
                    onValueChange = { desc = it },
                    label = { Text("Instructions (Optional)") },
                    modifier = Modifier.fillMaxWidth()
                )
                ExposedDropdownMenuBox(
                    expanded = workerDropdown,
                    onExpandedChange = { workerDropdown = it }
                ) {
                    OutlinedTextField(
                        value = selectedWorker?.fullName ?: "Select Worker",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Assign To") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(workerDropdown) },
                        modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable, enabled = true).fillMaxWidth()
                    )
                    ExposedDropdownMenu(
                        expanded = workerDropdown,
                        onDismissRequest = { workerDropdown = false }
                    ) {
                        workers.forEach { w ->
                            DropdownMenuItem(
                                text = { Text("${w.fullName} (@${w.username})") },
                                onClick = {
                                    selectedWorker = w
                                    workerDropdown = false
                                }
                            )
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TaskPriority.entries.forEach { p ->
                        FilterChip(
                            selected = priority == p,
                            onClick = { priority = p },
                            label = { Text(p.name) }
                        )
                    }
                }
                OutlinedButton(
                    onClick = { showDatePicker = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Due (EC): ${EthiopianCalendar.formatDate(dueEcDate, isAmharic)}")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    selectedWorker?.let { w ->
                        onAssign(title, desc, w, priority, EthiopianCalendar.endOfDayMillis(dueEcDate))
                    }
                },
                enabled = !isBusy && title.isNotBlank() && selectedWorker != null
            ) {
                Text("Assign")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )

    if (showDatePicker) {
        EthiopianDatePickerDialog(
            title = "Due Date (EC)",
            initialDate = dueEcDate,
            isAmharic = isAmharic,
            onDismiss = { showDatePicker = false },
            onDateSelected = {
                dueEcDate = it
                showDatePicker = false
            }
        )
    }
}
