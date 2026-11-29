package com.foamplayer.app.ui.modals

import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.Icon
import androidx.compose.material.icons.Icons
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.foamplayer.app.R
import com.foamplayer.app.scrobble.lastfm.LastFmCredentialSource
import com.foamplayer.app.ui.theme.FoamDimens
import com.foamplayer.app.ui.theme.FoamTheme
import com.foamplayer.app.ui.theme.foamSurfaceVariant
import com.foamplayer.scrobble.listenbrainz.ListenBrainzApi

/**
 * Login sheets for the scrobbling services, opened from the "sign in" row of
 * each account card: everything needed to connect lives in the sheet, so the
 * card itself only ever shows the sign-in action.
 */

/**
 * Last.fm sign-in sheet: the API credentials the app signs requests with plus
 * the browser authorization action. The credential choice opens on top of
 * this sheet so the user can switch keys without losing their place.
 */
@Composable
fun LastFmLoginModal(
    visible: Boolean,
    credentialSource: LastFmCredentialSource,
    credentialsConfigured: Boolean,
    waiting: Boolean,
    onDismiss: () -> Unit,
    onOpenCredentials: () -> Unit,
    onSignIn: () -> Unit
) {
    ScrobbleLoginModal(
        visible = visible,
        title = stringResource(R.string.lastfm_log_in),
        description = stringResource(R.string.lastfm_login_desc),
        signInEnabled = credentialsConfigured && !waiting,
        onSignIn = onSignIn,
        onDismiss = onDismiss
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(FoamDimens.itemRounding))
                .foamSurfaceVariant()
        ) {
            ApiKeyRow(
                title = stringResource(R.string.lastfm_api_key),
                description = when {
                    credentialSource == LastFmCredentialSource.APP &&
                            !credentialsConfigured ->
                        stringResource(R.string.lastfm_api_key_app_missing)
                    credentialSource == LastFmCredentialSource.APP ->
                        stringResource(R.string.lastfm_api_key_app)
                    else -> stringResource(R.string.lastfm_api_key_custom)
                },
                onClick = onOpenCredentials
            )
        }
    }
}

/**
 * Libre.fm sign-in sheet: the browser authorization action. Libre.fm needs no
 * configuration, so the sheet only explains the flow.
 */
@Composable
fun LibreFmLoginModal(
    visible: Boolean,
    waiting: Boolean,
    onDismiss: () -> Unit,
    onSignIn: () -> Unit
) {
    ScrobbleLoginModal(
        visible = visible,
        title = stringResource(R.string.librefm_log_in),
        description = stringResource(R.string.librefm_login_desc),
        signInEnabled = !waiting,
        onSignIn = onSignIn,
        onDismiss = onDismiss
    )
}

/**
 * ListenBrainz sign-in sheet: the user token field, a shortcut to the page
 * that issues tokens, and the connect action that validates the token.
 */
@Composable
fun ListenBrainzLoginModal(
    visible: Boolean,
    validating: Boolean,
    onDismiss: () -> Unit,
    onConnect: (String) -> Unit
) {
    // Token state lives in the sheet: it resets every time the sheet closes.
    var token by remember { mutableStateOf("") }

    ScrobbleLoginModal(
        visible = visible,
        title = stringResource(R.string.listenbrainz_log_in),
        description = stringResource(R.string.listenbrainz_token_desc),
        signInEnabled = token.isNotBlank() && !validating,
        onSignIn = { onConnect(token.trim()) },
        onDismiss = onDismiss
    ) {
        BasicText(
            text = stringResource(R.string.listenbrainz_token_label),
            style = FoamTheme.typography.caption
        )
        Spacer(modifier = Modifier.height(FoamDimens.spacingTiny))
        TokenTextField(
            value = token,
            onValueChange = { token = it },
            hint = stringResource(R.string.listenbrainz_token_hint)
        )
        Spacer(modifier = Modifier.height(FoamDimens.spacingTiny))
        TokenSettingsLink()
    }
}

/** Shared skeleton of the scrobble login sheets: title, description, action. */
@Composable
private fun ScrobbleLoginModal(
    visible: Boolean,
    title: String,
    description: String,
    signInEnabled: Boolean,
    onSignIn: () -> Unit,
    onDismiss: () -> Unit,
    fields: @Composable ColumnScope.() -> Unit = {}
) {
    FoamBottomModal(
        visible = visible,
        onDismissRequest = onDismiss
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            BasicText(
                text = title,
                style = FoamTheme.typography.titleMedium
            )
            Spacer(modifier = Modifier.height(FoamDimens.spacingTiny))
            BasicText(
                text = description,
                style = FoamTheme.typography.body
            )
            Spacer(modifier = Modifier.height(FoamDimens.spacingStandard))
            fields()
            Spacer(modifier = Modifier.height(FoamDimens.spacingStandard))
            ModalButton(
                label = stringResource(R.string.scrobble_sign_in),
                filled = true,
                enabled = signInEnabled,
                onClick = onSignIn
            )
            // Wider than the other sheets' action gap: stacked full-width
            // buttons read as one block when only spacingTiny apart.
            Spacer(modifier = Modifier.height(FoamDimens.spacingSmall))
            ModalButton(
                label = stringResource(R.string.cancel),
                filled = false,
                onClick = onDismiss
            )
        }
    }
}

/** Current credential source of the Last.fm sheet, opens the choice on top. */
@Composable
private fun ApiKeyRow(
    title: String,
    description: String,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(color = FoamTheme.colors.textPrimary),
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = FoamDimens.paddingMedium, vertical = FoamDimens.paddingSmall),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            BasicText(text = title, style = FoamTheme.typography.titleMedium)
            BasicText(text = description, style = FoamTheme.typography.body)
        }
        Spacer(modifier = Modifier.width(FoamDimens.spacingStandard))
        Icon(
            imageVector = Icons.Rounded.ExpandMore,
            contentDescription = null,
            tint = FoamTheme.colors.textSecondary,
            modifier = Modifier.size(20.dp)
        )
    }
}

/** Caption-style shortcut to the ListenBrainz page that issues user tokens. */
@Composable
private fun TokenSettingsLink() {
    val context = LocalContext.current
    val interactionSource = remember { MutableInteractionSource() }

    BasicText(
        text = stringResource(R.string.listenbrainz_settings_link),
        style = FoamTheme.typography.caption.copy(color = FoamTheme.colors.textSecondary),
        modifier = Modifier
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(color = FoamTheme.colors.textPrimary),
                role = Role.Button,
                onClick = {
                    runCatching {
                        context.startActivity(
                            Intent(
                                Intent.ACTION_VIEW,
                                ListenBrainzApi.SETTINGS_URL.toUri()
                            ).apply {
                                addCategory(Intent.CATEGORY_BROWSABLE)
                            }
                        )
                    }
                }
            )
            .padding(vertical = FoamDimens.spacingTiny)
    )
}

/** Pill-shaped single-line input matching the other modal fields. */
@Composable
private fun TokenTextField(
    value: String,
    onValueChange: (String) -> Unit,
    hint: String
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(CircleShape)
            .foamSurfaceVariant()
            .padding(
                horizontal = FoamDimens.paddingLarge,
                vertical = FoamDimens.spacingStandard
            ),
        contentAlignment = Alignment.CenterStart
    ) {
        if (value.isEmpty()) {
            BasicText(
                text = hint,
                style = FoamTheme.typography.body.copy(color = FoamTheme.colors.textSecondary)
            )
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            textStyle = FoamTheme.typography.body.copy(color = FoamTheme.colors.textPrimary),
            cursorBrush = SolidColor(FoamTheme.accentColor),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
    }
}
