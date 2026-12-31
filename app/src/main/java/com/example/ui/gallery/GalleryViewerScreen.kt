package com.example.ui.gallery

import android.app.Activity
import android.content.Intent
import android.media.MediaPlayer
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BlurOn
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.MotionPhotosOn
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.data.model.ExifMetadata
import com.example.data.model.MainTab
import com.example.data.model.MediaItem
import com.example.data.model.RefocusSidecarMeta
import com.example.data.model.SoocPresets
import com.example.data.repository.DeleteResult
import com.example.ui.camera.CameraViewModel
import com.example.ui.camera.components.SoocEditorSheet
import com.example.ui.settings.MainTabPillBar
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CarbonMatte
import com.example.ui.theme.CinemaAmber
import com.example.ui.theme.CinemaRed
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.GlassSurface
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.PureBlack
import com.example.ui.theme.TelemetryTextStyle
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun GalleryViewerScreen(
    items: List<MediaItem>,
    viewModel: CameraViewModel,
    onSelectTab: (MainTab) -> Unit,
    onBack: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedIndex by remember { mutableStateOf<Int?>(null) }
    var showExif by remember { mutableStateOf(false) }
    var currentExif by remember { mutableStateOf(ExifMetadata()) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showSoocSheet by remember { mutableStateOf(false) }
    var activeRefocusMeta by remember { mutableStateOf<RefocusSidecarMeta?>(null) }

    BackHandler {
        if (selectedIndex != null) {
            selectedIndex = null
            viewModel.dismissGalleryCritique()
        } else {
            onBack()
        }
    }

    val deleteSenderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            selectedIndex = null
            viewModel.dismissGalleryCritique()
            viewModel.refreshGallery()
        }
    }

    val pickPhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.importGalleryPhoto(uri)
        }
    }

    val importSoocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris -> if (uris.isNotEmpty()) viewModel.importSoocRecipesBatch(uris) }

    val exportSoocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> uri?.let(viewModel::exportCurrentSoocRecipe) }

    LaunchedEffect(Unit) {
        viewModel.refreshGallery()
    }

    // ---- GRID MODE (Date-grouped with Import button) ----
    if (selectedIndex == null) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(PureBlack)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("Thư viện", color = TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Text("${items.size} tệp Lumina Cam", color = TextSecondary, fontSize = 11.sp)
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = CarbonMatte,
                    border = BorderStroke(0.7.dp, CinemaAmber.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .clickable {
                            pickPhotoLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                        .testTag("gallery_import_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Outlined.AddPhotoAlternate,
                            contentDescription = "Nhập ảnh",
                            tint = CinemaAmber,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Nhập ảnh", color = CinemaAmber, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            if (items.isEmpty()) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(32.dp)) {
                        Icon(
                            imageVector = Icons.Outlined.PhotoLibrary,
                            contentDescription = null,
                            tint = TextSecondary,
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(Modifier.height(14.dp))
                        Text(stringResource(R.string.gallery_empty_title), color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(6.dp))
                        Text(stringResource(R.string.gallery_empty_desc), color = TextSecondary, fontSize = 13.sp, textAlign = TextAlign.Center)
                    }
                }
            } else {
                val dateFmt = remember { SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()) }
                val grouped = remember(items) {
                    items.mapIndexed { idx, media -> idx to media }
                        .groupBy { (_, media) -> dateFmt.format(Date(media.dateAddedSec * 1000L)) }
                }

                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    grouped.forEach { (dateLabel, groupItems) ->
                        item(key = "header_$dateLabel", span = { GridItemSpan(3) }) {
                            Text(
                                text = dateLabel,
                                color = TextSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(start = 4.dp, top = 10.dp, bottom = 4.dp)
                            )
                        }
                        items(groupItems, key = { it.second.uri.toString() }) { (globalIdx, media) ->
                            val isLegacyLive = media.isVideo && media.displayName.startsWith("LUMINA_LIVE_")
                            val isMotion = media.isMotionPhoto
                            val cacheKey = "${media.uri}_${media.sizeBytes}_${media.dateModifiedSec}"
                            val imageModel = remember(cacheKey) {
                                ImageRequest.Builder(context)
                                    .data(media.uri)
                                    .memoryCacheKey(cacheKey)
                                    .diskCacheKey(cacheKey)
                                    .crossfade(true)
                                    .build()
                            }
                            Box(
                                modifier = Modifier
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(CarbonMatte)
                                    .clickable { selectedIndex = globalIdx }
                            ) {
                                AsyncImage(
                                    model = imageModel,
                                    contentDescription = media.displayName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                if (media.isVideo || isMotion) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = Color.Black.copy(alpha = 0.65f),
                                        modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                if (isMotion || isLegacyLive) Icons.Outlined.MotionPhotosOn else Icons.Filled.PlayArrow,
                                                contentDescription = null,
                                                tint = if (isMotion || isLegacyLive) CinemaAmber else Color.White,
                                                modifier = Modifier.size(11.dp)
                                            )
                                            if (isMotion || isLegacyLive) {
                                                Spacer(Modifier.width(2.dp))
                                                Text("LIVE", color = CinemaAmber, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                } else if (media.hasRefocusData) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = Color.Black.copy(alpha = 0.65f),
                                        modifier = Modifier.align(Alignment.TopEnd).padding(4.dp)
                                    ) {
                                        Text(
                                            "f/●",
                                            color = CinemaAmber,
                                            fontSize = 8.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            MainTabPillBar(
                activeTab = MainTab.GALLERY,
                onSelectTab = onSelectTab,
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(vertical = 10.dp)
            )
        }
        return
    }

    // ---- DETAIL VIEWER WITH IN-APP VIDEO / LIVE PHOTO PLAYER ----
    val startIdx = selectedIndex ?: return
    val safeStart = startIdx.coerceIn(0, (items.size - 1).coerceAtLeast(0))
    val pagerState = rememberPagerState(initialPage = safeStart, pageCount = { items.size })
    val activeItem = items.getOrNull(pagerState.currentPage) ?: run {
        selectedIndex = null
        return
    }

    LaunchedEffect(activeItem.uri, showExif) {
        if (showExif) {
            currentExif = viewModel.loadExif(activeItem)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(PureBlack)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize()
        ) { page ->
            val item = items.getOrNull(page) ?: return@HorizontalPager
            when {
                item.isVideo -> InAppVideoPlayerPage(
                    item = item,
                    isActivePage = page == pagerState.currentPage
                )
                item.isMotionPhoto -> MotionPhotoPage(
                    item = item,
                    isActivePage = page == pagerState.currentPage,
                    onExtractVideo = { viewModel.extractMotionPhotoToCache(item) }
                )
                else -> ZoomableImagePage(item = item)
            }
        }

        // Top floating header
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Surface(
                color = GlassSurface,
                shape = CircleShape,
                border = BorderStroke(0.5.dp, GlassBorder)
            ) {
                IconButton(
                    onClick = {
                        selectedIndex = null
                        viewModel.dismissGalleryCritique()
                    },
                    modifier = Modifier.testTag("gallery_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back),
                        tint = TextPrimary
                    )
                }
            }

            Surface(
                color = GlassSurface,
                shape = RoundedCornerShape(99.dp),
                border = BorderStroke(0.5.dp, GlassBorder)
            ) {
                val badge = when {
                    activeItem.isMotionPhoto -> "LIVE · "
                    activeItem.isVideo && activeItem.displayName.startsWith("LUMINA_LIVE_") -> "LIVE · "
                    activeItem.isVideo -> "VIDEO · "
                    else -> ""
                }
                Text(
                    text = "$badge${pagerState.currentPage + 1} / ${items.size}",
                    style = TelemetryTextStyle.copy(color = TextPrimary, fontSize = 12.sp),
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }

            val shareTitle = stringResource(R.string.share_title)
            Surface(
                color = GlassSurface,
                shape = CircleShape,
                border = BorderStroke(0.5.dp, GlassBorder)
            ) {
                IconButton(
                    onClick = {
                        runCatching {
                            context.startActivity(
                                Intent.createChooser(viewModel.buildShareIntent(activeItem), shareTitle)
                            )
                        }.onFailure {
                            viewModel.showBanner("Không tìm thấy ứng dụng để chia sẻ tệp này")
                        }
                    },
                    modifier = Modifier.testTag("gallery_share_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Share,
                        contentDescription = stringResource(R.string.cd_share),
                        tint = TextPrimary
                    )
                }
            }
        }

        // AI Critique overlay card when active
        if (state.galleryCritiqueLoading || state.galleryCritique != null || state.galleryCritiqueError != null) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = CarbonMatte.copy(alpha = 0.94f),
                border = BorderStroke(0.8.dp, CinemaAmber.copy(alpha = 0.6f)),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp)
                    .padding(bottom = 86.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("AI Nhận xét ảnh", color = CinemaAmber, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text(
                            "Đóng",
                            color = TextSecondary,
                            fontSize = 11.sp,
                            modifier = Modifier.clickable { viewModel.dismissGalleryCritique() }
                        )
                    }
                    when {
                        state.galleryCritiqueLoading -> {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = CinemaAmber)
                                Spacer(Modifier.width(8.dp))
                                Text("Đang phân tích ánh sáng & bố cục...", color = TextSecondary, fontSize = 12.sp)
                            }
                        }
                        state.galleryCritiqueError != null -> {
                            Text(state.galleryCritiqueError.orEmpty(), color = CinemaRed, fontSize = 11.sp)
                        }
                        state.galleryCritique != null -> {
                            val c = state.galleryCritique
                            if (c != null) {
                                Text("Điểm: ${c.score}/10 · Gợi ý màu: ${c.recommendedSoocId.uppercase()}", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                Text("Bố cục: ${c.summary}", color = TextSecondary, fontSize = 11.sp)
                                Text("Điểm mạnh: ${c.strength}", color = TextSecondary, fontSize = 11.sp)
                                Text("Gợi ý cải thiện: ${c.improvement}", color = TextSecondary, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        }

        // Bottom toolbar: SOOC / Refocus / AI / EXIF / Delete
        Surface(
            color = GlassSurface,
            shape = RoundedCornerShape(99.dp),
            border = BorderStroke(0.5.dp, GlassBorder),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 18.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
            ) {
                if (!activeItem.isVideo) {
                    ToolbarIcon(Icons.Outlined.Palette, "SOOC", TextPrimary) { showSoocSheet = true }
                    if (activeItem.isMotionPhoto) {
                        ToolbarIcon(Icons.Outlined.Movie, "Xuất MP4 (TikTok)", CinemaAmber, tag = "gallery_export_mp4_button") {
                            viewModel.exportMotionPhotoVideo(activeItem)
                        }
                    }
                    if (activeItem.hasRefocusData) {
                        ToolbarIcon(Icons.Outlined.BlurOn, "Refocus", CinemaAmber) {
                            scope.launch {
                                activeRefocusMeta = viewModel.loadRefocusMeta(activeItem)
                            }
                        }
                    }
                    ToolbarIcon(Icons.Outlined.AutoAwesome, "AI Nhận xét", CinemaAmber) {
                        viewModel.requestGalleryCritique(activeItem)
                    }
                }
                ToolbarIcon(Icons.Outlined.Info, "EXIF", AmberGold, tag = "gallery_info_button") { showExif = true }
                ToolbarIcon(Icons.Outlined.Delete, "Xóa", CinemaRed, tag = "gallery_delete_button") { showDeleteConfirm = true }
            }
        }

        if (showExif) {
            ExifDetailSheet(
                fileName = activeItem.displayName,
                metadata = currentExif,
                onDismiss = { showExif = false }
            )
        }

        if (showSoocSheet && !activeItem.isVideo) {
            SoocEditorSheet(
                activeSoocId = state.settings.activeSoocId,
                soocIntensity = state.settings.soocIntensity,
                params = state.activeSoocParams,
                customRecipes = state.customSoocRecipes,
                onSelectPreset = viewModel::selectSoocPreset,
                onIntensityChange = viewModel::updateSoocIntensity,
                onParamsChange = viewModel::updateSoocParams,
                onSaveRecipe = viewModel::saveCustomSoocRecipe,
                onImportRecipes = { importSoocLauncher.launch(arrayOf("application/json", "text/plain")) },
                onExportRecipe = { exportSoocLauncher.launch("lumina_sooc_${state.settings.activeSoocId}.json") },
                onResetToOriginal = viewModel::resetSoocToOriginal,
                onApplyToGalleryPhoto = {
                    showSoocSheet = false
                    viewModel.applySoocToGalleryPhoto(activeItem)
                },
                onDismiss = { showSoocSheet = false }
            )
        }

        val rMeta = activeRefocusMeta
        if (rMeta != null) {
            RefocusEditorSheet(
                meta = rMeta,
                onSaveCopy = { bmp ->
                    activeRefocusMeta = null
                    viewModel.saveRefocusCopy(bmp)
                },
                onOverwrite = { bmp ->
                    activeRefocusMeta = null
                    viewModel.overwriteWithRefocus(activeItem, bmp)
                },
                onDismiss = { activeRefocusMeta = null }
            )
        }

        if (showDeleteConfirm) {
            AlertDialog(
                onDismissRequest = { showDeleteConfirm = false },
                containerColor = ObsidianSurface,
                titleContentColor = TextPrimary,
                textContentColor = TextSecondary,
                title = { Text(stringResource(R.string.delete_confirm_title)) },
                text = { Text(stringResource(R.string.delete_confirm_desc)) },
                confirmButton = {
                    Button(
                        onClick = {
                            showDeleteConfirm = false
                            when (val result = viewModel.deleteMedia(activeItem)) {
                                DeleteResult.Deleted -> {
                                    selectedIndex = null
                                    viewModel.refreshGallery()
                                }
                                is DeleteResult.NeedsConfirmation -> {
                                    deleteSenderLauncher.launch(
                                        IntentSenderRequest.Builder(result.intentSender).build()
                                    )
                                }
                                is DeleteResult.Error -> viewModel.showBanner(result.message)
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = CinemaRed, contentColor = Color.White)
                    ) {
                        Text(stringResource(R.string.action_delete))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showDeleteConfirm = false }) {
                        Text(stringResource(R.string.action_cancel), color = TextSecondary)
                    }
                }
            )
        }
    }
}

@Composable
private fun ToolbarIcon(
    icon: ImageVector,
    cd: String,
    tint: Color,
    tag: String? = null,
    onClick: () -> Unit
) {
    IconButton(
        onClick = onClick,
        modifier = if (tag != null) Modifier.testTag(tag) else Modifier
    ) {
        Icon(icon, contentDescription = cd, tint = tint, modifier = Modifier.size(22.dp))
    }
}

@Composable
private fun InAppVideoPlayerPage(
    item: MediaItem,
    isActivePage: Boolean
) {
    val isLivePhoto = item.displayName.startsWith("LUMINA_LIVE_")
    var videoViewRef by remember(item.uri) { mutableStateOf<VideoView?>(null) }
    var mediaPlayerRef by remember(item.uri) { mutableStateOf<MediaPlayer?>(null) }
    var isPlaying by remember(item.uri) { mutableStateOf(false) }
    var isMuted by remember(item.uri) { mutableStateOf(false) }
    var durationMs by remember(item.uri) { mutableIntStateOf(0) }
    var positionMs by remember(item.uri) { mutableIntStateOf(0) }
    var videoError by remember(item.uri) { mutableStateOf<String?>(null) }

    LaunchedEffect(isPlaying, isActivePage) {
        while (isPlaying && isActivePage) {
            positionMs = videoViewRef?.currentPosition ?: 0
            delay(120L)
        }
    }

    LaunchedEffect(isActivePage) {
        if (!isActivePage) {
            runCatching {
                videoViewRef?.pause()
                isPlaying = false
            }
        } else if (isLivePhoto) {
            runCatching {
                videoViewRef?.start()
                isPlaying = true
            }
        }
    }

    DisposableEffect(item.uri) {
        onDispose {
            runCatching { videoViewRef?.stopPlayback() }
            videoViewRef = null
            mediaPlayerRef = null
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(PureBlack)
            .clickable {
                val vv = videoViewRef ?: return@clickable
                if (vv.isPlaying) {
                    vv.pause()
                    isPlaying = false
                } else {
                    vv.start()
                    isPlaying = true
                }
            },
        contentAlignment = Alignment.Center
    ) {
        AndroidView(
            factory = { ctx ->
                VideoView(ctx).apply {
                    setVideoURI(item.uri)
                    setOnPreparedListener { mp ->
                        videoError = null
                        mediaPlayerRef = mp
                        mp.isLooping = isLivePhoto
                        val vol = if (isMuted) 0f else 1f
                        mp.setVolume(vol, vol)
                        durationMs = mp.duration.coerceAtLeast(1)
                        if (isActivePage && isLivePhoto) {
                            start()
                            isPlaying = true
                        }
                    }
                    setOnCompletionListener {
                        if (!isLivePhoto) {
                            isPlaying = false
                            positionMs = 0
                        }
                    }
                    setOnErrorListener { _, _, _ ->
                        isPlaying = false
                        videoError = "Không phát được tệp video này"
                        true
                    }
                    videoViewRef = this
                }
            },
            modifier = Modifier.fillMaxSize()
        )
        videoError?.let { err ->
            Surface(
                color = CarbonMatte.copy(alpha = 0.88f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.padding(24.dp)
            ) {
                Text(err, color = CinemaRed, fontSize = 12.sp, modifier = Modifier.padding(14.dp))
            }
        }

        if (!isPlaying) {
            Surface(
                color = GlassSurface,
                shape = CircleShape,
                border = BorderStroke(1.dp, CinemaAmber.copy(alpha = 0.75f)),
                modifier = Modifier.size(64.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Filled.PlayArrow,
                        contentDescription = "Phát video",
                        tint = CinemaAmber,
                        modifier = Modifier.size(34.dp)
                    )
                }
            }
        }

        // Compact in-app transport bar
        Surface(
            color = Color.Black.copy(alpha = 0.65f),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(0.5.dp, GlassBorder),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 82.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                IconButton(
                    onClick = {
                        val vv = videoViewRef ?: return@IconButton
                        if (vv.isPlaying) {
                            vv.pause()
                            isPlaying = false
                        } else {
                            vv.start()
                            isPlaying = true
                        }
                    }
                ) {
                    Icon(
                        if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (isPlaying) "Tạm dừng" else "Phát",
                        tint = CinemaAmber
                    )
                }
                Slider(
                    value = positionMs.toFloat().coerceIn(0f, durationMs.coerceAtLeast(1).toFloat()),
                    onValueChange = { pos ->
                        positionMs = pos.toInt()
                        videoViewRef?.seekTo(positionMs)
                    },
                    valueRange = 0f..durationMs.coerceAtLeast(1).toFloat(),
                    colors = SliderDefaults.colors(thumbColor = CinemaAmber, activeTrackColor = CinemaAmber),
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "${positionMs / 1000}s/${durationMs / 1000}s",
                    color = TextPrimary,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
                IconButton(
                    onClick = {
                        isMuted = !isMuted
                        val vol = if (isMuted) 0f else 1f
                        runCatching { mediaPlayerRef?.setVolume(vol, vol) }
                    }
                ) {
                    Icon(
                        if (isMuted) Icons.AutoMirrored.Outlined.VolumeOff else Icons.AutoMirrored.Outlined.VolumeUp,
                        contentDescription = "Tắt/bật tiếng",
                        tint = TextPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun MotionPhotoPage(
    item: MediaItem,
    isActivePage: Boolean,
    onExtractVideo: suspend () -> File?
) {
    val scope = rememberCoroutineScope()
    var cachedVideoFile by remember(item.uri) { mutableStateOf<File?>(null) }
    var isPlayingLive by remember(item.uri) { mutableStateOf(false) }
    var isExtracting by remember(item.uri) { mutableStateOf(false) }
    var liveError by remember(item.uri) { mutableStateOf<String?>(null) }
    var videoViewRef by remember(item.uri) { mutableStateOf<VideoView?>(null) }

    fun toggleLivePlayback() {
        if (isPlayingLive) {
            runCatching { videoViewRef?.stopPlayback() }
            isPlayingLive = false
            return
        }
        val existing = cachedVideoFile
        if (existing != null && existing.exists() && existing.length() > 0L) {
            liveError = null
            isPlayingLive = true
            return
        }
        if (isExtracting) return
        scope.launch {
            isExtracting = true
            liveError = null
            val extracted = onExtractVideo()
            isExtracting = false
            if (extracted != null && extracted.exists() && extracted.length() > 0L) {
                cachedVideoFile = extracted
                isPlayingLive = true
            } else {
                liveError = "Không đọc được video nhúng"
            }
        }
    }

    LaunchedEffect(isActivePage) {
        if (!isActivePage && isPlayingLive) {
            runCatching { videoViewRef?.stopPlayback() }
            isPlayingLive = false
        }
    }

    DisposableEffect(item.uri) {
        onDispose {
            runCatching { videoViewRef?.stopPlayback() }
            videoViewRef = null
        }
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(PureBlack)
            .pointerInput(item.uri) {
                detectTapGestures(
                    onLongPress = { toggleLivePlayback() }
                )
            }
    ) {
        val activeFile = cachedVideoFile
        if (isPlayingLive && activeFile != null) {
            AndroidView(
                factory = { ctx ->
                    VideoView(ctx).apply {
                        setVideoPath(activeFile.absolutePath)
                        setOnPreparedListener { mp ->
                            mp.isLooping = false
                            start()
                        }
                        setOnCompletionListener {
                            isPlayingLive = false
                        }
                        setOnErrorListener { _, _, _ ->
                            isPlayingLive = false
                            liveError = "Lỗi phát clip Live"
                            true
                        }
                        videoViewRef = this
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            ZoomableImagePage(item = item)
        }

        // Interactive LIVE toggle pill (minimum 48.dp touch target)
        Surface(
            color = if (isPlayingLive) CinemaAmber else GlassSurface,
            shape = RoundedCornerShape(99.dp),
            border = BorderStroke(0.8.dp, if (isPlayingLive) CinemaAmber else CinemaAmber.copy(alpha = 0.7f)),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 16.dp, top = 70.dp)
                .heightIn(min = 48.dp)
                .clickable { toggleLivePlayback() }
                .testTag("motion_photo_live_toggle")
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                if (isExtracting) {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        color = if (isPlayingLive) PureBlack else CinemaAmber,
                        modifier = Modifier.size(16.dp)
                    )
                } else {
                    Icon(
                        imageVector = Icons.Outlined.MotionPhotosOn,
                        contentDescription = if (isPlayingLive) "Dừng Live Photo" else "Phát Live Photo",
                        tint = if (isPlayingLive) PureBlack else CinemaAmber,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (isPlayingLive) "ĐANG PHÁT" else "LIVE · Nhấn giữ",
                    color = if (isPlayingLive) PureBlack else TextPrimary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        if (liveError != null) {
            Surface(
                color = CarbonMatte.copy(alpha = 0.9f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 92.dp)
            ) {
                Text(
                    text = liveError.orEmpty(),
                    color = CinemaRed,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }
    }
}

@Composable
private fun ZoomableImagePage(item: MediaItem) {
    var scale by remember(item.uri) { mutableFloatStateOf(1f) }
    var offset by remember(item.uri) { mutableStateOf(Offset.Zero) }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(item.uri) {
                detectTapGestures(
                    onDoubleTap = {
                        if (scale > 1.2f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            scale = 2.6f
                        }
                    }
                )
            }
            .pointerInput(item.uri) {
                detectTransformGestures { _, pan, zoom, _ ->
                    val newScale = (scale * zoom).coerceIn(1f, 5f)
                    scale = newScale
                    offset = if (newScale > 1f) Offset(offset.x + pan.x, offset.y + pan.y) else Offset.Zero
                }
            }
    ) {
        AsyncImage(
            model = item.uri,
            contentDescription = item.displayName,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offset.x
                    translationY = offset.y
                }
        )
    }
}
