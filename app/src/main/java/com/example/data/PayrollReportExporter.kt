package com.example.data

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.ui.EmployeePayrollItem
import com.example.ui.MonthlyOverview
import com.example.ui.PayrollDashboardSummary
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToLong

enum class PayrollExportFormat(
    val label: String,
    val title: String,
    val subtitle: String,
    val extension: String,
    val mimeType: String
) {
    PDF(
        label = "PDF",
        title = "PDF Statement",
        subtitle = "Landscape A4 accounting ledger ready to print or share",
        extension = "pdf",
        mimeType = "application/pdf"
    ),
    CSV(
        label = "CSV",
        title = "CSV Spreadsheet",
        subtitle = "Excel, Google Sheets & Tally compatible raw columns",
        extension = "csv",
        mimeType = "text/csv"
    )
}

enum class PayrollExportScope(val label: String) {
    ALL("All Staff"),
    WITH_SALARY("With Salary"),
    PAID("Paid Only"),
    PENDING("Pending Only")
}

object PayrollReportExporter {

    private const val PAGE_WIDTH = 842   // A4 Landscape (pt)
    private const val PAGE_HEIGHT = 595  // A4 Landscape (pt)
    private const val MARGIN_H = 28f
    private const val CONTENT_WIDTH = PAGE_WIDTH - (MARGIN_H * 2f) // 786f

    private const val EXPORTS_DIR_NAME = "exports"

    fun filterItems(
        items: List<EmployeePayrollItem>,
        scope: PayrollExportScope
    ): List<EmployeePayrollItem> = when (scope) {
        PayrollExportScope.ALL -> items
        PayrollExportScope.WITH_SALARY -> items.filter { it.hasSalary || it.isPaid }
        PayrollExportScope.PAID -> items.filter { it.isPaid }
        PayrollExportScope.PENDING -> items.filter { it.hasSalary && !it.isPaid }
    }

    fun suggestedFileName(
        period: PayrollPeriod,
        format: PayrollExportFormat
    ): String {
        val cycleSlug = when (period.cycle) {
            PayrollCycle.WEEKLY -> "Weekly"
            PayrollCycle.BIWEEKLY_15 -> "BiWeekly15"
            PayrollCycle.MONTHLY -> "Monthly"
        }
        val safeKey = period.periodKey.replace(Regex("[^A-Za-z0-9_-]"), "_")
        return "StaffCheck_Payroll_${cycleSlug}_${safeKey}.${format.extension}"
    }

    fun summaryFromMonthlyOverview(
        monthKey: String,
        overview: MonthlyOverview
    ): PayrollDashboardSummary {
        val period = DateHelper.monthlyPayrollPeriod(monthKey)
        val items = overview.employeeReports.map { report ->
            EmployeePayrollItem(report = report, savedRecord = null)
        }
        val eligible = items.filter { it.hasSalary }
        val noSalary = items.filter { !it.hasSalary }
        val pendingTotal = eligible.sumOf { it.netPayable }
        return PayrollDashboardSummary(
            period = period,
            totalNetPayable = pendingTotal,
            totalPaidAmount = 0.0,
            totalPendingAmount = pendingTotal,
            totalOvertimeMinutes = overview.totalOvertimeMinutes,
            totalAutoOvertimePay = overview.totalAutoOvertimePay,
            paidStaffCount = 0,
            pendingStaffCount = eligible.size,
            noSalaryStaffCount = noSalary.size,
            items = items
        )
    }

    fun writeToUri(
        context: Context,
        uri: Uri,
        workspaceName: String,
        summary: PayrollDashboardSummary,
        scope: PayrollExportScope,
        format: PayrollExportFormat
    ): Result<Unit> = runCatching {
        val items = filterItems(summary.items, scope)
        val stream = context.contentResolver.openOutputStream(uri, "wt")
            ?: context.contentResolver.openOutputStream(uri)
            ?: error("Unable to open destination file for writing.")
        stream.use { out ->
            when (format) {
                PayrollExportFormat.CSV -> writeCsvToStream(out, workspaceName, summary, items, scope)
                PayrollExportFormat.PDF -> writePdfToStream(out, workspaceName, summary, items, scope)
            }
            out.flush()
        }
    }

    fun exportToCacheFile(
        context: Context,
        workspaceName: String,
        summary: PayrollDashboardSummary,
        scope: PayrollExportScope,
        format: PayrollExportFormat
    ): Result<File> = runCatching {
        val items = filterItems(summary.items, scope)
        val exportsDir = File(context.cacheDir, EXPORTS_DIR_NAME).apply {
            if (!exists()) mkdirs()
        }
        cleanupOldExports(exportsDir)
        val outFile = File(exportsDir, suggestedFileName(summary.period, format))
        FileOutputStream(outFile).use { fos ->
            when (format) {
                PayrollExportFormat.CSV -> writeCsvToStream(fos, workspaceName, summary, items, scope)
                PayrollExportFormat.PDF -> writePdfToStream(fos, workspaceName, summary, items, scope)
            }
            fos.flush()
        }
        outFile
    }

