package com.foamplayer.app.ui.components

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.LocalMinimumInteractiveComponentEnforcement
import androidx.compose.material.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.foamplayer.app.ui.theme.FoamDimens
import com.foamplayer.app.ui.theme.FoamTheme

/**
 * Toggle row with a bounded ripple. The row's height is driven by its text:
 * the [FoamSwitch] reports zero measured height and draws centered on the
 * text (overflowing into the row's vertical padding), so single-line rows
 * collapse to the text height plus [verticalPadding]. The switch's
 * touch-target inflation is disabled — the row itself (toggleable across its
 * full width) is the switch's touch target. Cards that stack several
 * single-line switches (listening toggles, mode groups) pass
 * [FoamDimens.spacingSmall] to keep the group tight. When the caller supplies
 * an [interactionSource] it also owns the ripple (typically drawn at card
 * level with [Modifier.indication] so it reaches the card's borders) and the
 * row itself draws none.
 */
@OptIn(ExperimentalMaterialApi::class)
@Composable
fun FoamSwitchItem(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    description: String? = null,
    interactionSource: MutableInteractionSource? = null,
    verticalPadding: Dp = FoamDimens.spacingStandard,
) {
    val rowInteractionSource = interactionSource ?: remember { MutableInteractionSource() }
    val rowIndication = if (interactionSource != null) {
        null
    } else {
        ripple(color = FoamTheme.colors.textPrimary)
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .toggleable(
                value = checked,
                interactionSource = rowInteractionSource,
                indication = rowIndication,
                role = Role.Switch,
                onValueChange = onCheckedChange
            )
            .padding(horizontal = FoamDimens.spacingStandard, vertical = verticalPadding),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            BasicText(
                text = title,
                style = FoamTheme.typography.itemTitle
            )
            description?.let {
                Spacer(modifier = Modifier.height(2.dp))
                BasicText(
                    text = it,
                    style = FoamTheme.typography.body
                )
            }
        }

        // The switch must not inflate the row's height: it reports zero
        // measured height and draws centered on the text, overflowing into
        // the row's vertical padding. The touch-target inflation is disabled
        // so its touch region stays inside the row — the row itself (already
        // toggleable across its full width) is the switch's touch target.
        CompositionLocalProvider(LocalMinimumInteractiveComponentEnforcement provides false) {
            Box(
                modifier = Modifier
                    .height(0.dp)
                    .wrapContentSize(align = Alignment.Center, unbounded = true)
            ) {
                FoamSwitch(
                    checked = checked,
                    onCheckedChange = onCheckedChange,
                    modifier = Modifier.clearAndSetSemantics {}
                )
            }
        }
    }
}
