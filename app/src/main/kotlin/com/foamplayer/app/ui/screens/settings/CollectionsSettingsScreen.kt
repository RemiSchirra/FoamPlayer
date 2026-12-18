package com.foamplayer.app.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.foamplayer.app.R
import com.foamplayer.app.constants.CollectionHeroLayout
import com.foamplayer.app.constants.CollectionHeroTarget
import com.foamplayer.app.ui.components.CollectionHeroCompactImmersiveHeightFraction
import com.foamplayer.app.ui.components.CollectionHeroCompactImmersiveOverlayFraction
import com.foamplayer.app.ui.components.CollectionHeroImmersiveBleedFraction
import com.foamplayer.app.ui.components.CollectionHeroImmersiveFadeStartFraction
import com.foamplayer.app.ui.components.CollectionHeroImmersiveHeightFraction
import com.foamplayer.app.ui.components.CollectionHeroImmersiveOverlayFraction
import com.foamplayer.app.ui.theme.FoamDimens
import com.foamplayer.app.ui.navigation.LocalBottomBarClearance
import com.foamplayer.app.ui.theme.FoamTheme
import com.foamplayer.app.ui.theme.foamBorderOverlay
import com.foamplayer.app.ui.theme.foamSurface

/** Width of one layout-preview phone thumbnail; the 9:19.5 aspect fixes its height. */
private val CollectionLayoutPreviewWidth = 96.dp

/**
 * Height of one layout-preview phone thumbnail. Intentionally much shorter than
 * the true 9:19.5 phone aspect (which would be ~208.dp at this width) so the
 * picker row doesn't dominate the screen. Width stays fixed; the previews below
 * lay their content out proportionally (weights/fractions, not fixed offsets)
 * so this can be tuned freely without content overlapping or overflowing.
 */
private val CollectionLayoutPreviewHeight = 136.dp

/** Corner rounding of the preview phone body. */
private val CollectionLayoutPreviewRounding = 12.dp

@Composable
fun CollectionsSettingsScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val settings by viewModel.settings.collectAsState()

    val onLayoutSelected: (CollectionHeroTarget, CollectionHeroLayout) -> Unit = { target, layout ->
        when (target) {
            CollectionHeroTarget.Default -> viewModel.setCollectionLayoutDefault(layout)
            CollectionHeroTarget.Artist -> viewModel.setCollectionLayoutArtist(layout)
            CollectionHeroTarget.Album -> viewModel.setCollectionLayoutAlbum(layout)
            CollectionHeroTarget.Playlist -> viewModel.setCollectionLayoutPlaylist(layout)
        }
    }

    SettingsPage(
        title = stringResource(R.string.collections),
        onBack = onBack
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = SettingsHeaderZoneHeight,
                bottom = LocalBottomBarClearance.current
            )
        ) {
            items(
                items = CollectionHeroTarget.entries,
                key = { target -> "collection_layout_${target.name}" }
            ) { target ->
                Column {
                    SettingsSectionTitle(
                        text = collectionHeroTargetLabel(target),
                        modifier = Modifier.padding(horizontal = FoamDimens.paddingMedium)
                    )
                    Spacer(modifier = Modifier.height(FoamDimens.spacingMedium))
                    CollectionLayoutPicker(
                        selected = settings.collectionHeroLayout(target),
                        onSelect = { onLayoutSelected(target, it) }
                    )
                }
                Spacer(modifier = Modifier.height(FoamDimens.spacingLarge))
            }

            item(key = "collection_layout_bottom_spacer") {
                Spacer(modifier = Modifier.height(FoamDimens.spacingExtraLarge))
            }
        }
    }
}

@Composable
private fun collectionHeroTargetLabel(target: CollectionHeroTarget): String = when (target) {
    CollectionHeroTarget.Default -> stringResource(R.string.kind_default)
    CollectionHeroTarget.Artist -> stringResource(R.string.kind_artist)
    CollectionHeroTarget.Album -> stringResource(R.string.kind_album)
    CollectionHeroTarget.Playlist -> stringResource(R.string.kind_playlist)
}

