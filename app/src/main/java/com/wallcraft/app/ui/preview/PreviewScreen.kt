package com.wallcraft.app.ui.preview

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.OfflinePin
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material.icons.outlined.DownloadForOffline
import androidx.compose.material.icons.outlined.ImageNotSupported
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wallcraft.app.data.local.WallpaperWithState
import com.wallcraft.app.ui.appViewModel
import com.wallcraft.app.ui.components.EmptyState
import com.wallcraft.app.ui.components.FavoriteRed
import com.wallcraft.app.ui.components.NameDialog
import com.wallcraft.app.ui.components.WallpaperImage
import com.wallcraft.app.util.ShareHelper
import com.wallcraft.app.util.ShareTarget
import com.wallcraft.app.util.WallpaperTarget
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

private enum class MockScreen(val label: String, val icon: ImageVector) {
    NONE("Preview", Icons.Filled.Smartphone),
    HOME("Home", Icons.Filled.Home),
    LOCK("Lock", Icons.Filled.Lock),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PreviewScreen(onBack: () -> Unit) {
    val vm = appViewModel { container, handle ->
        PreviewViewModel(container, checkNotNull(handle.get<String>("id")))
    }
    val item by vm.item.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val notFound by vm.notFound.collectAsStateWithLifecycle()
    val userCategories by vm.userCategories.collectAsStateWithLifecycle()
    val memberOf by vm.memberOf.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(vm) {
        vm.events.collect { event ->
            when (event) {
                is PreviewEvent.Message -> snackbar.showSnackbar(event.text)
                is PreviewEvent.Share -> {
                    val shared = ShareHelper.share(context, event.uri, event.target, event.caption)
                    if (!shared) {
                        val result = snackbar.showSnackbar(
                            "${event.target.label} isn't installed",
                            actionLabel = "Install",
                        )
                        if (result == SnackbarResult.ActionPerformed) ShareHelper.openStore(context, event.target)
                    }
                }
            }
        }
    }

    LightSystemBarIcons()

    val storagePermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) vm.saveToGallery()
        else scope.launch { snackbar.showSnackbar("Storage permission is needed to save to the gallery") }
    }
    val saveToGallery = {
        val needsPermission = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) !=
            PackageManager.PERMISSION_GRANTED
        if (needsPermission) storagePermission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        else vm.saveToGallery()
    }

    var chromeVisible by remember { mutableStateOf(true) }
    var mock by remember { mutableStateOf(MockScreen.NONE) }
    var showSetSheet by remember { mutableStateOf(false) }
    var showShareSheet by remember { mutableStateOf(false) }
    var showCategorySheet by remember { mutableStateOf(false) }
    var creatingCategory by remember { mutableStateOf(false) }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        val current = item
        if (current == null) {
            if (notFound) {
                EmptyState(
                    Icons.Outlined.ImageNotSupported,
                    "Wallpaper not found",
                    "It may have been removed from the gallery.",
                )
            } else {
                CircularProgressIndicator(Modifier.align(Alignment.Center), color = Color.White)
            }
        } else {
            ZoomableWallpaper(current, onTap = { chromeVisible = !chromeVisible })

            when (mock) {
                MockScreen.HOME -> HomeScreenMock()
                MockScreen.LOCK -> LockScreenMock()
                MockScreen.NONE -> Unit
            }

            AnimatedVisibility(
                visible = chromeVisible,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.TopCenter),
            ) {
                PreviewTopBar(current, onBack)
            }

            AnimatedVisibility(
                visible = chromeVisible,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                PreviewControls(
                    item = current,
                    mock = mock,
                    onToggleFavorite = vm::toggleFavorite,
                    onToggleOffline = vm::toggleOffline,
                    onAddToCategory = { showCategorySheet = true },
                    onShare = { showShareSheet = true },
                    onCycleMock = { mock = MockScreen.entries[(mock.ordinal + 1) % MockScreen.entries.size] },
                    onSetWallpaper = { showSetSheet = true },
                )
            }
        }

        busy?.let { label ->
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.align(Alignment.Center),
            ) {
                Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 3.dp)
                    Spacer(Modifier.width(16.dp))
                    Text(label)
                }
            }
        }

        SnackbarHost(
            snackbar,
            Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 150.dp),
        )
    }

    if (showSetSheet) {
        ModalBottomSheet(
            onDismissRequest = { showSetSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            SheetTitle("Set as wallpaper")
            SheetOption(Icons.Filled.Home, "Home screen") {
                showSetSheet = false; vm.setWallpaper(WallpaperTarget.HOME)
            }
            SheetOption(Icons.Filled.Lock, "Lock screen") {
                showSetSheet = false; vm.setWallpaper(WallpaperTarget.LOCK)
            }
            SheetOption(Icons.Filled.Smartphone, "Home and lock screens") {
                showSetSheet = false; vm.setWallpaper(WallpaperTarget.BOTH)
            }
            Spacer(Modifier.navigationBarsPadding().height(16.dp))
        }
    }

    if (showShareSheet) {
        ModalBottomSheet(onDismissRequest = { showShareSheet = false }) {
            SheetTitle("Share or export")
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                ShareOption(
                    "Instagram",
                    Icons.Filled.PhotoCamera,
                    Brush.linearGradient(listOf(Color(0xFFFEDA75), Color(0xFFD62976), Color(0xFF4F5BD5))),
                ) { showShareSheet = false; vm.share(ShareTarget.INSTAGRAM) }
                ShareOption(
                    "WhatsApp",
                    Icons.AutoMirrored.Filled.Chat,
                    Brush.linearGradient(listOf(Color(0xFF25D366), Color(0xFF128C7E))),
                ) { showShareSheet = false; vm.share(ShareTarget.WHATSAPP) }
                ShareOption(
                    "More apps",
                    Icons.Filled.Share,
                    Brush.linearGradient(listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.tertiary)),
                ) { showShareSheet = false; vm.share(ShareTarget.OTHER) }
                ShareOption(
                    "Save to gallery",
                    Icons.Filled.SaveAlt,
                    Brush.linearGradient(listOf(MaterialTheme.colorScheme.secondary, MaterialTheme.colorScheme.secondary)),
                ) { showShareSheet = false; saveToGallery() }
            }
            Spacer(Modifier.navigationBarsPadding().height(24.dp))
        }
    }

    if (showCategorySheet) {
        ModalBottomSheet(onDismissRequest = { showCategorySheet = false }) {
            SheetTitle("Add to category")
            if (userCategories.isEmpty()) {
                Text(
                    "You don't have any categories yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                )
            }
            LazyColumn(Modifier.heightIn(max = 360.dp)) {
                items(userCategories, key = { it.category.id }) { entry ->
                    val checked = entry.category.id in memberOf
                    ListItem(
                        headlineContent = { Text(entry.category.name) },
                        supportingContent = { Text("${entry.itemCount} wallpapers") },
                        trailingContent = {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { vm.setInCategory(entry.category.id, it) },
                            )
                        },
                        modifier = Modifier.clickable { vm.setInCategory(entry.category.id, !checked) },
                    )
                }
            }
            OutlinedButton(
                onClick = { creatingCategory = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 12.dp),
            ) {
                Icon(Icons.Filled.Add, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("New category")
            }
            Spacer(Modifier.navigationBarsPadding().height(8.dp))
        }
    }

    if (creatingCategory) {
        NameDialog(
            title = "New category",
            confirmLabel = "Create & add",
            onDismiss = { creatingCategory = false },
            onConfirm = { vm.createCategoryAndAdd(it); creatingCategory = false },
        )
    }
}

