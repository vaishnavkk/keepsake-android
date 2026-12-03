package com.keepsake.gallery

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.keepsake.gallery.reminders.MemoryReminderWorker
import com.keepsake.gallery.ui.components.ElasticPullArchiveContainer
import com.keepsake.gallery.ui.components.FloatingPillNavBar
import com.keepsake.gallery.ui.components.KeepsakeTopBar
import com.keepsake.gallery.ui.components.WavySplashOverlay
import com.keepsake.gallery.ui.screens.AlbumDetailScreen
import com.keepsake.gallery.ui.screens.AlbumsScreen
import com.keepsake.gallery.ui.screens.CreateAlbumDialog
import com.keepsake.gallery.ui.screens.GalleryScreen
import com.keepsake.gallery.ui.screens.LightboxScreen
import com.keepsake.gallery.ui.screens.SettingsScreen
import com.keepsake.gallery.ui.state.KeepsakeTab
import com.keepsake.gallery.ui.state.KeepsakeViewModel
import com.keepsake.gallery.ui.theme.ExhibitionGold
import com.keepsake.gallery.ui.theme.KeepsakeTheme
import com.keepsake.gallery.ui.theme.KeepsakeThemeTokens
import com.keepsake.gallery.ui.theme.PlusJakartaSans
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {

    private var pendingReminderMediaId by mutableStateOf<Long?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        extractReminderDeepLink(intent)
        enableEdgeToEdge()
        setContent {
            val viewModel: KeepsakeViewModel = viewModel()
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()

            LaunchedEffect(pendingReminderMediaId) {
                val targetId = pendingReminderMediaId
                if (targetId != null && targetId > 0L) {
                    viewModel.openPhotoFromReminderIntent(targetId)
                    pendingReminderMediaId = null
                }
            }

            val effectiveDarkBars = uiState.isDarkTheme || uiState.lightboxSession != null
            LaunchedEffect(effectiveDarkBars) {
                enableEdgeToEdge(
                    statusBarStyle = if (effectiveDarkBars) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT,
                        )
                    },
                    navigationBarStyle = if (effectiveDarkBars) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT,
                        )
                    },
                )
            }

            KeepsakeTheme(darkTheme = uiState.isDarkTheme) {
                KeepsakeRoot(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractReminderDeepLink(intent)
    }

    private fun extractReminderDeepLink(intent: Intent?) {
        if (intent == null) return
        if (intent.hasExtra(MemoryReminderWorker.EXTRA_REMINDER_MEDIA_STORE_ID)) {
            val id = intent.getLongExtra(MemoryReminderWorker.EXTRA_REMINDER_MEDIA_STORE_ID, -1L)
            if (id > 0L) {
                pendingReminderMediaId = id
            }
            intent.removeExtra(MemoryReminderWorker.EXTRA_REMINDER_MEDIA_STORE_ID)
        }
    }
}

