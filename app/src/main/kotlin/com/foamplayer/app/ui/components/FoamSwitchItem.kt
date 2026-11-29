package com.foamplayer.app.ui.components

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.ripple
import androidx.compose.runtime.Composable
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
 * Toggle row with a bounded ripple. The default [verticalPadding] of
 * [FoamDimens.spacingMedium] yields a 72dp row around the switch's 48dp
 * minimum touch target — roomy without the airy 80dp the old 16dp default
 * produced. Cards that stack several single-line switches (listening
 * toggles, mode groups) pass [FoamDimens.spacingSmall] to keep the group
 * tight. When the caller supplies an [interactionSource] it also owns the
 * ripple (typically drawn at card level with [Modifier.indication] so it
 * reaches the card's borders) and the row itself draws none.
 */
@Composable
fun FoamSwitchItem(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    description: String? = null,
    interactionSource: MutableInteractionSource? = null,
    verticalPadding: Dp = FoamDimens.spacingMedium,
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
                style = FoamTheme.typography.titleMedium
            )
            description?.let {
                Spacer(modifier = Modifier.height(2.dp))
                BasicText(
                    text = it,
                    style = FoamTheme.typography.body
                )
            }
        }

        FoamSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.clearAndSetSemantics {}
        )
    }
}