/** Preview is always shown on a dark image, so force light status/nav bar icons. */
@Composable
private fun LightSystemBarIcons() {
    val view = LocalView.current
    val appIsDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    DisposableEffect(view) {
        val window = (view.context as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        controller?.isAppearanceLightStatusBars = false
        controller?.isAppearanceLightNavigationBars = false
        onDispose {
            controller?.isAppearanceLightStatusBars = !appIsDark
            controller?.isAppearanceLightNavigationBars = !appIsDark
        }
    }
}

/** Pinch to zoom, drag to pan, double-tap to zoom in/out, tap to hide the controls. */
@Composable
private fun ZoomableWallpaper(item: WallpaperWithState, onTap: () -> Unit) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    val currentOnTap by rememberUpdatedState(onTap)

    val transform = Modifier
        .fillMaxSize()
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
            translationX = offset.x
            translationY = offset.y
        }

    Box(
        Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { currentOnTap() },
                    onDoubleTap = {
                        if (scale > 1f) {
                            scale = 1f; offset = Offset.Zero
                        } else {
                            scale = 2.5f
                        }
                    },
                )
            }
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    scale = (scale * zoom).coerceIn(1f, 5f)
                    offset = if (scale == 1f) Offset.Zero else offset + pan
                }
            }
    ) {
        // Thumbnail first (already cached from the grid), then the full image on top.
        WallpaperImage(item, transform, fullQuality = false)
        WallpaperImage(item, transform, fullQuality = true, showPlaceholder = false)
    }
}