    fun buildShareIntent(
        context: Context,
        file: File,
        period: PayrollPeriod,
        format: PayrollExportFormat,
        workspaceName: String
    ): Intent {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val cycleTitle = cycleReportTitle(period.cycle)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = format.mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(
                Intent.EXTRA_SUBJECT,
                "$workspaceName — $cycleTitle (${period.displayTitle})"
            )
            putExtra(
                Intent.EXTRA_TEXT,
                "Attached is the ${period.cycle.label} payroll accounting report (${format.label}) for $workspaceName covering ${period.displayTitle}."
            )
            clipData = ClipData.newRawUri(file.name, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(shareIntent, "Share ${format.label} Payroll Report")
    }

    fun buildCsvContent(
        workspaceName: String,
        summary: PayrollDashboardSummary,
        items: List<EmployeePayrollItem>,
        scope: PayrollExportScope
    ): String {
        val period = summary.period
        val generatedAt = currentTimestampLabel()
        val refMonthDays = period.daysInReferenceMonth.coerceAtLeast(28)

        val totalBase = items.sumOf { it.baseSalary }
        val totalPaidDays = items.sumOf { it.report.paidDays }
        val totalUnpaidDays = items.sumOf { it.report.unpaidDays }
        val totalEarned = items.sumOf { it.attendanceEarned }
        val totalBonus = items.sumOf { it.overtimeBonus }
        val totalAdvance = items.sumOf { it.advanceDeduction }
        val totalNet = items.sumOf { it.netPayable }
        val totalPaidAmount = items.filter { it.isPaid }.sumOf { it.netPayable }
        val totalPendingAmount = items.filter { it.hasSalary && !it.isPaid }.sumOf { it.netPayable }

        val totalOvertimeHours = items.sumOf { it.report.totalOvertimeMinutes } / 60.0
        val totalAutoOtPay = items.sumOf { it.autoOvertimePay }

        val sb = StringBuilder()
        // UTF-8 BOM so Microsoft Excel renders ₹ and Unicode staff names cleanly
        sb.append('\uFEFF')

        // Accounting Report Header Block
        sb.appendCsvRow("Report", "${cycleReportTitle(period.cycle)} (StaffCheck)")
        sb.appendCsvRow("Workspace", workspaceName)
        sb.appendCsvRow("Payroll Cycle", period.subtitle)
        sb.appendCsvRow("Pay Period", period.displayTitle)
        sb.appendCsvRow("Start Date", period.startDateKey)
        sb.appendCsvRow("End Date", period.endDateKey)
        sb.appendCsvRow("Cycle Days", period.periodDays.toString())
        sb.appendCsvRow("Reference Month Days (Rate Divisor)", refMonthDays.toString())
        sb.appendCsvRow("Export Scope", scope.label)
        sb.appendCsvRow("Staff Count", items.size.toString())
        sb.appendCsvRow("Total Overtime Hours", formatCsvDecimal(totalOvertimeHours))
        sb.appendCsvRow("Total Auto Overtime Pay (INR)", formatCsvDecimal(totalAutoOtPay))
        sb.appendCsvRow("Total Net Payable (INR)", formatCsvDecimal(totalNet))
        sb.appendCsvRow("Total Paid Out (INR)", formatCsvDecimal(totalPaidAmount))
        sb.appendCsvRow("Total Pending Due (INR)", formatCsvDecimal(totalPendingAmount))
        sb.appendCsvRow("Generated At", generatedAt)
        sb.appendLine()

        // Column Headers
        sb.appendCsvRow(
            "Employee Code",
            "Employee Name",
            "Department",
            "Role",
            "Email",
            "Phone",
            "Monthly Base Salary (INR)",
            "Per-Day Rate (INR)",
            "Standard Daily Hours",
            "OT Rate Multiplier",
            "Cycle Days",
            "Present Days",
            "Late Days",
            "Half Days",
            "Absent Days",
            "Leave Days",
            "Paid Days",
            "Unpaid Days",
            "Worked Hours",
            "Overtime Hours",
            "Auto OT Pay (INR)",
            "Attendance Earned (INR)",
            "Overtime / Bonus (INR)",
            "Advance / Deduction (INR)",
            "Net Payable (INR)",
            "Payment Status",
            "Payment Mode",
            "Paid Date",
            "Notes / Reference"
        )

        // Staff Ledger Rows
        for (item in items) {
            val emp = item.employee
            val rep = item.report
            val perDay = item.perDayRate(refMonthDays)
            val workedHours = rep.totalWorkedMinutes / 60.0
            val overtimeHours = rep.totalOvertimeMinutes / 60.0
            val statusLabel = when {
                item.isPaid -> "PAID"
                item.hasSalary -> "PENDING"
                else -> "NO SALARY"
            }
            sb.appendCsvRow(
                emp.employeeCode,
                emp.fullName,
                emp.department,
                emp.role,
                emp.email.orEmpty(),
                emp.phone.orEmpty(),
                formatCsvDecimal(item.baseSalary),
                formatCsvDecimal(perDay),
                formatCsvDecimal(emp.resolvedStandardDailyHours()),
                DateHelper.formatMultiplier(emp.resolvedOvertimeMultiplier()),
                period.periodDays.toString(),
                rep.presentDays.toString(),
                rep.lateDays.toString(),
                rep.halfDays.toString(),
                rep.absentDays.toString(),
                rep.leaveDays.toString(),
                formatCsvDecimal(rep.paidDays),
                formatCsvDecimal(rep.unpaidDays),
                formatCsvDecimal(workedHours),
                formatCsvDecimal(overtimeHours),
                formatCsvDecimal(item.autoOvertimePay),
                formatCsvDecimal(item.attendanceEarned),
                formatCsvDecimal(item.overtimeBonus),
                formatCsvDecimal(item.advanceDeduction),
                formatCsvDecimal(item.netPayable),
                statusLabel,
                item.paymentMode?.label.orEmpty(),
                item.paidDateKey.orEmpty(),
                item.note.orEmpty()
            )
        }

        // Totals Reconciliation Row
        sb.appendCsvRow(
            "TOTAL",
            "${items.size} Staff",
            "",
            "",
            "",
            "",
            formatCsvDecimal(totalBase),
            "",
            "",
            "",
            "",
            items.sumOf { it.report.presentDays }.toString(),
            items.sumOf { it.report.lateDays }.toString(),
            items.sumOf { it.report.halfDays }.toString(),
            items.sumOf { it.report.absentDays }.toString(),
            items.sumOf { it.report.leaveDays }.toString(),
            formatCsvDecimal(totalPaidDays),
            formatCsvDecimal(totalUnpaidDays),
            formatCsvDecimal(items.sumOf { it.report.totalWorkedMinutes } / 60.0),
            formatCsvDecimal(totalOvertimeHours),
            formatCsvDecimal(totalAutoOtPay),
            formatCsvDecimal(totalEarned),
            formatCsvDecimal(totalBonus),
            formatCsvDecimal(totalAdvance),
            formatCsvDecimal(totalNet),
            "Paid: ${items.count { it.isPaid }} | Pending: ${items.count { it.hasSalary && !it.isPaid }}",
            "",
            "",
            ""
        )

        return sb.toString()
    }

    fun writeCsvToStream(
        outputStream: OutputStream,
        workspaceName: String,
        summary: PayrollDashboardSummary,
        items: List<EmployeePayrollItem>,
        scope: PayrollExportScope
    ) {
        val content = buildCsvContent(workspaceName, summary, items, scope)
        outputStream.write(content.toByteArray(Charsets.UTF_8))
    }

    fun writePdfToStream(
        outputStream: OutputStream,
        workspaceName: String,
        summary: PayrollDashboardSummary,
        items: List<EmployeePayrollItem>,
        scope: PayrollExportScope
    ) {
        val document = PdfDocument()
        try {
            val period = summary.period
            val generatedAt = currentTimestampLabel()

            // Totals across exported items
            val totalBase = items.sumOf { it.baseSalary }
            val totalEarned = items.sumOf { it.attendanceEarned }
            val totalBonus = items.sumOf { it.overtimeBonus }
            val totalAdvance = items.sumOf { it.advanceDeduction }
            val totalNet = items.sumOf { it.netPayable }
            val paidItems = items.filter { it.isPaid }
            val pendingItems = items.filter { it.hasSalary && !it.isPaid }
            val paidTotal = paidItems.sumOf { it.netPayable }
            val pendingTotal = pendingItems.sumOf { it.netPayable }

            // Column layout (total width = 786f)
            val cols = listOf(
                PdfColumn("#", 24f, Paint.Align.CENTER),
                PdfColumn("Employee", 140f, Paint.Align.LEFT),
                PdfColumn("Department", 76f, Paint.Align.LEFT),
                PdfColumn("Monthly Base", 72f, Paint.Align.RIGHT),
                PdfColumn("P/L/H/A/Lv", 76f, Paint.Align.CENTER),
                PdfColumn("Paid Days", 54f, Paint.Align.RIGHT),
                PdfColumn("Earned", 68f, Paint.Align.RIGHT),
                PdfColumn("Bonus/OT", 62f, Paint.Align.RIGHT),
                PdfColumn("Adv/Cut", 62f, Paint.Align.RIGHT),
                PdfColumn("Net Payable", 76f, Paint.Align.RIGHT),
                PdfColumn("Status / Mode", 76f, Paint.Align.LEFT)
            )

            // Pre-paginate rows so we know total page count upfront for "Page X of Y"
            val rowHeight = 23f
            val firstPageTableStartY = 186f
            val nextPageTableStartY = 76f
            val tableHeaderHeight = 24f
            val footerReservedY = PAGE_HEIGHT - 34f
            val totalsAndSignOffHeight = 84f

            val pageChunks = mutableListOf<List<IndexedValue<EmployeePayrollItem>>>()
            val indexedItems = items.withIndex().toList()
            var cursor = 0
            while (cursor < indexedItems.size || pageChunks.isEmpty()) {
                val isFirst = pageChunks.isEmpty()
                val startY = (if (isFirst) firstPageTableStartY else nextPageTableStartY) + tableHeaderHeight
                val maxRowsFull = ((footerReservedY - startY) / rowHeight).toInt().coerceAtLeast(1)
                val remaining = indexedItems.size - cursor
                if (remaining <= 0) {
                    pageChunks.add(emptyList())
                    break
                }
                val chunkSize = remaining.coerceAtMost(maxRowsFull)
                pageChunks.add(indexedItems.subList(cursor, cursor + chunkSize))
                cursor += chunkSize
            }

            // Check whether totals + sign-off fits at the bottom of the last page
            val lastIsFirst = pageChunks.size == 1
            val lastTableStart = (if (lastIsFirst) firstPageTableStartY else nextPageTableStartY) + tableHeaderHeight
            val lastRowsBottom = lastTableStart + (pageChunks.last().size * rowHeight)
            val needsExtraSummaryPage = (lastRowsBottom + totalsAndSignOffHeight) > footerReservedY
            val totalPages = pageChunks.size + if (needsExtraSummaryPage) 1 else 0

            val paints = PdfPaints()

            pageChunks.forEachIndexed { pageIdx, chunk ->
                val pageNumber = pageIdx + 1
                val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
                val page = document.startPage(pageInfo)
                val canvas = page.canvas

                var y = if (pageIdx == 0) {
                    drawFirstPageHeader(
                        canvas = canvas,
                        paints = paints,
                        workspaceName = workspaceName,
                        period = period,
                        scope = scope,
                        generatedAt = generatedAt,
                        totalNet = totalNet,
                        paidTotal = paidTotal,
                        paidCount = paidItems.size,
                        pendingTotal = pendingTotal,
                        pendingCount = pendingItems.size,
                        totalBonus = totalBonus,
                        totalAdvance = totalAdvance,
                        staffCount = items.size
                    )
                    firstPageTableStartY
                } else {
                    drawContinuationHeader(
                        canvas = canvas,
                        paints = paints,
                        workspaceName = workspaceName,
                        period = period,
                        pageNumber = pageNumber,
                        totalPages = totalPages
                    )
                    nextPageTableStartY
                }

                // Table Column Header
                y = drawTableHeader(canvas, paints, cols, y, tableHeaderHeight)

                if (chunk.isEmpty() && pageIdx == 0) {
                    canvas.drawText(
                        "No staff payroll records matched the selected filter (${scope.label}).",
                        MARGIN_H + 10f,
                        y + 20f,
                        paints.bodyMuted
                    )
                    y += 34f
                } else {
                    chunk.forEachIndexed { localIdx, indexed ->
                        val item = indexed.value
                        val rep = item.report
                        val isStriped = localIdx % 2 == 1
                        if (isStriped) {
                            canvas.drawRect(
                                MARGIN_H,
                                y,
                                MARGIN_H + CONTENT_WIDTH,
                                y + rowHeight,
                                paints.zebraFill
                            )
                        }

                        val attCompact = "${rep.presentDays}/${rep.lateDays}/${rep.halfDays}/${rep.absentDays}/${rep.leaveDays}"
                        val paidDaysStr = "${DateHelper.formatDays(rep.paidDays)}/${period.periodDays}d"
                        val statusText = when {
                            item.isPaid -> "PAID${item.paymentMode?.let { " (${it.label})" }.orEmpty()}"
                            item.hasSalary -> "PENDING"
                            else -> "NO SALARY"
                        }

                        val rowValues = listOf(
                            "${indexed.index + 1}",
                            "${item.employee.employeeCode} ${item.employee.fullName}",
                            item.employee.department,
                            if (item.baseSalary > 0.0) formatPdfInr(item.baseSalary) else "—",
                            attCompact,
                            paidDaysStr,
                            if (item.hasSalary) formatPdfInr(item.attendanceEarned) else "—",
                            if (item.overtimeBonus > 0.0) "+${formatPdfInr(item.overtimeBonus)}" else "—",
                            if (item.advanceDeduction > 0.0) "-${formatPdfInr(item.advanceDeduction)}" else "—",
                            if (item.hasSalary) formatPdfInr(item.netPayable) else "—",
                            statusText
                        )

                        drawTableRow(
                            canvas = canvas,
                            paints = paints,
                            cols = cols,
                            values = rowValues,
                            topY = y,
                            rowHeight = rowHeight,
                            isPaid = item.isPaid,
                            isPending = item.hasSalary && !item.isPaid
                        )

                        y += rowHeight
                        canvas.drawLine(MARGIN_H, y, MARGIN_H + CONTENT_WIDTH, y, paints.hairline)
                    }
                }

                // Draw Grand Totals & Sign-off on last page if space permits
                if (pageIdx == pageChunks.lastIndex && !needsExtraSummaryPage) {
                    drawTotalsAndSignOff(
                        canvas = canvas,
                        paints = paints,
                        cols = cols,
                        startY = y + 4f,
                        staffCount = items.size,
                        totalBase = totalBase,
                        totalPaidDays = items.sumOf { it.report.paidDays },
                        totalEarned = totalEarned,
                        totalBonus = totalBonus,
                        totalAdvance = totalAdvance,
                        totalNet = totalNet,
                        paidCount = paidItems.size,
                        pendingCount = pendingItems.size
                    )
                }

                drawPageFooter(canvas, paints, generatedAt, pageNumber, totalPages)
                document.finishPage(page)
            }

            if (needsExtraSummaryPage) {
                val pageNumber = totalPages
                val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
                val page = document.startPage(pageInfo)
                val canvas = page.canvas

                drawContinuationHeader(
                    canvas = canvas,
                    paints = paints,
                    workspaceName = workspaceName,
                    period = period,
                    pageNumber = pageNumber,
                    totalPages = totalPages
                )
                drawTotalsAndSignOff(
                    canvas = canvas,
                    paints = paints,
                    cols = cols,
                    startY = nextPageTableStartY + 8f,
                    staffCount = items.size,
                    totalBase = totalBase,
                    totalPaidDays = items.sumOf { it.report.paidDays },
                    totalEarned = totalEarned,
                    totalBonus = totalBonus,
                    totalAdvance = totalAdvance,
                    totalNet = totalNet,
                    paidCount = paidItems.size,
                    pendingCount = pendingItems.size
                )
                drawPageFooter(canvas, paints, generatedAt, pageNumber, totalPages)
                document.finishPage(page)
            }

            document.writeTo(outputStream)
        } finally {
            document.close()
        }
    }

    private fun drawFirstPageHeader(
        canvas: Canvas,
        paints: PdfPaints,
        workspaceName: String,
        period: PayrollPeriod,
        scope: PayrollExportScope,
        generatedAt: String,
        totalNet: Double,
        paidTotal: Double,
        paidCount: Int,
        pendingTotal: Double,
        pendingCount: Int,
        totalBonus: Double,
        totalAdvance: Double,
        staffCount: Int
    ) {
        // Branded deep teal-slate header banner
        val bannerRect = RectF(MARGIN_H, 24f, MARGIN_H + CONTENT_WIDTH, 98f)
        canvas.drawRoundRect(bannerRect, 10f, 10f, paints.bannerFill)

        canvas.drawText(
            workspaceName.uppercase(Locale.getDefault()),
            MARGIN_H + 16f,
            46f,
            paints.bannerEyebrow
        )
        canvas.drawText(
            cycleReportTitle(period.cycle),
            MARGIN_H + 16f,
            68f,
            paints.bannerTitle
        )
        canvas.drawText(
            "Period: ${period.displayTitle} (${period.startDateKey} to ${period.endDateKey})  •  ${period.subtitle}  •  Scope: ${scope.label}",
            MARGIN_H + 16f,
            86f,
            paints.bannerSubtitle
        )

        // Right-aligned badge & metadata inside banner
        canvas.drawText(
            "STAFFCHECK ACCOUNTING",
            MARGIN_H + CONTENT_WIDTH - 16f,
            46f,
            paints.bannerRightEyebrow
        )
        canvas.drawText(
            "Generated: $generatedAt",
            MARGIN_H + CONTENT_WIDTH - 16f,
            66f,
            paints.bannerRightMeta
        )
        canvas.drawText(
            "Rate Divisor: ${period.daysInReferenceMonth} days  •  $staffCount staff",
            MARGIN_H + CONTENT_WIDTH - 16f,
            84f,
            paints.bannerRightMeta
        )

        // 4-Card Accounting KPI Strip
        val cardTop = 110f
        val cardBottom = 172f
        val gap = 10f
        val cardW = (CONTENT_WIDTH - gap * 3f) / 4f

        drawKpiBox(
            canvas = canvas,
            paints = paints,
            left = MARGIN_H,
            top = cardTop,
            width = cardW,
            bottom = cardBottom,
            label = "TOTAL NET PAYROLL",
            value = formatPdfInr(totalNet),
            sub = "$staffCount staff in statement",
            accentColor = Color.rgb(15, 118, 110)
        )
        drawKpiBox(
            canvas = canvas,
            paints = paints,
            left = MARGIN_H + (cardW + gap),
            top = cardTop,
            width = cardW,
            bottom = cardBottom,
            label = "PAID OUT ($paidCount STAFF)",
            value = formatPdfInr(paidTotal),
            sub = "Settled disbursements",
            accentColor = Color.rgb(21, 128, 61)
        )
        drawKpiBox(
            canvas = canvas,
            paints = paints,
            left = MARGIN_H + (cardW + gap) * 2f,
            top = cardTop,
            width = cardW,
            bottom = cardBottom,
            label = "PENDING DUE ($pendingCount STAFF)",
            value = formatPdfInr(pendingTotal),
            sub = "Unpaid payable balance",
            accentColor = Color.rgb(180, 83, 9)
        )
        drawKpiBox(
            canvas = canvas,
            paints = paints,
            left = MARGIN_H + (cardW + gap) * 3f,
            top = cardTop,
            width = cardW,
            bottom = cardBottom,
            label = "ADJUSTMENTS",
            value = "+${formatPdfInr(totalBonus)}",
            sub = "Bonus/OT • Cut: -${formatPdfInr(totalAdvance)}",
            accentColor = Color.rgb(71, 85, 105)
        )
    }

    private fun drawKpiBox(
        canvas: Canvas,
        paints: PdfPaints,
        left: Float,
        top: Float,
        width: Float,
        bottom: Float,
        label: String,
        value: String,
        sub: String,
        accentColor: Int
    ) {
        val rect = RectF(left, top, left + width, bottom)
        canvas.drawRoundRect(rect, 8f, 8f, paints.kpiFill)
        canvas.drawRoundRect(rect, 8f, 8f, paints.kpiStroke)

        val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentColor }
        canvas.drawRoundRect(RectF(left, top, left + 4f, bottom), 2f, 2f, accentPaint)

        canvas.drawText(label, left + 12f, top + 17f, paints.kpiLabel)
        val valPaint = Paint(paints.kpiValue).apply { color = accentColor }
        canvas.drawText(value, left + 12f, top + 38f, valPaint)
        canvas.drawText(ellipsize(sub, paints.kpiSub, width - 20f), left + 12f, top + 53f, paints.kpiSub)
    }

