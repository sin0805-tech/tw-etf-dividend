package com.twetf.dividend.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.twetf.dividend.domain.BrokerModel
import com.twetf.dividend.ui.theme.BrokerPresetColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BrokerEditDialog(
    existing: BrokerModel? = null,
    onDismiss: () -> Unit,
    onSave: (name: String, colorHex: String, feeDiscount: Double, minFee: Int) -> Unit
) {
    var name by remember(existing) { mutableStateOf(existing?.name ?: "") }
    var colorHex by remember(existing) { mutableStateOf(existing?.colorHex ?: BrokerPresetColors.first()) }
    var discountText by remember(existing) {
        mutableStateOf(
            if (existing != null) trimZero(existing.feeDiscount) else "0.28"
        )
    }
    var minFeeText by remember(existing) { mutableStateOf((existing?.minFee ?: 1).toString()) }
    var nameError by remember { mutableStateOf<String?>(null) }

    val quickDiscounts = listOf("0.28" to "2.8折", "0.2" to "2折", "0.5" to "5折", "0.6" to "6折", "1" to "原價")
    val quickMinFees = listOf(1 to "NT$1", 20 to "NT$20")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(text = if (existing == null) "新增券商帳戶" else "編輯券商帳戶")
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        nameError = null
                    },
                    label = { Text("券商名稱") },
                    placeholder = { Text("例：國泰證券、富邦證券") },
                    singleLine = true,
                    isError = nameError != null,
                    supportingText = nameError?.let { msg -> { Text(msg) } },
                    modifier = Modifier.fillMaxWidth()
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "代表色標籤",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        BrokerPresetColors.forEach { hex ->
                            val selected = colorHex.equals(hex, ignoreCase = true)
                            val color = parseHexColor(hex)
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(color)
                                    .then(
                                        if (selected) {
                                            Modifier.border(2.5.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .clickable { colorHex = hex },
                                contentAlignment = Alignment.Center
                            ) {
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = discountText,
                        onValueChange = { discountText = it },
                        label = { Text("手續費折數（0.28 = 2.8折）") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth()
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        quickDiscounts.forEach { (value, label) ->
                            val selected = discountText.toDoubleOrNull() == value.toDouble()
                            FilterChip(
                                selected = selected,
                                onClick = { discountText = value },
                                label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = minFeeText,
                            onValueChange = { input ->
                                minFeeText = input.filter { it.isDigit() }
                            },
                            label = { Text("最低手續費 (元)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                        quickMinFees.forEach { (value, label) ->
                            FilterChip(
                                selected = minFeeText == value.toString(),
                                onClick = { minFeeText = value.toString() },
                                label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val trimmed = name.trim()
                    if (trimmed.isEmpty()) {
                        nameError = "請輸入券商名稱"
                        return@TextButton
                    }
                    val discount = (discountText.toDoubleOrNull() ?: 0.28).coerceIn(0.0, 1.0)
                    val minFee = (minFeeText.toIntOrNull() ?: 1).coerceAtLeast(0)
                    onSave(trimmed, colorHex, discount, minFee)
                }
            ) {
                Text("儲存")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        }
    )
}

private fun trimZero(value: Double): String {
    val text = value.toString()
    return if (text.endsWith(".0")) text.dropLast(2) else text
}
