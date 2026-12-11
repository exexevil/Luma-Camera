package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayCircleFilled
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.model.GalleryMediaItem
import com.example.model.MediaExifInfo
import com.example.ui.components.AnimeParticleLayer
import com.example.ui.components.LiquidGlassBackground
import com.example.ui.components.LiquidGlassChip
import com.example.ui.components.LiquidGlassIconButton
import com.example.ui.components.LiquidGlassSurface
import com.example.permissions.PermissionHelper
import com.example.permissions.PermissionStatus
import com.example.ui.theme.LocalLiquidGlassPalette
import com.example.viewmodel.LumiCamViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun GalleryScreen(
    viewModel: LumiCamViewModel,
    modifier: Modifier = Modifier
) {
    val palette = LocalLiquidGlassPalette.current
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val items by viewModel.galleryItems.collectAsStateWithLifecycle()
    val favoriteUris by viewModel.favoriteUris.collectAsStateWithLifecycle()
    val pendingDeleteItem by viewModel.pendingDeleteItem.collectAsStateWithLifecycle()
    val viewerIndex by viewModel.viewerStartIndex.collectAsStateWithLifecycle()
    val activeExif by viewModel.activeExif.collectAsStateWithLifecycle()

    var filterTab by remember { mutableIntStateOf(0) } // 0=All, 1=Photos, 2=Videos, 3=Favorites
    val filteredItems = remember(items, filterTab, favoriteUris) {
        when (filterTab) {
            1 -> items.filter { !it.isVideo }
            2 -> items.filter { it.isVideo }
            3 -> items.filter { favoriteUris.contains(it.uri.toString()) }
            else -> items
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    var legacyStorageStatus by remember {
        mutableStateOf(
            if (PermissionHelper.requiresLegacyStoragePermission()) {
                PermissionHelper.getStatus(context, Manifest.permission.WRITE_EXTERNAL_STORAGE)
            } else {
                PermissionStatus.GRANTED
            }
        )
    }

    val legacyStorageLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        legacyStorageStatus = PermissionHelper.onPermissionResult(
            context,
            Manifest.permission.WRITE_EXTERNAL_STORAGE,
            granted
        )
        if (granted) {
            viewModel.refreshGallery()
        }
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                if (PermissionHelper.requiresLegacyStoragePermission()) {
                    legacyStorageStatus = PermissionHelper.getStatus(
                        context,
                        Manifest.permission.WRITE_EXTERNAL_STORAGE
                    )
                }
                viewModel.refreshGallery()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.importPickedPhoto(uri)
        }
    }

    LiquidGlassBackground(
        modifier = modifier,
        seasonalTheme = settings.seasonalTheme,
        profile = settings.animationProfile,
        intensity = settings.animationIntensity,
        reduceMotion = settings.reduceMotion
    ) {
        AnimeParticleLayer(
            enabled = settings.animeAnimationsEnabled,
            intensity = settings.animationIntensity,
            profile = settings.animationProfile,
            seasonalTheme = settings.seasonalTheme,
            reduceMotion = settings.reduceMotion,
            burstTrigger = if (pendingDeleteItem != null) 1 else 0
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(horizontal = 16.dp)
        ) {
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Crystal Gallery",
                        style = MaterialTheme.typography.headlineMedium,
                        color = palette.textPrimary
                    )
                    Text(
                        text = "${filteredItems.size} creations",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary
                    )
                }

                LiquidGlassChip(
                    label = "Import Photo",
                    selected = true,
                    leadingIcon = Icons.Filled.AddPhotoAlternate,
                    onClick = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    testTag = "gallery_import_photo"
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("All", "Photos", "Videos", "♡ Favs").forEachIndexed { idx, label ->
                    LiquidGlassChip(
                        label = label,
                        selected = filterTab == idx,
                        onClick = { filterTab = idx },
                        testTag = "gallery_filter_$idx"
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (PermissionHelper.requiresLegacyStoragePermission() &&
                legacyStorageStatus != PermissionStatus.GRANTED
            ) {
                val isPermDenied = legacyStorageStatus == PermissionStatus.PERMANENTLY_DENIED
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = 96.dp),
                    contentAlignment = Alignment.Center
                ) {
                    LiquidGlassSurface(
                        shape = RoundedCornerShape(28.dp),
                        elevated = true,
                        reduceMotion = settings.reduceMotion,
                        contentPadding = PaddingValues(22.dp)
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = if (isPermDenied) "Storage Access Disabled" else "Enable Gallery Storage",
                                style = MaterialTheme.typography.titleLarge,
                                color = palette.textPrimary,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = if (isPermDenied) {
                                    "Storage permission was permanently denied. Open App Settings to allow LumiCam to load saved photos and videos."
                                } else {
                                    "On Android 9 and earlier, LumiCam needs storage permission to save and display your Crystal Gallery."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.textSecondary,
                                textAlign = TextAlign.Center
                            )
                            Button(
                                onClick = {
                                    if (isPermDenied) {
                                        PermissionHelper.openAppSettings(context)
                                    } else {
                                        PermissionHelper.markLaunched(
                                            context,
                                            Manifest.permission.WRITE_EXTERNAL_STORAGE
                                        )
                                        legacyStorageLauncher.launch(
                                            Manifest.permission.WRITE_EXTERNAL_STORAGE
                                        )
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = palette.primaryAccent),
                                shape = RoundedCornerShape(50)
                            ) {
                                Text(
                                    text = if (isPermDenied) "Open App Settings" else "Allow Storage",
                                    color = Color.White
                                )
                            }
                        }
                    }
                }
            } else if (filteredItems.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = 96.dp),
                    contentAlignment = Alignment.Center
                ) {
                    LiquidGlassSurface(
                        shape = RoundedCornerShape(30.dp),
                        elevated = true,
                        reduceMotion = settings.reduceMotion,
                        contentPadding = PaddingValues(22.dp)
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.img_gallery_empty_1796928948027),
                                contentDescription = "Empty crystal gallery",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(180.dp)
                                    .clip(RoundedCornerShape(20.dp))
                            )
                            Text(
                                text = "Your Crystal Studio Awaits",
                                style = MaterialTheme.typography.titleLarge,
                                color = palette.textPrimary,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = "Snap a photo, record a cinematic video, or import any photo to edit with anime stickers & LUTs.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.textSecondary,
                                textAlign = TextAlign.Center
                            )
                            Button(
                                onClick = {
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = palette.primaryAccent),
                                shape = RoundedCornerShape(50)
                            ) {
                                Text("Pick a Photo to Edit", color = Color.White)
                            }
                        }
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 112.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 112.dp)
                ) {
                    itemsIndexed(filteredItems, key = { _, item -> item.uri.toString() }) { idx, item ->
                        val masterIdx = items.indexOfFirst { it.uri == item.uri }.coerceAtLeast(0)
                        val isFav = favoriteUris.contains(item.uri.toString())
                        GalleryGridTile(
                            item = item,
                            index = idx,
                            isFavorite = isFav,
                            reduceMotion = settings.reduceMotion,
                            onClick = { viewModel.openMediaViewer(masterIdx) },
                            onToggleFavorite = { viewModel.toggleFavorite(item) },
                            modifier = Modifier.testTag("gallery_tile_$idx")
                        )
                    }
                }
            }
        }

        // Undo Deletion Banner with sparkle scatter
        AnimatedVisibility(
            visible = pendingDeleteItem != null,
            enter = fadeIn() + scaleIn(spring(dampingRatio = Spring.DampingRatioMediumBouncy)),
            exit = fadeOut() + scaleOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 96.dp, start = 20.dp, end = 20.dp)
        ) {
            LiquidGlassSurface(
                shape = RoundedCornerShape(24.dp),
                elevated = true,
                accentGlow = true,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "✦ Photo deleted",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textPrimary
                    )
                    LiquidGlassChip(
                        label = "Undo",
                        selected = true,
                        leadingIcon = Icons.Filled.Undo,
                        onClick = { viewModel.undoPendingDelete() },
                        testTag = "gallery_undo_delete"
                    )
                }
            }
        }

        // Full-Screen Swipe Media Viewer with Swipe-to-Dismiss
        val startIdx = viewerIndex
        if (startIdx != null && items.isNotEmpty()) {
            FullScreenMediaViewer(
                items = items,
                initialIndex = startIdx.coerceIn(0, items.lastIndex),
                favoriteUris = favoriteUris,
                activeExif = activeExif,
                reduceMotion = settings.reduceMotion,
                onPageChanged = { pageIdx ->
                    items.getOrNull(pageIdx)?.let { viewModel.loadExif(it) }
                },
                onClose = { viewModel.closeMediaViewer() },
                onEditPhoto = { item ->
                    viewModel.closeMediaViewer()
                    viewModel.openEditorForUri(item.uri)
                },
                onToggleFavorite = { viewModel.toggleFavorite(it) },
                onDeleteItem = { viewModel.requestDeleteWithUndo(it) },
                onShareItem = { item ->
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = if (item.isVideo) "video/mp4" else "image/jpeg"
                        putExtra(Intent.EXTRA_STREAM, item.uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(shareIntent, "Share via LumiCam"))
                }
            )
        }
    }
}

