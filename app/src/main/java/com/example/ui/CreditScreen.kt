package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TableView
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.example.data.CreditDirection
import com.example.data.CreditRecord
import com.example.data.CreditStatus
import com.example.data.Shop
import com.example.data.StaffSession
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.MonoFontFamily
import com.example.util.AppLabels
import com.example.util.EthiopianCalendar
import com.example.util.ExportResult
import com.example.util.ReportExporter
import com.example.util.formatEtb

private data class NewCreditRequest(
    val direction: CreditDirection,
    val initialPersonName: String = ""
)

@Composable
fun CreditScreen(
    shop: Shop,
    credits: List<CreditRecord>,
    staffSession: StaffSession,
    labels: AppLabels,
    isBusy: Boolean,
    onAddCredit: (
        direction: CreditDirection,
        personName: String,
        itemName: String,
        qty: Long,
        totalAmount: Double,
        paidAmount: Double,
        notes: String?,
        creditEpochMillis: Long,
        onDone: () -> Unit
    ) -> Unit,
    onRecordPayment: (CreditRecord, Double, onDone: () -> Unit) -> Unit,
    onAddMoreCredit: (CreditRecord, Long, Double, String?, onDone: () -> Unit) -> Unit,
    onDeleteCredit: (CreditRecord) -> Unit,
    onExportDone: (ExportResult) -> Unit,
    onExportError: (String) -> Unit
) {
    val context = LocalContext.current
    var selectedDirection by remember { mutableStateOf(CreditDirection.GIVEN) }
    var searchPerson by remember { mutableStateOf("") }
    var newCreditRequest by remember { mutableStateOf<NewCreditRequest?>(null) }
    var creditToPay by remember { mutableStateOf<CreditRecord?>(null) }
    var creditToAddMore by remember { mutableStateOf<CreditRecord?>(null) }
    var expandedPersonKey by remember { mutableStateOf<String?>(null) }

    val filtered = remember(credits, selectedDirection, searchPerson) {
        val q = searchPerson.trim().lowercase()
        credits.filter {
            it.parsedDirection == selectedDirection &&
                (q.isEmpty() || it.personName.lowercase().contains(q) || it.itemName.lowercase().contains(q))
        }.sortedByDescending { it.creditEpochMillis }
    }

    // Group case-insensitively by personName so additional credits for the same person always combine cleanly
    val groupedByPerson = remember(filtered) {
        filtered.groupBy { it.personName.trim().lowercase() }
            .entries
            .sortedByDescending { entry -> entry.value.sumOf { it.remainingAmount } }
    }

    val totalAmount = remember(filtered) { filtered.sumOf { it.totalAmount } }
    val totalPaid = remember(filtered) { filtered.sumOf { it.paidAmount } }
    val totalNotPaid = remember(filtered) { filtered.sumOf { it.remainingAmount } }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Action buttons stacked cleanly: New Credit I Given, then New Credit I Received below it
        item {
            Card(
                modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (staffSession.canAddCredit) {
                        Button(
                            onClick = { newCreditRequest = NewCreditRequest(CreditDirection.GIVEN) },
                            enabled = !isBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("new_credit_given_button")
                        ) {
                            Icon(Icons.Default.Add, null, Modifier.size(18.dp))
                            Spacer(Modifier.size(6.dp))
                            Text(labels.newCreditGiven)
                        }

                        OutlinedButton(
                            onClick = { newCreditRequest = NewCreditRequest(CreditDirection.RECEIVED) },
                            enabled = !isBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("new_credit_received_button")
                        ) {
                            Icon(Icons.Default.Add, null, Modifier.size(18.dp))
                            Spacer(Modifier.size(6.dp))
                            Text(labels.newCreditReceived)
                        }

                        HorizontalDivider()
                    } else if (!staffSession.canIncreaseCredit && !staffSession.canRecordPayment && !staffSession.canDelete) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = if (labels.isAmharic) {
                                    "ክሬዲት ማየት ብቻ — ማከል፣ መጨመር፣ ክፍያ እና መደለት በአድሚን ተዘግቷል።"
                                } else {
                                    "View-only access — Adding, increasing, paying, and deleting credits are disabled by Admin."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    // List Filter Tabs: Credit I Given vs Credit I Received
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = selectedDirection == CreditDirection.GIVEN,
                            onClick = {
                                selectedDirection = CreditDirection.GIVEN
                                expandedPersonKey = null
                            },
                            label = { Text(labels.creditGiven) },
                            modifier = Modifier.weight(1f)
                        )
                        FilterChip(
                            selected = selectedDirection == CreditDirection.RECEIVED,
                            onClick = {
                                selectedDirection = CreditDirection.RECEIVED
                                expandedPersonKey = null
                            },
                            label = { Text(labels.creditReceived) },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Search Bar by Person Name (e.g. Tolosa, Chala)
                    OutlinedTextField(
                        value = searchPerson,
                        onValueChange = { searchPerson = it },
                        placeholder = { Text(labels.searchPersonHint) },
                        leadingIcon = { Icon(Icons.Default.Search, null) },
                        trailingIcon = {
                            if (searchPerson.isNotEmpty()) {
                                IconButton(onClick = { searchPerson = "" }) {
                                    Icon(Icons.Default.Clear, "Clear")
                                }
                            }
                        },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("credit_search_input")
                    )
                }
            }
        }

        // Totals Bar
        item {
            Row(
                modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SummaryMetricCard(
                    label = if (labels.isAmharic) "ጠቅላላ" else "Total",
                    value = formatEtb(totalAmount, labels.isAmharic),
                    modifier = Modifier.weight(1f)
                )
                SummaryMetricCard(
                    label = labels.paid,
                    value = formatEtb(totalPaid, labels.isAmharic),
                    accentColor = EmeraldSuccess,
                    modifier = Modifier.weight(1f)
                )
                SummaryMetricCard(
                    label = labels.notPaid,
                    value = formatEtb(totalNotPaid, labels.isAmharic),
                    accentColor = MaterialTheme.colorScheme.error,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        if (groupedByPerson.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Text(
                        text = if (labels.isAmharic) "ምንም የክሬዲት መዝገብ አልተገኘም።"
                        else "No credit records match your filter.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(20.dp)
                    )
                }
            }
        } else {
            items(groupedByPerson, key = { it.key }) { (personKey, records) ->
                val displayPerson = records.first().personName.trim()
                val pTotal = records.sumOf { it.totalAmount }
                val pPaid = records.sumOf { it.paidAmount }
                val pRemaining = records.sumOf { it.remainingAmount }
                val isExpanded = expandedPersonKey == personKey || groupedByPerson.size == 1

                Card(
                    modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    expandedPersonKey = if (expandedPersonKey == personKey) null else personKey
                                },
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = displayPerson,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f)
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Surface(
                                        color = if (pRemaining <= 0.0) MaterialTheme.colorScheme.primaryContainer
                                        else MaterialTheme.colorScheme.errorContainer,
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Text(
                                            text = if (pRemaining <= 0.0) labels.paid
                                            else "${labels.notPaid}: ${formatEtb(pRemaining)}",
                                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                                            color = if (pRemaining <= 0.0) MaterialTheme.colorScheme.onPrimaryContainer
                                            else MaterialTheme.colorScheme.onErrorContainer,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                    Icon(
                                        imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                        contentDescription = "Expand"
                                    )
                                }
                            }
                            Text(
                                text = if (labels.isAmharic) {
                                    "${records.size} እቃ(ዎች)  •  ጠቅላላ: ${formatEtb(pTotal)}  •  የተከፈለ: ${formatEtb(pPaid)}"
                                } else {
                                    "${records.size} item(s)  •  Total: ${formatEtb(pTotal)}  •  Paid: ${formatEtb(pPaid)}"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        AnimatedVisibility(visible = isExpanded) {
                            Column(
                                modifier = Modifier.padding(top = 4.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                HorizontalDivider()
                                records.forEach { rec ->
                                    Surface(
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = "${rec.quantity} × ${rec.itemName}",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                if (staffSession.canDelete) {
                                                    IconButton(
                                                        onClick = { onDeleteCredit(rec) },
                                                        modifier = Modifier.size(36.dp)
                                                    ) {
                                                        Icon(
                                                            Icons.Default.DeleteOutline,
                                                            contentDescription = "Delete credit",
                                                            tint = MaterialTheme.colorScheme.error,
                                                            modifier = Modifier.size(20.dp)
                                                        )
                                                    }
                                                }
                                            }
                                            Text(
                                                text = if (labels.isAmharic) {
                                                    "መጠን: ${formatEtb(rec.totalAmount)}  •  የተከፈለ: ${formatEtb(rec.paidAmount)}  •  ቀሪ: ${formatEtb(rec.remainingAmount)}"
                                                } else {
                                                    "Amount: ${formatEtb(rec.totalAmount)}  •  Paid: ${formatEtb(rec.paidAmount)}  •  Bal: ${formatEtb(rec.remainingAmount)}"
                                                },
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            rec.notes?.takeIf { it.isNotBlank() }?.let { note ->
                                                Text(
                                                    text = note,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Text(
                                                text = EthiopianCalendar.formatDateTimeWithSeconds(rec.creditEpochMillis, labels.isAmharic),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            val showPayBtn = staffSession.canRecordPayment && rec.parsedStatus != CreditStatus.PAID
                                            if (staffSession.canIncreaseCredit || showPayBtn) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(top = 4.dp),
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    if (staffSession.canIncreaseCredit) {
                                                        OutlinedButton(
                                                            onClick = { creditToAddMore = rec },
                                                            enabled = !isBusy,
                                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                                            modifier = Modifier
                                                                .weight(1f)
                                                                .testTag("add_more_credit_${rec.id}")
                                                        ) {
                                                            Icon(Icons.Default.AddCircleOutline, null, Modifier.size(16.dp))
                                                            Spacer(Modifier.size(6.dp))
                                                            Text(
                                                                text = if (labels.isAmharic) "ተጨማሪ ጨምር" else "Add More",
                                                                style = MaterialTheme.typography.labelLarge
                                                            )
                                                        }
                                                    }
                                                    if (showPayBtn) {
                                                        Button(
                                                            onClick = { creditToPay = rec },
                                                            enabled = !isBusy,
                                                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldSuccess),
                                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                                            modifier = Modifier
                                                                .weight(1f)
                                                                .testTag("pay_credit_${rec.id}")
                                                        ) {
                                                            Icon(Icons.Default.Payments, null, Modifier.size(16.dp))
                                                            Spacer(Modifier.size(6.dp))
                                                            Text(
                                                                text = if (labels.isAmharic) "ክፈል" else "Pay",
                                                                style = MaterialTheme.typography.labelLarge
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                if (staffSession.canAddCredit) {
                                    OutlinedButton(
                                        onClick = {
                                            newCreditRequest = NewCreditRequest(
                                                direction = selectedDirection,
                                                initialPersonName = displayPerson
                                            )
                                        },
                                        enabled = !isBusy,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("add_item_for_person_$personKey")
                                    ) {
                                        Icon(Icons.Default.Add, null, Modifier.size(18.dp))
                                        Spacer(Modifier.size(6.dp))
                                        Text(
                                            if (labels.isAmharic) "ለ $displayPerson ሌላ እቃ/ክሬዲት ጨምር"
                                            else "Add Another Item for $displayPerson"
                                        )
                                    }
                                }

                                // Individual Customer / Supplier PDF & Excel Download inside their card
                                if (staffSession.isAdminSession || staffSession.canViewReports) {
                                    val dirTitle = if (selectedDirection == CreditDirection.GIVEN) "Credit I Given" else "Credit I Received"
                                    val dirPrefix = if (selectedDirection == CreditDirection.GIVEN) "Credit_Given" else "Credit_Received"
                                    val periodText = EthiopianCalendar.formatDate(EthiopianCalendar.today(), labels.isAmharic)
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = {
                                                ReportExporter.exportPdfReport(
                                                    context = context,
                                                    shopName = shop.name,
                                                    reportTitle = "$dirTitle - $displayPerson",
                                                    periodLabel = periodText,
                                                    credits = records,
                                                    sales = emptyList(),
                                                    includeSalesSummary = false,
                                                    isAmharic = labels.isAmharic,
                                                    filePrefix = "${dirPrefix}_$displayPerson"
                                                ).fold(
                                                    onSuccess = { onExportDone(it) },
                                                    onFailure = { onExportError(it.localizedMessage ?: "PDF export failed") }
                                                )
                                            },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("export_person_pdf_$personKey")
                                        ) {
                                            Icon(Icons.Default.PictureAsPdf, null, Modifier.size(16.dp))
                                            Spacer(Modifier.size(6.dp))
                                            Text(
                                                text = if (labels.isAmharic) "ወደ PDF አውርድ" else "Export PDF",
                                                maxLines = 1
                                            )
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                ReportExporter.exportExcelCsvReport(
                                                    context = context,
                                                    shopName = shop.name,
                                                    reportTitle = "$dirTitle - $displayPerson",
                                                    periodLabel = periodText,
                                                    credits = records,
                                                    sales = emptyList(),
                                                    includeSalesSummary = false,
                                                    filePrefix = "${dirPrefix}_$displayPerson"
                                                ).fold(
                                                    onSuccess = { onExportDone(it) },
                                                    onFailure = { onExportError(it.localizedMessage ?: "Excel export failed") }
                                                )
                                            },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("export_person_excel_$personKey")
                                        ) {
                                            Icon(Icons.Default.TableView, null, Modifier.size(16.dp))
                                            Spacer(Modifier.size(6.dp))
                                            Text(
                                                text = if (labels.isAmharic) "ወደ Excel አውርድ" else "Export Excel",
                                                maxLines = 1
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

    newCreditRequest?.let { req ->
        val existingPeopleForDir = remember(credits, req.direction) {
            credits.filter { it.parsedDirection == req.direction }
                .map { it.personName.trim() }
                .filter { it.isNotEmpty() }
                .distinctBy { it.lowercase() }
        }
        NewCreditDialog(
            direction = req.direction,
            initialPersonName = req.initialPersonName,
            existingPeople = existingPeopleForDir,
            isAmharic = labels.isAmharic,
            isBusy = isBusy,
            onDismiss = { newCreditRequest = null },
            onSave = { person, item, qty, total, paid, notes, epochMillis ->
                onAddCredit(req.direction, person, item, qty, total, paid, notes, epochMillis) {
                    newCreditRequest = null
                    selectedDirection = req.direction
                    expandedPersonKey = person.trim().lowercase()
                }
            }
        )
    }

    creditToAddMore?.let { rec ->
        AddMoreCreditDialog(
            credit = rec,
            isAmharic = labels.isAmharic,
            isBusy = isBusy,
            onDismiss = { creditToAddMore = null },
            onConfirm = { addQty, addAmount, note ->
                onAddMoreCredit(rec, addQty, addAmount, note) {
                    creditToAddMore = null
                }
            }
        )
    }

    creditToPay?.let { rec ->
        RecordCreditPaymentDialog(
            credit = rec,
            isAmharic = labels.isAmharic,
            isBusy = isBusy,
            onDismiss = { creditToPay = null },
            onPay = { amt ->
                onRecordPayment(rec, amt) { creditToPay = null }
            }
        )
    }
}

@Composable
private fun NewCreditDialog(
    direction: CreditDirection,
    initialPersonName: String,
    existingPeople: List<String>,
    isAmharic: Boolean,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (person: String, item: String, qty: Long, total: Double, paid: Double, notes: String?, creditEpochMillis: Long) -> Unit
) {
    var person by remember(initialPersonName) { mutableStateOf(initialPersonName) }
    var item by remember { mutableStateOf("") }
    var qtyText by remember { mutableStateOf("1") }
    var totalText by remember { mutableStateOf("") }
    var paidText by remember { mutableStateOf("0") }
    var notes by remember { mutableStateOf("") }
    val todayEc = remember { EthiopianCalendar.today() }
    var selectedEcDate by remember { mutableStateOf(todayEc) }
    var showDatePicker by remember { mutableStateOf(false) }

    val qty = qtyText.toLongOrNull() ?: 0L
    val total = totalText.toDoubleOrNull() ?: -1.0
    val paid = paidText.toDoubleOrNull() ?: 0.0
    val valid = !isBusy && person.isNotBlank() && item.isNotBlank() && qty >= 1 && total >= 0 && paid in 0.0..total

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.fillMaxWidth(0.92f).widthIn(max = 520.dp),
        title = {
            Text(
                if (direction == CreditDirection.GIVEN) {
                    if (isAmharic) "አዲስ የሰጠሁት ክሬዲት" else "New Credit I Given"
                } else {
                    if (isAmharic) "አዲስ የተቀበልኩት ክሬዲት" else "New Credit I Received"
                }
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = person,
                    onValueChange = { person = it },
                    label = {
                        Text(
                            if (direction == CreditDirection.GIVEN) {
                                if (isAmharic) "የደንበኛ / የሰው ስም" else "Customer / Person Name"
                            } else {
                                if (isAmharic) "የአቅራቢ / የሰው ስም" else "Supplier / Person Name"
                            }
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (existingPeople.isNotEmpty() && initialPersonName.isBlank()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        existingPeople.take(10).forEach { existing ->
                            FilterChip(
                                selected = person.trim().equals(existing, ignoreCase = true),
                                onClick = { person = existing },
                                label = { Text(existing) }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = item,
                    onValueChange = { item = it },
                    label = { Text(if (isAmharic) "እቃ / ምክንያት" else "Item / Reason") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = qtyText,
                        onValueChange = { qtyText = it.filter { ch -> ch.isDigit() } },
                        label = { Text(if (isAmharic) "ብዛት" else "Qty") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(0.8f)
                    )
                    OutlinedTextField(
                        value = totalText,
                        onValueChange = { totalText = it },
                        label = { Text(if (isAmharic) "ጠቅላላ ብር" else "Total Amount") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1.2f)
                    )
                }
                OutlinedTextField(
                    value = paidText,
                    onValueChange = { paidText = it },
                    label = { Text(if (isAmharic) "አሁን የተከፈለ (ETB)" else "Paid So Far (ETB)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = { showDatePicker = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.CalendarMonth, null, Modifier.size(16.dp))
                    Spacer(Modifier.size(6.dp))
                    Text(
                        if (isAmharic) "ቀን: ${EthiopianCalendar.formatDate(selectedEcDate, true)}"
                        else "Date (EC): ${EthiopianCalendar.formatDate(selectedEcDate, false)}"
                    )
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text(if (isAmharic) "ማስታወሻ (አማራጭ)" else "Notes (Optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val epochMillis = if (selectedEcDate == todayEc) {
                        System.currentTimeMillis()
                    } else {
                        EthiopianCalendar.startOfDayMillis(selectedEcDate) + 12 * 3600_000L
                    }
                    onSave(person, item, qty, total, paid, notes, epochMillis)
                },
                enabled = valid
            ) {
                Text(if (isAmharic) "አስቀምጥ" else "Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(if (isAmharic) "ሰርዝ" else "Cancel") }
        }
    )

    if (showDatePicker) {
        EthiopianDatePickerDialog(
            title = if (isAmharic) "የክሬዲት ቀን (EC)" else "Credit Date (EC)",
            initialDate = selectedEcDate,
            isAmharic = isAmharic,
            onDismiss = { showDatePicker = false },
            onDateSelected = {
                selectedEcDate = it
                showDatePicker = false
            }
        )
    }
}

@Composable
private fun AddMoreCreditDialog(
    credit: CreditRecord,
    isAmharic: Boolean,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (addQty: Long, addAmount: Double, note: String?) -> Unit
) {
    var addQtyText by remember { mutableStateOf("0") }
    var addAmountText by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }

    val addQty = addQtyText.toLongOrNull() ?: 0L
    val addAmount = addAmountText.toDoubleOrNull() ?: 0.0
    val newTotal = credit.totalAmount + addAmount.coerceAtLeast(0.0)
    val newRemaining = (newTotal - credit.paidAmount).coerceAtLeast(0.0)
    val isValid = !isBusy && addQty >= 0L && addAmount > 0.0

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.fillMaxWidth(0.92f).widthIn(max = 520.dp),
        title = {
            Text(
                if (isAmharic) "ተጨማሪ ክሬዲት ጨምር • ${credit.personName}"
                else "Add More Credit • ${credit.personName}"
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = if (isAmharic) {
                        "እቃ: ${credit.itemName} (አሁን ብዛት: ${credit.quantity})"
                    } else {
                        "Item: ${credit.itemName} (Current Qty: ${credit.quantity})"
                    },
                    style = MaterialTheme.typography.titleSmall
                )
                Text(
                    text = if (isAmharic) {
                        "ያለፈ ጠቅላላ: ${formatEtb(credit.totalAmount)} • ቀሪ: ${formatEtb(credit.remainingAmount)}"
                    } else {
                        "Current Total: ${formatEtb(credit.totalAmount)} • Not Paid: ${formatEtb(credit.remainingAmount)}"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = addQtyText,
                        onValueChange = { addQtyText = it.filter { ch -> ch.isDigit() } },
                        label = { Text(if (isAmharic) "ተጨማሪ ብዛት" else "Extra Qty") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(0.85f)
                    )
                    OutlinedTextField(
                        value = addAmountText,
                        onValueChange = { addAmountText = it },
                        label = { Text(if (isAmharic) "ተጨማሪ ብር (ETB)" else "Extra Amount (ETB)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1.15f).testTag("add_more_amount_input")
                    )
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text(if (isAmharic) "ማስታወሻ (አማራጭ)" else "Note (Optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (addAmount > 0.0) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = if (isAmharic) {
                                    "አዲስ ጠቅላላ: ${formatEtb(newTotal)} (${credit.quantity + addQty} × ${credit.itemName})"
                                } else {
                                    "New Total: ${formatEtb(newTotal)} (${credit.quantity + addQty} × ${credit.itemName})"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (isAmharic) "አዲስ ያልተከፈለ ቀሪ: ${formatEtb(newRemaining)}"
                                else "New Not Paid Balance: ${formatEtb(newRemaining)}",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(addQty, addAmount, note) },
                enabled = isValid,
                modifier = Modifier.testTag("confirm_add_more_credit")
            ) {
                Text(if (isAmharic) "ጨምር" else "Add Credit")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(if (isAmharic) "ሰርዝ" else "Cancel") }
        }
    )
}

@Composable
private fun RecordCreditPaymentDialog(
    credit: CreditRecord,
    isAmharic: Boolean,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onPay: (Double) -> Unit
) {
    val remaining = credit.remainingAmount
    var amountText by remember {
        mutableStateOf(
            if (remaining % 1.0 == 0.0) remaining.toLong().toString() else remaining.toString()
        )
    }
    val amount = amountText.toDoubleOrNull() ?: 0.0

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.fillMaxWidth(0.92f).widthIn(max = 520.dp),
        title = {
            Text(
                if (isAmharic) "ክፍያ መዝግብ • ${credit.personName}"
                else "Record Payment • ${credit.personName}"
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${if (isAmharic) "እቃ" else "Item"}: ${credit.itemName}")
                Text(
                    text = "${if (isAmharic) "ያልተከፈለ ቀሪ" else "Remaining Not Paid"}: ${formatEtb(remaining)}",
                    fontWeight = FontWeight.Bold
                )
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text(if (isAmharic) "የክፍያ መጠን (ETB)" else "Payment Amount (ETB)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onPay(amount) },
                enabled = !isBusy && amount > 0.0 && amount <= remaining + 0.01,
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldSuccess)
            ) {
                Text(if (isAmharic) "ክፍያ አረጋግጥ" else "Confirm Payment")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(if (isAmharic) "ሰርዝ" else "Cancel") }
        }
    )
}
