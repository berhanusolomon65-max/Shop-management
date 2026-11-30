package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Store
import androidx.compose.material.icons.filled.Warehouse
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.InventoryItem
import com.example.data.LocationType
import com.example.data.PaymentMethod
import com.example.data.SaleRecord
import com.example.data.Shop
import com.example.data.StaffSession
import com.example.data.StockLocation
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.MonoFontFamily
import com.example.util.AppLabels
import com.example.util.EthDate
import com.example.util.EthiopianCalendar
import com.example.util.formatEtb

@Composable
fun SaleScreen(
    shop: Shop,
    locations: List<StockLocation>,
    items: List<InventoryItem>,
    sales: List<SaleRecord>,
    staffSession: StaffSession,
    labels: AppLabels,
    isBusy: Boolean,
    showJoinBanner: Boolean = false,
    onOpenJoinShop: () -> Unit = {},
    onRecordSale: (
        item: InventoryItem,
        locationType: LocationType,
        qty: Long,
        unitSellingPrice: Double,
        paymentMethod: PaymentMethod,
        customerNameOptional: String?,
        onDone: () -> Unit
    ) -> Unit,
    onDeleteSale: (SaleRecord) -> Unit
) {
    var selectedLocationId by remember(locations) {
        mutableStateOf(
            locations.firstOrNull { it.parsedType == LocationType.SHOP }?.id
                ?: locations.firstOrNull()?.id
                ?: ""
        )
    }
    val selectedLocation = locations.firstOrNull { it.id == selectedLocationId } ?: locations.firstOrNull()

    var searchQuery by remember { mutableStateOf("") }
    var selectedItemId by remember { mutableStateOf<String?>(null) }
    var qtyText by remember { mutableStateOf("1") }
    var priceText by remember { mutableStateOf("") }
    var paymentMethod by remember { mutableStateOf(PaymentMethod.CASH) }
    var optionalCreditCustomer by remember { mutableStateOf("") }

    val todayEc = EthiopianCalendar.today()
    var selectedEcDate by remember { mutableStateOf(todayEc) }
    var showDailyDatePicker by remember { mutableStateOf(false) }
    var showAllRecentSales by remember { mutableStateOf(false) }

    val locationItems = remember(items, selectedLocation, searchQuery) {
        val locId = selectedLocation?.id ?: ""
        val q = searchQuery.trim().lowercase()
        items.filter { item ->
            item.locationId == locId &&
                item.quantity > 0 &&
                (q.isEmpty() || item.name.lowercase().contains(q) || (item.brand?.lowercase()?.contains(q) == true))
        }.sortedBy { it.name.lowercase() }
    }

    val selectedItem = items.firstOrNull { it.id == selectedItemId && it.locationId == selectedLocation?.id }

    // Metrics computed strictly in Ethiopian Calendar around selectedEcDate
    val dayStart = remember(selectedEcDate) { EthiopianCalendar.startOfDayMillis(selectedEcDate) }
    val dayEnd = remember(selectedEcDate) { EthiopianCalendar.endOfDayMillis(selectedEcDate) }
    val monthStart = remember(selectedEcDate) {
        EthiopianCalendar.startOfDayMillis(EthDate(selectedEcDate.year, selectedEcDate.month, 1))
    }
    val monthEnd = remember(selectedEcDate) {
        val lastDay = EthiopianCalendar.daysInMonth(selectedEcDate.year, selectedEcDate.month)
        EthiopianCalendar.endOfDayMillis(EthDate(selectedEcDate.year, selectedEcDate.month, lastDay))
    }
    val yearStart = remember(selectedEcDate) {
        EthiopianCalendar.startOfDayMillis(EthDate(selectedEcDate.year, 1, 1))
    }
    val yearEnd = remember(selectedEcDate) {
        val pagumeDays = EthiopianCalendar.daysInMonth(selectedEcDate.year, 13)
        EthiopianCalendar.endOfDayMillis(EthDate(selectedEcDate.year, 13, pagumeDays))
    }

    val daySalesList = remember(sales, dayStart, dayEnd) {
        sales.filter { it.saleEpochMillis in dayStart..dayEnd }
            .sortedByDescending { it.saleEpochMillis }
    }
    val dayTotal = remember(daySalesList) { daySalesList.sumOf { it.totalAmount } }
    val monthTotal = remember(sales, monthStart, monthEnd) {
        sales.filter { it.saleEpochMillis in monthStart..monthEnd }.sumOf { it.totalAmount }
    }
    val yearTotal = remember(sales, yearStart, yearEnd) {
        sales.filter { it.saleEpochMillis in yearStart..yearEnd }.sumOf { it.totalAmount }
    }
    val allTotal = remember(sales) { sales.sumOf { it.totalAmount } }

    val sortedSales = remember(sales) { sales.sortedByDescending { it.saleEpochMillis } }
    val displayedSales = if (showAllRecentSales) sortedSales else daySalesList

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (showJoinBanner) {
            item {
                Card(
                    modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (labels.isAmharic) "የሱቅ ሰራተኛ ነዎት?" else "Working in an existing shop?",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Text(
                                text = if (labels.isAmharic) "በኢሜይል እና ፓስዎርድ (ወይም Invite Code) የአድሚን ሱቅ ከስልክዎ ይቀላቀሉ"
                                else "Join your Admin's online shop using your Email & Password or Invite Code.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                        Spacer(Modifier.size(8.dp))
                        Button(onClick = onOpenJoinShop, modifier = Modifier.testTag("banner_join_shop_button")) {
                            Icon(Icons.Default.GroupAdd, null, Modifier.size(16.dp))
                            Spacer(Modifier.size(4.dp))
                            Text(if (labels.isAmharic) "ተቀላቀል" else "Join")
                        }
                    }
                }
            }
        }

        // 0. Ethiopian Calendar Daily Date Selector Bar
        item {
            Card(
                modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { selectedEcDate = EthiopianCalendar.shiftDays(selectedEcDate, -1) }) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous Ethiopian Day")
                    }
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { showDailyDatePicker = true }
                            .padding(vertical = 8.dp, horizontal = 8.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.CalendarMonth,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.size(6.dp))
                        Text(
                            text = EthiopianCalendar.formatDate(selectedEcDate, labels.isAmharic),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (selectedEcDate != todayEc) {
                            TextButton(onClick = { selectedEcDate = todayEc }) {
                                Text(labels.today)
                            }
                        }
                        IconButton(onClick = { selectedEcDate = EthiopianCalendar.shiftDays(selectedEcDate, 1) }) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next Ethiopian Day")
                        }
                    }
                }
            }
        }

        // 1. Sales Summary Row (Selected EC Day, EC Month, EC Year, All)
        item {
            Column(
                modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SummaryMetricCard(
                        label = if (selectedEcDate == todayEc) labels.todaySales
                        else EthiopianCalendar.formatDateShort(selectedEcDate, labels.isAmharic),
                        value = formatEtb(dayTotal, labels.isAmharic),
                        subtitle = "${daySalesList.size} ${if (labels.isAmharic) "ሽያጭ" else "sales"}",
                        accentColor = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                    SummaryMetricCard(
                        label = labels.monthSales,
                        value = formatEtb(monthTotal, labels.isAmharic),
                        subtitle = "${EthiopianCalendar.monthName(selectedEcDate.month, labels.isAmharic)} ${selectedEcDate.year}",
                        accentColor = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SummaryMetricCard(
                        label = labels.yearSales,
                        value = formatEtb(yearTotal, labels.isAmharic),
                        subtitle = if (labels.isAmharic) "${selectedEcDate.year} ዓ.ም" else "${selectedEcDate.year} EC",
                        accentColor = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.weight(1f)
                    )
                    SummaryMetricCard(
                        label = labels.allSales,
                        value = formatEtb(allTotal, labels.isAmharic),
                        subtitle = "${sales.size} total",
                        accentColor = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // 2. Daily Sale POS Card
        item {
            Card(
                modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Default.PointOfSale,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = if (labels.isAmharic) "የዕለት ሽያጭ" else "Quick Daily Sale",
                                style = MaterialTheme.typography.titleLarge
                            )
                        }
                        Text(
                            text = EthiopianCalendar.formatDateShort(todayEc, labels.isAmharic),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    if (!staffSession.canSell) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = if (labels.isAmharic) {
                                    "ሽያጭ መመዝገብ በአድሚን ተዘግቷል። አድሚን አክሰስ ON ሲያደርግልዎ መሸጥ ይችላሉ።"
                                } else {
                                    "Selling is currently turned OFF for your account by Admin."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    } else {
                    // Select Shop or Store
                    Text(
                        text = if (labels.isAmharic) "ከየት ይሸጥ? (ሱቅ ወይም ስቶር)" else "Sell From (Shop or Store)",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        locations.forEach { loc ->
                            val isShop = loc.parsedType == LocationType.SHOP
                            FilterChip(
                                selected = loc.id == selectedLocation?.id,
                                onClick = {
                                    selectedLocationId = loc.id
                                    selectedItemId = null
                                    priceText = ""
                                },
                                label = { Text(loc.name) },
                                leadingIcon = {
                                    Icon(
                                        if (isShop) Icons.Default.Store else Icons.Default.Warehouse,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            )
                        }
                    }

                    // Search bar for items in selected location
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text(labels.searchItemsHint) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Default.Clear, contentDescription = "Clear search")
                                }
                            }
                        },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sale_search_input")
                    )

                    // Matching items list (compact scrollable picker)
                    if (locationItems.isEmpty()) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = if (labels.isAmharic) "በዚህ ቦታ የሚሸጥ እቃ የለም። በ Stock ትር ላይ እቃ ያክሉ።"
                                else "No in-stock items match in ${selectedLocation?.name ?: "this location"}. Add stock in the Stock tab.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    } else {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            locationItems.take(6).forEach { item ->
                                val isSelected = item.id == selectedItem?.id
                                Surface(
                                    color = if (isSelected) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            selectedItemId = item.id
                                            qtyText = "1"
                                            priceText = if (item.defaultSellingPrice > 0) {
                                                if (item.defaultSellingPrice % 1.0 == 0.0) item.defaultSellingPrice.toLong().toString()
                                                else item.defaultSellingPrice.toString()
                                            } else ""
                                        }
                                        .testTag("sale_pick_item_${item.id}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = item.name,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                                                else MaterialTheme.colorScheme.onSurface
                                            )
                                            val brandPart = item.brand?.let { "$it • " } ?: ""
                                            Text(
                                                text = "${brandPart}Stock: ${item.quantity} • Cost: ${formatEtb(item.costPrice)}",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Text(
                                            text = formatEtb(item.defaultSellingPrice),
                                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = MonoFontFamily),
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Selected item Qty + Flexible Price + Cash/Credit + Confirm
                    AnimatedVisibility(visible = selectedItem != null) {
                        selectedItem?.let { item ->
                            val parsedQty = qtyText.toLongOrNull() ?: 0L
                            val parsedPrice = priceText.toDoubleOrNull() ?: -1.0
                            val lineTotal = if (parsedQty > 0 && parsedPrice >= 0) parsedQty * parsedPrice else 0.0
                            val estProfit = if (parsedQty > 0 && parsedPrice >= 0) (parsedPrice - item.costPrice) * parsedQty else 0.0
                            val canConfirm = !isBusy && parsedQty in 1L..item.quantity && parsedPrice >= 0.0

                            Column(
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                                        RoundedCornerShape(14.dp)
                                    )
                                    .padding(12.dp)
                            ) {
                                Text(
                                    text = "${item.name} (${item.locationName} • Avail: ${item.quantity})",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    OutlinedTextField(
                                        value = qtyText,
                                        onValueChange = { qtyText = it.filter { ch -> ch.isDigit() } },
                                        label = { Text(if (labels.isAmharic) "ብዛት (Qty)" else "Quantity") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        singleLine = true,
                                        isError = parsedQty > item.quantity,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("sale_qty_input")
                                    )
                                    OutlinedTextField(
                                        value = priceText,
                                        onValueChange = { priceText = it },
                                        label = { Text(if (labels.isAmharic) "ዋጋ (Price)" else "Unit Price (ETB)") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true,
                                        modifier = Modifier
                                            .weight(1.3f)
                                            .testTag("sale_price_input")
                                    )
                                }

                                // Cash vs Credit Option (NO Customer field required!)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    FilterChip(
                                        selected = paymentMethod == PaymentMethod.CASH,
                                        onClick = { paymentMethod = PaymentMethod.CASH },
                                        label = { Text(labels.sellOnCash) },
                                        leadingIcon = { Icon(Icons.Default.Payments, null, Modifier.size(16.dp)) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("sale_cash_chip")
                                    )
                                    FilterChip(
                                        selected = paymentMethod == PaymentMethod.CREDIT,
                                        onClick = { paymentMethod = PaymentMethod.CREDIT },
                                        label = { Text(labels.sellOnCredit) },
                                        leadingIcon = { Icon(Icons.Default.CreditCard, null, Modifier.size(16.dp)) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("sale_credit_chip")
                                    )
                                }

                                // Optional person name ONLY when selling on Credit (never blocks confirmation!)
                                if (paymentMethod == PaymentMethod.CREDIT) {
                                    OutlinedTextField(
                                        value = optionalCreditCustomer,
                                        onValueChange = { optionalCreditCustomer = it },
                                        label = {
                                            Text(
                                                if (labels.isAmharic) "የተበዳሪ ስም (አማራጭ)"
                                                else "Person Name for Credit (Optional)"
                                            )
                                        },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(
                                            text = "Total: ${formatEtb(lineTotal, labels.isAmharic)}",
                                            style = MaterialTheme.typography.titleMedium.copy(
                                                fontFamily = MonoFontFamily,
                                                fontWeight = FontWeight.Bold
                                            )
                                        )
                                        Text(
                                            text = "Profit: ${formatEtb(estProfit, labels.isAmharic)}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (estProfit >= 0) EmeraldSuccess else MaterialTheme.colorScheme.error
                                        )
                                    }

                                    Button(
                                        onClick = {
                                            val locType = selectedLocation?.parsedType ?: LocationType.SHOP
                                            onRecordSale(
                                                item,
                                                locType,
                                                parsedQty,
                                                parsedPrice,
                                                paymentMethod,
                                                if (paymentMethod == PaymentMethod.CREDIT) optionalCreditCustomer else null
                                            ) {
                                                selectedItemId = null
                                                qtyText = "1"
                                                priceText = ""
                                                optionalCreditCustomer = ""
                                            }
                                        },
                                        enabled = canConfirm,
                                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("confirm_sale_button")
                                    ) {
                                        Icon(Icons.Default.CheckCircle, null, Modifier.size(18.dp))
                                        Spacer(Modifier.size(6.dp))
                                        Text(labels.confirmSale)
                                    }
                                }
                            }
                        }
                    }
                    }
                }
            }
        }

        // 3. Daily / Recent Sales List
        item {
            Row(
                modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth().padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = !showAllRecentSales,
                    onClick = { showAllRecentSales = false },
                    label = {
                        Text(
                            "${EthiopianCalendar.formatDateShort(selectedEcDate, labels.isAmharic)} (${daySalesList.size})"
                        )
                    }
                )
                FilterChip(
                    selected = showAllRecentSales,
                    onClick = { showAllRecentSales = true },
                    label = {
                        Text(
                            if (labels.isAmharic) "ሁሉም (${sortedSales.size})"
                            else "All Sales (${sortedSales.size})"
                        )
                    }
                )
            }
        }

        if (displayedSales.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Text(
                        text = if (labels.isAmharic) "በዚህ ቀን የተመዘገበ ሽያጭ የለም።"
                        else "No sales recorded for ${EthiopianCalendar.formatDate(selectedEcDate, false)}.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(displayedSales.take(50), key = { it.id }) { sale ->
                Card(
                    modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "${sale.quantity} × ${sale.itemName}",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Surface(
                                    color = if (sale.parsedPaymentMethod == PaymentMethod.CASH)
                                        MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.secondaryContainer,
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = sale.paymentMethod,
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                text = "${sale.locationName} • @${formatEtb(sale.unitSellingPrice)} • By ${sale.workerName}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = EthiopianCalendar.formatDateTimeWithSeconds(sale.saleEpochMillis, labels.isAmharic),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = formatEtb(sale.totalAmount, labels.isAmharic),
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontFamily = MonoFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "+${formatEtb(sale.profitAmount)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = EmeraldSuccess
                            )
                            if (staffSession.canDelete) {
                                IconButton(
                                    onClick = { onDeleteSale(sale) },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        Icons.Default.DeleteOutline,
                                        contentDescription = "Delete sale",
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
    }

    if (showDailyDatePicker) {
        EthiopianDatePickerDialog(
            title = if (labels.isAmharic) "የሽያጭ ቀን ይምረጡ (EC)" else "Select Sales Date (EC)",
            initialDate = selectedEcDate,
            isAmharic = labels.isAmharic,
            onDismiss = { showDailyDatePicker = false },
            onDateSelected = {
                selectedEcDate = it
                showDailyDatePicker = false
            }
        )
    }
}