@Composable
private fun PreviewTopBar(item: WallpaperWithState, onBack: () -> Unit) {
    val w = item.wallpaper
    Row(
        Modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.6f), Color.Transparent)))
            .statusBarsPadding()
            .padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
        }
        Column(Modifier.weight(1f)) {
            Text(
                w.title,
                color = Color.White,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                listOfNotNull(w.author.ifBlank { null }, "${w.width}×${w.height}").joinToString(" · "),
                color = Color.White.copy(alpha = 0.75f),
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun PreviewControls(
    item: WallpaperWithState,
    mock: MockScreen,
    onToggleFavorite: () -> Unit,
    onToggleOffline: () -> Unit,
    onAddToCategory: () -> Unit,
    onShare: () -> Unit,
    onCycleMock: () -> Unit,
    onSetWallpaper: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.75f))))
            .navigationBarsPadding()
            .padding(16.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            PreviewAction(
                icon = if (item.isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                label = "Favorite",
                tint = if (item.isFavorite) FavoriteRed else Color.White,
                onClick = onToggleFavorite,
            )
            PreviewAction(
                icon = if (item.localPath != null) Icons.Filled.OfflinePin else Icons.Outlined.DownloadForOffline,
                label = if (item.localPath != null) "Saved" else "Offline",
                onClick = onToggleOffline,
            )
            PreviewAction(Icons.Filled.BookmarkAdd, "Category", onClick = onAddToCategory)
            PreviewAction(Icons.Filled.Share, "Share", onClick = onShare)
            PreviewAction(mock.icon, mock.label, onClick = onCycleMock)
        }
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = onSetWallpaper,
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
        ) {
            Icon(Icons.Filled.Wallpaper, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Set wallpaper", style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun PreviewAction(
    icon: ImageVector,
    label: String,
    tint: Color = Color.White,
    onClick: () -> Unit,
) {
    Column(
        Modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, contentDescription = label, tint = tint)
        Spacer(Modifier.height(4.dp))
        Text(label, color = Color.White, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun LockScreenMock() {
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(15_000)
            now = LocalDateTime.now()
        }
    }
    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(top = 72.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Filled.Lock, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
        Spacer(Modifier.height(12.dp))
        Text(
            now.format(DateTimeFormatter.ofPattern("EEEE, d MMMM")),
            color = Color.White,
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            now.format(DateTimeFormatter.ofPattern("HH:mm")),
            color = Color.White,
            fontSize = 88.sp,
            fontWeight = FontWeight.Light,
        )
    }
}

@Composable
private fun HomeScreenMock() {
    Column(
        Modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .padding(start = 24.dp, end = 24.dp, bottom = 170.dp),
        verticalArrangement = Arrangement.Bottom,
    ) {
        repeat(2) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                repeat(4) {
                    Box(
                        Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.85f))
                    )
                }
            }
            Spacer(Modifier.height(20.dp))
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(52.dp)
                .clip(RoundedCornerShape(26.dp))
                .background(Color.White.copy(alpha = 0.85f))
        )
    }
}

@Composable
private fun SheetTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleLarge,
        modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
    )
}

@Composable
private fun SheetOption(icon: ImageVector, label: String, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(label) },
        leadingContent = { Icon(icon, contentDescription = null) },
        modifier = Modifier.clickable(onClick = onClick),
    )
}

@Composable
private fun ShareOption(label: String, icon: ImageVector, brush: Brush, onClick: () -> Unit) {
    Column(
        Modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(brush),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = Color.White)
        }
        Spacer(Modifier.height(8.dp))
        Text(label, style = MaterialTheme.typography.labelMedium)
    }
}
