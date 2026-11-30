package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.GroupAdd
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
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.ui.unit.dp
import com.example.data.Shop
import com.example.data.StaffSession
import com.example.data.WorkerAccount
import com.example.ui.theme.MonoFontFamily
import com.example.util.EthDate
import com.example.util.EthiopianCalendar

@Composable
fun SummaryMetricCard(
    label: String,
    value: String,
    subtitle: String? = null,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = MonoFontFamily,
                    fontWeight = FontWeight.Bold
                ),
                color = accentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EthiopianDatePickerDialog(
    title: String,
    initialDate: EthDate,
    isAmharic: Boolean,
    onDismiss: () -> Unit,
    onDateSelected: (EthDate) -> Unit
) {
    var year by remember { mutableIntStateOf(initialDate.year) }
    var month by remember { mutableIntStateOf(initialDate.month) }
    var day by remember { mutableIntStateOf(initialDate.day) }
    var monthExpanded by remember { mutableStateOf(false) }

    val maxDay = EthiopianCalendar.daysInMonth(year, month)
    if (day > maxDay) day = maxDay

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(title, style = MaterialTheme.typography.titleLarge)
                Text(
                    text = EthiopianCalendar.formatDate(EthDate(year, month, day), isAmharic),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // Year selector + Today quick jump
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { year -= 1 }) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous Year")
                    }
                    Text(
                        text = if (isAmharic) "$year ዓ.ም" else "$year EC",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = {
                            val t = EthiopianCalendar.today()
                            year = t.year
                            month = t.month
                            day = t.day
                        }) {
                            Text(if (isAmharic) "ዛሬ" else "Today")
                        }
                        IconButton(onClick = { year += 1 }) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next Year")
                        }
                    }
                }

                // Month dropdown (1..13)
                ExposedDropdownMenuBox(
                    expanded = monthExpanded,
                    onExpandedChange = { monthExpanded = it }
                ) {
                    OutlinedTextField(
                        value = "${month}. ${EthiopianCalendar.monthName(month, isAmharic)}",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text(if (isAmharic) "ወር (Month)" else "Ethiopian Month") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = monthExpanded) },
                        modifier = Modifier
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable, enabled = true)
                            .fillMaxWidth()
                    )
                    ExposedDropdownMenu(
                        expanded = monthExpanded,
                        onDismissRequest = { monthExpanded = false }
                    ) {
                        (1..13).forEach { m ->
                            DropdownMenuItem(
                                text = { Text("$m. ${EthiopianCalendar.monthName(m, isAmharic)}") },
                                onClick = {
                                    month = m
                                    monthExpanded = false
                                }
                            )
                        }
                    }
                }

                // Day grid
                val days = (1..maxDay).toList()
                LazyVerticalGrid(
                    columns = GridCells.Fixed(7),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(190.dp),
                    contentPadding = PaddingValues(2.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(days) { d ->
                        val selected = d == day
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    if (selected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.surfaceVariant
                                )
                                .clickable { day = d },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = d.toString(),
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onDateSelected(EthDate(year, month, day)) },
                modifier = Modifier.testTag("confirm_ec_date_button")
            ) {
                Text(if (isAmharic) "ምረጥ" else "Select")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isAmharic) "ዝጋ" else "Cancel")
            }
        }
    )
}

