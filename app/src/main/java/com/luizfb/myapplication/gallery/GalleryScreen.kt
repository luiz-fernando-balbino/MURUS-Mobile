package com.luizfb.myapplication.gallery

import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.ImageLoader
import coil3.compose.AsyncImage
import coil3.network.NetworkHeaders
import coil3.network.httpHeaders
import coil3.request.ImageRequest
import com.luizfb.myapplication.R
import com.luizfb.myapplication.network.MediaItem
import com.luizfb.myapplication.network.MediaType
import com.luizfb.myapplication.network.UploadFailure
import com.luizfb.myapplication.ui.components.MurusButton
import com.luizfb.myapplication.ui.components.MurusButtonStyle
import com.luizfb.myapplication.ui.components.ShapeSmall
import com.luizfb.myapplication.ui.theme.Hairline
import com.luizfb.myapplication.ui.theme.MurusBlue
import com.luizfb.myapplication.ui.theme.MurusCyan
import com.luizfb.myapplication.ui.theme.MurusNavy
import com.luizfb.myapplication.ui.theme.MurusOnDark
import com.luizfb.myapplication.ui.theme.MurusOnDarkMuted
import com.luizfb.myapplication.ui.theme.StatusBad
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter

/** Quantos itens antes do fim da lista a próxima página começa a carregar. */
private const val PREFETCH_DISTANCE = 18

@Composable
fun GalleryScreen(
    viewModel: GalleryViewModel,
    imageLoader: ImageLoader,
    contentPadding: PaddingValues,
    onOpenSettings: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val upload by viewModel.uploadState.collectAsStateWithLifecycle()
    var viewerIndex by rememberSaveable { mutableStateOf<Int?>(null) }

    // Seletor de fotos do sistema: não exige nenhuma permissão de armazenamento.
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { uris ->
        viewModel.upload(uris.map { it.toString() })
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(top = 16.dp),
    ) {
        GalleryHeader(
            state = state,
            uploading = upload?.running == true,
            onFilter = viewModel::setFilter,
            onUpload = {
                picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
            },
        )
        upload?.let { UploadBanner(it, onCancel = viewModel::cancelUpload, onDismiss = viewModel::dismissUpload) }

        val bottom = contentPadding.calculateBottomPadding()
        when {
            state.config == null || state.loading -> CenteredMessage(bottom) {
                CircularProgressIndicator(color = MurusCyan, strokeWidth = 2.dp, modifier = Modifier.size(28.dp))
            }
            state.notConfigured -> CenteredMessage(bottom) {
                MessageText(stringResource(R.string.gallery_not_configured))
                MurusButton(text = stringResource(R.string.gallery_open_settings), onClick = onOpenSettings)
            }
            state.error != null -> CenteredMessage(bottom) {
                MessageText(errorText(state.error!!), color = StatusBad)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    MurusButton(text = stringResource(R.string.gallery_retry), onClick = viewModel::refresh)
                    if (state.error == GalleryError.Unauthorized || state.error == GalleryError.InvalidAddress) {
                        MurusButton(
                            text = stringResource(R.string.gallery_open_settings),
                            onClick = onOpenSettings,
                            style = MurusButtonStyle.SECONDARY,
                        )
                    }
                }
            }
            else -> PullToRefreshBox(
                isRefreshing = state.refreshing,
                onRefresh = viewModel::refresh,
                modifier = Modifier.fillMaxSize(),
            ) {
                if (state.items.isEmpty()) {
                    CenteredMessage(bottom) { MessageText(emptyText(state.filter)) }
                } else {
                    MediaGrid(
                        state = state,
                        imageLoader = imageLoader,
                        bottomPadding = bottom,
                        onLoadMore = viewModel::loadMore,
                        onOpen = { viewerIndex = it },
                    )
                }
            }
        }
    }

    val index = viewerIndex
    val config = state.config
    if (index != null && config != null && state.items.isNotEmpty()) {
        MediaViewer(
            items = state.items,
            initialIndex = index.coerceIn(0, state.items.lastIndex),
            config = config,
            imageLoader = imageLoader,
            onNearEnd = viewModel::loadMore,
            onDismiss = { viewerIndex = null },
        )
    }
}

