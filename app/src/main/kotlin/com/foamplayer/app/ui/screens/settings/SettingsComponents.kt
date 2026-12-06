package com.foamplayer.app.ui.screens.settings

import android.content.Context
import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.CircularProgressIndicator
import androidx.compose.material.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.foamplayer.app.R
import com.foamplayer.app.ui.components.FoamCard
import com.foamplayer.app.ui.components.FoamSwitch
import com.foamplayer.app.ui.components.FoamSwitchItem
import com.foamplayer.app.ui.modals.FoamBottomModal
import com.foamplayer.app.ui.theme.FoamDimens
import com.foamplayer.app.ui.theme.FoamTheme
import com.foamplayer.app.ui.theme.foamBorderOverlay
import com.foamplayer.app.ui.theme.foamSurfaceBlend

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
 * and first-artist-only scrobbles. Both single-line [FoamSwitchItem] rows use
 * the component's standard padding so the stacked switches breathe evenly.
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
                onCheckedChange = onNowPlayingChange
            )

            SettingsSectionDivider()

            FoamSwitchItem(
                title = stringResource(R.string.scrobble_first_artist),
                checked = firstArtistOnlyEnabled,
                onCheckedChange = onFirstArtistOnlyChange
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

/** Connection state of a scrobbling service, mapped from each service's UI state. */
internal sealed interface ScrobbleAuthStatus {
    data object Idle : ScrobbleAuthStatus
    data object Waiting : ScrobbleAuthStatus
    data object Success : ScrobbleAuthStatus
    data class Failure(val message: String?) : ScrobbleAuthStatus
}

/** Status line for a scrobbling service connection: spinner, check or error icon + text. */
@Composable
internal fun ScrobbleAuthStatusRow(
    status: ScrobbleAuthStatus,
    waitingText: String,
    connectedText: String,
    failureFallbackText: String,
) {
    when (status) {
        ScrobbleAuthStatus.Idle -> Unit
        ScrobbleAuthStatus.Waiting -> SettingsStatusRow(
            text = waitingText,
            icon = {
                CircularProgressIndicator(
                    modifier = Modifier.size(FoamDimens.iconSmall),
                    color = FoamTheme.accentColor,
                    strokeWidth = 2.dp
                )
            }
        )
        ScrobbleAuthStatus.Success -> SettingsStatusRow(
            text = connectedText,
            icon = {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = FoamTheme.accentColor,
                    modifier = Modifier.size(FoamDimens.iconSmall)
                )
            }
        )
        is ScrobbleAuthStatus.Failure -> SettingsStatusRow(
            text = status.message ?: failureFallbackText,
            icon = {
                Icon(
                    imageVector = Icons.Rounded.ErrorOutline,
                    contentDescription = null,
                    tint = FoamTheme.accentColor,
                    modifier = Modifier.size(FoamDimens.iconSmall)
                )
            }
        )
    }
}

/** Delay before a transient "connected" success status resets to idle. */
internal const val SUCCESS_STATE_RESET_DELAY_MS = 2_600L

/** Opens [url] in an external app; silently ignores the (rare) ActivityNotFound. */
internal fun openUrl(context: Context, url: String) {
    runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, url.toUri()).apply {
                addCategory(Intent.CATEGORY_BROWSABLE)
            }
        )
    }
}

/**
 * Account card shared by the scrobbling services: signed-in state shows the
 * logged-in title, the scrobbling switch, an optional profile row and sign
 * out; signed-out state shows a single sign-in row.
 */
@Composable
internal fun ScrobbleAccountCard(
    signedIn: Boolean,
    signedInText: String,
    scrobbleTitle: String,
    scrobbleDescription: String?,
    scrobbleChecked: Boolean,
    onScrobbleChange: (Boolean) -> Unit,
    profileLabel: String?,
    onOpenProfile: (() -> Unit)?,
    signOutLabel: String,
    onSignOut: () -> Unit,
    signInLabel: String,
    signInEnabled: Boolean = true,
    onSignIn: () -> Unit,
    modifier: Modifier = Modifier
) {
    FoamCard(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.fillMaxWidth()) {
            if (signedIn) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(FoamDimens.paddingMedium)
                ) {
                    BasicText(text = signedInText, style = FoamTheme.typography.itemTitle)
                }
                SettingsSectionDivider()
                FoamSwitchItem(
                    title = scrobbleTitle,
                    description = scrobbleDescription,
                    checked = scrobbleChecked,
                    onCheckedChange = onScrobbleChange
                )
                SettingsSectionDivider()
                if (profileLabel != null && onOpenProfile != null) {
                    SettingsTextActionRow(label = profileLabel, onClick = onOpenProfile)
                    SettingsSectionDivider()
                }
                SettingsTextActionRow(label = signOutLabel, onClick = onSignOut)
            } else {
                SettingsTextActionRow(
                    label = signInLabel,
                    enabled = signInEnabled,
                    onClick = onSignIn
                )
            }
        }
    }
}

