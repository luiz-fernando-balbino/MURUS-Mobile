package com.luizfb.myapplication.gallery

import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.ImageLoader
import coil3.compose.AsyncImage
import com.luizfb.myapplication.R
import com.luizfb.myapplication.network.MediaItem
import com.luizfb.myapplication.network.MediaType
import com.luizfb.myapplication.ui.theme.MurusBlack
import com.luizfb.myapplication.ui.theme.MurusCyan
import com.luizfb.myapplication.ui.theme.MurusOnDark
import com.luizfb.myapplication.ui.theme.MurusOnDarkMuted
import com.luizfb.myapplication.ui.theme.MurusTheme
import com.luizfb.myapplication.ui.theme.StatusBad
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private const val MAX_ZOOM = 5f

/** Visualizador em tela cheia: desliza entre as mídias, pinça/toque duplo para zoom. */
@Composable
fun MediaViewer(
    items: List<MediaItem>,
    initialIndex: Int,
    config: ServerConfig,
    imageLoader: ImageLoader,
    onNearEnd: () -> Unit,
    onDelete: (MediaItem) -> Unit,
    onDismiss: () -> Unit,
) {
    val pagerState = rememberPagerState(initialPage = initialIndex) { items.size }
    var zoomed by remember { mutableStateOf(false) }

    LaunchedEffect(pagerState, items.size) {
        snapshotFlow { pagerState.currentPage }.collect { page ->
            if (page >= items.size - 5) onNearEnd()
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        BackHandler(onBack = onDismiss)
        // Visualizador sempre escuro (como todo visualizador de fotos), em qualquer tema do app.
        MurusTheme(darkTheme = true) {
        Box(
            Modifier
                .fillMaxSize()
                .background(MurusBlack)
        ) {
            HorizontalPager(
                state = pagerState,
                // Com zoom, o arraste move a imagem em vez de trocar de página.
                userScrollEnabled = !zoomed,
                beyondViewportPageCount = 1,
                key = { items[it].filename },
                modifier = Modifier.fillMaxSize(),
            ) { page ->
                val item = items[page]
                if (item.type == MediaType.VIDEO) {
                    VideoPlaceholder(item)
                } else {
                    ZoomableImage(
                        url = config.absolute(item.url),
                        token = config.token,
                        imageLoader = imageLoader,
                        active = page == pagerState.currentPage,
                        onZoomChange = { zoomed = it },
                    )
                }
            }

            ViewerTopBar(
                item = items.getOrNull(pagerState.currentPage),
                position = pagerState.currentPage + 1,
                count = items.size,
                onClose = onDismiss,
                onDelete = { items.getOrNull(pagerState.currentPage)?.let(onDelete) },
            )
        }
        }
    }
}

@Composable
private fun ViewerTopBar(item: MediaItem?, position: Int, count: Int, onClose: () -> Unit, onDelete: () -> Unit) {
    val context = LocalContext.current
    val dateFormatter = remember { DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MurusBlack.copy(alpha = 0.55f))
            .safeDrawingPadding()
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        TextButton(onClick = onClose) {
            Text(stringResource(R.string.gallery_close), color = MurusCyan)
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.gallery_position, position, count),
                style = MaterialTheme.typography.titleSmall,
                color = MurusOnDark,
            )
            if (item != null) {
                val date = item.uploadedAt?.atZone(ZoneId.systemDefault())?.format(dateFormatter)
                    ?: GallerySections.label(item.period)
                Text(
                    text = "$date · ${Formatter.formatShortFileSize(context, item.size)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MurusOnDarkMuted,
                )
            }
        }
        TextButton(onClick = onDelete, enabled = item != null) {
            Text(stringResource(R.string.gallery_delete), color = StatusBad)
        }
    }
}

@Composable
private fun ZoomableImage(
    url: String,
    token: String,
    imageLoader: ImageLoader,
    active: Boolean,
    onZoomChange: (Boolean) -> Unit,
) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    // Ao sair da página, volta ao tamanho normal.
    LaunchedEffect(active) {
        if (!active) {
            scale = 1f
            offset = Offset.Zero
        }
    }

    val transformState = rememberTransformableState { zoomChange, panChange, _ ->
        scale = (scale * zoomChange).coerceIn(1f, MAX_ZOOM)
        offset = if (scale > 1f) offset + panChange * scale else Offset.Zero
        if (active) onZoomChange(scale > 1f)
    }

    AsyncImage(
        model = rememberAuthorizedRequest(url, token),
        contentDescription = null,
        imageLoader = imageLoader,
        contentScale = ContentScale.Fit,
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures(onDoubleTap = {
                    val zoomIn = scale <= 1f
                    scale = if (zoomIn) 2.5f else 1f
                    offset = Offset.Zero
                    onZoomChange(zoomIn)
                })
            }
            .transformable(transformState, canPan = { scale > 1f })
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationX = offset.x
                translationY = offset.y
            },
    )
}

@Composable
private fun VideoPlaceholder(item: MediaItem) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("▶", style = MaterialTheme.typography.displayMedium, color = MurusOnDark)
        Text(
            text = stringResource(R.string.gallery_video_soon),
            style = MaterialTheme.typography.bodyLarge,
            color = MurusOnDarkMuted,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 16.dp),
        )
        Text(
            text = item.filename,
            style = MaterialTheme.typography.labelSmall,
            color = MurusOnDarkMuted,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}