@Composable
private fun UploadBanner(upload: UploadUiState, onCancel: () -> Unit, onDismiss: () -> Unit) {
    Column(
        modifier = Modifier
            .padding(horizontal = 20.dp, vertical = 8.dp)
            .fillMaxWidth()
            .clip(ShapeSmall)
            .border(1.dp, Hairline, ShapeSmall)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (upload.running) {
            Text(
                text = stringResource(R.string.gallery_upload_progress, upload.currentIndex, upload.total),
                style = MaterialTheme.typography.bodyMedium,
                color = MurusOnDark,
            )
            if (upload.currentProgress >= 0f) {
                LinearProgressIndicator(
                    progress = { upload.currentProgress },
                    color = MurusBlue,
                    trackColor = Hairline,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                LinearProgressIndicator(color = MurusBlue, trackColor = Hairline, modifier = Modifier.fillMaxWidth())
            }
            MurusButton(
                text = stringResource(R.string.gallery_upload_cancel),
                onClick = onCancel,
                style = MurusButtonStyle.SECONDARY,
            )
        } else {
            val summary = if (upload.failed == 0) {
                pluralStringResource(R.plurals.gallery_upload_done, upload.uploaded, upload.uploaded)
            } else {
                stringResource(R.string.gallery_upload_partial, upload.uploaded, upload.failed)
            }
            Text(
                text = summary,
                style = MaterialTheme.typography.bodyMedium,
                color = if (upload.failed == 0) MurusOnDark else StatusBad,
            )
            upload.firstFailure?.let {
                Text(
                    text = uploadFailureText(it),
                    style = MaterialTheme.typography.bodySmall,
                    color = MurusOnDarkMuted,
                )
            }
            MurusButton(
                text = stringResource(R.string.gallery_close),
                onClick = onDismiss,
                style = MurusButtonStyle.SECONDARY,
            )
        }
    }
}

@Composable
private fun UploadChip(enabled: Boolean, onClick: () -> Unit) {
    val description = stringResource(R.string.gallery_upload_description)
    Text(
        text = stringResource(R.string.gallery_upload),
        style = MaterialTheme.typography.labelLarge,
        color = if (enabled) MurusOnDark else MurusOnDarkMuted,
        modifier = Modifier
            .clip(ShapeSmall)
            .border(1.dp, if (enabled) MurusBlue else Hairline, ShapeSmall)
            .clickable(enabled = enabled, onClickLabel = description, role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    )
}

@Composable
private fun GalleryHeader(
    state: GalleryUiState,
    uploading: Boolean,
    onFilter: (GalleryFilter) -> Unit,
    onUpload: () -> Unit,
) {
    Column(
        modifier = Modifier.padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = stringResource(R.string.gallery_title),
                style = MaterialTheme.typography.headlineSmall,
                color = MurusOnDark,
                modifier = Modifier.semantics { heading() },
            )
            if (state.items.isNotEmpty()) {
                Text(
                    text = pluralStringResource(R.plurals.gallery_count, state.total, state.total),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MurusOnDarkMuted,
                    modifier = Modifier.padding(bottom = 3.dp),
                )
            }
        }
        if (state.config?.isConfigured == true) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                FilterRow(selected = state.filter, onSelect = onFilter)
                UploadChip(enabled = !uploading, onClick = onUpload)
            }
        }
        Box(Modifier.size(1.dp))
    }
}

@Composable
private fun FilterRow(selected: GalleryFilter, onSelect: (GalleryFilter) -> Unit) {
    Row(
        modifier = Modifier.selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        GalleryFilter.entries.forEach { filter ->
            val isSelected = filter == selected
            Text(
                text = stringResource(
                    when (filter) {
                        GalleryFilter.ALL -> R.string.gallery_filter_all
                        GalleryFilter.IMAGES -> R.string.gallery_filter_images
                        GalleryFilter.VIDEOS -> R.string.gallery_filter_videos
                    }
                ),
                style = MaterialTheme.typography.labelLarge,
                color = if (isSelected) MurusOnDark else MurusOnDarkMuted,
                modifier = Modifier
                    .clip(ShapeSmall)
                    .background(if (isSelected) MurusBlue.copy(alpha = 0.18f) else Color.Transparent)
                    .border(1.dp, if (isSelected) MurusBlue else Hairline, ShapeSmall)
                    .selectable(selected = isSelected, role = Role.Tab, onClick = { onSelect(filter) })
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }
    }
}

@Composable
private fun MediaGrid(
    state: GalleryUiState,
    imageLoader: ImageLoader,
    bottomPadding: androidx.compose.ui.unit.Dp,
    onLoadMore: () -> Unit,
    onOpen: (Int) -> Unit,
) {
    val gridState = rememberLazyGridState()
    LoadMoreEffect(gridState, state.items.size, onLoadMore)
    val config = state.config ?: return

    LazyVerticalGrid(
        state = gridState,
        columns = GridCells.Adaptive(minSize = 104.dp),
        contentPadding = PaddingValues(start = 2.dp, end = 2.dp, bottom = bottomPadding + 16.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        state.sections.forEach { section ->
            item(key = "header-${section.period}-${section.firstIndex}", span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    text = GallerySections.label(section.period),
                    style = MaterialTheme.typography.titleSmall,
                    color = MurusOnDark,
                    modifier = Modifier.padding(start = 18.dp, top = 18.dp, bottom = 8.dp),
                )
            }
            section.items.forEachIndexed { offset, item ->
                val index = section.firstIndex + offset
                item(key = item.filename) {
                    MediaTile(item, config, imageLoader, onClick = { onOpen(index) })
                }
            }
        }
        item(key = "footer", span = { GridItemSpan(maxLineSpan) }) {
            GridFooter(state, onRetry = onLoadMore)
        }
    }
}

/** Pede a próxima página quando o usuário se aproxima do fim da grade. */
@Composable
private fun LoadMoreEffect(gridState: LazyGridState, itemCount: Int, onLoadMore: () -> Unit) {
    val nearEnd by remember(gridState) {
        derivedStateOf {
            val info = gridState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            info.totalItemsCount > 0 && last >= info.totalItemsCount - PREFETCH_DISTANCE
        }
    }
    LaunchedEffect(gridState, itemCount) {
        snapshotFlow { nearEnd }.distinctUntilChanged().filter { it }.collect { onLoadMore() }
    }
}

@Composable
private fun MediaTile(item: MediaItem, config: ServerConfig, imageLoader: ImageLoader, onClick: () -> Unit) {
    val description = stringResource(
        if (item.type == MediaType.VIDEO) R.string.gallery_video_description else R.string.gallery_image_description,
        GallerySections.label(item.period),
    )
    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .background(MurusNavy)
            .clickable(onClickLabel = description, onClick = onClick),
    ) {
        if (item.type == MediaType.VIDEO) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("▶", style = MaterialTheme.typography.headlineSmall, color = MurusOnDark)
                Text(
                    text = Formatter.formatShortFileSize(LocalContext.current, item.size),
                    style = MaterialTheme.typography.labelSmall,
                    color = MurusOnDarkMuted,
                )
            }
        } else {
            AsyncImage(
                model = rememberAuthorizedRequest(config.absolute(item.url), config.token),
                contentDescription = description,
                imageLoader = imageLoader,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun GridFooter(state: GalleryUiState, onRetry: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 20.dp),
        contentAlignment = Alignment.Center,
    ) {
        when {
            state.loadingMore -> CircularProgressIndicator(
                color = MurusCyan,
                strokeWidth = 2.dp,
                modifier = Modifier.size(22.dp),
            )
            state.loadMoreError != null -> Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                MessageText(errorText(state.loadMoreError), color = StatusBad)
                MurusButton(
                    text = stringResource(R.string.gallery_retry),
                    onClick = onRetry,
                    style = MurusButtonStyle.SECONDARY,
                )
            }
        }
    }
}