/**
 * One reorderable settings row: drag handle + optional leading slot + label +
 * switch, on a surface that blends to surfaceVariant while dragging. The drag
 * gesture itself is wired by the caller through [dragHandleModifier].
 */
@Composable
internal fun SettingsDragRow(
    label: String,
    enabled: Boolean,
    onEnabledChange: (Boolean) -> Unit,
    isDragging: Boolean,
    dragHandleModifier: Modifier,
    modifier: Modifier = Modifier,
    leading: (@Composable () -> Unit)? = null,
    showSwitch: Boolean = true
) {
    val dragBlend by animateFloatAsState(
        targetValue = if (isDragging) 1f else 0f,
        label = "settingsDragBackgroundBlend"
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(FoamDimens.itemRounding))
            .foamSurfaceBlend(dragBlend)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .padding(horizontal = FoamDimens.spacingMedium),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = FoamTheme.icons.current.dragHandle,
                contentDescription = stringResource(R.string.reorder),
                modifier = dragHandleModifier.size(20.dp),
                tint = if (enabled) FoamTheme.colors.textSecondary
                       else FoamTheme.colors.textSecondary.copy(alpha = 0.6f)
            )
            Spacer(modifier = Modifier.width(FoamDimens.spacingMedium))
            if (leading != null) {
                leading()
                Spacer(modifier = Modifier.width(FoamDimens.spacingMedium))
            }
            BasicText(
                text = label,
                style = FoamTheme.typography.body.copy(
                    fontWeight = FontWeight.Medium,
                    color = if (enabled) FoamTheme.colors.textPrimary
                            else FoamTheme.colors.textSecondary.copy(alpha = 0.6f)
                ),
                modifier = Modifier.weight(1f)
            )
            if (showSwitch) {
                FoamSwitch(checked = enabled, onCheckedChange = onEnabledChange)
            }
        }
    }
}

/** One centered option row of a settings dropdown modal: 12% textPrimary fill when selected. */
@Composable
internal fun SettingsModalOptionRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(FoamDimens.cornerRadiusSmall))
            .background(
                if (selected) FoamTheme.colors.textPrimary.copy(alpha = 0.12f)
                else Color.Transparent
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = FoamTheme.colors.textPrimary),
                onClick = onClick
            )
            .padding(vertical = FoamDimens.paddingMedium),
        contentAlignment = Alignment.Center
    ) {
        BasicText(
            text = label,
            style = FoamTheme.typography.body.copy(
                color = FoamTheme.colors.textPrimary,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                textAlign = TextAlign.Center
            )
        )
    }
}

/** Card showing the current value + ExpandMore; tapping opens a bottom-modal option list. */
@Composable
internal fun <T> SettingsDropdownCard(
    value: String,
    modalTitle: String,
    options: List<T>,
    selected: T,
    optionLabel: @Composable (T) -> String,
    onOptionSelected: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    var showModal by remember { mutableStateOf(false) }
    FoamCard(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(FoamDimens.paddingMedium),
        onClick = { showModal = true }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            BasicText(
                text = value,
                style = FoamTheme.typography.body.copy(color = FoamTheme.colors.textPrimary)
            )
            Icon(
                imageVector = Icons.Rounded.ExpandMore,
                contentDescription = null,
                tint = FoamTheme.colors.textSecondary
            )
        }
    }
    FoamBottomModal(
        visible = showModal,
        onDismissRequest = { showModal = false }
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            BasicText(
                text = modalTitle,
                style = FoamTheme.typography.titleMedium.copy(textAlign = TextAlign.Center),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(FoamDimens.spacingSmall))
            options.forEach { option ->
                SettingsModalOptionRow(
                    label = optionLabel(option),
                    selected = option == selected,
                    onClick = {
                        onOptionSelected(option)
                        showModal = false
                    }
                )
            }
        }
    }
}
