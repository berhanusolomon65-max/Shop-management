package com.example.ui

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TableView
import androidx.compose.material3.Button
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
import androidx.compose.ui.unit.dp
import com.example.data.CreditDirection
import com.example.data.CreditRecord
import com.example.data.CreditStatus
import com.example.data.InventoryItem
import com.example.data.PaymentMethod
import com.example.data.SaleRecord
import com.example.data.Shop
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.MonoFontFamily
import com.example.util.AppLabels
import com.example.util.EthDate
import com.example.util.EthiopianCalendar
import com.example.util.ExportResult
import com.example.util.ReportExporter
import com.example.util.formatEtb

private enum class ReportPeriod { TODAY, MONTH, ALL, CUSTOM }
private enum class ReportSection { OVERVIEW_CASH, CREDIT_GIVEN, CREDIT_RECEIVED }

@Composable
fun ReportScreen(
    shop: Shop,
    items: List<InventoryItem>,
    sales: List<SaleRecord>,
    credits: List<CreditRecord>,
    labels: AppLabels,
    onExportDone: (ExportResult) -> Unit,
    onExportError: (String) -> Unit
) {
    val context = LocalContext.current
    var period by remember { mutableStateOf(ReportPeriod.TODAY) }
    var section by remember { mutableStateOf(ReportSection.OVERVIEW_CASH) }

    val todayEc = remember { EthiopianCalendar.today() }
    var startEcDate by remember { mutableStateOf(EthDate(todayEc.year, todayEc.month, 1)) }
    var endEcDate by remember { mutableStateOf(todayEc) }
    var pickingStart by remember { mutableStateOf(false) }
    var pickingEnd by remember { mutableStateOf(false) }

    var creditSearch by remember { mutableStateOf("") }
    var selectedPersonKey by remember { mutableStateOf<String?>(null) }

    val (rangeStart, rangeEnd) = remember(period, startEcDate, endEcDate) {
        when (period) {
            ReportPeriod.TODAY -> {
                val t = EthiopianCalendar.today()
                EthiopianCalendar.startOfDayMillis(t) to EthiopianCalendar.endOfDayMillis(t)
            }
            ReportPeriod.MONTH -> {
                val t = EthiopianCalendar.today()
                EthiopianCalendar.startOfDayMillis(EthDate(t.year, t.month, 1)) to EthiopianCalendar.endOfDayMillis(t)
            }
            ReportPeriod.ALL -> 0L to Long.MAX_VALUE
            ReportPeriod.CUSTOM -> {
                val minD = minOf(startEcDate, endEcDate)
                val maxD = maxOf(startEcDate, endEcDate)
                EthiopianCalendar.startOfDayMillis(minD) to EthiopianCalendar.endOfDayMillis(maxD)
            }
        }
    }

    val periodLabel = remember(period, startEcDate, endEcDate, labels.isAmharic) {
        val currentEc = EthiopianCalendar.today()
        when (period) {
            ReportPeriod.TODAY -> "${labels.today} (${EthiopianCalendar.formatDate(currentEc, labels.isAmharic)})"
            ReportPeriod.MONTH -> "${labels.thisMonth} (${EthiopianCalendar.monthName(currentEc.month, labels.isAmharic)} ${currentEc.year})"
            ReportPeriod.ALL -> labels.allTime
            ReportPeriod.CUSTOM -> "${EthiopianCalendar.formatDate(startEcDate, labels.isAmharic)} - ${EthiopianCalendar.formatDate(endEcDate, labels.isAmharic)}"
        }
    }

    val filteredSales = remember(sales, rangeStart, rangeEnd) {
        sales.filter { it.saleEpochMillis in rangeStart..rangeEnd }
            .sortedByDescending { it.saleEpochMillis }
    }
    val cashSales = remember(filteredSales) {
        filteredSales.filter { it.parsedPaymentMethod == PaymentMethod.CASH }
    }

    val filteredCreditsAll = remember(credits, rangeStart, rangeEnd) {
        credits.filter { it.creditEpochMillis in rangeStart..rangeEnd }
            .sortedByDescending { it.creditEpochMillis }
    }

    val baseGivenCredits = remember(filteredCreditsAll, creditSearch) {
        val q = creditSearch.trim().lowercase()
        filteredCreditsAll.filter {
            it.parsedDirection == CreditDirection.GIVEN &&
                (q.isEmpty() || it.personName.lowercase().contains(q) || it.itemName.lowercase().contains(q))
        }
    }

    val baseReceivedCredits = remember(filteredCreditsAll, creditSearch) {
        val q = creditSearch.trim().lowercase()
        filteredCreditsAll.filter {
            it.parsedDirection == CreditDirection.RECEIVED &&
                (q.isEmpty() || it.personName.lowercase().contains(q) || it.itemName.lowercase().contains(q))
        }
    }

    val filteredGivenCredits = remember(baseGivenCredits, selectedPersonKey, section) {
        val pk = if (section == ReportSection.CREDIT_GIVEN) selectedPersonKey else null
        if (pk == null) baseGivenCredits else baseGivenCredits.filter { it.personName.trim().lowercase() == pk }
    }

    val filteredReceivedCredits = remember(baseReceivedCredits, selectedPersonKey, section) {
        val pk = if (section == ReportSection.CREDIT_RECEIVED) selectedPersonKey else null
        if (pk == null) baseReceivedCredits else baseReceivedCredits.filter { it.personName.trim().lowercase() == pk }
    }

    val totalStockUnits = remember(items) { items.sumOf { it.quantity } }
    val totalStockCostValue = remember(items) { items.sumOf { it.quantity * it.costPrice } }
    val itemsSoldCount = remember(filteredSales) { filteredSales.sumOf { it.quantity } }
    val totalCashAmount = remember(cashSales) { cashSales.sumOf { it.totalAmount } }
    val totalSalesRevenue = remember(filteredSales) { filteredSales.sumOf { it.totalAmount } }
    val totalProfit = remember(filteredSales) { filteredSales.sumOf { it.profitAmount } }

    val activeExportCredits = when (section) {
        ReportSection.CREDIT_GIVEN -> filteredGivenCredits
        ReportSection.CREDIT_RECEIVED -> filteredReceivedCredits
        ReportSection.OVERVIEW_CASH -> filteredCreditsAll
    }
    val selectedPersonDisplay = remember(section, selectedPersonKey, baseGivenCredits, baseReceivedCredits) {
        val pk = selectedPersonKey ?: return@remember null
        val source = if (section == ReportSection.CREDIT_GIVEN) baseGivenCredits else baseReceivedCredits
        source.firstOrNull { it.personName.trim().lowercase() == pk }?.personName?.trim()
    }
    val activePersonChips = remember(section, baseGivenCredits, baseReceivedCredits) {
        val baseList = if (section == ReportSection.CREDIT_GIVEN) baseGivenCredits else baseReceivedCredits
        baseList.groupBy { it.personName.trim().lowercase() }
            .entries
            .map { (k, recs) -> k to recs.first().personName.trim() }
    }
    val activeReportTitle = when (section) {
        ReportSection.OVERVIEW_CASH -> "Business & Sales Report"
        ReportSection.CREDIT_GIVEN -> selectedPersonDisplay?.let { "Credit I Given - $it" } ?: "Credit I Given Ledger"
        ReportSection.CREDIT_RECEIVED -> selectedPersonDisplay?.let { "Credit I Received - $it" } ?: "Credit I Received Ledger"
    }
    val activeFilePrefix = when (section) {
        ReportSection.OVERVIEW_CASH -> "ShopLedger_Report"
        ReportSection.CREDIT_GIVEN -> selectedPersonDisplay?.let { "Credit_Given_$it" } ?: "Credit_Given"
        ReportSection.CREDIT_RECEIVED -> selectedPersonDisplay?.let { "Credit_Received_$it" } ?: "Credit_Received"
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Ethiopian Calendar Date Filters & Export Buttons
        item {
            Card(
                modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = if (labels.isAmharic) "ሪፖርቶች (የኢትዮጵያ ካላንደር)" else "Reports (Ethiopian Calendar)",
                        style = MaterialTheme.typography.titleMedium
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = period == ReportPeriod.TODAY,
                            onClick = { period = ReportPeriod.TODAY },
                            label = { Text(labels.today) }
                        )
                        FilterChip(
                            selected = period == ReportPeriod.MONTH,
                            onClick = { period = ReportPeriod.MONTH },
                            label = { Text(labels.thisMonth) }
                        )
                        FilterChip(
                            selected = period == ReportPeriod.ALL,
                            onClick = { period = ReportPeriod.ALL },
                            label = { Text(labels.allTime) }
                        )
                        FilterChip(
                            selected = period == ReportPeriod.CUSTOM,
                            onClick = { period = ReportPeriod.CUSTOM },
                            label = { Text(labels.customRange) },
                            leadingIcon = { Icon(Icons.Default.CalendarMonth, null, Modifier.size(16.dp)) }
                        )
                    }

                    if (period == ReportPeriod.CUSTOM) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { pickingStart = true },
                                modifier = Modifier.weight(1f)
                            ) {
                                Column {
                                    Text(labels.startDate, style = MaterialTheme.typography.labelSmall)
                                    Text(
                                        EthiopianCalendar.formatDate(startEcDate, labels.isAmharic),
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                            }
                            OutlinedButton(
                                onClick = { pickingEnd = true },
                                modifier = Modifier.weight(1f)
                            ) {
                                Column {
                                    Text(labels.endDate, style = MaterialTheme.typography.labelSmall)
                                    Text(
                                        EthiopianCalendar.formatDate(endEcDate, labels.isAmharic),
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                            }
                        }
                    }

                    // Export PDF & Export Excel buttons
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                ReportExporter.exportPdfReport(
                                    context = context,
                                    shopName = shop.name,
                                    reportTitle = activeReportTitle,
                                    periodLabel = periodLabel,
                                    credits = activeExportCredits,
                                    sales = filteredSales,
                                    includeSalesSummary = section == ReportSection.OVERVIEW_CASH,
                                    isAmharic = labels.isAmharic,
                                    filePrefix = activeFilePrefix
                                ).fold(
                                    onSuccess = { onExportDone(it) },
                                    onFailure = { onExportError(it.localizedMessage ?: "PDF export failed") }
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("export_pdf_button")
                        ) {
                            Icon(Icons.Default.PictureAsPdf, null, Modifier.size(18.dp))
                            Spacer(Modifier.size(6.dp))
                            Text(labels.exportPdf)
                        }
                        OutlinedButton(
                            onClick = {
                                ReportExporter.exportExcelCsvReport(
                                    context = context,
                                    shopName = shop.name,
                                    reportTitle = activeReportTitle,
                                    periodLabel = periodLabel,
                                    credits = activeExportCredits,
                                    sales = filteredSales,
                                    includeSalesSummary = section == ReportSection.OVERVIEW_CASH,
                                    filePrefix = activeFilePrefix
                                ).fold(
                                    onSuccess = { onExportDone(it) },
                                    onFailure = { onExportError(it.localizedMessage ?: "Excel export failed") }
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("export_excel_button")
                        ) {
                            Icon(Icons.Default.TableView, null, Modifier.size(18.dp))
                            Spacer(Modifier.size(6.dp))
                            Text(labels.exportExcel)
                        }
                    }
                }
            }
        }

        // Section Selector: Overview & Cash | Credit I Given | Credit I Received
        item {
            Row(
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = section == ReportSection.OVERVIEW_CASH,
                    onClick = {
                        section = ReportSection.OVERVIEW_CASH
                        selectedPersonKey = null
                    },
                    label = { Text(if (labels.isAmharic) "ስቶክ እና ካሽ ሽያጭ" else "Stock & Cash Sales") }
                )
                FilterChip(
                    selected = section == ReportSection.CREDIT_GIVEN,
                    onClick = {
                        section = ReportSection.CREDIT_GIVEN
                        selectedPersonKey = null
                    },
                    label = { Text(labels.creditGiven) }
                )
                FilterChip(
                    selected = section == ReportSection.CREDIT_RECEIVED,
                    onClick = {
                        section = ReportSection.CREDIT_RECEIVED
                        selectedPersonKey = null
                    },
                    label = { Text(labels.creditReceived) }
                )
            }
        }

        when (section) {
            ReportSection.OVERVIEW_CASH -> {
                item {
                    Column(
                        modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SummaryMetricCard(
                                label = if (labels.isAmharic) "ጠቅላላ ስቶክ" else "Total Stock",
                                value = "$totalStockUnits units",
                                subtitle = "Val: ${formatEtb(totalStockCostValue)}",
                                modifier = Modifier.weight(1f)
                            )
                            SummaryMetricCard(
                                label = if (labels.isAmharic) "የተሸጠ እቃ" else "Items Sold",
                                value = "$itemsSoldCount units",
                                subtitle = "Rev: ${formatEtb(totalSalesRevenue)}",
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SummaryMetricCard(
                                label = if (labels.isAmharic) "ካሽ ሽያጭ" else "Cash Sales",
                                value = formatEtb(totalCashAmount, labels.isAmharic),
                                accentColor = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f)
                            )
                            SummaryMetricCard(
                                label = if (labels.isAmharic) "ትርፍ (Profit)" else "Net Profit",
                                value = formatEtb(totalProfit, labels.isAmharic),
                                accentColor = EmeraldSuccess,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val givenUnpaid = filteredGivenCredits.sumOf { it.remainingAmount }
                            val recUnpaid = filteredReceivedCredits.sumOf { it.remainingAmount }
                            SummaryMetricCard(
                                label = labels.creditGiven,
                                value = formatEtb(givenUnpaid, labels.isAmharic),
                                subtitle = "Unpaid balance",
                                accentColor = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.weight(1f)
                            )
                            SummaryMetricCard(
                                label = labels.creditReceived,
                                value = formatEtb(recUnpaid, labels.isAmharic),
                                subtitle = "My unpaid debt",
                                accentColor = MaterialTheme.colorScheme.error,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                item {
                    Text(
                        text = if (labels.isAmharic) "በካሽ የተሸጡ (${cashSales.size})" else "Cash Sales (${cashSales.size})",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth()
                    )
                }

                if (cashSales.isEmpty()) {
                    item {
                        Card(modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth()) {
                            Text(
                                text = "No cash sales in this period.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                } else {
                    items(cashSales, key = { it.id }) { sale ->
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
                                    Text("${sale.quantity} × ${sale.itemName}", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "${sale.locationName} • ${EthiopianCalendar.formatDateTimeWithSeconds(sale.saleEpochMillis, labels.isAmharic)}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        formatEtb(sale.totalAmount, labels.isAmharic),
                                        style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        "Profit: ${formatEtb(sale.profitAmount)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = EmeraldSuccess
                                    )
                                }
                            }
                        }
                    }
                }
            }

            ReportSection.CREDIT_GIVEN, ReportSection.CREDIT_RECEIVED -> {
                val list = if (section == ReportSection.CREDIT_GIVEN) filteredGivenCredits else filteredReceivedCredits
                val sumTotal = list.sumOf { it.totalAmount }
                val sumPaid = list.sumOf { it.paidAmount }
                val sumNotPaid = list.sumOf { it.remainingAmount }
                val personChips = activePersonChips

                item {
                    OutlinedTextField(
                        value = creditSearch,
                        onValueChange = { creditSearch = it },
                        placeholder = { Text(labels.searchPersonHint) },
                        leadingIcon = { Icon(Icons.Default.Search, null) },
                        trailingIcon = {
                            if (creditSearch.isNotEmpty()) {
                                IconButton(onClick = { creditSearch = "" }) {
                                    Icon(Icons.Default.Clear, "Clear")
                                }
                            }
                        },
                        singleLine = true,
                        modifier = Modifier
                            .widthIn(max = 720.dp)
                            .fillMaxWidth()
                            .testTag("report_credit_search")
                    )
                }

                if (personChips.isNotEmpty()) {
                    item {
                        Row(
                            modifier = Modifier
                                .widthIn(max = 720.dp)
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = selectedPersonKey == null,
                                onClick = { selectedPersonKey = null },
                                label = { Text(if (labels.isAmharic) "ሁሉም (${personChips.size})" else "All (${personChips.size})") }
                            )
                            personChips.forEach { (key, displayName) ->
                                FilterChip(
                                    selected = selectedPersonKey == key,
                                    onClick = { selectedPersonKey = if (selectedPersonKey == key) null else key },
                                    label = { Text(displayName) }
                                )
                            }
                        }
                    }
                }

                item {
                    Row(
                        modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SummaryMetricCard("Total", formatEtb(sumTotal, labels.isAmharic), modifier = Modifier.weight(1f))
                        SummaryMetricCard(labels.paid, formatEtb(sumPaid, labels.isAmharic), accentColor = EmeraldSuccess, modifier = Modifier.weight(1f))
                        SummaryMetricCard(labels.notPaid, formatEtb(sumNotPaid, labels.isAmharic), accentColor = MaterialTheme.colorScheme.error, modifier = Modifier.weight(1f))
                    }
                }

                if (list.isEmpty()) {
                    item {
                        Card(modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth()) {
                            Text(
                                text = "No credit records match in this period.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                } else {
                    items(list, key = { it.id }) { rec ->
                        Card(
                            modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(rec.personName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    val isPaid = rec.parsedStatus == CreditStatus.PAID
                                    Surface(
                                        color = if (isPaid) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.errorContainer,
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text(
                                            text = if (isPaid) labels.paid else labels.notPaid,
                                            style = MaterialTheme.typography.labelSmall,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                                Text("${rec.quantity} × ${rec.itemName}", style = MaterialTheme.typography.bodyLarge)
                                HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Amount: ${formatEtb(rec.totalAmount)}", style = MaterialTheme.typography.bodyMedium)
                                    Text("Paid: ${formatEtb(rec.paidAmount)}", style = MaterialTheme.typography.bodyMedium, color = EmeraldSuccess)
                                    Text("Not Paid: ${formatEtb(rec.remainingAmount)}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                                }
                                Text(
                                    EthiopianCalendar.formatDateTimeWithSeconds(rec.creditEpochMillis, labels.isAmharic),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (pickingStart) {
        EthiopianDatePickerDialog(
            title = labels.startDate,
            initialDate = startEcDate,
            isAmharic = labels.isAmharic,
            onDismiss = { pickingStart = false },
            onDateSelected = {
                startEcDate = it
                pickingStart = false
            }
        )
    }

    if (pickingEnd) {
        EthiopianDatePickerDialog(
            title = labels.endDate,
            initialDate = endEcDate,
            isAmharic = labels.isAmharic,
            onDismiss = { pickingEnd = false },
            onDateSelected = {
                endEcDate = it
                pickingEnd = false
            }
        )
    }
}
