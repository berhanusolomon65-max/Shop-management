package com.example.util

data class AppLabels(
    val isAmharic: Boolean
) {
    val tabSale get() = if (isAmharic) "ሽያጭ" else "Sale"
    val tabStock get() = if (isAmharic) "ስቶክ" else "Stock"
    val tabCredit get() = if (isAmharic) "ክሬዲት" else "Credit"
    val tabReport get() = if (isAmharic) "ሪፖርት" else "Report"
    val tabActivity get() = if (isAmharic) "አክቲቪቲ" else "Activity"

    val todaySales get() = if (isAmharic) "የዛሬ ሽያጭ" else "Today Sale"
    val monthSales get() = if (isAmharic) "የወር ሽያጭ" else "Month Sale"
    val yearSales get() = if (isAmharic) "የዓመት ሽያጭ" else "Year Sale"
    val allSales get() = if (isAmharic) "ጠቅላላ ሽያጭ" else "All Sale"

    val shopLabel get() = if (isAmharic) "ሱቅ" else "Shop"
    val storeLabel get() = if (isAmharic) "ስቶር" else "Store"
    val searchItemsHint get() = if (isAmharic) "እቃ ይፈልጉ (ለምሳሌ ቶዮታ)..." else "Search items (e.g. Toyota)..."
    val searchPersonHint get() = if (isAmharic) "በስም ይፈልጉ (ለምሳሌ ቶሎሳ)..." else "Search by name (e.g. Tolosa)..."

    val sellOnCash get() = if (isAmharic) "በካሽ ሽጥ" else "Sell on Cash"
    val sellOnCredit get() = if (isAmharic) "በክሬዲት ሽጥ" else "Sell on Credit"
    val confirmSale get() = if (isAmharic) "ሽያጭ አረጋግጥ" else "Confirm Sale"

    val creditGiven get() = if (isAmharic) "የሰጠሁት ክሬዲት" else "Credit I Given"
    val creditReceived get() = if (isAmharic) "የተቀበልኩት ክሬዲት" else "Credit I Received"
    val newCreditGiven get() = if (isAmharic) "አዲስ የሰጠሁት ክሬዲት" else "New Credit I Given"
    val newCreditReceived get() = if (isAmharic) "አዲስ የተቀበልኩት ክሬዲት" else "New Credit I Received"

    val paid get() = if (isAmharic) "የተከፈለ" else "Paid"
    val notPaid get() = if (isAmharic) "ያልተከፈለ" else "Not Paid"
    val partial get() = if (isAmharic) "በከፊል" else "Partial"

    val exportPdf get() = if (isAmharic) "ፒዲኤፍ አውጣ" else "Export PDF"
    val exportExcel get() = if (isAmharic) "ኤክሴል አውጣ" else "Export Excel"

    val today get() = if (isAmharic) "ዛሬ" else "Today"
    val thisMonth get() = if (isAmharic) "ይህ ወር" else "This Month"
    val allTime get() = if (isAmharic) "ሁሉም" else "All Time"
    val customRange get() = if (isAmharic) "ቀን ምረጥ" else "Custom Date"
    val startDate get() = if (isAmharic) "መነሻ ቀን" else "Start Date"
    val endDate get() = if (isAmharic) "መድረሻ ቀን" else "End Date"

    val adminLabel get() = if (isAmharic) "አድሚን" else "Admin"
    val workerLabel get() = if (isAmharic) "ሰራተኛ" else "Worker"
}