@Composable
fun StaffSwitchDialog(
    shop: Shop?,
    currentSession: StaffSession,
    workers: List<WorkerAccount>,
    isAmharic: Boolean,
    onDismiss: () -> Unit,
    onSwitchAdmin: (String) -> Boolean,
    onSwitchWorker: (String, String) -> Boolean,
    onOpenJoinShop: () -> Unit = {}
) {
    var modeAdmin by remember { mutableStateOf(!currentSession.isAdminSession) }
    var adminPassword by remember { mutableStateOf("") }
    var showAdminPassword by remember { mutableStateOf(false) }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showWorkerPassword by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (isAmharic) "መለያ ቀይር (Admin / Worker)" else "Switch Staff Account")
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = modeAdmin,
                        onClick = { modeAdmin = true },
                        label = { Text(if (isAmharic) "አድሚን" else "Admin") },
                        leadingIcon = { Icon(Icons.Default.AdminPanelSettings, null, Modifier.size(16.dp)) }
                    )
                    FilterChip(
                        selected = !modeAdmin,
                        onClick = { modeAdmin = false },
                        label = { Text(if (isAmharic) "ሰራተኛ" else "Worker") },
                        leadingIcon = { Icon(Icons.Default.Badge, null, Modifier.size(16.dp)) }
                    )
                }

                if (modeAdmin) {
                    val hasPassword = !shop?.adminPinHash.isNullOrBlank()
                    if (hasPassword) {
                        OutlinedTextField(
                            value = adminPassword,
                            onValueChange = { adminPassword = it },
                            label = { Text(if (isAmharic) "የአድሚን ፓስዎርድ (Admin Password)" else "Admin Password") },
                            visualTransformation = if (showAdminPassword) VisualTransformation.None else PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            trailingIcon = {
                                IconButton(
                                    onClick = { showAdminPassword = !showAdminPassword },
                                    modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                ) {
                                    Icon(
                                        imageVector = if (showAdminPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                        contentDescription = if (showAdminPassword) "Hide password" else "Show password"
                                    )
                                }
                            },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        Text(
                            text = if (isAmharic) {
                                "ወደ አድሚን መለያ ይመለሱ (በ Profile Settings ውስጥ የአድሚን ፓስዎርድ ማስቀመጥ ይችላሉ)።"
                            } else {
                                "Switch back to Shop Owner Admin session (you can set an Admin Password in Profile Settings)."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    if (workers.isEmpty()) {
                        Text(
                            text = if (isAmharic) "ገና ሰራተኛ አልተመዘገበም። በ Team ትር ላይ ያክሉ።" else "No worker accounts yet. Add workers in Activity -> Team first.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                    } else {
                        OutlinedTextField(
                            value = username,
                            onValueChange = { username = it },
                            label = { Text(if (isAmharic) "ስም፣ ኢሜይል ወይም Username" else "Name, Email or Username") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = { Text(if (isAmharic) "የይለፍ ቃል (Password)" else "Worker Password") },
                            visualTransformation = if (showWorkerPassword) VisualTransformation.None else PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            trailingIcon = {
                                IconButton(
                                    onClick = { showWorkerPassword = !showWorkerPassword },
                                    modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                ) {
                                    Icon(
                                        imageVector = if (showWorkerPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                        contentDescription = if (showWorkerPassword) "Hide password" else "Show password"
                                    )
                                }
                            },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onOpenJoinShop()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.GroupAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (isAmharic) "በኢሜይል ወይም Invite Code ሱቅ ይቀላቀሉ"
                        else "Join Boss's Shop (Email / Invite)"
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val ok = if (modeAdmin) {
                        onSwitchAdmin(adminPassword)
                    } else {
                        onSwitchWorker(username, password)
                    }
                    if (ok) onDismiss()
                },
                enabled = modeAdmin || (username.isNotBlank() && password.isNotBlank())
            ) {
                Text(if (isAmharic) "ግባ" else "Log In")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isAmharic) "ዝጋ" else "Cancel")
            }
        }
    )
}

@Composable
fun JoinShopDialog(
    isAmharic: Boolean,
    isBusy: Boolean,
    defaultEmail: String = "",
    onDismiss: () -> Unit,
    onJoin: (inviteCode: String, emailOrUsername: String, password: String) -> Unit
) {
    var useInviteCode by remember { mutableStateOf(false) }
    var inviteCode by remember { mutableStateOf("") }
    var emailOrUsername by remember(defaultEmail) { mutableStateOf(defaultEmail) }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isAmharic) "የአድሚን ሱቅ ይቀላቀሉ" else "Join Shop Online") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (isAmharic) {
                        "አድሚን የሰጠዎትን ኢሜይል እና ፓስዎርድ ያስገቡ (ወይም Invite Code ይጠቀሙ)። በዓለም ዙሪያ በኢንተርኔት ይገናኛሉ።"
                    } else {
                        "Enter the Email & Password your Admin created for you (or switch to Invite Code). Works anywhere online."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !useInviteCode,
                        onClick = { useInviteCode = false },
                        label = { Text(if (isAmharic) "በኢሜይል እና ፓስዎርድ" else "Email & Password") }
                    )
                    FilterChip(
                        selected = useInviteCode,
                        onClick = { useInviteCode = true },
                        label = { Text(if (isAmharic) "Invite Code አለኝ" else "Use Invite Code") }
                    )
                }
                if (useInviteCode) {
                    OutlinedTextField(
                        value = inviteCode,
                        onValueChange = { inviteCode = it.uppercase() },
                        label = { Text("Invite Code") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                OutlinedTextField(
                    value = emailOrUsername,
                    onValueChange = { emailOrUsername = it },
                    label = {
                        Text(
                            if (useInviteCode) {
                                if (isAmharic) "ኢሜይል ወይም Username" else "Worker Email or Username"
                            } else {
                                if (isAmharic) "የሰራተኛ ኢሜይል" else "Worker Email"
                            }
                        )
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text(if (isAmharic) "ፓስዎርድ" else "Worker Password") },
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
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val codeToSend = if (useInviteCode) inviteCode.trim() else ""
                    onJoin(codeToSend, emailOrUsername.trim(), password)
                },
                enabled = !isBusy && emailOrUsername.isNotBlank() && password.isNotBlank() && (!useInviteCode || inviteCode.isNotBlank())
            ) {
                Text(if (isAmharic) "ተቀላቀል" else "Join Shop")
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) {
                Text(if (isAmharic) "ዝጋ" else "Cancel")
            }
        }
    )
}