    private fun drawContinuationHeader(
        canvas: Canvas,
        paints: PdfPaints,
        workspaceName: String,
        period: PayrollPeriod,
        pageNumber: Int,
        totalPages: Int
    ) {
        canvas.drawText(
            "$workspaceName — ${cycleReportTitle(period.cycle)} (${period.displayTitle})",
            MARGIN_H,
            44f,
            paints.sectionTitle
        )
        canvas.drawText(
            "Continued • Page $pageNumber of $totalPages",
            MARGIN_H + CONTENT_WIDTH,
            44f,
            paints.rightMuted
        )
        canvas.drawLine(MARGIN_H, 54f, MARGIN_H + CONTENT_WIDTH, 54f, paints.accentDivider)
    }

    private fun drawTableHeader(
        canvas: Canvas,
        paints: PdfPaints,
        cols: List<PdfColumn>,
        topY: Float,
        height: Float
    ): Float {
        canvas.drawRoundRect(
            RectF(MARGIN_H, topY, MARGIN_H + CONTENT_WIDTH, topY + height),
            4f,
            4f,
            paints.tableHeaderFill
        )
        var x = MARGIN_H
        val baseline = topY + 15.5f
        for (col in cols) {
            val paint = when (col.align) {
                Paint.Align.RIGHT -> paints.tableHeaderRight
                Paint.Align.CENTER -> paints.tableHeaderCenter
                else -> paints.tableHeaderLeft
            }
            val drawX = when (col.align) {
                Paint.Align.RIGHT -> x + col.width - 5f
                Paint.Align.CENTER -> x + col.width / 2f
                else -> x + 5f
            }
            canvas.drawText(ellipsize(col.title, paint, col.width - 8f), drawX, baseline, paint)
            x += col.width
        }
        return topY + height
    }

