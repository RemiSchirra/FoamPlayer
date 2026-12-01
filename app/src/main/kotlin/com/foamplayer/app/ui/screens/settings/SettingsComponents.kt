package com.foamplayer.app.ui.screens.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.foamplayer.app.R
import com.foamplayer.app.ui.components.FoamCard
import com.foamplayer.app.ui.components.FoamSwitchItem
import com.foamplayer.app.ui.theme.FoamDimens
import com.foamplayer.app.ui.theme.FoamTheme
import com.foamplayer.app.ui.theme.foamBorderOverlay

/**
 * Section title right above a settings card: the sectionTitle text style,
 * inset on the start by the card rounding ([FoamDimens.cornerRadiusMedium])
 * so the text lines up with the rounded corner's visual edge instead of the
 * card's raw left border.
 */
@Composable
internal fun SettingsSectionTitle(
    text: String,
    modifier: Modifier = Modifier
) {
    BasicText(
        text = text,
        style = FoamTheme.typography.sectionTitle,
        modifier = modifier.padding(start = FoamDimens.paddingMedium)
    )
}

/**
 * Hairline separator between rows of a settings card. Inset horizontally by
 * [FoamDimens.paddingMedium] so it lines up with the row content instead of
 * running the full width of the card.
 */
@Composable
internal fun SettingsSectionDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = FoamDimens.paddingMedium)
            .height(FoamDimens.separatorHeight)
            .foamBorderOverlay(alpha = 0.4f)
    )
}

/**
 * Listening card shared by the three scrobbling screens: now-playing updates
 * and first-artist-only scrobbles. Both single-line [FoamSwitchItem] rows
 * pass [FoamDimens.spacingSmall] so the stacked switches stay tight.
 */
@Composable
internal fun ScrobbleListeningCard(
    nowPlayingEnabled: Boolean,
    onNowPlayingChange: (Boolean) -> Unit,
    firstArtistOnlyEnabled: Boolean,
    onFirstArtistOnlyChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    FoamCard(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.fillMaxWidth()) {
            FoamSwitchItem(
                title = stringResource(R.string.scrobble_now_playing),
                checked = nowPlayingEnabled,
                onCheckedChange = onNowPlayingChange,
                verticalPadding = FoamDimens.spacingSmall
            )

            SettingsSectionDivider()

            FoamSwitchItem(
                title = stringResource(R.string.scrobble_first_artist),
                checked = firstArtistOnlyEnabled,
                onCheckedChange = onFirstArtistOnlyChange,
                verticalPadding = FoamDimens.spacingSmall
            )
        }
    }
}

/** [AnimatedVisibility] whose transitions are disabled until [animate] is first set. */
@Composable
internal fun SettingsExpandVisibility(
    visible: Boolean,
    animate: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable AnimatedVisibilityScope.() -> Unit
) {
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = if (animate) fadeIn() + expandVertically() else EnterTransition.None,
        exit = if (animate) fadeOut() + shrinkVertically() else ExitTransition.None,
        content = content
    )
}

/**
 * Filled button used for actions in settings. With [accent] (default) the
 * button is filled with the theme accent; without it the button stays on a
 * neutral surface — for secondary actions such as cancel.
 */
@Composable
internal fun SettingsActionButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    accent: Boolean = true
) {
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(FoamDimens.buttonRounding))
            .background(
                when {
                    enabled && accent -> FoamTheme.accentColor
                    enabled -> FoamTheme.tintedSurface
                    else -> FoamTheme.tintedSurfaceVariant
                }
            )
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(color = FoamTheme.colors.textPrimary),
                enabled = enabled,
                onClick = onClick
            )
            .padding(horizontal = FoamDimens.paddingMedium, vertical = FoamDimens.spacingSmall),
        contentAlignment = Alignment.Center
    ) {
        BasicText(
            text = label,
            style = FoamTheme.typography.titleMedium.copy(
                color = if (enabled && accent) FoamTheme.colors.background else FoamTheme.colors.textPrimary,
                fontWeight = FontWeight.Bold
            )
        )
    }
}

/**
 * Plain clickable text row used for in-card actions such as sign in, open
 * profile and sign out: full-width ripple like the project's navigation rows,
 * without a chevron or filled button background.
 */
@Composable
internal fun SettingsTextActionRow(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    description: String? = null,
    enabled: Boolean = true
) {
    val interactionSource = remember { MutableInteractionSource() }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(color = FoamTheme.colors.textPrimary),
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            )
            .padding(FoamDimens.spacingStandard),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            BasicText(text = label, style = FoamTheme.typography.itemTitle)
            description?.let {
                Spacer(modifier = Modifier.height(2.dp))
                BasicText(text = it, style = FoamTheme.typography.body)
            }
        }
    }
}

/** Status line under an account section: spinner, check or error icon + text. */
@Composable
internal fun SettingsStatusRow(
    text: String,
    icon: @Composable () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = FoamDimens.spacingMedium)
            .padding(horizontal = FoamDimens.spacingTiny),
        verticalAlignment = Alignment.CenterVertically
    ) {
        icon()
        Spacer(modifier = Modifier.width(FoamDimens.spacingSmall))
        BasicText(text = text, style = FoamTheme.typography.body)
    }
}
