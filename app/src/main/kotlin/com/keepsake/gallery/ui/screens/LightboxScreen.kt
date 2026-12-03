package com.keepsake.gallery.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.Sell
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.imageLoader
import coil.memory.MemoryCache
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Precision
import coil.size.Size
import com.keepsake.gallery.data.KeepsakeRepository
import com.keepsake.gallery.data.MediaStoreRepository
import com.keepsake.gallery.data.model.CustomAlbumSummary
import com.keepsake.gallery.data.model.FilterPreset
import com.keepsake.gallery.data.model.PhotoExif
import com.keepsake.gallery.data.model.PhotoItem
import com.keepsake.gallery.ui.components.thumbnailCacheKey
import com.keepsake.gallery.ui.state.LightboxSession
import com.keepsake.gallery.ui.theme.ExhibitionBlack
import com.keepsake.gallery.ui.theme.ExhibitionCard
import com.keepsake.gallery.ui.theme.ExhibitionGold
import com.keepsake.gallery.ui.theme.PlusJakartaSans

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LightboxScreen(
    session: LightboxSession,
    gridColumns: Int = 3,
    selectedFilterByPhotoId: Map<Long, FilterPreset>,
    exifCache: Map<Long, PhotoExif>,
    customAlbums: List<CustomAlbumSummary>,
    allCustomTagsInRoom: List<String>,
    tagsForPhoto: (Long) -> List<String>,
    isPhotoSuppressed: (Long) -> Boolean,
    isPhotoFavorite: (Long) -> Boolean,
    onEnsureExif: (PhotoItem) -> Unit,
    onSelectPreset: (Long, FilterPreset) -> Unit,
    onToggleTag: (Long, String) -> Unit,
    onAddCustomTag: (Long, String) -> Unit,
    onTogglePhotoInAlbum: (albumId: Long, albumName: String, photoId: Long) -> Unit,
    onCreateAlbumFromSheet: (photoId: Long) -> Unit,
    onToggleFavorite: (Long) -> Unit,
    onSuppressPhoto: (Long) -> Unit,
    onRestorePhoto: (Long) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onClose)

    val targetPage = remember(session.sessionNonce, session.targetMediaStoreId, session.photos) {
        val byId = session.photos.indexOfFirst { it.id == session.targetMediaStoreId }
        if (byId >= 0) byId else session.initialIndex.coerceIn(0, (session.photos.size - 1).coerceAtLeast(0))
    }

    val pagerState = rememberPagerState(
        initialPage = targetPage,
        pageCount = { session.photos.size },
    )

    // Clean full-screen viewing; single tap toggles top/bottom chrome
    var showChrome by remember(session.sessionNonce) { mutableStateOf(true) }
    var showFiltersPanel by remember(session.sessionNonce) { mutableStateOf(false) }
    var isHoldingCompare by remember(session.sessionNonce) { mutableStateOf(false) }
    var showExifSheet by remember { mutableStateOf(false) }
    var showTagsSheet by remember { mutableStateOf(false) }
    var showAlbumSheet by remember { mutableStateOf(false) }
    var isZoomed by remember(session.sessionNonce) { mutableStateOf(false) }
    var dismissDragY by remember(session.sessionNonce) { mutableFloatStateOf(0f) }
    val animatedDismissDragY by animateFloatAsState(
        targetValue = dismissDragY,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 420f),
        label = "lightboxDismissDrag",
    )

    LaunchedEffect(session.sessionNonce, targetPage) {
        showChrome = true
        showFiltersPanel = false
        isHoldingCompare = false
        isZoomed = false
        dismissDragY = 0f
        if (pagerState.currentPage != targetPage && targetPage in session.photos.indices) {
            pagerState.scrollToPage(targetPage)
        }
    }

    val currentPhoto = session.photos.getOrNull(pagerState.currentPage) ?: session.photos.first()
    val activePreset = selectedFilterByPhotoId[currentPhoto.id] ?: FilterPreset.ORIGINAL
    val currentExif = exifCache[currentPhoto.id]
    val photoTags = tagsForPhoto(currentPhoto.id)
    val suppressed = isPhotoSuppressed(currentPhoto.id)
    val favorite = isPhotoFavorite(currentPhoto.id)
    val context = LocalContext.current

    LaunchedEffect(currentPhoto.id) {
        onEnsureExif(currentPhoto)
    }

    // Pre-load adjacent photos (currentPage - 1 and currentPage + 1) for instant swiping
    LaunchedEffect(pagerState.currentPage, session.photos) {
        val adjacentIndices = listOf(pagerState.currentPage - 1, pagerState.currentPage + 1)
        for (idx in adjacentIndices) {
            val adjPhoto = session.photos.getOrNull(idx) ?: continue
            val preloadReq = ImageRequest.Builder(context)
                .data(adjPhoto.uri)
                .size(Size(2048, 2048))
                .precision(Precision.INEXACT)
                .bitmapConfig(android.graphics.Bitmap.Config.ARGB_8888)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .placeholderMemoryCacheKey(
                    MemoryCache.Key(thumbnailCacheKey(adjPhoto.mediaStoreId, gridColumns))
                )
                .build()
            context.imageLoader.enqueue(preloadReq)
        }
    }

    val dragFraction = (kotlin.math.abs(animatedDismissDragY) / 500f).coerceIn(0f, 1f)
    val backdropAlpha = (1f - dragFraction * 0.55f).coerceIn(0.45f, 1f)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ExhibitionBlack.copy(alpha = backdropAlpha))
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // Clean Full-Screen Swipeable Photo Stage (always fills screen, unobstructed when chrome hidden)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationY = animatedDismissDragY
                    val s = 1f - dragFraction * 0.10f
                    scaleX = s
                    scaleY = s
                },
            contentAlignment = Alignment.Center,
        ) {
            HorizontalPager(
                state = pagerState,
                beyondViewportPageCount = 2,
                userScrollEnabled = !isZoomed,
                modifier = Modifier.fillMaxSize(),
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
                val request = remember(photo.id, gridColumns) {
                    ImageRequest.Builder(context)
                        .data(photo.uri)
                        .size(Size(2048, 2048))
                        .precision(Precision.INEXACT)
                        .bitmapConfig(android.graphics.Bitmap.Config.ARGB_8888)
                        .memoryCachePolicy(CachePolicy.ENABLED)
                        .placeholderMemoryCacheKey(
                            MemoryCache.Key(thumbnailCacheKey(photo.mediaStoreId, gridColumns))
                        )
                        .crossfade(false)
                        .build()
                }

                var pageScale by remember(photo.id, session.sessionNonce) { mutableFloatStateOf(1f) }
                var offsetX by remember(photo.id, session.sessionNonce) { mutableFloatStateOf(0f) }
                var offsetY by remember(photo.id, session.sessionNonce) { mutableFloatStateOf(0f) }

                LaunchedEffect(pagerState.currentPage) {
                    if (pagerState.currentPage != page && pageScale != 1f) {
                        pageScale = 1f
                        offsetX = 0f
                        offsetY = 0f
                    }
                    if (pagerState.currentPage == page) {
                        isZoomed = pageScale > 1.02f
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(photo.id) {
                            detectTapGestures(
                                onTap = {
                                    showChrome = !showChrome
                                    if (!showChrome) showFiltersPanel = false
                                },
                                onDoubleTap = {
                                    if (pageScale > 1.05f) {
                                        pageScale = 1f
                                        offsetX = 0f
                                        offsetY = 0f
                                        isZoomed = false
                                    } else {
                                        pageScale = 2.5f
                                        isZoomed = true
                                    }
                                },
                            )
                        }
                        .pointerInput(photo.id) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                val nextScale = (pageScale * zoom).coerceIn(1f, 4f)
                                pageScale = nextScale
                                isZoomed = nextScale > 1.02f
                                if (nextScale > 1.02f) {
                                    val maxOffset = (nextScale - 1f) * 450f
                                    offsetX = (offsetX + pan.x).coerceIn(-maxOffset, maxOffset)
                                    offsetY = (offsetY + pan.y).coerceIn(-maxOffset, maxOffset)
                                } else {
                                    offsetX = 0f
                                    offsetY = 0f
                                }
                            }
                        }
                        .then(
                            if (pageScale <= 1.02f) {
                                Modifier.pointerInput(photo.id) {
                                    detectVerticalDragGestures(
                                        onDragEnd = {
                                            if (kotlin.math.abs(dismissDragY) > 180f) {
                                                onClose()
                                            } else {
                                                dismissDragY = 0f
                                            }
                                        },
                                        onDragCancel = { dismissDragY = 0f },
                                        onVerticalDrag = { _, dragAmount ->
                                            dismissDragY = (dismissDragY + dragAmount).coerceAtLeast(0f)
                                        },
                                    )
                                }
                            } else {
                                Modifier
                            }
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    AsyncImage(
                        model = request,
                        contentDescription = photo.displayName,
                        contentScale = ContentScale.Fit,
                        colorFilter = colorFilter,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = pageScale
                                scaleY = pageScale
                                translationX = offsetX
                                translationY = offsetY
                            },
                    )
                }
            }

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
        }

        // Minimal Top Bar: Back, Date/Counter, Favorite, Not a Good Vibe (auto-hides on single tap)
        androidx.compose.animation.AnimatedVisibility(
            visible = showChrome,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ExhibitionBlack.copy(alpha = 0.55f))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                LightboxIconBtn(
                    icon = Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = "Close Lightbox",
                    highlighted = false,
                    onClick = onClose,
                )

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = "${pagerState.currentPage + 1} / ${session.photos.size}",
                        fontFamily = PlusJakartaSans,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 10.sp,
                        letterSpacing = 0.1.em,
                        color = Color.White.copy(alpha = 0.65f),
                    )
                    Text(
                        text = currentExif?.dateFormatted
                            ?: MediaStoreRepository.formatTimestamp(currentPhoto.dateTakenMillis),
                        fontFamily = PlusJakartaSans,
                        fontWeight = FontWeight.Medium,
                        fontSize = 11.sp,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    LightboxIconBtn(
                        icon = if (favorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                        contentDescription = "Favorite",
                        highlighted = favorite,
                        onClick = { onToggleFavorite(currentPhoto.id) },
                    )
                    LightboxIconBtn(
                        icon = Icons.Outlined.VisibilityOff,
                        contentDescription = "Not a good vibe",
                        highlighted = suppressed,
                        onClick = {
                            if (suppressed) onRestorePhoto(currentPhoto.id)
                            else onSuppressPhoto(currentPhoto.id)
                        },
                    )
                }
            }
        }

        // Bottom Chrome: Expandable Edit/Filters + Compact Action Bar (Add to Album, Edit/Filters)
        androidx.compose.animation.AnimatedVisibility(
            visible = showChrome,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ExhibitionBlack.copy(alpha = 0.68f)),
            ) {

        // Expandable Edit / Filters Panel (hidden by default; shown ONLY when user taps Edit / Filters)
        androidx.compose.animation.AnimatedVisibility(
            visible = showFiltersPanel,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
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

                // Hold to Compare button inside Edit / Filters panel
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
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
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.TouchApp,
                            contentDescription = null,
                            tint = ExhibitionGold,
                            modifier = Modifier.size(17.dp),
                        )
                        Text(
                            text = if (isHoldingCompare) "ORIGINAL" else "HOLD TO COMPARE",
                            fontFamily = PlusJakartaSans,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 11.sp,
                            letterSpacing = 0.08.em,
                            color = Color.White,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        // Compact Bottom Action Bar: Add to Album + Edit / Filters
        val inAnyAlbum = customAlbums.any { it.photoIds.contains(currentPhoto.id) }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BottomActionPill(
                icon = Icons.Outlined.BookmarkAdd,
                label = "Add to Album",
                active = inAnyAlbum,
                onClick = { showAlbumSheet = true },
                modifier = Modifier.weight(1f),
            )
            BottomActionPill(
                icon = Icons.Outlined.Tune,
                label = if (showFiltersPanel) "Hide Filters" else "Edit / Filters",
                active = showFiltersPanel || activePreset != FilterPreset.ORIGINAL,
                onClick = { showFiltersPanel = !showFiltersPanel },
                modifier = Modifier.weight(1f),
            )
        }
            }
        }
    }

    // Tags Bottom Sheet
    if (showTagsSheet) {
        var customTagInput by remember { mutableStateOf("") }
        val suggestedTags = remember(allCustomTagsInRoom) {
            (KeepsakeRepository.PRESET_TAGS + allCustomTagsInRoom).distinctBy { it.lowercase() }
        }
        ModalBottomSheet(
            onDismissRequest = { showTagsSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = ExhibitionCard,
            contentColor = Color.White,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Text(
                            text = "CURATE FRAME",
                            fontFamily = PlusJakartaSans,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 10.sp,
                            letterSpacing = 0.1.em,
                            color = Color.White.copy(alpha = 0.52f),
                        )
                        Text(
                            text = "Photo Tags",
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
                            .clickable { showTagsSheet = false },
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

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    suggestedTags.forEach { tag ->
                        val active = photoTags.any { it.equals(tag, ignoreCase = true) }
                        Box(
                            modifier = Modifier
                                .height(34.dp)
                                .clip(CircleShape)
                                .background(if (active) ExhibitionGold else Color.White.copy(alpha = 0.08f))
                                .border(
                                    1.dp,
                                    if (active) ExhibitionGold else Color.White.copy(alpha = 0.16f),
                                    CircleShape,
                                )
                                .clickable { onToggleTag(currentPhoto.id, tag) }
                                .padding(horizontal = 14.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = (if (active) "✓ " else "+ ") + tag,
                                fontFamily = PlusJakartaSans,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                fontSize = 12.sp,
                                color = if (active) ExhibitionBlack else Color.White.copy(alpha = 0.9f),
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color.Black.copy(alpha = 0.35f))
                            .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (customTagInput.isEmpty()) {
                            Text(
                                text = "Add custom tag (e.g. Sunset)...",
                                fontFamily = PlusJakartaSans,
                                fontSize = 13.sp,
                                color = Color.White.copy(alpha = 0.4f),
                            )
                        }
                        BasicTextField(
                            value = customTagInput,
                            onValueChange = { customTagInput = it.take(20) },
                            singleLine = true,
                            textStyle = TextStyle(
                                fontFamily = PlusJakartaSans,
                                fontSize = 13.sp,
                                color = Color.White,
                            ),
                            cursorBrush = SolidColor(ExhibitionGold),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .height(42.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (customTagInput.isNotBlank()) ExhibitionGold else Color.White.copy(alpha = 0.12f))
                            .clickable(enabled = customTagInput.isNotBlank()) {
                                onAddCustomTag(currentPhoto.id, customTagInput)
                                customTagInput = ""
                            }
                            .padding(horizontal = 16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "Add",
                            fontFamily = PlusJakartaSans,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp,
                            color = if (customTagInput.isNotBlank()) ExhibitionBlack else Color.White.copy(alpha = 0.5f),
                        )
                    }
                }
            }
        }
    }

    // Add to Album Bottom Sheet
    if (showAlbumSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAlbumSheet = false },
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
                            text = "ORGANIZE ARCHIVE",
                            fontFamily = PlusJakartaSans,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 10.sp,
                            letterSpacing = 0.1.em,
                            color = Color.White.copy(alpha = 0.52f),
                        )
                        Text(
                            text = "Add to Album",
                            fontFamily = PlusJakartaSans,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 18.sp,
                            color = Color.White,
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .height(32.dp)
                                .clip(CircleShape)
                                .background(Color.White)
                                .clickable { onCreateAlbumFromSheet(currentPhoto.id) }
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = "+ Create Album",
                                fontFamily = PlusJakartaSans,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.sp,
                                color = ExhibitionBlack,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.1f))
                                .clickable { showAlbumSheet = false },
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
                }

                if (customAlbums.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.White.copy(alpha = 0.05f))
                            .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(12.dp))
                            .padding(20.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "No custom albums yet. Tap + Create Album above.",
                            fontFamily = PlusJakartaSans,
                            fontSize = 13.sp,
                            color = Color.White.copy(alpha = 0.7f),
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height((customAlbums.size.coerceAtMost(5) * 68).dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(customAlbums, key = { it.id }) { album ->
                            val isMember = album.photoIds.contains(currentPhoto.id)
                            val countText = "${album.photoCount} ${if (album.photoCount == 1) "photo" else "photos"}"
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (isMember) Color.White.copy(alpha = 0.14f)
                                        else Color.White.copy(alpha = 0.05f)
                                    )
                                    .border(
                                        1.dp,
                                        if (isMember) ExhibitionGold.copy(alpha = 0.5f) else Color.White.copy(alpha = 0.1f),
                                        RoundedCornerShape(12.dp),
                                    )
                                    .clickable {
                                        onTogglePhotoInAlbum(album.id, album.name, currentPhoto.id)
                                    }
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(Color.White.copy(alpha = 0.1f)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Folder,
                                            contentDescription = null,
                                            tint = Color.White.copy(alpha = 0.85f),
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = album.name,
                                            fontFamily = PlusJakartaSans,
                                            fontWeight = FontWeight.Medium,
                                            fontSize = 14.sp,
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = countText,
                                            fontFamily = PlusJakartaSans,
                                            fontSize = 11.sp,
                                            color = Color.White.copy(alpha = 0.55f),
                                        )
                                    }
                                }
                                Icon(
                                    imageVector = if (isMember) Icons.Filled.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                                    contentDescription = null,
                                    tint = if (isMember) ExhibitionGold else Color.White.copy(alpha = 0.35f),
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // EXIF Exposure Manifest Sheet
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
private fun BottomActionPill(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .height(44.dp)
            .clip(CircleShape)
            .background(
                if (active) ExhibitionGold.copy(alpha = 0.22f)
                else Color.White.copy(alpha = 0.1f)
            )
            .border(
                1.dp,
                if (active) ExhibitionGold.copy(alpha = 0.5f) else Color.White.copy(alpha = 0.14f),
                CircleShape,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (active) ExhibitionGold else Color.White.copy(alpha = 0.9f),
            modifier = Modifier.size(17.dp),
        )
        Text(
            text = "  $label",
            fontFamily = PlusJakartaSans,
            fontWeight = FontWeight.SemiBold,
            fontSize = 12.sp,
            color = if (active) ExhibitionGold else Color.White,
            maxLines = 1,
        )
    }
}

@Composable
private fun LightboxIconBtn(
    icon: ImageVector,
    contentDescription: String,
    highlighted: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(
                if (highlighted) ExhibitionGold.copy(alpha = 0.22f)
                else Color.White.copy(alpha = 0.1f)
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (highlighted) ExhibitionGold else Color.White,
            modifier = Modifier.size(17.dp),
        )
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