@Composable
private fun collectionLayoutLabel(layout: CollectionHeroLayout): String = when (layout) {
    CollectionHeroLayout.Normal -> stringResource(R.string.collection_layout_normal)
    CollectionHeroLayout.Immersive -> stringResource(R.string.collection_layout_immersive)
    CollectionHeroLayout.Compact -> stringResource(R.string.collection_layout_compact)
    CollectionHeroLayout.CompactImmersive -> stringResource(R.string.collection_layout_compact_immersive)
}

/**
 * One section's layout picker: a freely scrollable horizontal list of the four
 * layout previews, spanning the full screen width so previews crop at the
 * screen edges while scrolling. The start content padding keeps the initial
 * resting position aligned with the section title; the end padding leaves a
 * gap once the last preview is scrolled into view. Tapping a preview writes
 * the section's DataStore value; the selected one is highlighted with an
 * accent border, and presses play a bounded ripple from the touch point.
 */
@Composable
private fun CollectionLayoutPicker(
    selected: CollectionHeroLayout,
    onSelect: (CollectionHeroLayout) -> Unit
) {
    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(FoamDimens.spacingSmall),
        contentPadding = PaddingValues(horizontal = FoamDimens.paddingMedium)
    ) {
        items(CollectionHeroLayout.entries) { layout ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CollectionLayoutPreview(
                    layout = layout,
                    selected = layout == selected,
                    onClick = { onSelect(layout) }
                )
                Spacer(modifier = Modifier.height(4.dp))
                BasicText(
                    text = collectionLayoutLabel(layout),
                    style = FoamTheme.typography.caption.copy(
                        color = if (layout == selected) FoamTheme.accentColor else FoamTheme.colors.textSecondary
                    ),
                    modifier = Modifier.width(CollectionLayoutPreviewWidth)
                )
            }
        }
    }
}

/**
 * Skeleton preview of one hero layout inside a 9:19.5 phone-aspect thumbnail:
 * a rectangle for the artwork, thin lines for the title/stats, one thicker
 * accent line for the play button, and grouped track lines below the hero.
 * The geometry mirrors the real layouts' constants (immersive bleed height,
 * fade span, overlay position; compact split; normal margins). Presses show
 * a bounded ripple clipped to the phone's rounded shape.
 */
@Composable
private fun CollectionLayoutPreview(
    layout: CollectionHeroLayout,
    selected: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .width(CollectionLayoutPreviewWidth)
            .height(CollectionLayoutPreviewHeight)
            .clip(RoundedCornerShape(CollectionLayoutPreviewRounding))
            .foamSurface()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = FoamTheme.colors.textPrimary),
                onClick = onClick
            )
            .collectionLayoutSelectionRing(
                selected = selected,
                rounding = CollectionLayoutPreviewRounding
            )
    ) {
        when (layout) {
            CollectionHeroLayout.Compact -> CompactPreview()
            CollectionHeroLayout.Immersive -> ImmersivePreview(
                imageHeightFraction = CollectionHeroImmersiveHeightFraction,
                overlayFraction = CollectionHeroImmersiveOverlayFraction,
                centered = true
            )
            CollectionHeroLayout.CompactImmersive -> ImmersivePreview(
                imageHeightFraction = CollectionHeroCompactImmersiveHeightFraction,
                overlayFraction = CollectionHeroCompactImmersiveOverlayFraction,
                centered = false
            )
            CollectionHeroLayout.Normal -> NormalPreview()
        }
    }
}

/**
 * Selection ring drawn on top of the preview content, so it stays visible over
 * the immersive previews' edge-to-edge artwork. The selected preview gets the
 * accent color and a thicker stroke; the others keep a hairline.
 */
@Composable
private fun Modifier.collectionLayoutSelectionRing(selected: Boolean, rounding: Dp): Modifier {
    val strokeWidth = if (selected) 2.dp else 1.dp
    val color = if (selected) FoamTheme.accentColor else FoamTheme.colors.borderOverlay
    return drawWithContent {
        drawContent()
        val stroke = strokeWidth.toPx()
        drawRoundRect(
            color = color,
            topLeft = Offset(stroke / 2f, stroke / 2f),
            size = Size(size.width - stroke, size.height - stroke),
            cornerRadius = CornerRadius((rounding.toPx() - stroke / 2f).coerceAtLeast(0f)),
            style = Stroke(stroke)
        )
    }
}

