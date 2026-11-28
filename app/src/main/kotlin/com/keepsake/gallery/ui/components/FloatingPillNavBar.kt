package com.keepsake.gallery.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.keepsake.gallery.ui.state.KeepsakeTab
import com.keepsake.gallery.ui.theme.KeepsakeThemeTokens

@Composable
fun FloatingPillNavBar(
    activeTab: KeepsakeTab,
    onSelectGallery: () -> Unit,
    onSelectAlbums: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = KeepsakeThemeTokens.colors
    val isGallery = activeTab == KeepsakeTab.GALLERY
    val isAlbums = activeTab == KeepsakeTab.ALBUMS || activeTab == KeepsakeTab.ALBUM_DETAIL

    Box(
        modifier = modifier
            .navigationBarsPadding()
            .padding(bottom = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .height(52.dp)
                .shadow(
                    elevation = 10.dp,
                    shape = CircleShape,
                    clip = false,
                )
                .clip(CircleShape)
                .background(colors.surfaceGlass)
                .border(1.dp, colors.hairline, CircleShape)
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(28.dp),
        ) {
            PillNavItem(
                icon = Icons.Outlined.PhotoLibrary,
                contentDescription = "Gallery",
                selected = isGallery,
                onClick = onSelectGallery,
            )
            PillNavItem(
                icon = Icons.Outlined.Folder,
                contentDescription = "Albums",
                selected = isAlbums,
                onClick = onSelectAlbums,
            )
        }
    }
}

@Composable
private fun PillNavItem(
    icon: ImageVector,
    contentDescription: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = KeepsakeThemeTokens.colors
    val dotAlpha by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        label = "navDotAlpha",
    )

    Box(
        modifier = Modifier
            .size(44.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (selected) colors.onSurface else colors.onSurfaceVariant,
            modifier = Modifier.size(21.dp),
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 5.dp)
                .size(4.dp)
                .alpha(dotAlpha)
                .clip(CircleShape)
                .background(colors.onSurface),
        )
    }
}
