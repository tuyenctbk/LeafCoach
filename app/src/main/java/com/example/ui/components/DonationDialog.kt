package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.LocalCafe
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.analytics.DonationConfig
import com.example.analytics.PromptUserAction
import com.example.analytics.QrCodeGenerator
import com.example.ui.theme.StatusThriving

@Composable
fun DonationDialog(
    isActiveSupporter: Boolean,
    triggerReason: String = "",
    onOpenPayPal: (String) -> Unit,
    onCopyLink: (label: String, url: String) -> Unit,
    onShareLink: (String) -> Unit,
    onOpenKofi: (String) -> Unit,
    onActivateSupporter: (channel: String) -> Unit,
    onDismissAction: (PromptUserAction) -> Unit
) {
    // null represents "Any Amount"
    var selectedPreset by rememberSaveable { mutableStateOf<Int?>(5) }
    var customAmountText by rememberSaveable { mutableStateOf("") }

    val resolvedAmountUsd: Int? = remember(selectedPreset, customAmountText) {
        if (selectedPreset != null) {
            selectedPreset
        } else {
            customAmountText.trim().toIntOrNull()?.takeIf { it in 1..999 }
        }
    }
    val paypalUrl = remember(resolvedAmountUsd) { DonationConfig.buildPayPalUrl(resolvedAmountUsd) }
    val kofiUrl = remember { DonationConfig.buildKofiUrl() }
    val qrBitmap by produceState<android.graphics.Bitmap?>(initialValue = null, key1 = paypalUrl) {
        value = withContext(Dispatchers.Default) {
            QrCodeGenerator.generateQrBitmap(paypalUrl, sizePx = 420)
        }
    }

    Dialog(
        onDismissRequest = { onDismissAction(PromptUserAction.SNOOZED) },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            shape = RoundedCornerShape(26.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
            modifier = Modifier
                .fillMaxWidth(0.93f)
                .testTag("donation_dialog")
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Header
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(54.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isActiveSupporter) Icons.Filled.Verified else Icons.Filled.LocalCafe,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = if (isActiveSupporter) stringResource(R.string.donate_thanks) else stringResource(R.string.donate_title),
                        style = MaterialTheme.typography.headlineSmall,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.donate_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }

                // Method 1: PayPal & Live QR Code
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.50f),
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Filled.QrCode2,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.donate_paypal_title),
                                style = MaterialTheme.typography.titleMedium
                            )
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.horizontalScroll(rememberScrollState())
                        ) {
                            DonationConfig.PAYPAL_PRESET_AMOUNTS.forEach { amount ->
                                FilterChip(
                                    selected = selectedPreset == amount,
                                    onClick = {
                                        selectedPreset = amount
                                        customAmountText = ""
                                    },
                                    label = { Text("$$amount") },
                                    modifier = Modifier.testTag("paypal_preset_$amount")
                                )
                            }
                            FilterChip(
                                selected = selectedPreset == null,
                                onClick = { selectedPreset = null },
                                label = { Text(stringResource(R.string.donate_any_amount)) },
                                modifier = Modifier.testTag("paypal_preset_custom")
                            )
                        }

                        if (selectedPreset == null) {
                            OutlinedTextField(
                                value = customAmountText,
                                onValueChange = { input ->
                                    if (input.length <= 3 && input.all { it.isDigit() }) {
                                        customAmountText = input
                                    }
                                },
                                label = { Text(stringResource(R.string.donate_custom_label)) },
                                placeholder = { Text(stringResource(R.string.donate_custom_hint)) },
                                prefix = { Text("$") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().testTag("paypal_custom_amount_input")
                            )
                        }

                        // Live QR Code Box
                        val currentQr = qrBitmap
                        if (currentQr != null) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Surface(
                                    color = Color.White,
                                    shape = RoundedCornerShape(16.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.size(164.dp)
                                ) {
                                    Image(
                                        bitmap = currentQr.asImageBitmap(),
                                        contentDescription = "Live PayPal QR code for $paypalUrl",
                                        modifier = Modifier.padding(10.dp).testTag("paypal_qr_image")
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = paypalUrl,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Button(
                            onClick = { onOpenPayPal(paypalUrl) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("paypal_open_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                if (resolvedAmountUsd != null) {
                                    stringResource(R.string.donate_open_amount, resolvedAmountUsd)
                                } else {
                                    stringResource(R.string.donate_open_any)
                                }
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { onCopyLink("PayPal", paypalUrl) },
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("paypal_copy_button")
                            ) {
                                Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(5.dp))
                                Text(stringResource(R.string.action_copy_link), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            OutlinedButton(
                                onClick = { onShareLink(paypalUrl) },
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("paypal_share_button")
                            ) {
                                Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(5.dp))
                                Text(stringResource(R.string.action_share), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }

                // Method 2: Ko-fi Web Tip Jar
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.50f),
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Filled.LocalCafe,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.donate_kofi_title), style = MaterialTheme.typography.titleMedium)
                        }
                        Text(
                            text = stringResource(R.string.donate_kofi_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { onOpenKofi(kofiUrl) },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("kofi_open_button")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(5.dp))
                                Text(stringResource(R.string.donate_open_kofi), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            OutlinedButton(
                                onClick = { onCopyLink("Ko-fi", kofiUrl) },
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp),
                                modifier = Modifier.heightIn(min = 48.dp).testTag("kofi_copy_button")
                            ) {
                                Icon(
                                    Icons.Filled.ContentCopy,
                                    contentDescription = stringResource(R.string.action_copy_link),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // Active Supporter Confirmation & Low-Pressure Dismissal
                if (isActiveSupporter) {
                    Surface(
                        color = StatusThriving.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(12.dp)
                        ) {
                            Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = StatusThriving)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.donate_active_msg),
                                style = MaterialTheme.typography.bodySmall,
                                color = StatusThriving
                            )
                        }
                    }
                    Button(
                        onClick = { onDismissAction(PromptUserAction.SNOOZED) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        Text(stringResource(R.string.action_close))
                    }
                } else {
                    OutlinedButton(
                        onClick = { onActivateSupporter("paypal_or_kofi") },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("activate_supporter_button")
                    ) {
                        Icon(Icons.Filled.Favorite, contentDescription = null, modifier = Modifier.size(16.dp), tint = StatusThriving)
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.donate_activate_btn))
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TextButton(
                            onClick = { onDismissAction(PromptUserAction.SNOOZED) },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("donate_not_now_button")
                        ) {
                            Text(stringResource(R.string.action_not_now))
                        }
                        TextButton(
                            onClick = { onDismissAction(PromptUserAction.OPT_OUT) },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("donate_opt_out_button")
                        ) {
                            Text(stringResource(R.string.action_dont_ask_again))
                        }
                    }
                }
            }
        }
    }
}
