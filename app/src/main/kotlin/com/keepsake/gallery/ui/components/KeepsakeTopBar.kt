package com.keepsake.gallery.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.keepsake.gallery.ui.state.KeepsakeTab
import com.keepsake.gallery.ui.theme.KeepsakeThemeTokens
import com.keepsake.gallery.ui.theme.PlusJakartaSans
import java.util.Locale

@Composable
fun KeepsakeTopBar(
    activeTab: KeepsakeTab,
    albumDetailTitle: String?,
    gridColumns: Int,
    quickDensityOpen: Boolean,
    onBrandClick: () -> Unit,
    onBackClick: () -> Unit,
    onColumnsPillClick: () -> Unit,
    onSettingsClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = KeepsakeThemeTokens.colors
    val sectionLabel = if (activeTab == KeepsakeTab.ALBUM_DETAIL && !albumDetailTitle.isNullOrBlank()) {
        albumDetailTitle.uppercase(Locale.US)
    } else {
        activeTab.headerTitle
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.surfaceGlass)
            .statusBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.weight(1f, fill = false),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (activeTab == KeepsakeTab.ALBUM_DETAIL) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onBackClick),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "Back to Albums",
                            tint = colors.onSurface,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                }

                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(onClick = onBrandClick)
                        .padding(vertical = 4.dp, horizontal = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "keepsake",
                        fontFamily = PlusJakartaSans,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 22.sp,
                        letterSpacing = (-0.04).em,
                        color = colors.onSurface,
                        maxLines = 1,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "/",
                        fontFamily = PlusJakartaSans,
                        fontWeight = FontWeight.Light,
                        fontSize = 15.sp,
                        color = colors.outlineVariant,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = sectionLabel,
                        fontFamily = PlusJakartaSans,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.sp,
                        letterSpacing = 0.1.em,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (activeTab == KeepsakeTab.GALLERY) {
                    val pillBg = if (quickDensityOpen) colors.surfaceContainer else colors.surfaceLow
                    Row(
                        modifier = Modifier
                            .height(34.dp)
                            .clip(CircleShape)
                            .background(pillBg)
                            .border(1.dp, colors.hairline, CircleShape)
                            .clickable(onClick = onColumnsPillClick)
                            .padding(horizontal = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.GridView,
                            contentDescription = "Adjust Grid Columns",
                            tint = colors.goldAccent,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = "$gridColumns cols",
                            fontFamily = PlusJakartaSans,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 11.sp,
                            color = colors.onSurface,
                        )
                    }
                }

                val isSettings = activeTab == KeepsakeTab.SETTINGS
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(if (isSettings) colors.primary else colors.surfaceLow)
                        .border(1.dp, colors.hairline, CircleShape)
                        .clickable(onClick = onSettingsClick),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = "Settings",
                        tint = if (isSettings) colors.onPrimary else colors.onSurfaceVariant,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }
        }
        HorizontalDivider(thickness = 1.dp, color = colors.hairline)
    }
}
