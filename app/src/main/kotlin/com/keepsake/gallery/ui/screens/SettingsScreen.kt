package com.keepsake.gallery.ui.screens

import android.Manifest
import android.app.TimePickerDialog
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.HistoryEdu
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Sell
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.keepsake.gallery.data.MediaStoreRepository
import com.keepsake.gallery.reminders.ReminderCadence
import com.keepsake.gallery.ui.state.KeepsakeUiState
import com.keepsake.gallery.ui.theme.KeepsakeThemeTokens
import com.keepsake.gallery.ui.theme.PlusJakartaSans
import kotlin.math.roundToInt

/**
 * Clean Preferences screen (no filter icon in header, no pull indicator).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    uiState: KeepsakeUiState,
    topContentPadding: Dp,
    bottomContentPadding: Dp,
    onSelectTheme: (Boolean) -> Unit,
    onSetGridColumns: (Int) -> Unit,
    onSetShowTagFilterBar: (Boolean) -> Unit,
    onSetReminderEnabled: (Boolean) -> Unit,
    onSelectReminderCadence: (ReminderCadence) -> Unit,
    onSetReminderTime: (Int, Int) -> Unit,
    onSendTestReminder: () -> Unit,
    onNotificationPermissionDenied: () -> Unit,
    onRestorePhoto: (Long) -> Unit,
    onScanNow: () -> Unit,
    onRescanAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val colors = KeepsakeThemeTokens.colors
    var showSuppressedSheet by remember { mutableStateOf(false) }
    var sendTestAfterPermission by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val runTestNow = sendTestAfterPermission
        sendTestAfterPermission = false
        if (granted) {
            onSetReminderEnabled(true)
            if (runTestNow) {
                onSendTestReminder()
            }
        } else {
            onSetReminderEnabled(false)
            onNotificationPermissionDenied()
        }
    }

    fun hasNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            top = topContentPadding + 12.dp,
            bottom = bottomContentPadding,
            start = 16.dp,
            end = 16.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Clean Preferences Header (no filter/tune icon, no pull indicator)
        item(key = "prefs_header") {
            Column {
                Text(
                    text = "Preferences",
                    fontFamily = PlusJakartaSans,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 24.sp,
                    letterSpacing = (-0.02).em,
                    color = colors.onSurface,
                )
                Text(
                    text = "Display, Curation & Storage",
                    fontFamily = PlusJakartaSans,
                    fontWeight = FontWeight.Normal,
                    fontSize = 12.sp,
                    color = colors.onSurfaceVariant,
                )
            }
        }

        // Section 1: Canvas Tone (Off-White / Matte Dark)
        item(key = "prefs_theme") {
            SettingsCard {
                SectionCardHeader(
                    icon = Icons.Outlined.Palette,
                    title = "Canvas Tone",
                    badge = "DISPLAY",
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ThemeOptionCard(
                        title = "Off-White",
                        subtitle = "Natural Gallery",
                        swatchColor = Color(0xFFFAF9F6),
                        swatchBorder = Color(0xFFE3E2DF),
                        checkmarkTint = Color(0xFF171818),
                        selected = !uiState.isDarkTheme,
                        inactiveBadge = "LIGHT",
                        onClick = { onSelectTheme(false) },
                        modifier = Modifier.weight(1f),
                    )
                    ThemeOptionCard(
                        title = "Matte Dark",
                        subtitle = "Deep Contrast",
                        swatchColor = Color(0xFF141414),
                        swatchBorder = Color(0xFF3A3A3C),
                        checkmarkTint = Color.White,
                        selected = uiState.isDarkTheme,
                        inactiveBadge = "MATTE",
                        onClick = { onSelectTheme(true) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        // Section 2: 3–10 Column Grid Density with Live Preview
        item(key = "prefs_density") {
            val cols = uiState.gridColumns
            SettingsCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.GridView,
                            contentDescription = null,
                            tint = colors.secondary,
                            modifier = Modifier.size(19.dp),
                        )
                        Text(
                            text = "Grid Density",
                            fontFamily = PlusJakartaSans,
                            fontWeight = FontWeight.Medium,
                            fontSize = 16.sp,
                            color = colors.onSurface,
                        )
                    }
                    Text(
                        text = "$cols Columns",
                        fontFamily = PlusJakartaSans,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.sp,
                        color = colors.secondary,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    SettingsStepperButton(
                        icon = Icons.Outlined.Remove,
                        enabled = cols > 3,
                        onClick = { onSetGridColumns(cols - 1) },
                    )
                    Slider(
                        value = cols.toFloat(),
                        onValueChange = { onSetGridColumns(it.roundToInt()) },
                        valueRange = 3f..10f,
                        steps = 6,
                        colors = SliderDefaults.colors(
                            thumbColor = colors.primary,
                            activeTrackColor = colors.primary,
                            inactiveTrackColor = colors.surfaceHighest,
                        ),
                        modifier = Modifier.weight(1f),
                    )
                    SettingsStepperButton(
                        icon = Icons.Outlined.Add,
                        enabled = cols < 10,
                        onClick = { onSetGridColumns(cols + 1) },
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(CircleShape)
                        .background(colors.surfaceContainer)
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    listOf(3, 4, 6, 8, 10).forEach { preset ->
                        val active = cols == preset
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(30.dp)
                                .clip(CircleShape)
                                .background(if (active) colors.primary else Color.Transparent)
                                .clickable { onSetGridColumns(preset) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "$preset-Col",
                                fontFamily = PlusJakartaSans,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                fontSize = 11.sp,
                                color = if (active) colors.onPrimary else colors.onSurfaceVariant,
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.surfaceLow)
                        .border(1.dp, colors.hairline, RoundedCornerShape(8.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "ARRANGEMENT PREVIEW",
                            fontFamily = PlusJakartaSans,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 10.sp,
                            letterSpacing = 0.08.em,
                            color = colors.onSurfaceVariant,
                        )
                        Text(
                            text = densityLabel(cols),
                            fontFamily = PlusJakartaSans,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 10.sp,
                            color = colors.secondary,
                        )
                    }

                    LiveDensityPreviewGrid(
                        cols = cols,
                        uiState = uiState,
                    )
                }
            }
        }

        // Section 3: Gallery Filter Bar & Suppressed Vibes
        item(key = "prefs_tags") {
            SettingsCard {
                SectionCardHeader(
                    icon = Icons.Outlined.Sell,
                    title = "Gallery Chrome & Vibes",
                    badge = "CURATION",
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = "Show Tag Filter Bar",
                            fontFamily = PlusJakartaSans,
                            fontWeight = FontWeight.Medium,
                            fontSize = 14.sp,
                            color = colors.onSurface,
                        )
                        Text(
                            text = "Display Room tag pills at the top of Gallery",
                            fontFamily = PlusJakartaSans,
                            fontSize = 12.sp,
                            color = colors.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = uiState.showTagFilterBar,
                        onCheckedChange = onSetShowTagFilterBar,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = colors.surfaceLowest,
                            checkedTrackColor = colors.primary,
                            uncheckedThumbColor = colors.surfaceLowest,
                            uncheckedTrackColor = colors.surfaceHighest,
                            uncheckedBorderColor = colors.hairline,
                        ),
                    )
                }

                // Compact Suppressed Vibes Row
                val suppressedCount = uiState.suppressedCount
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.surfaceLow)
                        .border(1.dp, colors.hairline, RoundedCornerShape(10.dp))
                        .clickable { showSuppressedSheet = true }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.VisibilityOff,
                            contentDescription = null,
                            tint = colors.goldAccent,
                            modifier = Modifier.size(18.dp),
                        )
                        Column {
                            Text(
                                text = "Suppressed Vibes",
                                fontFamily = PlusJakartaSans,
                                fontWeight = FontWeight.Medium,
                                fontSize = 13.sp,
                                color = colors.onSurface,
                            )
                            Text(
                                text = when (suppressedCount) {
                                    0 -> "No photos hidden from Good Vibes"
                                    1 -> "1 photo hidden from Good Vibes"
                                    else -> "$suppressedCount photos hidden from Good Vibes"
                                },
                                fontFamily = PlusJakartaSans,
                                fontSize = 11.sp,
                                color = colors.onSurfaceVariant,
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .height(28.dp)
                            .clip(CircleShape)
                            .background(colors.surfaceLowest)
                            .border(1.dp, colors.hairline, CircleShape)
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (suppressedCount > 0) "Restore" else "View",
                            fontFamily = PlusJakartaSans,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 11.sp,
                            color = colors.onSurface,
                        )
                    }
                }
            }
        }

        // Section 3.5: On-Device AI Curation (WorkManager + ML Kit)
        item(key = "prefs_ai_curation") {
            val totalPhotos = uiState.allPhotos.size
            val analyzedPhotos = uiState.analyzedPhotosCount.coerceAtMost(totalPhotos)
            val crossVerifiedPhotos = uiState.crossVerifiedPhotosCount.coerceAtMost(totalPhotos)
            val progressFraction = if (totalPhotos > 0) {
                (analyzedPhotos.toFloat() / totalPhotos.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            }

            SettingsCard {
                SectionCardHeader(
                    icon = Icons.Outlined.AutoAwesome,
                    title = "On-Device AI Curation",
                    badge = "LOCAL ML",
                    accentBadge = true,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = if (uiState.isAiScanning) {
                                if (uiState.aiScanTotal > 0) {
                                    "Analyzing ${uiState.aiScanProcessed} / ${uiState.aiScanTotal} photos..."
                                } else {
                                    "Analyzing photos on device..."
                                }
                            } else {
                                "$analyzedPhotos / $totalPhotos analyzed · $crossVerifiedPhotos cross-verified"
                            },
                            fontFamily = PlusJakartaSans,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp,
                            color = colors.onSurface,
                        )
                        Text(
                            text = "Private on-device face & scene cross-verification",
                            fontFamily = PlusJakartaSans,
                            fontSize = 11.sp,
                            color = colors.onSurfaceVariant,
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .height(34.dp)
                                .clip(CircleShape)
                                .background(colors.surfaceLow)
                                .border(1.dp, colors.hairline, CircleShape)
                                .clickable(enabled = !uiState.isAiScanning, onClick = onRescanAll)
                                .padding(horizontal = 11.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "Re-scan All",
                                fontFamily = PlusJakartaSans,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.sp,
                                color = if (uiState.isAiScanning) colors.onSurfaceVariant else colors.onSurface,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .height(34.dp)
                                .clip(CircleShape)
                                .background(if (uiState.isAiScanning) colors.surfaceHighest else colors.primary)
                                .border(
                                    width = 1.dp,
                                    color = if (uiState.isAiScanning) colors.hairline else colors.primary,
                                    shape = CircleShape,
                                )
                                .clickable(enabled = !uiState.isAiScanning, onClick = onScanNow)
                                .padding(horizontal = 14.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = if (uiState.isAiScanning) "Scanning" else "Scan Now",
                                fontFamily = PlusJakartaSans,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp,
                                color = if (uiState.isAiScanning) colors.onSurfaceVariant else colors.onPrimary,
                            )
                        }
                    }
                }

                if (uiState.isAiScanning && uiState.aiScanTotal > 0) {
                    val scanProgress = (uiState.aiScanProcessed.toFloat() / uiState.aiScanTotal.toFloat()).coerceIn(0f, 1f)
                    LinearProgressIndicator(
                        progress = { scanProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(CircleShape),
                        color = colors.goldAccent,
                        trackColor = colors.surfaceLow,
                    )
                } else {
                    LinearProgressIndicator(
                        progress = { progressFraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(CircleShape),
                        color = colors.goldAccent,
                        trackColor = colors.surfaceLow,
                    )
                }
            }
        }

        // Section 4: Daily / Weekend Memory Reminder Toggle UI
        item(key = "prefs_reminder") {
            SettingsCard {
                SectionCardHeader(
                    icon = Icons.Outlined.HistoryEdu,
                    title = "Memory Recollection",
                    badge = "REMINDER",
                    accentBadge = true,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = "Daily / Weekend Memory",
                            fontFamily = PlusJakartaSans,
                            fontWeight = FontWeight.Medium,
                            fontSize = 14.sp,
                            color = colors.onSurface,
                        )
                        Text(
                            text = "Gentle archival reminder to revisit past captures",
                            fontFamily = PlusJakartaSans,
                            fontSize = 12.sp,
                            color = colors.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = uiState.reminderEnabled,
                        onCheckedChange = { wantEnabled ->
                            if (wantEnabled && !hasNotificationPermission() &&
                                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                            ) {
                                sendTestAfterPermission = false
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                onSetReminderEnabled(wantEnabled)
                            }
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = colors.surfaceLowest,
                            checkedTrackColor = colors.primary,
                            uncheckedThumbColor = colors.surfaceLowest,
                            uncheckedTrackColor = colors.surfaceHighest,
                            uncheckedBorderColor = colors.hairline,
                        ),
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(if (uiState.reminderEnabled) 1f else 0.5f)
                        .clip(CircleShape)
                        .background(colors.surfaceContainer)
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    ReminderCadence.entries.forEach { cadence ->
                        val active = uiState.reminderCadence == cadence
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(32.dp)
                                .clip(CircleShape)
                                .background(if (active) colors.primary else Color.Transparent)
                                .clickable(enabled = uiState.reminderEnabled) {
                                    onSelectReminderCadence(cadence)
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "${cadence.label} Memory",
                                fontFamily = PlusJakartaSans,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                fontSize = 12.sp,
                                color = if (active) colors.onPrimary else colors.onSurfaceVariant,
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(if (uiState.reminderEnabled) 1f else 0.5f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.surfaceLow)
                        .border(1.dp, colors.hairline, RoundedCornerShape(8.dp))
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Schedule,
                            contentDescription = null,
                            tint = colors.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "Delivery Time",
                            fontFamily = PlusJakartaSans,
                            fontSize = 13.sp,
                            color = colors.onSurface,
                        )
                    }

                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(colors.surfaceLowest)
                            .border(1.dp, colors.hairline, CircleShape)
                            .clickable(enabled = uiState.reminderEnabled) {
                                TimePickerDialog(
                                    context,
                                    { _, hour, minute -> onSetReminderTime(hour, minute) },
                                    uiState.reminderHour,
                                    uiState.reminderMinute,
                                    false,
                                ).show()
                            }
                            .padding(horizontal = 12.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        val cadence = if (uiState.reminderCadence == ReminderCadence.DAILY) {
                            "Every day"
                        } else {
                            "Sat & Sun"
                        }
                        Text(
                            text = "$cadence at ${uiState.reminderTimeLabel}",
                            fontFamily = PlusJakartaSans,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp,
                            color = colors.onSurface,
                        )
                        Icon(
                            imageVector = Icons.Outlined.ExpandMore,
                            contentDescription = null,
                            tint = colors.onSurfaceVariant,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.surfaceLow)
                        .border(1.dp, colors.hairline, RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.weight(1f).padding(end = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.NotificationsActive,
                            contentDescription = null,
                            tint = colors.goldAccent,
                            modifier = Modifier.size(18.dp),
                        )
                        Column {
                            Text(
                                text = "Instant Preview",
                                fontFamily = PlusJakartaSans,
                                fontWeight = FontWeight.Medium,
                                fontSize = 13.sp,
                                color = colors.onSurface,
                            )
                            Text(
                                text = "Dispatch a real Good Vibe notification now",
                                fontFamily = PlusJakartaSans,
                                fontSize = 11.sp,
                                color = colors.onSurfaceVariant,
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .height(32.dp)
                            .clip(CircleShape)
                            .background(colors.primary)
                            .clickable {
                                if (!hasNotificationPermission() &&
                                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                                ) {
                                    sendTestAfterPermission = true
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    onSendTestReminder()
                                }
                            }
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "Send Test Reminder",
                            fontFamily = PlusJakartaSans,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 11.sp,
                            color = colors.onPrimary,
                        )
                    }
                }
            }
        }

        item(key = "prefs_footer") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, bottom = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.History,
                        contentDescription = null,
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = "KEEPSAKE V2.0 · MILESTONE 2",
                        fontFamily = PlusJakartaSans,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 10.sp,
                        letterSpacing = 0.1.em,
                        color = colors.onSurfaceVariant,
                    )
                }
                Text(
                    text = "Curated with Care for Timeless Archiving",
                    fontFamily = PlusJakartaSans,
                    fontSize = 12.sp,
                    color = colors.onSurfaceVariant.copy(alpha = 0.8f),
                )
            }
        }
    }

    if (showSuppressedSheet) {
        val suppressedPhotos = uiState.suppressedPhotos
        ModalBottomSheet(
            onDismissRequest = { showSuppressedSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = colors.surfaceLowest,
            contentColor = colors.onSurface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Text(
                            text = "CURATION FILTER",
                            fontFamily = PlusJakartaSans,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 10.sp,
                            letterSpacing = 0.08.em,
                            color = colors.secondary,
                        )
                        Text(
                            text = "Suppressed Vibes",
                            fontFamily = PlusJakartaSans,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 18.sp,
                            color = colors.onSurface,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(colors.surfaceContainer)
                            .clickable { showSuppressedSheet = false },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Close",
                            tint = colors.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                if (suppressedPhotos.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.surfaceLow)
                            .border(1.dp, colors.hairline, RoundedCornerShape(12.dp))
                            .padding(24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "No photos are currently hidden from Good Vibes or Memory Echo.",
                            fontFamily = PlusJakartaSans,
                            fontSize = 13.sp,
                            color = colors.onSurfaceVariant,
                        )
                    }
                } else {
                    val context = LocalContext.current
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height((suppressedPhotos.size.coerceAtMost(5) * 68).dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(suppressedPhotos, key = { it.id }) { photo ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(colors.surfaceLow)
                                    .border(1.dp, colors.hairline, RoundedCornerShape(12.dp))
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    val req = remember(photo.id) {
                                        ImageRequest.Builder(context)
                                            .data(photo.uri)
                                            .size(128)
                                            .build()
                                    }
                                    AsyncImage(
                                        model = req,
                                        contentDescription = photo.displayName,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(colors.surfaceContainer),
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = photo.displayName,
                                            fontFamily = PlusJakartaSans,
                                            fontWeight = FontWeight.Medium,
                                            fontSize = 13.sp,
                                            color = colors.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = MediaStoreRepository.formatShortDate(photo.dateTakenMillis),
                                            fontFamily = PlusJakartaSans,
                                            fontSize = 11.sp,
                                            color = colors.onSurfaceVariant,
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier
                                        .height(32.dp)
                                        .clip(CircleShape)
                                        .background(colors.primary)
                                        .clickable { onRestorePhoto(photo.id) }
                                        .padding(horizontal = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Restore,
                                        contentDescription = null,
                                        tint = colors.onPrimary,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Text(
                                        text = "Restore",
                                        fontFamily = PlusJakartaSans,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 11.sp,
                                        color = colors.onPrimary,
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

@Composable
private fun SettingsCard(
    content: @Composable () -> Unit,
) {
    val colors = KeepsakeThemeTokens.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surfaceLowest)
            .border(1.dp, colors.hairline, RoundedCornerShape(12.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        content()
    }
}

@Composable
private fun SectionCardHeader(
    icon: ImageVector,
    title: String,
    badge: String,
    accentBadge: Boolean = false,
) {
    val colors = KeepsakeThemeTokens.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.secondary,
                modifier = Modifier.size(19.dp),
            )
            Text(
                text = title,
                fontFamily = PlusJakartaSans,
                fontWeight = FontWeight.Medium,
                fontSize = 16.sp,
                color = colors.onSurface,
            )
        }
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(if (accentBadge) colors.secondaryFixed else colors.surfaceContainer)
                .padding(horizontal = 8.dp, vertical = 3.dp),
        ) {
            Text(
                text = badge,
                fontFamily = PlusJakartaSans,
                fontWeight = FontWeight.SemiBold,
                fontSize = 10.sp,
                letterSpacing = 0.08.em,
                color = if (accentBadge) colors.onSecondaryFixed else colors.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ThemeOptionCard(
    title: String,
    subtitle: String,
    swatchColor: Color,
    swatchBorder: Color,
    checkmarkTint: Color,
    selected: Boolean,
    inactiveBadge: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = KeepsakeThemeTokens.colors
    Column(
        modifier = modifier
            .alpha(if (selected) 1f else 0.78f)
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) colors.surfaceLow else colors.surfaceContainer)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) colors.onSurface else colors.hairline,
                shape = RoundedCornerShape(12.dp),
            )
            .clickable(onClick = onClick)
            .padding(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(swatchColor)
                    .border(1.dp, swatchBorder, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) {
                    Icon(
                        imageVector = Icons.Outlined.Check,
                        contentDescription = null,
                        tint = checkmarkTint,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }

            Text(
                text = if (selected) "ACTIVE" else inactiveBadge,
                fontFamily = PlusJakartaSans,
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp,
                letterSpacing = 0.08.em,
                color = if (selected) colors.onSurface else colors.onSurfaceVariant,
            )
        }

        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = title,
            fontFamily = PlusJakartaSans,
            fontWeight = FontWeight.Medium,
            fontSize = 14.sp,
            color = colors.onSurface,
        )
        Text(
            text = subtitle,
            fontFamily = PlusJakartaSans,
            fontSize = 11.sp,
            color = colors.onSurfaceVariant,
        )
    }
}

@Composable
private fun SettingsStepperButton(
    icon: ImageVector,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val colors = KeepsakeThemeTokens.colors
    Box(
        modifier = Modifier
            .size(36.dp)
            .alpha(if (enabled) 1f else 0.4f)
            .clip(CircleShape)
            .background(colors.surfaceContainer)
            .border(1.dp, colors.hairline, CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.onSurface,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun LiveDensityPreviewGrid(
    cols: Int,
    uiState: KeepsakeUiState,
) {
    val colors = KeepsakeThemeTokens.colors
    val context = LocalContext.current
    val bwFilter = remember {
        ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(4.dp)),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        repeat(2) { rowIdx ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                repeat(cols) { colIdx ->
                    val index = rowIdx * cols + colIdx
                    val photo = uiState.allPhotos.getOrNull(index % uiState.allPhotos.size.coerceAtLeast(1))
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(2.dp))
                            .background(colors.surfaceHighest),
                    ) {
                        if (photo != null) {
                            val req = remember(photo.id) {
                                ImageRequest.Builder(context)
                                    .data(photo.uri)
                                    .size(128)
                                    .build()
                            }
                            AsyncImage(
                                model = req,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                colorFilter = bwFilter,
                                alpha = 0.78f,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                }
            }
        }
    }
}
