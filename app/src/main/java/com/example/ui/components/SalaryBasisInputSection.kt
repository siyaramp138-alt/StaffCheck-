package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CurrencyRupee
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.DateHelper
import com.example.data.SalaryBasis
import com.example.ui.theme.LocalAttendanceColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SalaryBasisInputSection(
    salaryBasis: SalaryBasis,
    onSalaryBasisChange: (SalaryBasis) -> Unit,
    salaryText: String,
    onSalaryTextChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    inputTestTag: String = "employee_salary_input",
    supportingHint: String? = null
) {
    val semantic = LocalAttendanceColors.current
    val parsedAmount = salaryText.trim().toDoubleOrNull()?.takeIf { it > 0.0 }
    val perDayRate = parsedAmount?.let { salaryBasis.toPerDayRate(it) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "Salary Basis (7 Days / 15 Days / 30 Days)",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface
        )

        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("salary_basis_selector")
        ) {
            SalaryBasis.entries.forEachIndexed { index, basis ->
                SegmentedButton(
                    selected = salaryBasis == basis,
                    onClick = { onSalaryBasisChange(basis) },
                    shape = SegmentedButtonDefaults.itemShape(
                        index = index,
                        count = SalaryBasis.entries.size
                    ),
                    modifier = Modifier.testTag("salary_basis_${basis.name.lowercase()}")
                ) {
                    Text(
                        text = basis.label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontWeight = if (salaryBasis == basis) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }

        OutlinedTextField(
            value = salaryText,
            onValueChange = { raw ->
                val cleaned = raw.filter { it.isDigit() || it == '.' }
                if (cleaned.count { it == '.' } <= 1) {
                    onSalaryTextChange(cleaned.take(12))
                }
            },
            label = { Text(salaryBasis.inputLabel) },
            placeholder = { Text(salaryBasis.placeholderExample) },
            supportingText = supportingHint?.let { hint -> { Text(hint) } },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Rounded.CurrencyRupee,
                    contentDescription = null
                )
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag(inputTestTag)
        )

        if (perDayRate != null) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("salary_auto_calc_preview")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "AUTO-CALCULATED BREAKDOWN",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AutoRatePill(
                            label = "1 Day",
                            value = DateHelper.formatInr(perDayRate),
                            highlighted = false,
                            accentColor = semantic.present,
                            modifier = Modifier.weight(1f)
                        )
                        AutoRatePill(
                            label = "7 Days",
                            value = DateHelper.formatInr(perDayRate * 7.0),
                            highlighted = salaryBasis == SalaryBasis.WEEKLY_7,
                            accentColor = semantic.present,
                            modifier = Modifier.weight(1f)
                        )
                        AutoRatePill(
                            label = "15 Days",
                            value = DateHelper.formatInr(perDayRate * 15.0),
                            highlighted = salaryBasis == SalaryBasis.BIWEEKLY_15,
                            accentColor = semantic.present,
                            modifier = Modifier.weight(1f)
                        )
                        AutoRatePill(
                            label = "30 Days",
                            value = DateHelper.formatInr(perDayRate * 30.0),
                            highlighted = salaryBasis == SalaryBasis.MONTHLY_30,
                            accentColor = semantic.present,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AutoRatePill(
    label: String,
    value: String,
    highlighted: Boolean,
    accentColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = if (highlighted) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
        }
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (highlighted) {
                    MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = if (highlighted) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    accentColor
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
