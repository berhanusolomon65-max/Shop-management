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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddBusiness
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Store
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Warehouse
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.InventoryItem
import com.example.data.LocationType
import com.example.data.Shop
import com.example.data.StaffSession
import com.example.data.StockLocation
import com.example.ui.theme.MonoFontFamily
import com.example.util.AppLabels
import com.example.util.EthiopianCalendar
import com.example.util.formatEtb

@Composable
fun StockScreen(
    shop: Shop,
    locations: List<StockLocation>,
    items: List<InventoryItem>,
    staffSession: StaffSession,
    labels: AppLabels,
    isBusy: Boolean,
    onAddLocation: (name: String, type: LocationType, desc: String?, onDone: () -> Unit) -> Unit,
    onDeleteLocation: (StockLocation) -> Unit,
    onAddItem: (
        location: StockLocation,
        name: String,
        brand: String?,
        category: String?,
        qty: Long,
        cost: Double,
        sellPrice: Double,
        lowThreshold: Long,
        onDone: () -> Unit
    ) -> Unit,
    onUpdateItem: (
        item: InventoryItem,
        name: String,
        brand: String?,
        qty: Long,
        cost: Double,
        sellPrice: Double,
        lowThreshold: Long,
        onDone: () -> Unit
    ) -> Unit,
    onDeleteItem: (InventoryItem) -> Unit,
    onTransferItem: (
        sourceItem: InventoryItem,
        targetLocation: StockLocation,
        existingTargetItem: InventoryItem?,
        qty: Long,
        onDone: () -> Unit
    ) -> Unit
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

    var showAddStoreDialog by remember { mutableStateOf(false) }
    var showAddItemDialog by remember { mutableStateOf(false) }
    var itemToEdit by remember { mutableStateOf<InventoryItem?>(null) }
    var itemToTransfer by remember { mutableStateOf<InventoryItem?>(null) }

    val locationItems = remember(items, selectedLocation, searchQuery) {
        val locId = selectedLocation?.id ?: ""
        val q = searchQuery.trim().lowercase()
        items.filter { item ->
            item.locationId == locId &&
                (q.isEmpty() || item.name.lowercase().contains(q) || (item.brand?.lowercase()?.contains(q) == true))
        }.sortedBy { it.name.lowercase() }
    }

    val totalUnitsInLoc = remember(locationItems) { locationItems.sumOf { it.quantity } }
    val totalValueInLoc = remember(locationItems) { locationItems.sumOf { it.quantity * it.costPrice } }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Location Selector: Shop & Stores + Add Store + Delete Store (Admin only)
        item {
            Card(
                modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (labels.isAmharic) "ሱቅ እና ስቶሮች" else "Shop & Stores",
                            style = MaterialTheme.typography.titleMedium
                        )
                        if (staffSession.canAddStock) {
                            OutlinedButton(
                                onClick = { showAddStoreDialog = true },
                                modifier = Modifier.testTag("add_store_button")
                            ) {
                                Icon(Icons.Default.AddBusiness, null, Modifier.size(16.dp))
                                Spacer(Modifier.size(6.dp))
                                Text(if (labels.isAmharic) "ስቶር ጨምር" else "Add Store")
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        locations.forEach { loc ->
                            val isSelected = loc.id == selectedLocation?.id
                            val isShop = loc.parsedType == LocationType.SHOP
                            FilterChip(
                                selected = isSelected,
                                onClick = { selectedLocationId = loc.id },
                                label = { Text(loc.name) },
                                leadingIcon = {
                                    Icon(
                                        if (isShop) Icons.Default.Store else Icons.Default.Warehouse,
                                        null,
                                        Modifier.size(16.dp)
                                    )
                                }
                            )
                        }
                    }

                    selectedLocation?.let { loc ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${loc.name} • ${locationItems.size} items ($totalUnitsInLoc units) • Cost Value: ${formatEtb(totalValueInLoc, labels.isAmharic)}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            if (staffSession.canDelete && loc.parsedType == LocationType.STORE) {
                                IconButton(
                                    onClick = { onDeleteLocation(loc) },
                                    modifier = Modifier.testTag("delete_store_button")
                                ) {
                                    Icon(
                                        Icons.Default.DeleteOutline,
                                        contentDescription = "Delete Store",
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }

                    // Search Bar directly under selected Shop/Store
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text(labels.searchItemsHint) },
                        leadingIcon = { Icon(Icons.Default.Search, null) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Default.Clear, "Clear")
                                }
                            }
                        },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("stock_search_input")
                    )

                    if (staffSession.canAddStock) {
                        Button(
                            onClick = { showAddItemDialog = true },
                            enabled = selectedLocation != null && !isBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("add_item_button")
                        ) {
                            Icon(Icons.Default.Add, null, Modifier.size(18.dp))
                            Spacer(Modifier.size(6.dp))
                            Text(
                                if (labels.isAmharic) "ወደ ${selectedLocation?.name ?: ""} እቃ ጨምር"
                                else "Add Item to ${selectedLocation?.name ?: "Location"}"
                            )
                        }
                    } else if (!staffSession.canEditStock && !staffSession.canDelete) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = if (labels.isAmharic) {
                                    "የእቃ ዝርዝር ማየት ብቻ — ማከል፣ ኢዲት ማድረግ እና መደለት በአድሚን ተዘግቷል።"
                                } else {
                                    "View-only access — Adding, editing, and deleting stock are disabled by Admin."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }
            }
        }

        // Inventory Items in Selected Location
        if (locationItems.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Text(
                        text = if (labels.isAmharic) "በዚህ ቦታ ምንም እቃ የለም። 'እቃ ጨምር' የሚለውን ይጫኑ።"
                        else "No items found in ${selectedLocation?.name ?: "this location"}. Tap Add Item above.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(20.dp)
                    )
                }
            }
        } else {
            items(locationItems, key = { it.id }) { item ->
                val isLow = item.quantity <= item.lowStockThreshold
                Card(
                    modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.name, style = MaterialTheme.typography.titleMedium)
                                val meta = listOfNotNull(item.brand, item.category).joinToString(" • ")
                                if (meta.isNotEmpty()) {
                                    Text(
                                        text = meta,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Surface(
                                color = if (isLow) MaterialTheme.colorScheme.errorContainer
                                else MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text(
                                    text = "Qty: ${item.quantity}",
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontFamily = MonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = if (isLow) MaterialTheme.colorScheme.onErrorContainer
                                    else MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Cost: ${formatEtb(item.costPrice)}  |  Default Sell: ${formatEtb(item.defaultSellingPrice)}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                item.updatedAt?.toDate()?.time?.let { millis ->
                                    Text(
                                        text = "${if (labels.isAmharic) "ተሻሽሏል:" else "Updated:"} ${EthiopianCalendar.formatDateTime(millis, labels.isAmharic)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Row {
                                if (staffSession.canEditStock) {
                                    IconButton(
                                        onClick = { itemToTransfer = item },
                                        enabled = locations.size > 1 && item.quantity > 0
                                    ) {
                                        Icon(Icons.Default.SwapHoriz, contentDescription = "Transfer Stock")
                                    }
                                    IconButton(onClick = { itemToEdit = item }) {
                                        Icon(Icons.Default.Edit, contentDescription = "Edit Item")
                                    }
                                }
                                if (staffSession.canDelete) {
                                    IconButton(onClick = { onDeleteItem(item) }) {
                                        Icon(
                                            Icons.Default.DeleteOutline,
                                            contentDescription = "Delete Item",
                                            tint = MaterialTheme.colorScheme.error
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

    if (showAddStoreDialog) {
        AddLocationDialog(
            isAmharic = labels.isAmharic,
            isBusy = isBusy,
            onDismiss = { showAddStoreDialog = false },
            onSave = { name, type, desc ->
                onAddLocation(name, type, desc) { showAddStoreDialog = false }
            }
        )
    }

    if (showAddItemDialog && selectedLocation != null) {
        ItemEditorDialog(
            title = "Add Item (${selectedLocation.name})",
            initialItem = null,
            isAdmin = staffSession.isAdminSession,
            isBusy = isBusy,
            onDismiss = { showAddItemDialog = false },
            onSave = { name, brand, category, qty, cost, sell, low ->
                onAddItem(selectedLocation, name, brand, category, qty, cost, sell, low) {
                    showAddItemDialog = false
                }
            }
        )
    }

    itemToEdit?.let { editing ->
        ItemEditorDialog(
            title = "Edit ${editing.name}",
            initialItem = editing,
            isAdmin = staffSession.isAdminSession,
            isBusy = isBusy,
            onDismiss = { itemToEdit = null },
            onSave = { name, brand, _, qty, cost, sell, low ->
                onUpdateItem(editing, name, brand, qty, cost, sell, low) {
                    itemToEdit = null
                }
            }
        )
    }

    itemToTransfer?.let { source ->
        val otherLocations = locations.filter { it.id != source.locationId }
        TransferStockDialog(
            sourceItem = source,
            targetLocations = otherLocations,
            isBusy = isBusy,
            onDismiss = { itemToTransfer = null },
            onTransfer = { target, qty ->
                val existingTarget = items.firstOrNull {
                    it.locationId == target.id && it.name.equals(source.name, ignoreCase = true)
                }
                onTransferItem(source, target, existingTarget, qty) {
                    itemToTransfer = null
                }
            }
        )
    }
}

@Composable
private fun AddLocationDialog(
    isAmharic: Boolean,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, LocationType, String?) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var type by remember { mutableStateOf(LocationType.STORE) }
    var desc by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isAmharic) "አዲስ ስቶር / ሱቅ" else "Add Store or Shop") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = type == LocationType.STORE,
                        onClick = { type = LocationType.STORE },
                        label = { Text(if (isAmharic) "ስቶር (Store)" else "Store") }
                    )
                    FilterChip(
                        selected = type == LocationType.SHOP,
                        onClick = { type = LocationType.SHOP },
                        label = { Text(if (isAmharic) "ሱቅ (Shop)" else "Shop") }
                    )
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(if (isAmharic) "ስም (ለምሳሌ ጎሮ ስቶር)" else "Name (e.g. Goro Store)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = desc,
                    onValueChange = { desc = it },
                    label = { Text("Note (Optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(name, type, desc) },
                enabled = !isBusy && name.isNotBlank()
            ) {
                Text(if (isAmharic) "አስቀምጥ" else "Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun ItemEditorDialog(
    title: String,
    initialItem: InventoryItem?,
    isAdmin: Boolean,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (name: String, brand: String?, category: String?, qty: Long, cost: Double, sell: Double, low: Long) -> Unit
) {
    var name by remember { mutableStateOf(initialItem?.name ?: "") }
    var brand by remember { mutableStateOf(initialItem?.brand ?: "") }
    var category by remember { mutableStateOf(initialItem?.category ?: "") }
    var qtyText by remember { mutableStateOf((initialItem?.quantity ?: 1L).toString()) }
    var costText by remember { mutableStateOf((initialItem?.costPrice ?: 0.0).let { if (it == 0.0) "" else it.toString() }) }
    var sellText by remember { mutableStateOf((initialItem?.defaultSellingPrice ?: 0.0).let { if (it == 0.0) "" else it.toString() }) }
    var lowText by remember { mutableStateOf((initialItem?.lowStockThreshold ?: 3L).toString()) }

    val qty = qtyText.toLongOrNull() ?: -1L
    val cost = costText.toDoubleOrNull() ?: 0.0
    val sell = sellText.toDoubleOrNull() ?: 0.0
    val low = lowText.toLongOrNull() ?: 3L

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Item Name (e.g. Toyota Corolla Mirror)") },
                    enabled = initialItem == null || isAdmin,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = brand,
                        onValueChange = { brand = it },
                        label = { Text("Brand") },
                        enabled = initialItem == null || isAdmin,
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = qtyText,
                        onValueChange = { qtyText = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Quantity") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = costText,
                        onValueChange = { costText = it },
                        label = { Text("Cost Price") },
                        enabled = initialItem == null || isAdmin,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = sellText,
                        onValueChange = { sellText = it },
                        label = { Text("Default Sell") },
                        enabled = initialItem == null || isAdmin,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                if (initialItem == null || isAdmin) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = category,
                            onValueChange = { category = it },
                            label = { Text("Category (Opt)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = lowText,
                            onValueChange = { lowText = it.filter { ch -> ch.isDigit() } },
                            label = { Text("Low Alert") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(name, brand, category, qty, cost, sell, low) },
                enabled = !isBusy && name.isNotBlank() && qty >= 0
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TransferStockDialog(
    sourceItem: InventoryItem,
    targetLocations: List<StockLocation>,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onTransfer: (StockLocation, Long) -> Unit
) {
    var selectedTarget by remember(targetLocations) { mutableStateOf(targetLocations.firstOrNull()) }
    var expanded by remember { mutableStateOf(false) }
    var qtyText by remember { mutableStateOf("1") }
    val qty = qtyText.toLongOrNull() ?: 0L

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Transfer ${sourceItem.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("From: ${sourceItem.locationName} (Available: ${sourceItem.quantity})")
                ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
                    OutlinedTextField(
                        value = selectedTarget?.name ?: "",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Move To") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
                        modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable, enabled = true).fillMaxWidth()
                    )
                    ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                        targetLocations.forEach { loc ->
                            DropdownMenuItem(
                                text = { Text(loc.name) },
                                onClick = {
                                    selectedTarget = loc
                                    expanded = false
                                }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = qtyText,
                    onValueChange = { qtyText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Quantity to Move") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    isError = qty > sourceItem.quantity,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { selectedTarget?.let { onTransfer(it, qty) } },
                enabled = !isBusy && selectedTarget != null && qty in 1L..sourceItem.quantity
            ) {
                Text("Transfer")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
