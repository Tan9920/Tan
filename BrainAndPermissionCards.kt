package com.example.ui.components

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.bot.BotUiState
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun BrainUpdateCard(
    state: BotUiState,
    onOpenJsonDialog: () -> Unit,
    onPickJsonFile: () -> Unit,
    onResetDefault: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(colorScheme.surface)
            .border(1.dp, HairlineBorder, RoundedCornerShape(20.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f),
            ) {
                Icon(
                    imageVector = Icons.Filled.Psychology,
                    contentDescription = null,
                    tint = colorScheme.secondary,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = "Cập nhật não (Không cần cài lại APK)",
                    style = MaterialTheme.typography.titleMedium,
                    color = colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(
                        if (state.brainIsCustom) colorScheme.primaryContainer else colorScheme.secondaryContainer
                    )
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            ) {
                Text(
                    text = if (state.brainIsCustom) "TÙY CHỈNH" else "GỐC v32.0",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = if (state.brainIsCustom) colorScheme.primary else colorScheme.secondary,
                )
            }
        }

        // Current active brain version line
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(colorScheme.surfaceVariant.copy(alpha = 0.5f))
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Đang dùng não: ${state.brainVersion}",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = colorScheme.onSurface,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.size(8.dp))
            Text(
                text = "α=${String.format("%.2f", state.brainAlpha)}",
                style = MaterialTheme.typography.labelSmall,
                color = colorScheme.secondary,
            )
        }

        // Two import actions
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(
                onClick = onOpenJsonDialog,
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("brain_paste_json_button"),
            ) {
                Icon(Icons.Filled.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.size(6.dp))
                Text("Dán JSON", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }

            OutlinedButton(
                onClick = onPickJsonFile,
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("brain_pick_file_button"),
            ) {
                Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.size(6.dp))
                Text("Chọn file", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }

        // Restore default button
        OutlinedButton(
            onClick = onResetDefault,
            shape = RoundedCornerShape(12.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("brain_reset_default_button"),
        ) {
            Icon(Icons.Filled.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.size(6.dp))
            Text("Khôi phục mặc định v32.0", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }

        if (!state.brainUpdateMessage.isNullOrBlank()) {
            Text(
                text = state.brainUpdateMessage,
                style = MaterialTheme.typography.bodySmall,
                color = if (state.brainUpdateIsError) colorScheme.error else colorScheme.primary,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        if (state.brainUpdateIsError) {
                            colorScheme.errorContainer.copy(alpha = 0.55f)
                        } else {
                            colorScheme.primaryContainer.copy(alpha = 0.45f)
                        }
                    )
                    .padding(horizontal = 10.dp, vertical = 8.dp),
            )
        }
    }
}

@Composable
fun BrainJsonInputDialog(
    onDismiss: () -> Unit,
    onApplyJson: (String) -> Unit,
) {
    val context = LocalContext.current
    var text by remember { mutableStateOf("") }
    var clipboardHint by remember { mutableStateOf<String?>(null) }
    val colorScheme = MaterialTheme.colorScheme

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Dán văn bản JSON",
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Hỗ trợ weights8, nnAlpha (0..0.5), nnMean, nnStd, nnYMean, nnYStd, nnB1, nnW2, nnB2, nnW1, boardRect, dragMs, delayNormalMs, delayClearMs, dragXGain, dragXOffset, dragYGain, dragHCoef, dragYLiftCells, brainVersion.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = {
                        text = it
                        clipboardHint = null
                    },
                    placeholder = { Text("{\"brainVersion\":\"v33.0\",\"nnAlpha\":0.18}") },
                    textStyle = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    minLines = 5,
                    maxLines = 9,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("brain_json_textfield"),
                )
                OutlinedButton(
                    onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        val clip = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()
                        if (!clip.isNullOrBlank()) {
                            text = clip
                            clipboardHint = "Đã dán ${clip.length} ký tự từ clipboard."
                        } else {
                            clipboardHint = "Clipboard đang trống."
                        }
                    },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("brain_paste_clipboard_button"),
                ) {
                    Icon(Icons.Filled.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.size(6.dp))
                    Text("Dán từ clipboard")
                }
                if (clipboardHint != null) {
                    Text(
                        text = clipboardHint!!,
                        style = MaterialTheme.typography.labelSmall,
                        color = colorScheme.secondary,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onApplyJson(text) },
                modifier = Modifier
                    .height(48.dp)
                    .testTag("brain_apply_json_button"),
            ) {
                Text("Áp dụng")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.height(48.dp),
            ) {
                Text("Đóng")
            }
        },
    )
}

@Composable
fun SequentialPermissionWizardDialog(
    mediaProjectionGranted: Boolean,
    overlayGranted: Boolean,
    accessibilityGranted: Boolean,
    onGrantNext: () -> Unit,
    onLater: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val activeStep = when {
        !mediaProjectionGranted -> 1
        !overlayGranted -> 2
        !accessibilityGranted -> 3
        else -> 0
    }
    val stepGuide = when (activeStep) {
        1 -> "Bấm Cho phép ngay để mở popup quay màn hình hệ thống (MediaProjection)."
        2 -> "Bật 'Cho phép hiển thị trên ứng dụng khác' cho BlockSolver V32 rồi quay lại."
        3 -> "Tìm 'BlockSolver V32' trong Dịch vụ Trợ năng đã cài đặt và bật lên."
        else -> "Đã cấp đủ cả 3 quyền!"
    }

    AlertDialog(
        onDismissRequest = onLater,
        icon = {
            Icon(
                imageVector = Icons.Filled.Security,
                contentDescription = null,
                tint = colorScheme.primary,
            )
        },
        title = {
            Text(
                text = "Cấp quyền để bắt đầu",
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                WizardStepRow(
                    step = 1,
                    title = "Đọc màn hình (MediaProjection)",
                    granted = mediaProjectionGranted,
                    active = activeStep == 1,
                )
                WizardStepRow(
                    step = 2,
                    title = "Nút nổi (Overlay)",
                    granted = overlayGranted,
                    active = activeStep == 2,
                )
                WizardStepRow(
                    step = 3,
                    title = "Trợ năng (Accessibility)",
                    granted = accessibilityGranted,
                    active = activeStep == 3,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = stepGuide,
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.secondary,
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onGrantNext,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("wizard_grant_now_button"),
            ) {
                Text("Cho phép ngay")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onLater,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("wizard_later_button"),
            ) {
                Text("Để sau")
            }
        },
    )
}

@Composable
private fun WizardStepRow(
    step: Int,
    title: String,
    granted: Boolean,
    active: Boolean,
) {
    val colorScheme = MaterialTheme.colorScheme
    val bg = when {
        granted -> colorScheme.primaryContainer.copy(alpha = 0.45f)
        active -> colorScheme.secondaryContainer.copy(alpha = 0.55f)
        else -> colorScheme.surfaceVariant.copy(alpha = 0.4f)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .border(
                width = if (active) 1.dp else 0.dp,
                color = if (active) colorScheme.secondary else HairlineBorder,
                shape = RoundedCornerShape(12.dp),
            )
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = if (granted) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
            contentDescription = null,
            tint = when {
                granted -> colorScheme.primary
                active -> colorScheme.secondary
                else -> colorScheme.onSurfaceVariant
            },
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = "$step. $title",
            style = MaterialTheme.typography.bodySmall.copy(
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
            ),
            color = colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = if (granted) "ĐÃ CẤP" else if (active) "TIẾP" else "CHỜ",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = when {
                granted -> colorScheme.primary
                active -> colorScheme.secondary
                else -> colorScheme.onSurfaceVariant
            },
        )
    }
}
