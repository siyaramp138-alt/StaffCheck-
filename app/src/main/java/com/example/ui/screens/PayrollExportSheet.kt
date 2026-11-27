package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.DateHelper
import com.example.data.PayrollCycle
import com.example.data.PayrollExportFormat
import com.example.data.PayrollExportScope
import com.example.data.PayrollReportExporter
import com.example.ui.PayrollDashboardSummary
import com.example.ui.theme.LocalAttendanceColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PayrollExportSheet(
    summary: PayrollDashboardSummary,
    workspaceName: String,
    isLoadingPeriod: Boolean = false,
    onCycleChange: ((PayrollCycle) -> Unit)? = null,
    onShiftPeriod: ((Int) -> Unit)? = null,
    onExportMessage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val semantic = LocalAttendanceColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var selectedFormat by remember { mutableStateOf(PayrollExportFormat.PDF) }
    var selectedScope by remember { mutableStateOf(PayrollExportScope.ALL) }
    var isExporting by remember { mutableStateOf(false) }
    var inlineError by remember { mutableStateOf<String?>(null) }

    val filteredItems = remember(summary.items, selectedScope) {
        PayrollReportExporter.filterItems(summary.items, selectedScope)
    }
    val previewNetTotal = remember(filteredItems) {
        filteredItems.sumOf { it.netPayable }
    }
    val suggestedName = remember(summary.period, selectedFormat) {
        PayrollReportExporter.suggestedFileName(summary.period, selectedFormat)
    }

    fun handleSaveToUri(uri: android.net.Uri?, format: PayrollExportFormat) {
        if (uri == null) return
        scope.launch {
            isExporting = true
            inlineError = null
            val result = withContext(Dispatchers.IO) {
                PayrollReportExporter.writeToUri(
                    context = context,
                    uri = uri,
                    workspaceName = workspaceName,
                    summary = summary,
                    scope = selectedScope,
                    format = format
                )
            }
            isExporting = false
            result.onSuccess {
                val fileName = PayrollReportExporter.suggestedFileName(summary.period, format)
                onExportMessage("Saved $fileName")
                onDismiss()
            }.onFailure { err ->
                inlineError = err.localizedMessage ?: "Could not save ${format.label} report."
            }
        }
    }

    val pdfSaveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(PayrollExportFormat.PDF.mimeType)
    ) { uri -> handleSaveToUri(uri, PayrollExportFormat.PDF) }

    val csvSaveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(PayrollExportFormat.CSV.mimeType)
    ) { uri -> handleSaveToUri(uri, PayrollExportFormat.CSV) }

    fun handleShareFile() {
        scope.launch {
            isExporting = true
            inlineError = null
            val result = withContext(Dispatchers.IO) {
                PayrollReportExporter.exportToCacheFile(
                    context = context,
                    workspaceName = workspaceName,
                    summary = summary,
                    scope = selectedScope,
                    format = selectedFormat
                )
            }
            isExporting = false
            result.onSuccess { file ->
                try {
                    val shareIntent = PayrollReportExporter.buildShareIntent(
                        context = context,
                        file = file,
                        period = summary.period,
                        format = selectedFormat,
                        workspaceName = workspaceName
                    )
                    context.startActivity(shareIntent)
                    onExportMessage("Prepared ${file.name} for sharing")
                    onDismiss()
                } catch (err: Exception) {
                    inlineError = err.localizedMessage ?: "No app available to share this file."
                }
            }.onFailure { err ->
                inlineError = err.localizedMessage ?: "Could not generate ${selectedFormat.label} file."
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = { if (!isExporting) onDismiss() },
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Sheet Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Description,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .padding(10.dp)
                            .size(22.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.title_export_payroll_report),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Accounting-ready statement with attendance & payout totals",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Optional Cycle Switcher (Weekly / 15 Days / Monthly)
            if (onCycleChange != null) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Payroll Cycle",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    SingleChoiceSegmentedButtonRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("export_cycle_selector")
                    ) {
                        PayrollCycle.entries.forEachIndexed { index, cycle ->
                            SegmentedButton(
                                selected = summary.period.cycle == cycle,
                                onClick = { onCycleChange(cycle) },
                                enabled = !isExporting,
                                shape = SegmentedButtonDefaults.itemShape(
                                    index = index,
                                    count = PayrollCycle.entries.size
                                ),
                                modifier = Modifier.testTag("export_cycle_${cycle.name.lowercase()}")
                            ) {
                                Text(
                                    text = cycle.label,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // Active Period Preview Banner (with optional prev/next arrows)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    if (onShiftPeriod != null) {
                        IconButton(
                            onClick = { onShiftPeriod(-1) },
                            enabled = !isExporting,
                            modifier = Modifier.testTag("export_prev_period_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                contentDescription = stringResource(R.string.cd_previous_period)
                            )
                        }
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 8.dp),
                        horizontalAlignment = if (onShiftPeriod != null) Alignment.CenterHorizontally else Alignment.Start
                    ) {
                        Text(
                            text = summary.period.displayTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${summary.period.subtitle} • ${summary.period.startDateKey} to ${summary.period.endDateKey}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (onShiftPeriod != null) {
                        IconButton(
                            onClick = { onShiftPeriod(1) },
                            enabled = !isExporting,
                            modifier = Modifier.testTag("export_next_period_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = stringResource(R.string.cd_next_period)
                            )
                        }
                    }
                }
            }

            // File Format Selector Cards (PDF vs CSV)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "File Format",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FormatOptionCard(
                        format = PayrollExportFormat.PDF,
                        icon = Icons.Rounded.PictureAsPdf,
                        selected = selectedFormat == PayrollExportFormat.PDF,
                        enabled = !isExporting,
                        onClick = { selectedFormat = PayrollExportFormat.PDF },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("export_format_pdf")
                    )
                    FormatOptionCard(
                        format = PayrollExportFormat.CSV,
                        icon = Icons.Rounded.TableChart,
                        selected = selectedFormat == PayrollExportFormat.CSV,
                        enabled = !isExporting,
                        onClick = { selectedFormat = PayrollExportFormat.CSV },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("export_format_csv")
                    )
                }
            }

            // Staff Scope Filter Chips
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Include Staff",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PayrollExportScope.entries.forEach { scopeOption ->
                        val count = PayrollReportExporter.filterItems(summary.items, scopeOption).size
                        FilterChip(
                            selected = selectedScope == scopeOption,
                            onClick = { selectedScope = scopeOption },
                            enabled = !isExporting,
                            label = { Text("${scopeOption.label} ($count)") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier.testTag("export_scope_${scopeOption.name.lowercase()}")
                        )
                    }
                }
            }

            // Live Output Summary Preview
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = suggestedName,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (isLoadingPeriod) {
                                "Loading attendance for selected period..."
                            } else {
                                "${filteredItems.size} staff rows • ${selectedFormat.label} format"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f)
                        )
                    }
                    if (isLoadingPeriod) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Text(
                            text = DateHelper.formatInr(previewNetTotal),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = semantic.present
                        )
                    }
                }
            }

            if (inlineError != null) {
                Text(
                    text = inlineError.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            if (!isLoadingPeriod && filteredItems.isEmpty()) {
                Text(
                    text = "No staff match '${selectedScope.label}'. Switch to 'All Staff' or add staff salaries first.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Primary Export Action Buttons (Save to Device + Share)
            val canExport = !isExporting && !isLoadingPeriod && filteredItems.isNotEmpty()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        inlineError = null
                        when (selectedFormat) {
                            PayrollExportFormat.PDF -> pdfSaveLauncher.launch(suggestedName)
                            PayrollExportFormat.CSV -> csvSaveLauncher.launch(suggestedName)
                        }
                    },
                    enabled = canExport,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("export_save_device_button")
                ) {
                    if (isExporting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.FileDownload,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.action_save_to_device),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Button(
                    onClick = { handleShareFile() },
                    enabled = canExport,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("export_share_file_button")
                ) {
                    if (isExporting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.action_share_file),
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun FormatOptionCard(
    format: PayrollExportFormat,
    icon: ImageVector,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.clickable(enabled = enabled, onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (selected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(24.dp)
                )
                if (selected) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Text(
                text = format.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                }
            )
            Text(
                text = format.subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