@Composable
private fun KeepsakeRoot(
    viewModel: KeepsakeViewModel,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = KeepsakeThemeTokens.colors
    var showOpeningWave by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        delay(2000L)
        showOpeningWave = false
    }

    LaunchedEffect(uiState.lightboxSession) {
        if (uiState.lightboxSession != null) {
            showOpeningWave = false
        }
    }

    val requiredPermissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        arrayOf(
            Manifest.permission.READ_MEDIA_IMAGES,
            Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
        )
    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        arrayOf(Manifest.permission.READ_MEDIA_IMAGES)
    } else {
        arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }

    fun hasAnyGalleryPermission(): Boolean {
        return when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> {
                ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_IMAGES) ==
                    PackageManager.PERMISSION_GRANTED ||
                    ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
                    ) == PackageManager.PERMISSION_GRANTED
            }
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> {
                ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_IMAGES) ==
                    PackageManager.PERMISSION_GRANTED
            }
            else -> {
                ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE) ==
                    PackageManager.PERMISSION_GRANTED
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        viewModel.onPermissionUpdated(hasAnyGalleryPermission())
    }

    LaunchedEffect(Unit) {
        val granted = hasAnyGalleryPermission()
        viewModel.onPermissionUpdated(granted)
        if (!granted) {
            permissionLauncher.launch(requiredPermissions)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.onPermissionUpdated(hasAnyGalleryPermission())
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(uiState.toastMessage, uiState.undoSuppressPhotoId) {
        if (uiState.toastMessage != null) {
            delay(if (uiState.undoSuppressPhotoId != null) 3800L else 2300L)
            viewModel.clearToast()
        }
    }

    val openAppSettings = {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null),
        )
        context.startActivity(intent)
    }

    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val topBarHeight = 64.dp + statusBarTop
    val bottomDockClearance = 88.dp + navBarBottom

    BackHandler(
        enabled = uiState.lightboxSession == null &&
            uiState.activeTab != KeepsakeTab.GALLERY,
    ) {
        if (uiState.activeTab == KeepsakeTab.ALBUM_DETAIL) {
            viewModel.navigateBackFromAlbumDetail()
        } else {
            viewModel.selectTab(KeepsakeTab.GALLERY)
        }
    }

    val galleryGridState = rememberLazyGridState()
    val albumsListState = rememberLazyListState()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.surface),
    ) {
        Crossfade(
            targetState = uiState.activeTab,
            label = "tabCrossfade",
        ) { tab ->
            when (tab) {
                KeepsakeTab.GALLERY -> ElasticPullArchiveContainer(topOffset = topBarHeight) {
                    GalleryScreen(
                        uiState = uiState,
                        topContentPadding = topBarHeight,
                        bottomContentPadding = bottomDockClearance,
                        onGrantPermission = { permissionLauncher.launch(requiredPermissions) },
                        onOpenAppSettings = openAppSettings,
                        onSelectFilterTag = viewModel::selectFilterTag,
                        onToggleMemoriesOnly = viewModel::toggleMemoriesOnly,
                        onSetGridColumns = viewModel::setGridColumns,
                        onPhotoClick = viewModel::openLightbox,
                        gridState = galleryGridState,
                    )
                }

                KeepsakeTab.ALBUMS -> ElasticPullArchiveContainer(topOffset = topBarHeight) {
                    AlbumsScreen(
                        uiState = uiState,
                        topContentPadding = topBarHeight,
                        bottomContentPadding = bottomDockClearance,
                        onSearchChange = viewModel::updateAlbumSearch,
                        onNewAlbumClick = { viewModel.openCreateAlbumDialog(true) },
                        onVibeClick = viewModel::openVibeCollection,
                        onCustomAlbumClick = viewModel::openCustomAlbum,
                        onDeviceFolderClick = viewModel::openDeviceFolder,
                        onGrantPermission = { permissionLauncher.launch(requiredPermissions) },
                        onOpenAppSettings = openAppSettings,
                        listState = albumsListState,
                    )
                }

                KeepsakeTab.ALBUM_DETAIL -> {
                    val target = uiState.albumDetailTarget
                    if (target != null) {
                        ElasticPullArchiveContainer(topOffset = topBarHeight) {
                            AlbumDetailScreen(
                                target = target,
                                photos = uiState.photosForAlbumDetail(target),
                                gridColumns = uiState.gridColumns,
                                selectedFilterByPhotoId = uiState.selectedFilterByPhotoId,
                                topContentPadding = topBarHeight,
                                bottomContentPadding = bottomDockClearance,
                                onPhotoClick = viewModel::openLightbox,
                                onRemovePhotoFromCustomAlbum = viewModel::removePhotoFromAlbum,
                                onRenameCustomAlbum = viewModel::renameCustomAlbum,
                                onDeleteCustomAlbum = viewModel::deleteCustomAlbum,
                            )
                        }
                    }
                }

                KeepsakeTab.SETTINGS -> SettingsScreen(
                    uiState = uiState,
                    topContentPadding = topBarHeight,
                    bottomContentPadding = bottomDockClearance,
                    onSelectTheme = viewModel::setDarkTheme,
                    onSetGridColumns = viewModel::setGridColumns,
                    onSetShowTagFilterBar = viewModel::setShowTagFilterBar,
                    onSetReminderEnabled = viewModel::setReminderEnabled,
                    onSelectReminderCadence = viewModel::setReminderCadence,
                    onSetReminderTime = viewModel::setReminderTime,
                    onSendTestReminder = viewModel::sendTestReminder,
                    onNotificationPermissionDenied = {
                        viewModel.showToast("Allow notifications in Android settings for memory reminders")
                    },
                    onRestorePhoto = viewModel::restorePhoto,
                    onScanNow = viewModel::triggerAiScanNow,
                    onRescanAll = viewModel::triggerRescanAll,
                )
            }
        }

        // Fixed Frosted Top Header
        KeepsakeTopBar(
            activeTab = uiState.activeTab,
            albumDetailTitle = uiState.albumDetailTarget?.title,
            gridColumns = uiState.gridColumns,
            quickDensityOpen = uiState.quickDensityOpen,
            onBrandClick = { viewModel.selectTab(KeepsakeTab.GALLERY) },
            onBackClick = viewModel::navigateBackFromAlbumDetail,
            onColumnsPillClick = viewModel::toggleQuickDensity,
            onSettingsClick = viewModel::toggleSettings,
            modifier = Modifier.align(Alignment.TopCenter),
        )

        // Floating Bottom Pill Navigation Dock
        FloatingPillNavBar(
            activeTab = uiState.activeTab,
            onSelectGallery = { viewModel.selectTab(KeepsakeTab.GALLERY) },
            onSelectAlbums = { viewModel.selectTab(KeepsakeTab.ALBUMS) },
            modifier = Modifier.align(Alignment.BottomCenter),
        )

        // Full-Screen Dark Exhibition Lightbox
        AnimatedVisibility(
            visible = uiState.lightboxSession != null,
            enter = fadeIn(animationSpec = spring(dampingRatio = 0.85f, stiffness = 420f)) +
                scaleIn(initialScale = 0.92f, animationSpec = spring(dampingRatio = 0.85f, stiffness = 420f)),
            exit = fadeOut(animationSpec = spring(dampingRatio = 0.85f, stiffness = 420f)) +
                scaleOut(targetScale = 0.94f, animationSpec = spring(dampingRatio = 0.85f, stiffness = 420f)),
            modifier = Modifier.fillMaxSize(),
        ) {
            val session = uiState.lightboxSession
            if (session != null) {
                key(session.sessionNonce) {
                    LightboxScreen(
                        session = session,
                        gridColumns = uiState.gridColumns,
                        selectedFilterByPhotoId = uiState.selectedFilterByPhotoId,
                        exifCache = uiState.exifCache,
                        customAlbums = uiState.customAlbums,
                        allCustomTagsInRoom = uiState.allCustomTagsInRoom,
                        tagsForPhoto = uiState::tagsForPhoto,
                        isPhotoSuppressed = uiState::isSuppressed,
                        isPhotoFavorite = uiState::isFavorite,
                        onEnsureExif = viewModel::ensureExifLoaded,
                        onSelectPreset = viewModel::selectFilterPreset,
                        onToggleTag = viewModel::toggleUserTag,
                        onAddCustomTag = viewModel::addUserTag,
                        onTogglePhotoInAlbum = viewModel::togglePhotoInAlbum,
                        onCreateAlbumFromSheet = { photoId ->
                            viewModel.openCreateAlbumDialog(show = true, attachPhotoId = photoId)
                        },
                        onToggleFavorite = viewModel::toggleFavorite,
                        onSuppressPhoto = viewModel::suppressPhoto,
                        onRestorePhoto = viewModel::restorePhoto,
                        onClose = viewModel::closeLightbox,
                    )
                }
            }
        }

        // Create New Album Modal (renders above both Albums and Lightbox sheets)
        if (uiState.showCreateAlbumDialog) {
            CreateAlbumDialog(
                onDismiss = { viewModel.openCreateAlbumDialog(false) },
                onCreate = { name ->
                    viewModel.createCustomAlbum(name, attachPhotoId = uiState.createAlbumForPhotoId)
                },
            )
        }

        // Subtle Action Toast / Suppression Undo Snackbar (renders above Lightbox too)
        AnimatedVisibility(
            visible = uiState.toastMessage != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = if (uiState.lightboxSession != null) 72.dp else 82.dp),
        ) {
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color(0xFF1A1C1A))
                    .border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape)
                    .padding(horizontal = 16.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = uiState.toastMessage.orEmpty(),
                    fontFamily = PlusJakartaSans,
                    fontWeight = FontWeight.Medium,
                    fontSize = 12.sp,
                    color = Color.White,
                )
                if (uiState.undoSuppressPhotoId != null) {
                    Text(
                        text = "UNDO",
                        fontFamily = PlusJakartaSans,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        color = ExhibitionGold,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(onClick = viewModel::undoSuppression)
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }
        }

        WavySplashOverlay(visible = showOpeningWave)
    }
}