    private fun drawTableRow(
        canvas: Canvas,
        paints: PdfPaints,
        cols: List<PdfColumn>,
        values: List<String>,
        topY: Float,
        rowHeight: Float,
        isPaid: Boolean,
        isPending: Boolean
    ) {
        var x = MARGIN_H
        val baseline = topY + (rowHeight * 0.66f)
        cols.forEachIndexed { idx, col ->
            val raw = values.getOrElse(idx) { "" }
            val paint = when {
                idx == 9 -> paints.bodyBoldRight // Net Payable
                idx == 10 && isPaid -> paints.statusPaid
                idx == 10 && isPending -> paints.statusPending
                col.align == Paint.Align.RIGHT -> paints.bodyRight
                col.align == Paint.Align.CENTER -> paints.bodyCenter
                else -> paints.bodyLeft
            }
            val drawX = when (col.align) {
                Paint.Align.RIGHT -> x + col.width - 5f
                Paint.Align.CENTER -> x + col.width / 2f
                else -> x + 5f
            }
            canvas.drawText(ellipsize(raw, paint, col.width - 8f), drawX, baseline, paint)
            x += col.width
        }
    }

    private fun drawTotalsAndSignOff(
        canvas: Canvas,
        paints: PdfPaints,
        cols: List<PdfColumn>,
        startY: Float,
        staffCount: Int,
        totalBase: Double,
        totalPaidDays: Double,
        totalEarned: Double,
        totalBonus: Double,
        totalAdvance: Double,
        totalNet: Double,
        paidCount: Int,
        pendingCount: Int
    ) {
        val rowH = 26f
        canvas.drawRoundRect(
            RectF(MARGIN_H, startY, MARGIN_H + CONTENT_WIDTH, startY + rowH),
            4f,
            4f,
            paints.totalsFill
        )
        canvas.drawRoundRect(
            RectF(MARGIN_H, startY, MARGIN_H + CONTENT_WIDTH, startY + rowH),
            4f,
            4f,
            paints.kpiStroke
        )

        val totals = listOf(
            "",
            "GRAND TOTAL ($staffCount Staff)",
            "",
            formatPdfInr(totalBase),
            "",
            "${DateHelper.formatDays(totalPaidDays)}d",
            formatPdfInr(totalEarned),
            "+${formatPdfInr(totalBonus)}",
            "-${formatPdfInr(totalAdvance)}",
            formatPdfInr(totalNet),
            "P:$paidCount / Due:$pendingCount"
        )

        var x = MARGIN_H
        val baseline = startY + 17f
        cols.forEachIndexed { idx, col ->
            val raw = totals.getOrElse(idx) { "" }
            if (raw.isNotEmpty()) {
                val paint = when (col.align) {
                    Paint.Align.RIGHT -> paints.totalsRight
                    Paint.Align.CENTER -> paints.totalsCenter
                    else -> paints.totalsLeft
                }
                val drawX = when (col.align) {
                    Paint.Align.RIGHT -> x + col.width - 5f
                    Paint.Align.CENTER -> x + col.width / 2f
                    else -> x + 5f
                }
                canvas.drawText(ellipsize(raw, paint, col.width - 8f), drawX, baseline, paint)
            }
            x += col.width
        }

        // Accountant / Admin Verification Sign-Off Lines
        val signY = startY + rowH + 34f
        val lineW = 190f
        canvas.drawLine(MARGIN_H, signY, MARGIN_H + lineW, signY, paints.signLine)
        canvas.drawText("Prepared By (Admin / HR)", MARGIN_H, signY + 13f, paints.kpiSub)

        val midX = MARGIN_H + (CONTENT_WIDTH - lineW) / 2f
        canvas.drawLine(midX, signY, midX + lineW, signY, paints.signLine)
        canvas.drawText("Verified By (Accountant)", midX, signY + 13f, paints.kpiSub)

        val rightX = MARGIN_H + CONTENT_WIDTH - lineW
        canvas.drawLine(rightX, signY, rightX + lineW, signY, paints.signLine)
        canvas.drawText("Authorized Signatory", rightX, signY + 13f, paints.kpiSub)
    }

