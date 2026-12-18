package com.foamplayer.app.ui.screens.settings

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.zIndex
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.foamplayer.app.R
import com.foamplayer.app.constants.LyricsSource
import com.foamplayer.app.ui.components.FoamCard
import com.foamplayer.app.ui.components.FoamNavigationButton
import com.foamplayer.app.ui.components.FoamSwitchItem
import com.foamplayer.app.ui.modals.LyricsProvidersModal
import com.foamplayer.app.ui.screens.queue.rememberDragDropListState
import com.foamplayer.app.ui.theme.FoamDimens
import com.foamplayer.app.ui.navigation.LocalBottomBarClearance
import com.foamplayer.app.ui.theme.FoamTheme

/*
 * LazyColumn layout (kept in sync with the reorder machinery below):
 *   0    – "Lyrics sources" section title
 *   1..n – the reorderable lyrics sources (n = sourceOrder size)
 *   ...  – providers, display and manager cards
 * The sources therefore occupy LazyColumn indices 1..n: every drag/reorder
 * index is offset by +1 relative to the source order (and mapped back by -1
 * in onMove). Rendering the sources as page items (instead of an inner
 * fixed-height list) lets the whole page scroll as one — no clipping at
 * large font scales.
 */
@Composable
fun LyricsSettingsScreen(
    onBack: () -> Unit,
    onNavigateToLyricsManager: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    var showProvidersModal by remember { mutableStateOf(false) }
    val settings by viewModel.settings.collectAsState()

    val order = settings.lyricsSourceOrder
    var displayedOrder by remember { mutableStateOf(order) }
    var dragOriginIndex by remember { mutableStateOf<Int?>(null) }
    var hasDragged by remember { mutableStateOf(false) }

    LaunchedEffect(order) {
        if (dragOriginIndex == null) {
            displayedOrder = order
        }
    }

    val lazyListState = rememberLazyListState()
    val dragDropListState = rememberDragDropListState(
        lazyListState = lazyListState,
        canMove = { from, to ->
            from in 1..displayedOrder.size && to in 1..displayedOrder.size
        },
        onMove = { from, to ->
            val fromIndex = from - 1
            val toIndex = to - 1
            if (fromIndex in displayedOrder.indices && toIndex in displayedOrder.indices) {
                displayedOrder = displayedOrder.toMutableList().apply {
                    add(toIndex, removeAt(fromIndex))
                }
            }
        }
    )

    SettingsPage(
        title = stringResource(R.string.lyrics),
        onBack = onBack
    ) {
        LazyColumn(
            state = lazyListState,
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = FoamDimens.paddingMedium),
            contentPadding = PaddingValues(
                top = SettingsHeaderZoneHeight,
                bottom = LocalBottomBarClearance.current
            )
        ) {
            item(key = "lyrics_sources_title") {
                SettingsSectionTitle(text = stringResource(R.string.lyrics_sources))
                Spacer(modifier = Modifier.height(FoamDimens.spacingMedium))
            }

            itemsIndexed(
                items = displayedOrder,
                key = { _, source -> source.name }
            ) { index, source ->
                val isDragging = dragDropListState.isItemDragging(index + 1)
                val currentIndex = rememberUpdatedState(index)

                Column(
                    modifier = Modifier
                        .let { if (isDragging || !hasDragged) it else it.animateItem() }
                        .zIndex(if (isDragging) 1f else 0f)
                        .graphicsLayer {
                            translationY = if (isDragging) {
                                val itemInfo = lazyListState.layoutInfo.visibleItemsInfo
                                    .firstOrNull { it.index == index + 1 }
                                if (itemInfo != null) {
                                    dragDropListState.draggingItemTop - itemInfo.offset
                                } else 0f
                            } else {
                                0f
                            }
                        }
                ) {
                    LyricsSourceItem(
                        source = source,
                        isEnabled = source in settings.enabledLyricsSources,
                        onEnabledChange = { viewModel.setLyricsSourceEnabled(source, it) },
                        isDragging = isDragging,
                        dragHandleModifier = Modifier.pointerInput(source.name) {
                            detectDragGestures(
                                onDragStart = {
                                    hasDragged = true
                                    dragOriginIndex = currentIndex.value
                                    dragDropListState.onDragStart(currentIndex.value + 1)
                                },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    dragDropListState.onDrag(dragAmount)
                                },
                                onDragEnd = {
                                    dragDropListState.onDragEnd()
                                    dragOriginIndex = null
                                    viewModel.setLyricsSourceOrder(displayedOrder)
                                },
                                onDragCancel = {
                                    dragDropListState.onDragCancel()
                                    dragOriginIndex = null
                                    displayedOrder = order
                                }
                            )
                        }
                    )
                    Spacer(modifier = Modifier.height(FoamDimens.spacingSmall))
                }
            }

            item(key = "lyrics_providers") {
                Spacer(modifier = Modifier.height(FoamDimens.spacingLarge))

                SettingsSectionTitle(text = stringResource(R.string.lyrics_providers))
                Spacer(modifier = Modifier.height(FoamDimens.spacingMedium))

                FoamCard(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(FoamDimens.paddingMedium),
                    onClick = { showProvidersModal = true }
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            BasicText(
                                text = stringResource(R.string.lyrics_providers_title),
                                style = FoamTheme.typography.itemTitle
                            )
                            Spacer(modifier = Modifier.height(FoamDimens.spacingTiny))
                            BasicText(
                                text = stringResource(R.string.lyrics_providers_desc),
                                style = FoamTheme.typography.body
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            tint = FoamTheme.colors.textSecondary
                        )
                    }
                }
            }

            item(key = "lyrics_display") {
                Spacer(modifier = Modifier.height(FoamDimens.spacingLarge))

                SettingsSectionTitle(text = stringResource(R.string.display))
                Spacer(modifier = Modifier.height(FoamDimens.spacingMedium))

                FoamCard(modifier = Modifier.fillMaxWidth()) {
                    Column {
                        FoamSwitchItem(
                            title = stringResource(R.string.blur_inactive_lines),
                            checked = settings.lyricsLineBlur,
                            onCheckedChange = viewModel::setLyricsLineBlur
                        )
                        SettingsSectionDivider()
                        FoamSwitchItem(
                            title = stringResource(R.string.disable_word_sync),
                            description = stringResource(R.string.disable_word_sync_desc),
                            checked = settings.lyricsWordSyncDisabled,
                            onCheckedChange = viewModel::setLyricsWordSyncDisabled
                        )
                    }
                }
            }

            item(key = "lyrics_manager") {
                Spacer(modifier = Modifier.height(FoamDimens.spacingLarge))

                SettingsSectionTitle(text = stringResource(R.string.manager))
                Spacer(modifier = Modifier.height(FoamDimens.spacingMedium))

                FoamCard(modifier = Modifier.fillMaxWidth()) {
                    FoamNavigationButton(
                        title = stringResource(R.string.lyrics_manager),
                        description = stringResource(R.string.lyrics_manager_desc),
                        onClick = onNavigateToLyricsManager
                    )
                }
            }
        }
    }

    LyricsProvidersModal(
        visible = showProvidersModal,
        onDismiss = { showProvidersModal = false }
    )
}

@Composable
private fun LyricsSourceItem(
    source: LyricsSource,
    isEnabled: Boolean,
    onEnabledChange: (Boolean) -> Unit,
    isDragging: Boolean,
    modifier: Modifier = Modifier,
    dragHandleModifier: Modifier = Modifier
) {
    SettingsDragRow(
        label = lyricsSourceLabel(source),
        enabled = isEnabled,
        onEnabledChange = onEnabledChange,
        isDragging = isDragging,
        dragHandleModifier = dragHandleModifier,
        modifier = modifier
    )
}

@Composable
private fun lyricsSourceLabel(source: LyricsSource): String = when (source) {
    LyricsSource.ONLINE -> stringResource(R.string.lyrics_source_online)
    LyricsSource.LYRICS_FILE -> stringResource(R.string.lyrics_source_file)
    LyricsSource.EMBEDDED -> stringResource(R.string.lyrics_source_embedded)
}