/** Requisição de imagem com o token no cabeçalho (o cache usa só a URL). */
@Composable
internal fun rememberAuthorizedRequest(url: String, token: String): ImageRequest {
    val context = LocalContext.current
    return remember(url, token) {
        ImageRequest.Builder(context)
            .data(url)
            .apply {
                if (token.isNotBlank()) {
                    httpHeaders(NetworkHeaders.Builder().set("Authorization", "Bearer $token").build())
                }
            }
            .build()
    }
}

@Composable
private fun CenteredMessage(bottomPadding: androidx.compose.ui.unit.Dp, content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = 32.dp, end = 32.dp, bottom = bottomPadding + 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) { content() }
    }
}

@Composable
private fun MessageText(text: String, color: Color = MurusOnDarkMuted) {
    Text(text = text, style = MaterialTheme.typography.bodyLarge, color = color, textAlign = TextAlign.Center)
}

@Composable
private fun emptyText(filter: GalleryFilter): String = stringResource(
    when (filter) {
        GalleryFilter.ALL -> R.string.gallery_empty
        GalleryFilter.IMAGES -> R.string.gallery_empty_images
        GalleryFilter.VIDEOS -> R.string.gallery_empty_videos
    }
)

@Composable
private fun uploadFailureText(failure: UploadFailure): String = when (failure) {
    UploadFailure.UnsupportedFormat -> stringResource(R.string.gallery_upload_error_unsupported)
    UploadFailure.Unreadable -> stringResource(R.string.gallery_upload_error_unreadable)
    UploadFailure.TooLarge -> stringResource(R.string.gallery_upload_error_too_large)
    UploadFailure.Rejected -> stringResource(R.string.gallery_upload_error_rejected)
    UploadFailure.RateLimited -> stringResource(R.string.gallery_upload_error_rate_limited)
    UploadFailure.InvalidAddress -> stringResource(R.string.server_error_invalid)
    UploadFailure.Unauthorized -> stringResource(R.string.server_error_unauthorized)
    UploadFailure.Unreachable -> stringResource(R.string.server_error_unreachable)
    UploadFailure.StorageUnavailable -> stringResource(R.string.gallery_error_storage)
    is UploadFailure.Http -> stringResource(R.string.server_error_http, failure.code)
}

@Composable
internal fun errorText(error: GalleryError): String = when (error) {
    GalleryError.InvalidAddress -> stringResource(R.string.server_error_invalid)
    GalleryError.Unauthorized -> stringResource(R.string.server_error_unauthorized)
    GalleryError.Unreachable -> stringResource(R.string.server_error_unreachable)
    GalleryError.StorageUnavailable -> stringResource(R.string.gallery_error_storage)
    GalleryError.MalformedResponse -> stringResource(R.string.gallery_error_malformed)
    is GalleryError.Http -> stringResource(R.string.server_error_http, error.code)
}
