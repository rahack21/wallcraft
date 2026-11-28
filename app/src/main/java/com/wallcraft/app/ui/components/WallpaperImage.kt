package com.wallcraft.app.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.compose.SubcomposeAsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.wallcraft.app.data.local.WallpaperWithState
import com.wallcraft.app.ui.LocalOfflineMode
import java.io.File

/** An image request that respects Offline mode (cache/disk only, no network). */
@Composable
fun rememberImageRequest(data: Any?): ImageRequest {
    val context = LocalContext.current
    val offline = LocalOfflineMode.current
    return remember(data, offline) {
        ImageRequest.Builder(context)
            .data(data)
            .crossfade(true)
            .networkCachePolicy(if (offline) CachePolicy.DISABLED else CachePolicy.ENABLED)
            .build()
    }
}

/** Prefers the saved offline file, then the cached/remote URL. */
@Composable
fun WallpaperImage(
    item: WallpaperWithState,
    modifier: Modifier = Modifier,
    fullQuality: Boolean = false,
    showPlaceholder: Boolean = true,
    contentScale: ContentScale = ContentScale.Crop,
) {
    val w = item.wallpaper
    val local = remember(item.localPath) { item.localPath?.let(::File)?.takeIf { it.exists() } }
    val data: Any = local ?: if (fullQuality) w.fullUrl else w.thumbUrl
    val request = rememberImageRequest(data)

    if (showPlaceholder) {
        SubcomposeAsyncImage(
            model = request,
            contentDescription = w.title,
            contentScale = contentScale,
            modifier = modifier,
            loading = { ShimmerBox(Modifier.matchParentSize()) },
            error = { ImageUnavailable(Modifier.matchParentSize()) },
        )
    } else {
        AsyncImage(
            model = request,
            contentDescription = w.title,
            contentScale = contentScale,
            modifier = modifier,
        )
    }
}

@Composable
fun ShimmerBox(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "shimmer")
    val alpha by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.9f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Reverse),
        label = "shimmerAlpha",
    )
    Box(
        modifier
            .graphicsLayer { this.alpha = alpha }
            .background(MaterialTheme.colorScheme.surfaceVariant)
    )
}

@Composable
fun ImageUnavailable(modifier: Modifier = Modifier) {
    Box(
        modifier.background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(12.dp),
        ) {
            Icon(
                Icons.Outlined.CloudOff,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "Not available offline",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}
