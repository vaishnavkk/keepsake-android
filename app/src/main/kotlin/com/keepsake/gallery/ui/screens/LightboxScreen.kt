package com.keepsake.gallery.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.keepsake.gallery.data.MediaStoreRepository
import com.keepsake.gallery.data.model.FilterPreset
import com.keepsake.gallery.data.model.PhotoExif
import com.keepsake.gallery.data.model.PhotoItem
import com.keepsake.gallery.ui.state.LightboxSession
import com.keepsake.gallery.ui.theme.ExhibitionBlack
import com.keepsake.gallery.ui.theme.ExhibitionCard
import com.keepsake.gallery.ui.theme.ExhibitionGold
import com.keepsake.gallery.ui.theme.PlusJakartaSans

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LightboxScreen(
    session: LightboxSession,
    selectedFilterByPhotoId: Map<Long, FilterPreset>,
    exifCache: Map<Long, PhotoExif>,
    onEnsureExif: (PhotoItem) -> Unit,
    onSelectPreset: (Long, FilterPreset) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onClose)

    val pagerState = rememberPagerState(
        initialPage = session.initialIndex.coerceIn(0, (session.photos.size - 1).coerceAtLeast(0)),
        pageCount = { session.photos.size },
    )

    val currentPhoto = session.photos.getOrNull(pagerState.currentPage) ?: session.photos.first()
    val activePreset = selectedFilterByPhotoId[currentPhoto.id] ?: FilterPreset.ORIGINAL
    val currentExif = exifCache[currentPhoto.id]

    var isHoldingCompare by remember { mutableStateOf(false) }
    var showExifSheet by remember { mutableStateOf(false) }

    LaunchedEffect(currentPhoto.id) {
        onEnsureExif(currentPhoto)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ExhibitionBlack)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // Lightbox Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.1f))
                    .clickable(onClick = onClose),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = "Close Lightbox",
                    tint = Color.White,
                    modifier = Modifier.size(18.dp),
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = "ARCHIVAL RECORD · ${pagerState.currentPage + 1}/${session.photos.size}",
                    fontFamily = PlusJakartaSans,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 10.sp,
                    letterSpacing = 0.1.em,
                    color = Color.White.copy(alpha = 0.55f),
                )
                Text(
                    text = currentExif?.dateFormatted
                        ?: MediaStoreRepository.formatTimestamp(currentPhoto.dateTakenMillis),
                    fontFamily = PlusJakartaSans,
                    fontWeight = FontWeight.Medium,
                    fontSize = 12.sp,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.1f))
                    .clickable { showExifSheet = true },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Info,
                    contentDescription = "Photo EXIF Info",
                    tint = Color.White,
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        // Swipeable Main Photo Stage
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(14.dp))
                    .background(ExhibitionCard),
            ) { page ->
                val photo = session.photos[page]
                val pagePreset = selectedFilterByPhotoId[photo.id] ?: FilterPreset.ORIGINAL
                val effectivePreset = if (isHoldingCompare && page == pagerState.currentPage) {
                    FilterPreset.ORIGINAL
                } else {
                    pagePreset
                }
                val colorFilter = remember(effectivePreset) {
                    effectivePreset.toColorMatrix()?.let { ColorFilter.colorMatrix(it) }
                }
                val context = LocalContext.current
                val request = remember(photo.id) {
                    ImageRequest.Builder(context)
                        .data(photo.uri)
                        .size(1600)
                        .build()
                }

                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    AsyncImage(
                        model = request,
                        contentDescription = photo.displayName,
                        contentScale = ContentScale.Fit,
                        colorFilter = colorFilter,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            // Hold-to-Compare Overlay Pill
            androidx.compose.animation.AnimatedVisibility(
                visible = isHoldingCompare,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.Center),
            ) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(ExhibitionBlack.copy(alpha = 0.9f))
                        .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Text(
                        text = "VIEWING ORIGINAL PRINT",
                        fontFamily = PlusJakartaSans,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 10.sp,
                        letterSpacing = 0.12.em,
                        color = Color.White,
                    )
                }
            }

            // Bottom-left EXIF summary pill
            if (!isHoldingCompare) {
                val exifText = currentExif?.let { "${it.camera} · ${it.exposureSummary}" }
                    ?: currentPhoto.displayName
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(12.dp)
                        .clip(CircleShape)
                        .background(ExhibitionBlack.copy(alpha = 0.8f))
                        .border(1.dp, Color.White.copy(alpha = 0.12f), CircleShape)
                        .clickable { showExifSheet = true }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CameraAlt,
                        contentDescription = null,
                        tint = ExhibitionGold,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = exifText,
                        fontFamily = PlusJakartaSans,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 10.sp,
                        letterSpacing = 0.06.em,
                        color = Color.White.copy(alpha = 0.92f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        // Bottom Filter Presets & Hold-to-Compare Controls
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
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
                        imageVector = Icons.Outlined.AutoAwesome,
                        contentDescription = null,
                        tint = ExhibitionGold,
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        text = "COLOR PRESETS",
                        fontFamily = PlusJakartaSans,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 10.sp,
                        letterSpacing = 0.1.em,
                        color = Color.White.copy(alpha = 0.58f),
                    )
                }
                Text(
                    text = activePreset.fullName.uppercase(),
                    fontFamily = PlusJakartaSans,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 10.sp,
                    letterSpacing = 0.08.em,
                    color = ExhibitionGold,
                )
            }

            // 4 Preset Chips (Original, Warm Film, Crisp B&W, Soft Matte)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                FilterPreset.entries.forEach { preset ->
                    val selected = activePreset == preset
                    val presetFilter = remember(preset) {
                        preset.toColorMatrix()?.let { ColorFilter.colorMatrix(it) }
                    }
                    val context = LocalContext.current
                    val thumbReq = remember(currentPhoto.id) {
                        ImageRequest.Builder(context)
                            .data(currentPhoto.uri)
                            .size(180)
                            .build()
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onSelectPreset(currentPhoto.id, preset) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color.White.copy(alpha = if (selected) 0.2f else 0.08f))
                                .then(
                                    if (selected) {
                                        Modifier.border(2.dp, Color(0xFFFAF9F6), RoundedCornerShape(10.dp))
                                    } else {
                                        Modifier
                                    }
                                )
                                .padding(3.dp),
                        ) {
                            AsyncImage(
                                model = thumbReq,
                                contentDescription = preset.label,
                                contentScale = ContentScale.Crop,
                                colorFilter = presetFilter,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(7.dp))
                                    .alpha(if (selected) 1f else 0.82f),
                            )
                        }
                        Text(
                            text = preset.label,
                            fontFamily = PlusJakartaSans,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            fontSize = 10.sp,
                            color = if (selected) Color.White else Color.White.copy(alpha = 0.58f),
                            maxLines = 1,
                        )
                    }
                }
            }

            // Hold to Compare Button
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(CircleShape)
                    .background(
                        if (isHoldingCompare) Color.White.copy(alpha = 0.26f)
                        else Color.White.copy(alpha = 0.14f)
                    )
                    .border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape)
                    .pointerInput(currentPhoto.id) {
                        detectTapGestures(
                            onPress = {
                                isHoldingCompare = true
                                tryAwaitRelease()
                                isHoldingCompare = false
                            }
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.TouchApp,
                        contentDescription = null,
                        tint = ExhibitionGold,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = if (isHoldingCompare) "SHOWING ORIGINAL" else "HOLD TO COMPARE",
                        fontFamily = PlusJakartaSans,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp,
                        letterSpacing = 0.08.em,
                        color = Color.White,
                    )
                }
            }
        }
    }

    if (showExifSheet) {
        ModalBottomSheet(
            onDismissRequest = { showExifSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = ExhibitionCard,
            contentColor = Color.White,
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
                            text = "EXPOSURE MANIFEST",
                            fontFamily = PlusJakartaSans,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 10.sp,
                            letterSpacing = 0.1.em,
                            color = Color.White.copy(alpha = 0.52f),
                        )
                        Text(
                            text = currentExif?.camera ?: "Device Camera",
                            fontFamily = PlusJakartaSans,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 18.sp,
                            color = Color.White,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.1f))
                            .clickable { showExifSheet = false },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Close",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ExifGridTile(
                        label = "EXPOSURE",
                        value = currentExif?.exposureSummary ?: "Reading EXIF...",
                        modifier = Modifier.weight(1f),
                    )
                    ExifGridTile(
                        label = "RESOLUTION",
                        value = currentExif?.resolution ?: "${currentPhoto.width} × ${currentPhoto.height}",
                        modifier = Modifier.weight(1f),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ExifGridTile(
                        label = "FOLDER",
                        value = currentExif?.folderName ?: currentPhoto.bucketName,
                        modifier = Modifier.weight(1f),
                    )
                    ExifGridTile(
                        label = "FILE",
                        value = currentExif?.fileName ?: currentPhoto.displayName,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun ExifGridTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White.copy(alpha = 0.06f))
            .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(12.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = label,
            fontFamily = PlusJakartaSans,
            fontWeight = FontWeight.SemiBold,
            fontSize = 10.sp,
            letterSpacing = 0.08.em,
            color = Color.White.copy(alpha = 0.5f),
        )
        Text(
            text = value,
            fontFamily = PlusJakartaSans,
            fontWeight = FontWeight.Medium,
            fontSize = 13.sp,
            color = Color.White,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