    private fun drawPageFooter(
        canvas: Canvas,
        paints: PdfPaints,
        generatedAt: String,
        pageNumber: Int,
        totalPages: Int
    ) {
        val y = PAGE_HEIGHT - 16f
        canvas.drawLine(MARGIN_H, y - 12f, MARGIN_H + CONTENT_WIDTH, y - 12f, paints.hairline)
        canvas.drawText(
            "StaffCheck Payroll & Attendance Ledger • Generated $generatedAt • Figures in Indian Rupees (INR)",
            MARGIN_H,
            y,
            paints.footerLeft
        )
        canvas.drawText(
            "Page $pageNumber of $totalPages",
            MARGIN_H + CONTENT_WIDTH,
            y,
            paints.footerRight
        )
    }

    private fun cycleReportTitle(cycle: PayrollCycle): String = when (cycle) {
        PayrollCycle.WEEKLY -> "Weekly Payroll Accounting Report"
        PayrollCycle.BIWEEKLY_15 -> "Bi-Weekly (15-Day) Payroll Accounting Report"
        PayrollCycle.MONTHLY -> "Monthly Payroll Accounting Report"
    }

    private fun currentTimestampLabel(): String {
        val fmt = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault())
        return fmt.format(Date())
    }

    private fun formatCsvDecimal(amount: Double): String =
        String.format(Locale.US, "%.2f", amount.coerceAtLeast(0.0))

    private fun formatPdfInr(amount: Double): String {
        val safe = amount.coerceAtLeast(0.0)
        val rounded = safe.roundToLong()
        val formatter = NumberFormat.getNumberInstance(Locale("en", "IN"))
        formatter.maximumFractionDigits = 0
        return "₹${formatter.format(rounded)}"
    }

    private fun ellipsize(text: String, paint: Paint, maxWidth: Float): String {
        if (maxWidth <= 0f || paint.measureText(text) <= maxWidth) return text
        val ellipsis = "…"
        val ellipsisWidth = paint.measureText(ellipsis)
        val target = (maxWidth - ellipsisWidth).coerceAtLeast(0f)
        val count = paint.breakText(text, true, target, null)
        return if (count <= 0) ellipsis else text.substring(0, count) + ellipsis
    }

    private fun StringBuilder.appendCsvRow(vararg cells: String) {
        cells.forEachIndexed { idx, raw ->
            if (idx > 0) append(',')
            append(escapeCsvCell(raw))
        }
        append("\r\n")
    }

    private fun escapeCsvCell(raw: String): String {
        val sanitized = if (raw.isNotEmpty() && raw[0] in charArrayOf('=', '+', '-', '@', '\t', '\r')) {
            // Keep clean negative numbers safe only if strictly numeric, otherwise neutralize formula prefix
            val isPlainNumber = raw.toDoubleOrNull() != null
            if (isPlainNumber) raw else "'$raw"
        } else {
            raw
        }
        val needsQuotes = sanitized.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
        return if (needsQuotes) {
            "\"${sanitized.replace("\"", "\"\"")}\""
        } else {
            sanitized
        }
    }

    private fun cleanupOldExports(dir: File) {
        val files = dir.listFiles() ?: return
        if (files.size <= 10) return
        files.sortedBy { it.lastModified() }
            .take(files.size - 10)
            .forEach { it.delete() }
    }

    private data class PdfColumn(
        val title: String,
        val width: Float,
        val align: Paint.Align
    )

    private class PdfPaints {
        val bannerFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(15, 76, 92)
            style = Paint.Style.FILL
        }
        val bannerEyebrow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(153, 246, 228)
            textSize = 9f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val bannerTitle = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 18f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val bannerSubtitle = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(226, 232, 240)
            textSize = 9.5f
        }
        val bannerRightEyebrow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(153, 246, 228)
            textSize = 9f
            textAlign = Paint.Align.RIGHT
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val bannerRightMeta = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(226, 232, 240)
            textSize = 9f
            textAlign = Paint.Align.RIGHT
        }

        val kpiFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(248, 250, 252)
            style = Paint.Style.FILL
        }
        val kpiStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(203, 213, 225)
            style = Paint.Style.STROKE
            strokeWidth = 0.8f
        }
        val kpiLabel = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(100, 116, 139)
            textSize = 8f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val kpiValue = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(15, 23, 42)
            textSize = 15.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val kpiSub = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(100, 116, 139)
            textSize = 8f
        }

        val sectionTitle = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(15, 23, 42)
            textSize = 12f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val rightMuted = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(100, 116, 139)
            textSize = 9f
            textAlign = Paint.Align.RIGHT
        }
        val accentDivider = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(15, 118, 110)
            strokeWidth = 1.5f
        }

        val tableHeaderFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(30, 41, 59)
            style = Paint.Style.FILL
        }
        val tableHeaderLeft = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 8.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.LEFT
        }
        val tableHeaderRight = Paint(tableHeaderLeft).apply { textAlign = Paint.Align.RIGHT }
        val tableHeaderCenter = Paint(tableHeaderLeft).apply { textAlign = Paint.Align.CENTER }

        val zebraFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(248, 250, 252)
            style = Paint.Style.FILL
        }
        val hairline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(226, 232, 240)
            strokeWidth = 0.6f
        }
        val signLine = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(148, 163, 184)
            strokeWidth = 0.9f
        }

        val bodyLeft = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(30, 41, 59)
            textSize = 8.5f
            textAlign = Paint.Align.LEFT
        }
        val bodyRight = Paint(bodyLeft).apply { textAlign = Paint.Align.RIGHT }
        val bodyCenter = Paint(bodyLeft).apply { textAlign = Paint.Align.CENTER }
        val bodyMuted = Paint(bodyLeft).apply { color = Color.rgb(100, 116, 139) }
        val bodyBoldRight = Paint(bodyRight).apply {
            color = Color.rgb(15, 23, 42)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val statusPaid = Paint(bodyLeft).apply {
            color = Color.rgb(21, 128, 61)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val statusPending = Paint(bodyLeft).apply {
            color = Color.rgb(180, 83, 9)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }

        val totalsFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(240, 253, 250)
            style = Paint.Style.FILL
        }
        val totalsLeft = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(15, 76, 92)
            textSize = 9f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.LEFT
        }
        val totalsRight = Paint(totalsLeft).apply { textAlign = Paint.Align.RIGHT }
        val totalsCenter = Paint(totalsLeft).apply { textAlign = Paint.Align.CENTER }

        val footerLeft = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(100, 116, 139)
            textSize = 8f
            textAlign = Paint.Align.LEFT
        }
        val footerRight = Paint(footerLeft).apply { textAlign = Paint.Align.RIGHT }
    }
}