@Composable
private fun GalleryGridTile(
    item: GalleryMediaItem,
    index: Int,
    isFavorite: Boolean,
    reduceMotion: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalLiquidGlassPalette.current
    val density = LocalDensity.current.density

    // Staggered 3D card entrance
    var revealed by remember(item.uri) { mutableStateOf(reduceMotion) }
    LaunchedEffect(item.uri) {
        if (!reduceMotion) {
            delay((index.coerceAtMost(10) * 40L))
            revealed = true
        }
    }
    val enterAlpha by animateFloatAsState(
        targetValue = if (revealed) 1f else 0f,
        animationSpec = tween(320),
        label = "tile_alpha"
    )
    val enterScale by animateFloatAsState(
        targetValue = if (revealed) 1f else 0.88f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "tile_scale"
    )
    val enterRotX by animateFloatAsState(
        targetValue = if (revealed) 0f else 18f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "tile_rotx"
    )

    val heartScale by animateFloatAsState(
        targetValue = if (isFavorite) 1.2f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "tile_heart"
    )

    LiquidGlassSurface(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(0.85f)
            .graphicsLayer {
                alpha = enterAlpha
                scaleX = enterScale
                scaleY = enterScale
                rotationX = enterRotX
                cameraDistance = 12f * density
            }
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        reduceMotion = reduceMotion
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (item.isVideo) {
                VideoThumbImage(uri = item.uri, modifier = Modifier.fillMaxSize())
                LiquidGlassSurface(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(6.dp),
                    shape = RoundedCornerShape(12.dp),
                    enable3DTilt = false,
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 3.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Videocam,
                            contentDescription = "Video",
                            tint = palette.primaryAccent,
                            modifier = Modifier.size(12.dp)
                        )
                        val sec = (item.durationMs / 1000L).coerceAtLeast(1)
                        Text(
                            text = String.format("%d:%02d", sec / 60, sec % 60),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White
                        )
                    }
                }
                Icon(
                    imageVector = Icons.Filled.PlayCircleFilled,
                    contentDescription = "Play video",
                    tint = Color.White.copy(alpha = 0.9f),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(34.dp)
                )
            } else {
                AsyncImage(
                    model = item.uri,
                    contentDescription = item.displayName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Animated favorite heart corner pill
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(28.dp)
                    .scale(heartScale)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.42f))
                    .clickable(onClick = onToggleFavorite),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                    contentDescription = "Toggle favorite",
                    tint = if (isFavorite) Color(0xFFFF5C8A) else Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun VideoThumbImage(uri: Uri, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val thumb by produceState<Bitmap?>(initialValue = null, uri) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val retriever = MediaMetadataRetriever()
                retriever.setDataSource(context, uri)
                val frame = retriever.getFrameAtTime(0)
                retriever.release()
                frame
            }.getOrNull()
        }
    }
    if (thumb != null) {
        Image(
            bitmap = thumb!!.asImageBitmap(),
            contentDescription = "Video thumbnail",
            contentScale = ContentScale.Crop,
            modifier = modifier
        )
    } else {
        Box(modifier = modifier.background(Color(0xFF1A162E)))
    }
}

