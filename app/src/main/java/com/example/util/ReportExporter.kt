package com.example.util

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.data.CreditDirection
import com.example.data.CreditRecord
import com.example.data.CreditStatus
import com.example.data.SaleRecord
import java.io.File
import java.io.FileOutputStream

data class ExportResult(
    val fileName: String,
    val uri: Uri,
    val mimeType: String,
    val savedToDownloads: Boolean
)

object ReportExporter {

    fun exportPdfReport(
        context: Context,
        shopName: String,
        reportTitle: String,
        periodLabel: String,
        credits: List<CreditRecord>,
        sales: List<SaleRecord>,
        includeSalesSummary: Boolean,
        isAmharic: Boolean,
        filePrefix: String = "ShopLedger"
    ): Result<ExportResult> {
        return runCatching {
            val pdfDocument = PdfDocument()
            val pageWidth = 595 // A4 width in pt
            val pageHeight = 842
            val margin = 32f
            val contentWidth = pageWidth - margin * 2

            val titlePaint = Paint().apply {
                color = Color.parseColor("#0F5132")
                textSize = 18f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val subPaint = Paint().apply {
                color = Color.parseColor("#374151")
                textSize = 10f
            }
            val sectionPaint = Paint().apply {
                color = Color.parseColor("#111827")
                textSize = 12f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val headerBgPaint = Paint().apply {
                color = Color.parseColor("#0F5132")
                style = Paint.Style.FILL
            }
            val headerTextPaint = Paint().apply {
                color = Color.WHITE
                textSize = 9.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val cellPaint = Paint().apply {
                color = Color.parseColor("#1F2937")
                textSize = 9f
            }
            val paidPaint = Paint().apply {
                color = Color.parseColor("#15803D")
                textSize = 9f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val notPaidPaint = Paint().apply {
                color = Color.parseColor("#B91C1C")
                textSize = 9f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val stripePaint = Paint().apply {
                color = Color.parseColor("#F3F4F6")
                style = Paint.Style.FILL
            }
            val linePaint = Paint().apply {
                color = Color.parseColor("#D1D5DB")
                strokeWidth = 0.8f
            }
            val summaryBoxPaint = Paint().apply {
                color = Color.parseColor("#ECFDF5")
                style = Paint.Style.FILL
            }

            var pageNum = 1
            var page = pdfDocument.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
            var canvas = page.canvas
            var y = margin + 12f

            fun newPageIfNeeded(requiredHeight: Float) {
                if (y + requiredHeight > pageHeight - margin) {
                    pdfDocument.finishPage(page)
                    pageNum++
                    page = pdfDocument.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                    canvas = page.canvas
                    y = margin + 12f
                }
            }

            // Header
            canvas.drawText("$shopName - $reportTitle", margin, y, titlePaint)
            y += 16f
            canvas.drawText("Period (EC): $periodLabel", margin, y, subPaint)
            y += 13f
            val generatedDate = EthiopianCalendar.formatDateTimeWithSeconds(System.currentTimeMillis(), isAmharic)
            canvas.drawText("Generated (EC): $generatedDate", margin, y, subPaint)
            y += 10f
            canvas.drawLine(margin, y, pageWidth - margin, y, linePaint)
            y += 18f

            if (includeSalesSummary) {
                val totalSalesAmount = sales.sumOf { it.totalAmount }
                val totalCash = sales.filter { it.paymentMethod == "CASH" }.sumOf { it.totalAmount }
                val totalCreditSales = sales.filter { it.paymentMethod == "CREDIT" }.sumOf { it.totalAmount }
                val totalProfit = sales.sumOf { it.profitAmount }
                val totalQtySold = sales.sumOf { it.quantity }

                canvas.drawText("Sales & Profit Summary", margin, y, sectionPaint)
                y += 14f
                canvas.drawRect(margin, y - 10f, pageWidth - margin, y + 40f, summaryBoxPaint)
                canvas.drawText("Items Sold: $totalQtySold   |   Total Sales: ${formatEtb(totalSalesAmount)}   |   Net Profit: ${formatEtb(totalProfit)}", margin + 8f, y + 6f, cellPaint)
                canvas.drawText("Cash Sales: ${formatEtb(totalCash)}   |   Credit Sales: ${formatEtb(totalCreditSales)}", margin + 8f, y + 24f, cellPaint)
                y += 56f
            }

            // Credit Table — Strictly follows user's exact column design:
            // Name | Item | Qty | Amount | Credit Payment | Paid / Not Paid | Date (EC)
            // Notice: NO repetitive "Type: Credit I Given" column!
            if (credits.isNotEmpty()) {
                newPageIfNeeded(70f)
                canvas.drawText("Credit Ledger Details", margin, y, sectionPaint)
                y += 14f

                val colX = floatArrayOf(
                    margin,             // Name
                    margin + 96f,       // Item
                    margin + 206f,      // Qty
                    margin + 240f,      // Amount
                    margin + 312f,      // Credit Payment
                    margin + 392f,      // Paid / Not Paid
                    margin + 464f       // Date (EC)
                )

                fun drawCreditTableHeader() {
                    canvas.drawRect(margin, y - 12f, pageWidth - margin, y + 8f, headerBgPaint)
                    canvas.drawText("Name", colX[0] + 4f, y, headerTextPaint)
                    canvas.drawText("Item", colX[1] + 2f, y, headerTextPaint)
                    canvas.drawText("Qty", colX[2] + 2f, y, headerTextPaint)
                    canvas.drawText("Amount", colX[3] + 2f, y, headerTextPaint)
                    canvas.drawText("Credit Pay", colX[4] + 2f, y, headerTextPaint)
                    canvas.drawText("Status", colX[5] + 2f, y, headerTextPaint)
                    canvas.drawText("Date (EC)", colX[6] + 2f, y, headerTextPaint)
                    y += 18f
                }

                drawCreditTableHeader()

                credits.forEachIndexed { idx, record ->
                    if (y + 24f > pageHeight - margin - 50f) {
                        newPageIfNeeded(80f)
                        drawCreditTableHeader()
                    }
                    if (idx % 2 == 1) {
                        canvas.drawRect(margin, y - 12f, pageWidth - margin, y + 8f, stripePaint)
                    }
                    val statusLabel = when (record.status) {
                        CreditStatus.PAID.name -> "Paid"
                        CreditStatus.PARTIAL.name -> "Partial (${formatEtb(record.remainingAmount)})"
                        else -> "Not Paid"
                    }
                    val statusPaintToUse = if (record.status == CreditStatus.PAID.name) paidPaint else notPaidPaint

                    canvas.drawText(record.personName.take(16), colX[0] + 4f, y, cellPaint)
                    canvas.drawText(record.itemName.take(18), colX[1] + 2f, y, cellPaint)
                    canvas.drawText(record.quantity.toString(), colX[2] + 2f, y, cellPaint)
                    canvas.drawText(formatEtb(record.totalAmount), colX[3] + 2f, y, cellPaint)
                    canvas.drawText(formatEtb(record.paidAmount), colX[4] + 2f, y, cellPaint)
                    canvas.drawText(statusLabel.take(14), colX[5] + 2f, y, statusPaintToUse)
                    canvas.drawText(EthiopianCalendar.fromMillis(record.creditEpochMillis).toKey(), colX[6] + 2f, y, cellPaint)
                    y += 20f
                }

                // Bottom Totals: Total, Total Paid, Total Not Paid
                newPageIfNeeded(56f)
                y += 4f
                canvas.drawLine(margin, y, pageWidth - margin, y, linePaint)
                y += 14f
                val totalAmt = credits.sumOf { it.totalAmount }
                val totalPaid = credits.sumOf { it.paidAmount }
                val totalNotPaid = credits.sumOf { it.remainingAmount }

                canvas.drawRect(margin, y - 12f, pageWidth - margin, y + 32f, summaryBoxPaint)
                canvas.drawText("Total Amount: ${formatEtb(totalAmt)}", margin + 8f, y + 4f, sectionPaint)
                canvas.drawText("Total Paid: ${formatEtb(totalPaid)}", margin + 195f, y + 4f, paidPaint)
                canvas.drawText("Total Not Paid: ${formatEtb(totalNotPaid)}", margin + 355f, y + 4f, notPaidPaint)
                y += 46f

                val byPerson = credits.groupBy { it.personName.trim().lowercase() }
                if (byPerson.size > 1) {
                    newPageIfNeeded(60f)
                    canvas.drawText("Summary by Customer / Person", margin, y, sectionPaint)
                    y += 14f
                    byPerson.values.forEach { personRecords ->
                        newPageIfNeeded(20f)
                        val pName = personRecords.first().personName.trim().take(22)
                        val pTot = personRecords.sumOf { it.totalAmount }
                        val pPd = personRecords.sumOf { it.paidAmount }
                        val pRem = personRecords.sumOf { it.remainingAmount }
                        canvas.drawText(
                            "$pName (${personRecords.size})  —  Total: ${formatEtb(pTot)}  |  Paid: ${formatEtb(pPd)}  |  Not Paid: ${formatEtb(pRem)}",
                            margin + 4f,
                            y,
                            cellPaint
                        )
                        y += 16f
                    }
                    y += 8f
                }
            }

            if (includeSalesSummary && sales.isNotEmpty()) {
                newPageIfNeeded(60f)
                canvas.drawText("Recent Sales Records", margin, y, sectionPaint)
                y += 14f
                val sColX = floatArrayOf(margin, margin + 125f, margin + 215f, margin + 255f, margin + 335f, margin + 415f, margin + 470f)
                canvas.drawRect(margin, y - 12f, pageWidth - margin, y + 8f, headerBgPaint)
                canvas.drawText("Item", sColX[0] + 4f, y, headerTextPaint)
                canvas.drawText("Location", sColX[1] + 2f, y, headerTextPaint)
                canvas.drawText("Qty", sColX[2] + 2f, y, headerTextPaint)
                canvas.drawText("Total", sColX[3] + 2f, y, headerTextPaint)
                canvas.drawText("Profit", sColX[4] + 2f, y, headerTextPaint)
                canvas.drawText("Mode", sColX[5] + 2f, y, headerTextPaint)
                canvas.drawText("Date(EC)", sColX[6] + 2f, y, headerTextPaint)
                y += 18f

                sales.take(60).forEachIndexed { idx, sale ->
                    if (y + 20f > pageHeight - margin) {
                        newPageIfNeeded(40f)
                    }
                    if (idx % 2 == 1) {
                        canvas.drawRect(margin, y - 12f, pageWidth - margin, y + 8f, stripePaint)
                    }
                    canvas.drawText(sale.itemName.take(20), sColX[0] + 4f, y, cellPaint)
                    canvas.drawText(sale.locationName.take(14), sColX[1] + 2f, y, cellPaint)
                    canvas.drawText(sale.quantity.toString(), sColX[2] + 2f, y, cellPaint)
                    canvas.drawText(formatEtb(sale.totalAmount), sColX[3] + 2f, y, cellPaint)
                    canvas.drawText(formatEtb(sale.profitAmount), sColX[4] + 2f, y, cellPaint)
                    canvas.drawText(sale.paymentMethod, sColX[5] + 2f, y, cellPaint)
                    canvas.drawText(EthiopianCalendar.fromMillis(sale.saleEpochMillis).toKey(), sColX[6] + 2f, y, cellPaint)
                    y += 18f
                }
            }

            pdfDocument.finishPage(page)

            val ecKey = EthiopianCalendar.today().toKey()
            val cleanPrefix = sanitizePrefix(filePrefix)
            val fileName = "${cleanPrefix}_EC_${ecKey}_${System.currentTimeMillis() % 100000}.pdf"
            saveBytesToDownloadsOrCache(context, fileName, "application/pdf") { out ->
                pdfDocument.writeTo(out)
            }.also {
                pdfDocument.close()
            }
        }
    }

    fun exportExcelCsvReport(
        context: Context,
        shopName: String,
        reportTitle: String,
        periodLabel: String,
        credits: List<CreditRecord>,
        sales: List<SaleRecord>,
        includeSalesSummary: Boolean,
        filePrefix: String = "ShopLedger"
    ): Result<ExportResult> {
        return runCatching {
            val sb = StringBuilder()
            // UTF-8 BOM for clean Excel Amharic/Unicode opening
            sb.append('\uFEFF')
            sb.appendLine("\"$shopName - $reportTitle\"")
            sb.appendLine("\"Period (EC)\",\"$periodLabel\"")
            sb.appendLine()

            if (credits.isNotEmpty()) {
                sb.appendLine("Name,Item,Qty,Amount,Credit Payment,Remaining (Not Paid),Status,Date (EC),Notes")
                credits.forEach { c ->
                    val statusText = when (c.status) {
                        CreditStatus.PAID.name -> "Paid"
                        CreditStatus.PARTIAL.name -> "Partial"
                        else -> "Not Paid"
                    }
                    val escPerson = c.personName.replace("\"", "\"\"")
                    val escItem = c.itemName.replace("\"", "\"\"")
                    val escNotes = (c.notes ?: "").replace("\"", "\"\"")
                    val ecDate = "${EthiopianCalendar.fromMillis(c.creditEpochMillis).toKey()} ${EthiopianCalendar.formatTime(c.creditEpochMillis)}"
                    sb.appendLine("\"$escPerson\",\"$escItem\",${c.quantity},${c.totalAmount},${c.paidAmount},${c.remainingAmount},\"$statusText\",\"$ecDate\",\"$escNotes\"")
                }
                val totalAmt = credits.sumOf { it.totalAmount }
                val totalPaid = credits.sumOf { it.paidAmount }
                val totalNotPaid = credits.sumOf { it.remainingAmount }
                sb.appendLine("\"TOTAL\",,,$totalAmt,$totalPaid,$totalNotPaid,,,")
                sb.appendLine()

                val byPerson = credits.groupBy { it.personName.trim().lowercase() }
                if (byPerson.size > 1) {
                    sb.appendLine("Customer / Person,Items,Total Amount,Paid,Remaining (Not Paid)")
                    byPerson.values.forEach { personRecords ->
                        val pName = personRecords.first().personName.trim().replace("\"", "\"\"")
                        sb.appendLine("\"$pName\",${personRecords.size},${personRecords.sumOf { it.totalAmount }},${personRecords.sumOf { it.paidAmount }},${personRecords.sumOf { it.remainingAmount }}")
                    }
                    sb.appendLine()
                }
            }

            if (includeSalesSummary && sales.isNotEmpty()) {
                sb.appendLine("Item,Location,Qty,Unit Price,Total Amount,Profit,Payment Method,Worker,Date (EC)")
                sales.forEach { s ->
                    val escItem = s.itemName.replace("\"", "\"\"")
                    val escLoc = s.locationName.replace("\"", "\"\"")
                    val escWorker = s.workerName.replace("\"", "\"\"")
                    val ecDate = "${EthiopianCalendar.fromMillis(s.saleEpochMillis).toKey()} ${EthiopianCalendar.formatTime(s.saleEpochMillis)}"
                    sb.appendLine("\"$escItem\",\"$escLoc\",${s.quantity},${s.unitSellingPrice},${s.totalAmount},${s.profitAmount},\"${s.paymentMethod}\",\"$escWorker\",\"$ecDate\"")
                }
                sb.appendLine("\"TOTAL\",,${sales.sumOf { it.quantity }},,${sales.sumOf { it.totalAmount }},${sales.sumOf { it.profitAmount }},,,")
            }

            val ecKey = EthiopianCalendar.today().toKey()
            val cleanPrefix = sanitizePrefix(filePrefix)
            val fileName = "${cleanPrefix}_EC_${ecKey}_${System.currentTimeMillis() % 100000}.csv"
            saveBytesToDownloadsOrCache(context, fileName, "text/csv") { out ->
                out.write(sb.toString().toByteArray(Charsets.UTF_8))
            }
        }
    }

    private fun sanitizePrefix(raw: String): String {
        val cleaned = raw.trim().replace(Regex("[^A-Za-z0-9_\\-]"), "_").replace(Regex("_+"), "_").trim('_')
        return cleaned.ifEmpty { "ShopLedger" }.take(48)
    }

    private fun saveBytesToDownloadsOrCache(
        context: Context,
        fileName: String,
        mimeType: String,
        writer: (java.io.OutputStream) -> Unit
    ): ExportResult {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, mimeType)
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/ShopLedger")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            if (uri != null) {
                resolver.openOutputStream(uri)?.use { out ->
                    writer(out)
                }
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                return ExportResult(fileName, uri, mimeType, savedToDownloads = true)
            }
        }

        // Fallback to app cache + FileProvider (zero storage permissions needed)
        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(exportDir, fileName)
        FileOutputStream(file).use { out ->
            writer(out)
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        return ExportResult(fileName, uri, mimeType, savedToDownloads = false)
    }

    fun openOrShareExport(context: Context, exportResult: ExportResult) {
        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(exportResult.uri, exportResult.mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(viewIntent, exportResult.fileName)
        try {
            context.startActivity(chooser)
        } catch (_: Exception) {
            shareExport(context, exportResult)
        }
    }

    fun shareExport(context: Context, exportResult: ExportResult) {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = exportResult.mimeType
            putExtra(Intent.EXTRA_STREAM, exportResult.uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(shareIntent, exportResult.fileName))
    }
}
