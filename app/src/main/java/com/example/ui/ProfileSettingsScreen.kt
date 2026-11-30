package com.example.ui

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.ManageAccounts
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.AccountStatus
import com.example.data.Shop
import com.example.data.StaffSession
import com.example.data.UserProfile
import com.example.data.WorkerAccount
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.MonoFontFamily
import com.example.util.AppLabels
import com.example.util.SessionPreferenceStore

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileSettingsScreen(
    shop: Shop,
    userProfile: UserProfile?,
    signedInEmail: String?,
    workers: List<WorkerAccount>,
    staffSession: StaffSession,
    isPrimaryOwner: Boolean,
    labels: AppLabels,
    isDarkTheme: Boolean,
    isBusy: Boolean,
    autoLogoutMinutes: Int,
    lockOnScreenOff: Boolean,
    onToggleTheme: () -> Unit,
    onToggleLanguage: () -> Unit,
    onSetAutoLogoutMinutes: (Int) -> Unit,
    onSetLockOnScreenOff: (Boolean) -> Unit,
    onSaveAdminProfile: (
        displayName: String,
        email: String?,
        phone: String?,
        newPassword: String?,
        onDone: () -> Unit
    ) -> Unit,
    onSaveWorkerProfile: (
        worker: WorkerAccount,
        fullName: String,
        username: String,
        email: String?,
        phone: String?,
        newPassword: String?,
        onDone: () -> Unit
    ) -> Unit,
    onToggleWorkerStatus: (WorkerAccount) -> Unit,
    onUpdateWorkerPermissions: (WorkerAccount, WorkerAccount) -> Unit,
    onSetWorkerAdminAccess: (WorkerAccount, Boolean) -> Unit,
    onGrantAdminByEmail: (
        email: String,
        fullName: String?,
        password: String?,
        onDone: (String) -> Unit,
        onError: (String) -> Unit
    ) -> Unit,
    onDeleteWorker: (WorkerAccount) -> Unit,
    onGenerateInvite: (WorkerAccount, onCode: (String) -> Unit) -> Unit,
    onVerifyAndResetAllShopData: (
        email: String,
        password: String,
        includeWorkers: Boolean,
        onError: (String) -> Unit,
        onDone: () -> Unit
    ) -> Unit,
    onLockToLoginScreen: () -> Unit,
    onOpenStaffSwitch: () -> Unit,
    onOpenJoinShop: () -> Unit,
    onManageWorkers: () -> Unit,
    onSignOut: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val isAmharic = labels.isAmharic
    val isAdmin = staffSession.isAdminSession
    val worker = (staffSession as? StaffSession.Worker)?.worker
    val canEditAccount = staffSession.canEditProfile

    val initialName = when (staffSession) {
        is StaffSession.Admin -> userProfile?.displayName?.takeIf { it.isNotBlank() } ?: staffSession.displayName
        is StaffSession.Worker -> staffSession.worker.fullName
    }
    val initialEmail = when (staffSession) {
        is StaffSession.Admin -> userProfile?.email?.takeIf { it.isNotBlank() } ?: signedInEmail.orEmpty()
        is StaffSession.Worker -> staffSession.worker.email.orEmpty()
    }
    val initialUsername = worker?.username.orEmpty()
    val initialPhone = when (staffSession) {
        is StaffSession.Admin -> userProfile?.phone.orEmpty()
        is StaffSession.Worker -> staffSession.worker.phone.orEmpty()
    }

    var displayName by remember(staffSession.actorId, initialName) { mutableStateOf(initialName) }
    var email by remember(staffSession.actorId, initialEmail) { mutableStateOf(initialEmail) }
    var username by remember(staffSession.actorId, initialUsername) { mutableStateOf(initialUsername) }
    var phone by remember(staffSession.actorId, initialPhone) { mutableStateOf(initialPhone) }
    var newPassword by remember(staffSession.actorId) { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var justSavedNotice by remember(staffSession.actorId) { mutableStateOf(false) }

    var expandedWorkerId by remember { mutableStateOf<String?>(null) }
    var inviteDialogInfo by remember { mutableStateOf<Triple<String, String?, String>?>(null) }
    var showGrantAdminDialog by remember { mutableStateOf(false) }
    var grantAdminError by remember { mutableStateOf<String?>(null) }

    var showResetConfirmDialog by remember { mutableStateOf(false) }
    var resetIncludeWorkers by remember { mutableStateOf(false) }
    var resetEmail by remember { mutableStateOf("") }
    var resetPassword by remember { mutableStateOf("") }
    var showResetPassword by remember { mutableStateOf(false) }
    var resetError by remember { mutableStateOf<String?>(null) }

    val hasSavedPassword = if (worker == null) shop.adminPinHash.isNotBlank() else true
    val passwordValid = newPassword.isBlank() || newPassword.length >= 4
    val initials = initialName.trim()
        .split(Regex("\\s+"))
        .filter { it.isNotEmpty() }
        .take(2)
        .joinToString("") { it.first().uppercase() }
        .ifBlank { if (isAdmin) "AD" else "WK" }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("profile_settings_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // 1. Hero Profile Summary Card
        item {
            Card(
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                                    MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
                                )
                            )
                        )
                        .padding(18.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(58.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = initials,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = initialName,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (isAdmin) {
                                    "${labels.adminLabel} • ${shop.name}"
                                } else {
                                    "${worker?.roleTitle ?: labels.workerLabel} • ${shop.name}"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (initialEmail.isNotBlank()) {
                                Text(
                                    text = initialEmail,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        Surface(
                            color = if (canEditAccount) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = if (canEditAccount) Icons.Default.LockOpen else Icons.Default.Lock,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp),
                                    tint = if (canEditAccount) EmeraldSuccess else MaterialTheme.colorScheme.onErrorContainer
                                )
                                Text(
                                    text = if (isAdmin) {
                                        if (isAmharic) "አድሚን" else "Full Access"
                                    } else if (canEditAccount) {
                                        if (isAmharic) "ፈቃድ ON" else "Edit ON"
                                    } else {
                                        if (isAmharic) "ፈቃድ OFF" else "Edit OFF"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (canEditAccount) EmeraldSuccess else MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. Account Details & Password Form Card
        item {
            Card(
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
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
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (isAdmin) Icons.Default.AdminPanelSettings else Icons.Default.ManageAccounts,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = if (isAmharic) "የመለያ ዝርዝሮች እና ፓስዎርድ" else "Account Details & Password",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Surface(
                            color = if (hasSavedPassword) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = if (hasSavedPassword) {
                                    if (isAmharic) "ፓስዎርድ ተቀምጧል ✓" else "Password Set ✓"
                                } else {
                                    if (isAmharic) "ፓስዎርድ የለም" else "No Password Set"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (hasSavedPassword) EmeraldSuccess else MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    if (worker != null && !isAdmin) {
                        Surface(
                            color = if (canEditAccount) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                            } else {
                                MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("profile_permission_banner")
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (canEditAccount) Icons.Default.CheckCircle else Icons.Default.Lock,
                                    contentDescription = null,
                                    tint = if (canEditAccount) EmeraldSuccess else MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = if (canEditAccount) {
                                        if (isAmharic) {
                                            "የመረጃ መቀየር ፈቃድ ON ነው። ስምዎን፣ ኢሜይልዎን፣ ዩዘርኔምዎን፣ ስልክዎን እና ፓስዎርድዎን መቀየር ይችላሉ።"
                                        } else {
                                            "Profile edit permission is ON. You can update your display name, email, username, phone, and password."
                                        }
                                    } else {
                                        if (isAmharic) {
                                            "የመረጃ መቀየር ፈቃድ በአድሚን OFF ተደርጓል። ለመቀየር አድሚን እንዲያበራልዎ ይጠይቁ።"
                                        } else {
                                            "Profile editing is turned OFF by Admin. Ask your Admin to enable 'Edit Own Profile & Settings'."
                                        }
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (canEditAccount) MaterialTheme.colorScheme.onPrimaryContainer
                                    else MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    } else if (worker == null) {
                        Text(
                            text = if (hasSavedPassword) {
                                if (isAmharic) {
                                    "የአድሚን ፓስዎርድዎ ተቀምጧል። ለመቀየር ከታች አዲስ ፓስዎርድ ያስገቡ (ወይም ነባሩን ለመጠበቅ ባዶ ይተዉ)።"
                                } else {
                                    "Your Admin Password is saved & active. Enter a new password below to change it, or leave blank to keep your current password."
                                }
                            } else {
                                if (isAmharic) {
                                    "የአድሚን ፓስዎርድ ገና አላስገቡም! ከታች ፓስዎርድ ጽፈው 'ለውጦችን አስቀምጥ' ይጫኑ።"
                                } else {
                                    "You haven't set an Admin Password yet! Enter a password below and tap 'Save Profile & Password'."
                                }
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (hasSavedPassword) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error
                        )
                    }

                    if (justSavedNotice) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.CheckCircle, null, tint = EmeraldSuccess, modifier = Modifier.size(18.dp))
                                Text(
                                    text = if (isAmharic) "መገለጫ እና ፓስዎርድ በተሳካ ሁኔታ ተቀምጧል!" else "Profile & password saved successfully!",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = displayName,
                        onValueChange = { displayName = it; justSavedNotice = false },
                        label = { Text(if (isAmharic) "መጠሪያ ስም (Display Name)" else "Display Name") },
                        enabled = canEditAccount && !isBusy,
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("profile_settings_display_name")
                    )

                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it; justSavedNotice = false },
                        label = { Text(if (isAmharic) "ኢሜይል (Email)" else "Email") },
                        enabled = canEditAccount && !isBusy,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("profile_settings_email")
                    )

                    if (worker != null) {
                        OutlinedTextField(
                            value = username,
                            onValueChange = { username = it.trim(); justSavedNotice = false },
                            label = { Text(if (isAmharic) "ዩዘርኔም (Username)" else "Username") },
                            enabled = canEditAccount && !isBusy,
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("profile_settings_username")
                        )
                    }

                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = it; justSavedNotice = false },
                        label = { Text(if (isAmharic) "ስልክ ቁጥር (አማራጭ)" else "Phone Number (Optional)") },
                        enabled = canEditAccount && !isBusy,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("profile_settings_phone")
                    )

                    OutlinedTextField(
                        value = newPassword,
                        onValueChange = { newPassword = it; justSavedNotice = false },
                        label = {
                            Text(
                                if (worker == null) {
                                    if (hasSavedPassword) {
                                        if (isAmharic) "አዲስ የአድሚን ፓስዎርድ (ባዶ ይተዉ ለመጠበቅ)"
                                        else "New Admin Password (blank to keep current)"
                                    } else {
                                        if (isAmharic) "የአድሚን ፓስዎርድ ያስገቡ (ቢያንስ 4 ፊደል/ቁጥር)"
                                        else "Create Admin Password (min 4 characters)"
                                    }
                                } else {
                                    if (isAmharic) "አዲስ ፓስዎርድ (ባዶ ይተዉ ለመጠበቅ)"
                                    else "New Password (leave blank to keep)"
                                }
                            )
                        },
                        enabled = canEditAccount && !isBusy,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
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
                        isError = !passwordValid,
                        supportingText = if (!passwordValid) {
                            { Text(if (isAmharic) "ቢያንስ 4 ፊደል ወይም ቁጥር ያስገቡ" else "Must be at least 4 characters") }
                        } else null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("profile_settings_password")
                    )

                    Button(
                        onClick = {
                            if (worker == null) {
                                onSaveAdminProfile(
                                    displayName.ifBlank { initialName },
                                    email.trim().takeIf { it.isNotBlank() },
                                    phone.trim().takeIf { it.isNotBlank() },
                                    newPassword.takeIf { it.isNotBlank() }
                                ) {
                                    newPassword = ""
                                    justSavedNotice = true
                                }
                            } else {
                                onSaveWorkerProfile(
                                    worker,
                                    displayName.ifBlank { worker.fullName },
                                    username.ifBlank { worker.username },
                                    email.trim().takeIf { it.isNotBlank() },
                                    phone.trim().takeIf { it.isNotBlank() },
                                    newPassword.takeIf { it.isNotBlank() }
                                ) {
                                    newPassword = ""
                                    justSavedNotice = true
                                }
                            }
                        },
                        enabled = canEditAccount && !isBusy && displayName.isNotBlank() && passwordValid,
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("save_profile_settings_button")
                    ) {
                        Text(
                            if (canEditAccount) {
                                if (isAmharic) "መገለጫ እና ፓስዎርድ አስቀምጥ" else "Save Profile & Password"
                            } else {
                                if (isAmharic) "በአድሚን ተቆልፏል" else "Locked by Admin Permissions"
                            }
                        )
                    }
                }
            }
        }

        // 3. Auto-Logout & Session Lock Card
        item {
            Card(
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.Timer, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(
                            text = if (isAmharic) "አውቶማቲክ መቆለፊያ (Auto-Lock / Logout)" else "Auto-Lock & Auto-Logout",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Text(
                        text = if (isAmharic) {
                            "ስልኩን ረስተው ቢተዉትም ሆነ ቢዘጉት ህጻናትና ሌሎች ሰዎች እንዳይገቡ አፑ ከተመረጠው ደቂቃ በኋላ በራሱ ወደ መግቢያ (Password) ይቆለፋል።"
                        } else {
                            "Protects your shop if you leave the phone unattended: automatically locks back to the Email/Password screen after inactivity."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SessionPreferenceStore.AUTO_LOGOUT_OPTIONS_MINUTES.forEach { minutes ->
                            FilterChip(
                                selected = autoLogoutMinutes == minutes,
                                onClick = { onSetAutoLogoutMinutes(minutes) },
                                label = {
                                    Text(SessionPreferenceStore.formatAutoLogoutOption(minutes, isAmharic))
                                },
                                modifier = Modifier.testTag("auto_logout_option_$minutes")
                            )
                        }
                    }
                    HorizontalDivider()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 52.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSetLockOnScreenOff(!lockOnScreenOff) }
                            .padding(horizontal = 4.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f).padding(end = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = if (isAmharic) "ስክሪን ሲጠፋ ወዲያው ቆልፍ" else "Lock Immediately on Screen Off",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = if (isAmharic) {
                                    "የስልኩ ስክሪን ሲጠፋ (Power ሲነካ ወይም ሲተኛ) አፑን ወዲያው ይቆልፋል"
                                } else {
                                    "Instantly locks the app when the phone screen turns off"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = lockOnScreenOff,
                            onCheckedChange = onSetLockOnScreenOff,
                            modifier = Modifier.testTag("lock_on_screen_off_switch")
                        )
                    }
                    HorizontalDivider()
                    OutlinedButton(
                        onClick = onLockToLoginScreen,
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("lock_to_login_screen_button")
                    ) {
                        Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(8.dp))
                        Text(
                            if (isAmharic) "አሁን ቆልፍ / ወደ መግቢያ (Login Screen) ውጣ"
                            else "Lock Now / Logout to Login Screen"
                        )
                    }
                }
            }
        }

        // 4. Accessibility & Display Preferences Card (Always accessible)
        item {
            Card(
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = if (isAmharic) "ተደራሽነት እና እይታ (Display)" else "Accessibility & Display",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 52.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onToggleTheme() }
                            .padding(horizontal = 8.dp, vertical = 6.dp),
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
                            Column {
                                Text(
                                    text = if (isAmharic) "ጨለማ / ብርሃን ሞድ (Theme)" else "Dark Mode",
                                    style = MaterialTheme.typography.bodyLarge
                                )
                                Text(
                                    text = if (isDarkTheme) {
                                        if (isAmharic) "ጨለማ ሞድ በርቷል" else "High-contrast dark theme active"
                                    } else {
                                        if (isAmharic) "ብርሃን ሞድ በርቷል" else "Daylight theme active"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = isDarkTheme,
                            onCheckedChange = { onToggleTheme() },
                            modifier = Modifier.testTag("profile_theme_switch")
                        )
                    }

                    HorizontalDivider(modifier = Modifier.padding(horizontal = 4.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 52.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onToggleLanguage() }
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f).padding(end = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Translate,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column {
                                Text(
                                    text = if (isAmharic) "ቋንቋ (አማርኛ / English)" else "App Language (አማርኛ)",
                                    style = MaterialTheme.typography.bodyLarge
                                )
                                Text(
                                    text = if (isAmharic) "አማርኛ ተመርጧል" else "English active — switch to Amharic",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = isAmharic,
                            onCheckedChange = { onToggleLanguage() },
                            modifier = Modifier.testTag("profile_language_switch")
                        )
                    }
                }
            }
        }

        // 5. Admin Workers List, Co-Admin Privileges & Quick Permissions Directly Inside Settings
        if (isAdmin) {
            if (isPrimaryOwner) {
                item {
                    CoAdminManagementCard(
                        shop = shop,
                        workers = workers,
                        isAmharic = isAmharic,
                        isBusy = isBusy,
                        onAddAdminClick = {
                            grantAdminError = null
                            showGrantAdminDialog = true
                        }
                    )
                }
            }

            item {
                Card(
                    modifier = Modifier
                        .widthIn(max = 720.dp)
                        .fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isAmharic) "የሰራተኞች ዝርዝር እና ፈቃዶች (${workers.size})" else "Workers List & Permissions (${workers.size})",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (isAmharic) {
                                        "ዝርዝር ለማየት እና አክሰስ ON/OFF ለማድረግ ሰራተኛውን ይንኩ"
                                    } else {
                                        "Tap any worker to view details and toggle ON/OFF permissions"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            OutlinedButton(
                                onClick = onManageWorkers,
                                modifier = Modifier.testTag("profile_manage_workers_button")
                            ) {
                                Icon(Icons.Default.PersonAdd, null, Modifier.size(16.dp))
                                Spacer(Modifier.size(4.dp))
                                Text(if (isAmharic) "+ አዲስ" else "+ Add")
                            }
                        }
                        if (workers.isEmpty()) {
                            Text(
                                text = if (isAmharic) {
                                    "ገና ሰራተኛ አልተመዘገበም። ከላይ '+ አዲስ' በመጫን ይፍጠሩ።"
                                } else {
                                    "No workers yet. Tap '+ Add' above to create a worker account."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 6.dp)
                            )
                        }
                    }
                }
            }

            items(workers, key = { "settings_worker_${it.id}" }) { w ->
                val isExpanded = expandedWorkerId == w.id
                val isAccessOn = w.parsedStatus == AccountStatus.ACTIVE
                val canManageThisWorker = !w.hasAdminAccess || isPrimaryOwner
                val enabledCount = listOf(
                    w.canSell, w.canAddStock, w.canEditStock, w.canAddCredit,
                    w.canIncreaseCredit, w.canRecordPayment, w.canDelete,
                    w.canViewReports, w.canEditProfile
                ).count { it }

                Card(
                    modifier = Modifier
                        .widthIn(max = 720.dp)
                        .fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(enabled = canManageThisWorker) {
                                    expandedWorkerId = if (isExpanded) null else w.id
                                }
                                .padding(vertical = 4.dp)
                                .testTag("settings_worker_row_${w.id}"),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(w.fullName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    if (w.hasAdminAccess) {
                                        Surface(
                                            color = MaterialTheme.colorScheme.primaryContainer,
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Text(
                                                text = if (isAmharic) "አድሚን" else "ADMIN",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = "@${w.username} • ${w.roleTitle}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                val contactLine = listOfNotNull(
                                    w.email?.takeIf { it.isNotBlank() },
                                    w.phone?.takeIf { it.isNotBlank() }
                                ).joinToString(" • ")
                                if (contactLine.isNotBlank()) {
                                    Text(contactLine, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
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
                                    Text(
                                        text = if (isAccessOn) "ON ($enabledCount/9)" else "OFF",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isAccessOn) EmeraldSuccess else MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                                if (canManageThisWorker) {
                                    Icon(
                                        imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                        contentDescription = "Expand worker"
                                    )
                                }
                            }
                        }

                        AnimatedVisibility(visible = isExpanded && canManageThisWorker) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                HorizontalDivider()
                                PermissionSwitchRow(
                                    title = if (isAmharic) "አክሰስ (Account Access)" else "Account Access (ON / OFF)",
                                    subtitle = if (isAccessOn) {
                                        if (isAmharic) "አክሰስ በርቷል" else "Access is ON"
                                    } else {
                                        if (isAmharic) "አክሰስ ተዘግቷል" else "Access is OFF"
                                    },
                                    checked = isAccessOn,
                                    enabled = !isBusy,
                                    testTag = "settings_perm_${w.id}_access",
                                    onCheckedChange = { onToggleWorkerStatus(w) }
                                )
                                if (isPrimaryOwner) {
                                    PermissionSwitchRow(
                                        title = if (isAmharic) "የአድሚን ፕሪቪሌጅ (Admin Privilege)" else "Admin Privilege (Co-Admin)",
                                        subtitle = if (w.hasAdminAccess) {
                                            if (isAmharic) "ሙሉ የአድሚን ፍቃድ አለው" else "Full Admin access, logs & notifications"
                                        } else {
                                            if (isAmharic) "መደበኛ ሰራተኛ" else "Grant full Admin permissions"
                                        },
                                        checked = w.hasAdminAccess,
                                        enabled = !isBusy && isAccessOn,
                                        testTag = "settings_perm_${w.id}_admin",
                                        onCheckedChange = { onSetWorkerAdminAccess(w, it) }
                                    )
                                }
                                PermissionSwitchRow(
                                    title = if (isAmharic) "ሽያጭ (Sell Items)" else "Sell Items (POS)",
                                    subtitle = if (isAmharic) "ሽያጭ መመዝገብ" else "Record sales",
                                    checked = w.canSell,
                                    enabled = !isBusy && isAccessOn,
                                    testTag = "settings_perm_${w.id}_sell",
                                    onCheckedChange = { onUpdateWorkerPermissions(w, w.copy(canSell = it)) }
                                )
                                PermissionSwitchRow(
                                    title = if (isAmharic) "እቃ/ስቶር ማከል (Add Stock)" else "Add Stock & Stores",
                                    subtitle = if (isAmharic) "አዲስ እቃ ወይም ስቶር መጨመር" else "Add stock or stores",
                                    checked = w.canAddStock,
                                    enabled = !isBusy && isAccessOn,
                                    testTag = "settings_perm_${w.id}_add_stock",
                                    onCheckedChange = { onUpdateWorkerPermissions(w, w.copy(canAddStock = it)) }
                                )
                                PermissionSwitchRow(
                                    title = if (isAmharic) "እቃ ማስተካከል (Edit Stock)" else "Edit & Transfer Stock",
                                    subtitle = if (isAmharic) "ብዛት/ዋጋ ማስተካከል" else "Edit items & transfer",
                                    checked = w.canEditStock,
                                    enabled = !isBusy && isAccessOn,
                                    testTag = "settings_perm_${w.id}_edit_stock",
                                    onCheckedChange = { onUpdateWorkerPermissions(w, w.copy(canEditStock = it)) }
                                )
                                PermissionSwitchRow(
                                    title = if (isAmharic) "አዲስ ክሬዲት (Add Credit)" else "Add New Credit",
                                    subtitle = if (isAmharic) "አዲስ ክሬዲት መመዝገብ" else "Create credit entries",
                                    checked = w.canAddCredit,
                                    enabled = !isBusy && isAccessOn,
                                    testTag = "settings_perm_${w.id}_add_credit",
                                    onCheckedChange = { onUpdateWorkerPermissions(w, w.copy(canAddCredit = it)) }
                                )
                                PermissionSwitchRow(
                                    title = if (isAmharic) "ተጨማሪ ክሬዲት (Increase)" else "Increase Credit",
                                    subtitle = if (isAmharic) "ያለ ክሬዲት ላይ መጨመር" else "Add more to credit",
                                    checked = w.canIncreaseCredit,
                                    enabled = !isBusy && isAccessOn,
                                    testTag = "settings_perm_${w.id}_inc_credit",
                                    onCheckedChange = { onUpdateWorkerPermissions(w, w.copy(canIncreaseCredit = it)) }
                                )
                                PermissionSwitchRow(
                                    title = if (isAmharic) "ክፍያ መመዝገብ (Pay)" else "Record Payment",
                                    subtitle = if (isAmharic) "የክሬዲት ክፍያ መመዝገብ" else "Record credit payments",
                                    checked = w.canRecordPayment,
                                    enabled = !isBusy && isAccessOn,
                                    testTag = "settings_perm_${w.id}_pay",
                                    onCheckedChange = { onUpdateWorkerPermissions(w, w.copy(canRecordPayment = it)) }
                                )
                                PermissionSwitchRow(
                                    title = if (isAmharic) "መደለት (Delete)" else "Delete Records",
                                    subtitle = if (isAmharic) "መረጃ መደለት" else "Delete items, sales, credits",
                                    checked = w.canDelete,
                                    enabled = !isBusy && isAccessOn,
                                    testTag = "settings_perm_${w.id}_delete",
                                    onCheckedChange = { onUpdateWorkerPermissions(w, w.copy(canDelete = it)) }
                                )
                                PermissionSwitchRow(
                                    title = if (isAmharic) "ሪፖርት እና ማውረድ (Reports)" else "View Reports & Export",
                                    subtitle = if (isAmharic) "PDF/Excel ማውረድ" else "View reports & export PDF/Excel",
                                    checked = w.canViewReports,
                                    enabled = !isBusy && isAccessOn,
                                    testTag = "settings_perm_${w.id}_reports",
                                    onCheckedChange = { onUpdateWorkerPermissions(w, w.copy(canViewReports = it)) }
                                )
                                PermissionSwitchRow(
                                    title = if (isAmharic) "የራስ መረጃ መቀየር (Settings)" else "Edit Own Profile",
                                    subtitle = if (isAmharic) "ስም/ኢሜይል/ስልክ/ፓስዎርድ መቀየር" else "Change own name, email & password",
                                    checked = w.canEditProfile,
                                    enabled = !isBusy && isAccessOn,
                                    testTag = "settings_perm_${w.id}_profile",
                                    onCheckedChange = { onUpdateWorkerPermissions(w, w.copy(canEditProfile = it)) }
                                )
                                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            onGenerateInvite(w) { code ->
                                                inviteDialogInfo = Triple(w.username, w.email, code)
                                            }
                                        },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Default.Share, null, Modifier.size(16.dp))
                                        Spacer(Modifier.size(6.dp))
                                        Text(if (isAmharic) "Invite አጋራ" else "Share Invite")
                                    }
                                    OutlinedButton(
                                        onClick = { onDeleteWorker(w) },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Default.DeleteOutline, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.size(6.dp))
                                        Text(
                                            text = if (isAmharic) "ሰራተኛ አጥፋ" else "Delete",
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

        // 6. Account & Workspace Actions + Admin Full Data Reset
        item {
            Card(
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = onOpenStaffSwitch,
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                        ) {
                            Icon(Icons.Default.Badge, null, Modifier.size(16.dp))
                            Spacer(Modifier.size(6.dp))
                            Text(if (isAmharic) "መለያ ቀይር" else "Switch Staff")
                        }
                        OutlinedButton(
                            onClick = onOpenJoinShop,
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                        ) {
                            Icon(Icons.Default.GroupAdd, null, Modifier.size(16.dp))
                            Spacer(Modifier.size(6.dp))
                            Text(if (isAmharic) "ሱቅ ተቀላቀል" else "Join Shop")
                        }
                    }

                    if (isPrimaryOwner) {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Default.Warning, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                                    Text(
                                        text = if (isAmharic) "የሱቅ መረጃ ሙሉ ሪሴት (Reset All Data)" else "Reset All Shop Data (Clean Start)",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.error,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Text(
                                    text = if (isAmharic) {
                                        "ከሙከራ በኋላ ትክክለኛ የሱቅ መረጃ ለመጀመር ሁሉንም ሽያጭ፣ ክሬዲት፣ እቃዎች እና ታሪክ ያጸዳል።"
                                    } else {
                                        "Delete all existing Sales, Credits, Inventory Items, Extra Stores, Tasks & Logs so you can start fresh."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Button(
                                    onClick = {
                                        resetIncludeWorkers = false
                                        resetEmail = ""
                                        resetPassword = ""
                                        resetError = null
                                        showResetConfirmDialog = true
                                    },
                                    enabled = !isBusy,
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("reset_all_shop_data_button")
                                ) {
                                    Icon(Icons.Default.DeleteForever, null, Modifier.size(18.dp))
                                    Spacer(Modifier.size(6.dp))
                                    Text(
                                        if (isAmharic) "ሁሉንም የሱቅ መረጃ አጽዳ (Reset)"
                                        else "Reset All Shop Data"
                                    )
                                }
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = onSignOut,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("profile_sign_out_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Logout, null, Modifier.size(18.dp))
                        Spacer(Modifier.size(8.dp))
                        Text(if (isAmharic) "ከ Google መለያ ውጣ (Sign Out)" else "Sign Out Google Account")
                    }
                }
            }
        }
    }

    if (showResetConfirmDialog) {
        AlertDialog(
            onDismissRequest = { if (!isBusy) showResetConfirmDialog = false },
            icon = {
                Icon(Icons.Default.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error)
            },
            title = {
                Text(if (isAmharic) "የአድሚን ማረጋገጫ (Verify Owner)" else "Verify Owner to Reset Shop")
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (isAmharic) {
                            "ይህ እርምጃ ሁሉንም ሽያጮች፣ ክሬዲቶች፣ እቃዎች፣ ተጨማሪ ስቶሮች፣ ስራዎች እና የእንቅስቃሴ ዝርዝሮችን በቋሚነት ይሰርዛል። ለማረጋገጥ ኢሜይልዎን እና የአድሚን ፓስዎርድዎን ያስገቡ፦"
                        } else {
                            "This permanently deletes all Sales, Credits, Inventory Items, Extra Stores, Tasks, Attendance, and Activity Logs across all devices. Enter your Owner Email and Admin Password to confirm:"
                        },
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (resetError != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = resetError!!,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                    OutlinedTextField(
                        value = resetEmail,
                        onValueChange = { resetEmail = it; resetError = null },
                        label = { Text(if (isAmharic) "የባለቤት ኢሜይል (Owner Email)" else "Owner Email") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("reset_confirm_email_input")
                    )
                    OutlinedTextField(
                        value = resetPassword,
                        onValueChange = { resetPassword = it; resetError = null },
                        label = { Text(if (isAmharic) "የአድሚን ፓስዎርድ (Admin Password)" else "Admin Password") },
                        visualTransformation = if (showResetPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        trailingIcon = {
                            IconButton(
                                onClick = { showResetPassword = !showResetPassword },
                                modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            ) {
                                Icon(
                                    imageVector = if (showResetPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = if (showResetPassword) "Hide password" else "Show password"
                                )
                            }
                        },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("reset_confirm_password_input")
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { resetIncludeWorkers = !resetIncludeWorkers }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = resetIncludeWorkers,
                            onCheckedChange = { resetIncludeWorkers = it }
                        )
                        Text(
                            text = if (isAmharic) "የሰራተኞችን አካውንትም አብሮ አጥፋ" else "Also delete all worker accounts",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onVerifyAndResetAllShopData(
                            resetEmail.trim(),
                            resetPassword,
                            resetIncludeWorkers,
                            { err -> resetError = err },
                            {
                                showResetConfirmDialog = false
                                resetEmail = ""
                                resetPassword = ""
                                resetError = null
                            }
                        )
                    },
                    enabled = !isBusy && resetEmail.isNotBlank() && resetPassword.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("confirm_reset_all_data_button")
                ) {
                    Text(if (isAmharic) "አረጋግጥ እና አጽዳ" else "Verify & Reset All")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showResetConfirmDialog = false },
                    enabled = !isBusy
                ) {
                    Text(if (isAmharic) "ተው (Cancel)" else "Cancel")
                }
            }
        )
    }

    if (showGrantAdminDialog) {
        GrantAdminEmailDialog(
            workers = workers,
            isAmharic = isAmharic,
            isBusy = isBusy,
            errorMessage = grantAdminError,
            onClearError = { grantAdminError = null },
            onDismiss = {
                showGrantAdminDialog = false
                grantAdminError = null
            },
            onGrant = { adminEmail, adminName, adminPass ->
                onGrantAdminByEmail(
                    adminEmail,
                    adminName,
                    adminPass,
                    {
                        showGrantAdminDialog = false
                        grantAdminError = null
                    },
                    { err ->
                        grantAdminError = err
                    }
                )
            }
        )
    }

    inviteDialogInfo?.let { (workerUser, workerEmail, code) ->
        AlertDialog(
            onDismissRequest = { inviteDialogInfo = null },
            title = { Text(if (isAmharic) "የሰራተኛ መግቢያ (Unlimited Share)" else "Worker Invite Ready") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        if (isAmharic) {
                            "ይህንን መግቢያ ያለገደብ ለሰራተኛው ማጋራት ይችላሉ (ስልክ ቢቀይሩም እንደገና መግባት ይችላሉ)፦"
                        } else {
                            "You can share this invite unlimited times (works even if your worker changes phones):"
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
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = { inviteDialogInfo = null }) { Text(if (isAmharic) "ጨርስ" else "Done") }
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
                    Text(if (isAmharic) "አጋራ" else "Share")
                }
            }
        )
    }
}