/** Thin skeleton line. */
@Composable
private fun PreviewLine(width: Dp, thickness: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .width(width)
            .height(thickness)
            .clip(RoundedCornerShape(thickness / 2))
            .background(FoamTheme.colors.textSecondary.copy(alpha = 0.4f))
    )
}

/** The one thicker line standing in for the play button. */
@Composable
private fun PreviewPlayPill(width: Dp) {
    Box(
        modifier = Modifier
            .width(width)
            .height(8.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(FoamTheme.accentColor)
    )
}

/** One grouped track-row skeleton: small square artwork plus two thin lines. */
@Composable
private fun PreviewTrackRow() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(14.dp)
                .clip(RoundedCornerShape(4.dp))
                .foamBorderOverlay()
        )
        Spacer(modifier = Modifier.width(6.dp))
        Column {
            PreviewLine(width = 52.dp, thickness = 3.dp)
            Spacer(modifier = Modifier.height(3.dp))
            PreviewLine(width = 34.dp, thickness = 3.dp)
        }
    }
}

@Composable
private fun PreviewTracksColumn(modifier: Modifier = Modifier, rows: Int = 3) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        repeat(rows) { PreviewTrackRow() }
    }
}

/** Text/play skeleton block; [centered] mirrors the layout's overlay alignment. */
@Composable
private fun PreviewTextBlock(centered: Boolean) {
    Column(
        horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start
    ) {
        PreviewLine(width = 56.dp, thickness = 5.dp)
        Spacer(modifier = Modifier.height(2.dp))
        PreviewLine(width = 32.dp, thickness = 3.dp)
        Spacer(modifier = Modifier.height(4.dp))
        PreviewPlayPill(width = 36.dp)
    }
}

/** Classic compact split: image left (a third of the width, like the 120dp header), lines + play right. */
@Composable
private fun CompactPreview() {
    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 5.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .foamBorderOverlay()
            )
            Spacer(modifier = Modifier.width(7.dp))
            Column(modifier = Modifier.weight(1f)) {
                PreviewTextBlock(centered = false)
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        PreviewTracksColumn()
    }
}

/**
 * Immersive bleed: full-width artwork from the very top of the phone, bottom
 * fading into the body, text block at the overlay fraction (centered for
 * Immersive, left for CompactImmersive), tracks below the image.
 */
@Composable
private fun ImmersivePreview(
    imageHeightFraction: Float,
    overlayFraction: Float,
    centered: Boolean
) {
    val artworkHeightFraction = imageHeightFraction + CollectionHeroImmersiveBleedFraction
    // The bleed extends the artwork downward; the fade start keeps the same
    // absolute height (same rescale as the real hero).
    val fadeStartFraction =
        imageHeightFraction * CollectionHeroImmersiveFadeStartFraction / artworkHeightFraction
    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(artworkHeightFraction)
                .foamBorderOverlay()
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(artworkHeightFraction)
                .background(
                    Brush.verticalGradient(
                        fadeStartFraction to Color.Transparent,
                        1f to FoamTheme.tintedSurface
                    )
                )
        )
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 5.dp)) {
            // Same relative position within the image as the real heroes, but as
            // a proportional spacer rather than an absolute y-offset, so the
            // text block below it is always placed, never overlapped.
            Spacer(
                modifier = Modifier.fillMaxHeight(
                    imageHeightFraction * overlayFraction
                )
            )
            Column(
                horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start,
                modifier = Modifier.fillMaxWidth()
            ) {
                PreviewTextBlock(centered = centered)
            }
            Spacer(modifier = Modifier.height(6.dp))
            PreviewTracksColumn()
        }
    }
}

/** Big rounded artwork with normal margins, text block centered underneath. */
@Composable
private fun NormalPreview() {
    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 5.dp, vertical = 6.dp)) {
        Box(
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .weight(1f)
                .aspectRatio(1f, matchHeightConstraintsFirst = true)
                .clip(RoundedCornerShape(8.dp))
                .foamBorderOverlay()
        )
        Spacer(modifier = Modifier.height(4.dp))
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            PreviewTextBlock(centered = true)
        }
        Spacer(modifier = Modifier.height(4.dp))
        PreviewTracksColumn(rows = 2)
    }
}