@Composable
private fun FullScreenMediaViewer(
    items: List<GalleryMediaItem>,
    initialIndex: Int,
    favoriteUris: Set<String>,
    activeExif: MediaExifInfo?,
    reduceMotion: Boolean,
    onPageChanged: (Int) -> Unit,
    onClose: () -> Unit,
    onEditPhoto: (GalleryMediaItem) -> Unit,
    onToggleFavorite: (GalleryMediaItem) -> Unit,
    onDeleteItem: (GalleryMediaItem) -> Unit,
    onShareItem: (GalleryMediaItem) -> Unit
) {
    BackHandler { onClose() }

    val palette = LocalLiquidGlassPalette.current
    val scope = rememberCoroutineScope()
    val pagerState = rememberPagerState(initialPage = initialIndex, pageCount = { items.size })
    var showExifDialog by remember { mutableStateOf(false) }

    // Swipe-to-dismiss vertical drag state
    val dismissOffsetY = remember { Animatable(0f) }
    val dismissProgress = (abs(dismissOffsetY.value) / 550f).coerceIn(0f, 1f)

    // Smooth entry expansion
    var viewerVisible by remember { mutableStateOf(reduceMotion) }
    LaunchedEffect(Unit) { viewerVisible = true }
    val viewerScale by animateFloatAsState(
        targetValue = if (viewerVisible) (1f - dismissProgress * 0.22f) else 0.85f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy),
        label = "viewer_expand"
    )

    // Double-tap heart burst
    var heartPopTrigger by remember { mutableIntStateOf(0) }
    var showHeartPop by remember { mutableStateOf(false) }
    LaunchedEffect(heartPopTrigger) {
        if (heartPopTrigger > 0) {
            showHeartPop = true
            delay(650)
            showHeartPop = false
        }
    }

    LaunchedEffect(pagerState.currentPage) {
        onPageChanged(pagerState.currentPage)
    }

    val currentItem = items.getOrNull(pagerState.currentPage)
    val isFav = currentItem != null && favoriteUris.contains(currentItem.uri.toString())

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xF507070E).copy(alpha = 0.96f - dismissProgress * 0.45f))
            .offset { IntOffset(0, dismissOffsetY.value.roundToInt()) }
            .graphicsLayer {
                scaleX = viewerScale
                scaleY = viewerScale
            }
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onVerticalDrag = { _, dragAmount ->
                        if (dragAmount > 0f || dismissOffsetY.value > 0f) {
                            scope.launch {
                                dismissOffsetY.snapTo((dismissOffsetY.value + dragAmount).coerceAtLeast(0f))
                            }
                        }
                    },
                    onDragEnd = {
                        scope.launch {
                            if (dismissOffsetY.value > 220f) {
                                onClose()
                            } else {
                                dismissOffsetY.animateTo(0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy))
                            }
                        }
                    }
                )
            }
    ) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize()
        ) { page ->
            val item = items[page]
            if (item.isVideo) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    AndroidView(
                        factory = { ctx ->
                            VideoView(ctx).apply {
                                setVideoURI(item.uri)
                                val ctrl = MediaController(ctx)
                                ctrl.setAnchorView(this)
                                setMediaController(ctrl)
                                start()
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            } else {
                var scale by remember { mutableFloatStateOf(1f) }
                var offsetX by remember { mutableFloatStateOf(0f) }
                var offsetY by remember { mutableFloatStateOf(0f) }
                val transformState = rememberTransformableState { zoomChange, panChange, _ ->
                    scale = (scale * zoomChange).coerceIn(1f, 4f)
                    if (scale > 1f) {
                        offsetX += panChange.x
                        offsetY += panChange.y
                    } else {
                        offsetX = 0f
                        offsetY = 0f
                    }
                }
                AsyncImage(
                    model = item.uri,
                    contentDescription = item.displayName,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(item.uri) {
                            detectTapGestures(
                                onDoubleTap = {
                                    onToggleFavorite(item)
                                    heartPopTrigger++
                                }
                            )
                        }
                        .transformable(state = transformState)
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = offsetX
                            translationY = offsetY
                        }
                )
            }
        }

        // Animated Center Favorite Heart Burst
        AnimatedVisibility(
            visible = showHeartPop,
            enter = scaleIn(spring(dampingRatio = Spring.DampingRatioMediumBouncy)) + fadeIn(),
            exit = scaleOut() + fadeOut(),
            modifier = Modifier.align(Alignment.Center)
        ) {
            Icon(
                imageVector = Icons.Filled.Favorite,
                contentDescription = null,
                tint = Color(0xFFFF5C8A),
                modifier = Modifier.size(92.dp)
            )
        }

        // Top Bar
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            LiquidGlassIconButton(
                onClick = onClose,
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Back to gallery",
                testTag = "viewer_back_button"
            )
            LiquidGlassSurface(
                shape = RoundedCornerShape(20.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Text(
                    text = "${pagerState.currentPage + 1} / ${items.size}",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White
                )
            }
            LiquidGlassIconButton(
                onClick = { showExifDialog = true },
                icon = Icons.Filled.Info,
                contentDescription = "Photo details",
                testTag = "viewer_info_button"
            )
        }

        // Bottom Action Bar
        if (currentItem != null) {
            LiquidGlassSurface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 20.dp)
                    .fillMaxWidth(),
                shape = RoundedCornerShape(28.dp),
                elevated = true,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!currentItem.isVideo) {
                        LiquidGlassChip(
                            label = "Edit",
                            selected = true,
                            leadingIcon = Icons.Filled.Edit,
                            onClick = { onEditPhoto(currentItem) },
                            testTag = "viewer_edit_button"
                        )
                    }
                    LiquidGlassIconButton(
                        onClick = {
                            onToggleFavorite(currentItem)
                            if (!isFav) heartPopTrigger++
                        },
                        icon = if (isFav) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        contentDescription = "Favorite",
                        active = isFav,
                        tint = if (isFav) Color(0xFFFF5C8A) else Color.White,
                        testTag = "viewer_favorite_button"
                    )
                    LiquidGlassIconButton(
                        onClick = { onShareItem(currentItem) },
                        icon = Icons.Filled.Share,
                        contentDescription = "Share media",
                        testTag = "viewer_share_button"
                    )
                    LiquidGlassIconButton(
                        onClick = { onDeleteItem(currentItem) },
                        icon = Icons.Filled.DeleteOutline,
                        contentDescription = "Delete media",
                        tint = palette.danger,
                        testTag = "viewer_delete_button"
                    )
                }
            }
        }
    }

    if (showExifDialog && activeExif != null) {
        AlertDialog(
            onDismissRequest = { showExifDialog = false },
            title = { Text("Capture Metadata") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ExifRow("Device", activeExif.deviceModel)
                    ExifRow("Date", activeExif.dateTaken)
                    ExifRow("Resolution", activeExif.resolution)
                    ExifRow("Size", activeExif.fileSize)
                    ExifRow("ISO", activeExif.iso)
                    ExifRow("Shutter", activeExif.exposureTime)
                    ExifRow("Aperture", activeExif.aperture)
                    ExifRow("Focal Length", activeExif.focalLength)
                }
            },
            confirmButton = {
                TextButton(onClick = { showExifDialog = false }) { Text("Done") }
            }
        )
    }
}

@Composable
private fun ExifRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
        Spacer(modifier = Modifier.width(12.dp))
        Text(text = value, style = MaterialTheme.typography.bodyMedium)
    }
}
