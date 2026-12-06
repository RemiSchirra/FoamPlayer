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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.Icon
import androidx.compose.material.ripple
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.foamplayer.app.R
import com.foamplayer.app.data.db.entities.TrackEntity
import com.foamplayer.app.data.mix.Mix
import com.foamplayer.app.data.mix.MixModifierConfig
import com.foamplayer.app.data.mix.MixParamDisplay
import com.foamplayer.app.data.mix.MixParamKind
import com.foamplayer.app.data.mix.MixParamSpec
import com.foamplayer.app.data.mix.MixPresets
import com.foamplayer.app.data.mix.MixRegistry
import com.foamplayer.app.data.mix.MixSourceConfig
import com.foamplayer.app.data.mix.boolParam
import com.foamplayer.app.data.mix.floatParam
import com.foamplayer.app.ui.components.FoamCard
import com.foamplayer.app.ui.components.FoamSliderItem
import com.foamplayer.app.ui.components.FoamSwitchItem
import com.foamplayer.app.ui.modals.FoamBottomModal
import com.foamplayer.app.ui.modals.ModalButton
import com.foamplayer.app.ui.modals.PickerHeaderButton
import com.foamplayer.app.ui.navigation.LocalBottomBarClearance
import com.foamplayer.app.ui.theme.FoamDimens
import com.foamplayer.app.ui.theme.FoamTheme
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/**
 * Mixes settings: choose the active mix (or a preset) and tune its weighted
 * sources and global modifiers. Everything is rendered from the registry, so
 * a new source or modifier appears here without UI changes.
 */
@Composable
fun MixesSettingsScreen(
    onBack: () -> Unit,
    viewModel: MixesViewModel = hiltViewModel()
) {
    val settings by viewModel.settings.collectAsState()
    val draft by viewModel.draft.collectAsState()
    val preview by viewModel.preview.collectAsState()

    var showMixPicker by remember { mutableStateOf(false) }
    var showSourcePicker by remember { mutableStateOf(false) }
    var showModifierPicker by remember { mutableStateOf(false) }
    var pendingDeleteId by remember { mutableStateOf<String?>(null) }

    val untitled = stringResource(R.string.mixes_untitled)
    val mix = draft ?: MixPresets.default()
    val isPreset = mix.isPreset
    val displayName = mix.nameRes?.let { stringResource(it) }
        ?: mix.name.ifBlank { untitled }
    // Name a preset gets when its first edit clones it into a custom mix.
    val cloneName = stringResource(R.string.mixes_custom_suffix, displayName)

    // All registry entries, so a picker's list can be frozen at open time.
    val allSourceEntries = MixRegistry.sources.map { source ->
        RegistryEntry(
            type = source.type,
            label = stringResource(source.labelRes),
            description = stringResource(source.descriptionRes),
            onSelect = { viewModel.addSource(source.type, cloneName) }
        )
    }
    val allModifierEntries = MixRegistry.modifiers.map { modifier ->
        RegistryEntry(
            type = modifier.type,
            label = stringResource(modifier.labelRes),
            description = stringResource(modifier.descriptionRes),
            onSelect = { viewModel.addModifier(modifier.type, cloneName) }
        )
    }
    // Picker lists are frozen when a picker opens: tapping a pick updates the
    // draft, but the sheet keeps showing the same list while it slides away;
    // the still-available entries are rebuilt the next time the picker opens.
    var sourcePickerEntries by remember { mutableStateOf(allSourceEntries) }
    var modifierPickerEntries by remember { mutableStateOf(allModifierEntries) }

    // The keyboard can be dismissed with the back gesture while the name
    // field keeps its focus, leaving the caret blinking. Clear focus when
    // the IME closes; the draft is auto-saved, so there is nothing to commit.
    val focusManager = LocalFocusManager.current
    val imeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    LaunchedEffect(imeVisible) {
        if (!imeVisible) focusManager.clearFocus()
    }

    // Debounced live preview: a slider release or a structural edit refreshes
    // the batch, while intermediate states do not pile up engine runs.
    LaunchedEffect(mix) {
        delay(250)
        viewModel.refreshPreview()
    }

    SettingsPage(
        title = stringResource(R.string.settings_mixes),
        onBack = onBack,
        trailing = {
            PickerHeaderButton(
                icon = Icons.Rounded.Add,
                contentDescription = stringResource(R.string.mixes_new),
                onClick = { viewModel.newMix(untitled) }
            )
        }
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = FoamDimens.paddingMedium),
            contentPadding = PaddingValues(
                top = SettingsHeaderZoneHeight,
                bottom = LocalBottomBarClearance.current
            )
        ) {
            item {
                MixSelectorCard(
                    name = displayName,
                    isPreset = isPreset,
                    onClick = { showMixPicker = true }
                )
                Spacer(modifier = Modifier.height(FoamDimens.spacingMedium))
            }

            item {
                if (isPreset) {
                    mix.descriptionRes?.let { descriptionRes ->
                        FoamCard(modifier = Modifier.fillMaxWidth()) {
                            BasicText(
                                text = stringResource(descriptionRes),
                                style = FoamTheme.typography.body,
                                modifier = Modifier.padding(FoamDimens.paddingMedium)
                            )
                        }
                        Spacer(modifier = Modifier.height(FoamDimens.spacingLarge))
                    }
                } else {
                    FoamCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(FoamDimens.paddingMedium)) {
                            BasicText(
                                text = stringResource(R.string.mixes_name_hint),
                                style = FoamTheme.typography.caption
                            )
                            Spacer(modifier = Modifier.height(FoamDimens.spacingSmall))
                            PluginTextField(
                                value = mix.name,
                                onValueChange = viewModel::renameDraft,
                                placeholder = untitled
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(FoamDimens.spacingLarge))
                }
            }

            item {
                SectionHeader(
                    title = stringResource(R.string.mixes_sources),
                    onAdd = {
                        sourcePickerEntries = allSourceEntries.filter { entry ->
                            mix.sources.none { it.type == entry.type }
                        }
                        showSourcePicker = true
                    },
                    addDescription = stringResource(R.string.mixes_add_source)
                )
                Spacer(modifier = Modifier.height(FoamDimens.spacingMedium))
            }

            if (mix.sources.isEmpty()) {
                item {
                    EmptyCard(text = stringResource(R.string.mixes_empty_sources))
                    Spacer(modifier = Modifier.height(FoamDimens.spacingLarge))
                }
            } else {
                itemsIndexed(mix.sources) { index, source ->
                    SourceCard(
                        index = index,
                        config = source,
                        presetName = cloneName,
                        viewModel = viewModel
                    )
                    Spacer(modifier = Modifier.height(FoamDimens.spacingMedium))
                }
                item { Spacer(modifier = Modifier.height(FoamDimens.spacingLarge)) }
            }

            item {
                SectionHeader(
                    title = stringResource(R.string.mixes_modifiers),
                    onAdd = {
                        modifierPickerEntries = allModifierEntries.filter { entry ->
                            mix.modifiers.none { it.type == entry.type }
                        }
                        showModifierPicker = true
                    },
                    addDescription = stringResource(R.string.mixes_add_modifier)
                )
                Spacer(modifier = Modifier.height(FoamDimens.spacingMedium))
            }

            if (mix.modifiers.isEmpty()) {
                item {
                    EmptyCard(text = stringResource(R.string.mixes_empty_modifiers))
                    Spacer(modifier = Modifier.height(FoamDimens.spacingLarge))
                }
            } else {
                itemsIndexed(mix.modifiers) { index, modifier ->
                    ModifierCard(
                        index = index,
                        config = modifier,
                        presetName = cloneName,
                        viewModel = viewModel
                    )
                    Spacer(modifier = Modifier.height(FoamDimens.spacingMedium))
                }
                item { Spacer(modifier = Modifier.height(FoamDimens.spacingLarge)) }
            }

            item {
                PreviewCard(tracks = preview)
                Spacer(modifier = Modifier.height(FoamDimens.spacingLarge))
            }
        }
    }

    MixPickerModal(
        visible = showMixPicker,
        currentId = mix.id,
        customMixes = settings.customMixes,
        untitled = untitled,
        onSelect = { id ->
            viewModel.selectMix(id)
            showMixPicker = false
        },
        onDelete = { id ->
            pendingDeleteId = id
            showMixPicker = false
        },
        onDismiss = { showMixPicker = false }
    )

    RegistryPickerModal(
        visible = showSourcePicker,
        title = stringResource(R.string.mixes_add_source),
        entries = sourcePickerEntries,
        onDismiss = { showSourcePicker = false }
    )

    RegistryPickerModal(
        visible = showModifierPicker,
        title = stringResource(R.string.mixes_add_modifier),
        entries = modifierPickerEntries,
        onDismiss = { showModifierPicker = false }
    )

    MixDeleteConfirmModal(
        name = pendingDeleteId?.let { id ->
            settings.customMixes.firstOrNull { it.id == id }?.name?.ifBlank { untitled }
        },
        onConfirm = {
            pendingDeleteId?.let(viewModel::deleteMix)
            pendingDeleteId = null
        },
        onDismiss = { pendingDeleteId = null }
    )
}

// -------------------------------------------------------------------- sections

@Composable
private fun MixSelectorCard(
    name: String,
    isPreset: Boolean,
    onClick: () -> Unit
) {
    FoamCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(FoamDimens.paddingMedium),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                BasicText(
                    text = name,
                    style = FoamTheme.typography.titleMedium
                )
                Spacer(modifier = Modifier.height(2.dp))
                BasicText(
                    text = stringResource(
                        if (isPreset) R.string.mixes_preset else R.string.mixes_custom
                    ),
                    style = FoamTheme.typography.caption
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

/**
 * Measures the content at its full size but reports zero height, drawing it
 * vertically centered on the line it occupies. Lets the + button keep its
 * full 40 dp touch target without inflating the header row height, which
 * would add dead space between the section title and the cards below.
 */
private fun Modifier.inlineOverlay(): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    layout(placeable.width, 0) {
        placeable.placeRelative(0, -placeable.height / 2)
    }
}

/**
 * Measures the content at its full size but reports [size], drawing it
 * centered on that box. Lets an action keep its full touch target without
 * inflating the row it sits in: the touch area overflows the visual bounds
 * invisibly, the same trick [inlineOverlay] uses vertically.
 */
private fun Modifier.inlineOverlay(size: Dp): Modifier = layout { measurable, _ ->
    val placeable = measurable.measure(Constraints())
    val width = size.roundToPx()
    val height = size.roundToPx()
    layout(width, height) {
        placeable.placeRelative(
            (width - placeable.width) / 2,
            (height - placeable.height) / 2
        )
    }
}

@Composable
private fun SectionHeader(
    title: String,
    onAdd: () -> Unit,
    addDescription: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SettingsSectionTitle(
            text = title,
            modifier = Modifier.weight(1f)
        )
        Box(modifier = Modifier.inlineOverlay()) {
            PickerHeaderButton(
                icon = Icons.Rounded.Add,
                contentDescription = addDescription,
                onClick = onAdd
            )
        }
    }
}

@Composable
private fun EmptyCard(text: String) {
    FoamCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(FoamDimens.paddingMedium)
    ) {
        BasicText(text = text, style = FoamTheme.typography.body)
    }
}

// ---------------------------------------------------------------- source card

/**
 * The weight row doubles as the card header: it is titled with the source
 * name and the ✕ removing the source sits at its end, so the card leads
 * with the slider instead of stacking a redundant title above it.
 */
@Composable
private fun SourceCard(
    index: Int,
    config: MixSourceConfig,
    presetName: String,
    viewModel: MixesViewModel
) {
    val source = MixRegistry.source(config.type)
    FoamCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.fillMaxWidth()) {
            SnapSliderItem(
                title = source?.let { stringResource(it.labelRes) } ?: config.type,
                initialValue = config.weight.coerceIn(0f, 100f),
                valueRange = 0f..100f,
                // Commit snaps to the nearest 5% step (0, 5, ... 100).
                snapOnRelease = { (it / 5f).roundToInt() * 5f },
                formatValue = { "${it.roundToInt()}%" },
                onValueChangeFinished = { viewModel.updateSourceWeight(index, it, presetName) },
                trailing = {
                    Spacer(modifier = Modifier.width(FoamDimens.paddingMedium))
                    // The ✕ keeps its full 40 dp touch target but only
                    // occupies the icon's footprint, so the row stays
                    // as tall as the title text.
                    Box(modifier = Modifier.inlineOverlay(FoamDimens.iconMedium)) {
                        PickerHeaderButton(
                            icon = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.remove),
                            onClick = { viewModel.removeSource(index, presetName) }
                        )
                    }
                },
                verticalPadding = FoamDimens.spacingStandard
            )

            source?.params?.forEach { spec ->
                ParamControl(
                    spec = spec,
                    params = config.params,
                    onValueChange = { key, value ->
                        viewModel.updateSourceParam(index, key, value, presetName)
                    }
                )
            }
        }
    }
}

// -------------------------------------------------------------- modifier card

@Composable
private fun ModifierCard(
    index: Int,
    config: MixModifierConfig,
    presetName: String,
    viewModel: MixesViewModel
) {
    val modifier = MixRegistry.modifier(config.type)
    FoamCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(FoamDimens.paddingMedium),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BasicText(
                    text = modifier?.let { stringResource(it.labelRes) } ?: config.type,
                    style = FoamTheme.typography.itemTitle,
                    modifier = Modifier.weight(1f)
                )
                // Same treatment as the source card: full 40 dp touch
                // target, icon-only footprint, so the header row keeps
                // the title text's height.
                Box(modifier = Modifier.inlineOverlay(FoamDimens.iconMedium)) {
                    PickerHeaderButton(
                        icon = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.remove),
                        onClick = { viewModel.removeModifier(index, presetName) }
                    )
                }
            }

            modifier?.params?.forEach { spec ->
                ParamControl(
                    spec = spec,
                    params = config.params,
                    // Modifiers render title-only controls; source cards
                    // keep their parameter descriptions.
                    showDescription = false,
                    onValueChange = { key, value ->
                        viewModel.updateModifierParam(index, key, value, presetName)
                    }
                )
            }
        }
    }
}

// ---------------------------------------------------------------- parameters

@Composable
private fun ParamControl(
    spec: MixParamSpec,
    params: Map<String, String>,
    onValueChange: (String, String) -> Unit,
    showDescription: Boolean = true
) {
    val description = if (showDescription) spec.descriptionRes?.let { stringResource(it) } else null
    when (spec.kind) {
        MixParamKind.SLIDER -> {
            val default = spec.default.toFloatOrNull() ?: spec.min
            val initial = params.floatParam(spec.key, default).coerceIn(spec.min, spec.max)
            val unit = spec.unitRes?.let { stringResource(it) }
            SnapSliderItem(
                title = stringResource(spec.labelRes),
                description = description,
                initialValue = initial,
                valueRange = spec.min..spec.max,
                snapOnRelease = { snapToStep(it, spec) },
                formatValue = { value -> formatParam(snapToStep(value, spec), spec, unit) },
                onValueChangeFinished = { value ->
                    onValueChange(spec.key, snapToStep(value, spec).toParamString())
                },
                verticalPadding = FoamDimens.spacingSmall
            )
        }
        MixParamKind.SWITCH -> {
            val default = spec.default.toBooleanStrictOrNull() ?: false
            FoamSwitchItem(
                title = stringResource(spec.labelRes),
                description = description,
                checked = params.boolParam(spec.key, default),
                onCheckedChange = { onValueChange(spec.key, it.toString()) },
                verticalPadding = FoamDimens.spacingSmall
            )
        }
    }
}

/**
 * Continuous slider row with snap-on-release: dragging is free-form (no
 * discrete steps) and the thumb, readout and committed value snap to
 * [snapOnRelease]'s result the moment the finger lifts.
 */
@Composable
private fun SnapSliderItem(
    title: String,
    initialValue: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    snapOnRelease: (Float) -> Float,
    formatValue: (Float) -> String,
    onValueChangeFinished: (Float) -> Unit,
    description: String? = null,
    verticalPadding: Dp = FoamDimens.spacingStandard,
    trailing: (@Composable () -> Unit)? = null
) {
    var localValue by remember { mutableFloatStateOf(initialValue) }
    // Re-sync when the setting changes from elsewhere (e.g. the committed
    // draft write landing after release).
    LaunchedEffect(initialValue) { localValue = initialValue }

    FoamSliderItem(
        title = title,
        value = localValue,
        onValueChange = { localValue = it },
        onValueChangeFinished = {
            val committed = snapOnRelease(localValue)
            localValue = committed
            onValueChangeFinished(committed)
        },
        valueDisplay = formatValue(localValue),
        valueRange = valueRange,
        description = description,
        verticalPadding = verticalPadding,
        trailing = trailing
    )
}

private fun snapToStep(value: Float, spec: MixParamSpec): Float {
    if (spec.step <= 0f) return value
    val steps = ((value - spec.min) / spec.step).roundToInt()
    return (spec.min + steps * spec.step).coerceIn(spec.min, spec.max)
}

private fun Float.toParamString(): String {
    val rounded = (this * 1000f).roundToInt() / 1000f
    return if (rounded % 1f == 0f) rounded.roundToInt().toString() else rounded.toString()
}

private fun formatParam(value: Float, spec: MixParamSpec, unit: String?): String =
    when (spec.display) {
        MixParamDisplay.NUMBER -> {
            val number = value.roundToInt().toString()
            if (unit != null) "$number $unit" else number
        }
        MixParamDisplay.PERCENT -> "${(value * 100f).roundToInt()}%"
        MixParamDisplay.MULTIPLIER -> {
            val rounded = (value * 10f).roundToInt() / 10f
            if (rounded % 1f == 0f) "x${rounded.roundToInt()}" else "x$rounded"
        }
    }

// ------------------------------------------------------------------- preview

@Composable
private fun PreviewCard(tracks: List<TrackEntity>) {
    FoamCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(FoamDimens.paddingMedium)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            BasicText(
                text = stringResource(R.string.mixes_preview),
                style = FoamTheme.typography.itemTitle
            )
            Spacer(modifier = Modifier.height(2.dp))
            BasicText(
                text = stringResource(R.string.mixes_preview_desc),
                style = FoamTheme.typography.body
            )
            Spacer(modifier = Modifier.height(FoamDimens.spacingMedium))
            if (tracks.isEmpty()) {
                BasicText(
                    text = stringResource(R.string.mixes_preview_empty),
                    style = FoamTheme.typography.caption
                )
            } else {
                tracks.forEachIndexed { index, track ->
                    PreviewTrackRow(position = index + 1, track = track)
                }
            }
        }
    }
}

@Composable
private fun PreviewTrackRow(position: Int, track: TrackEntity) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = FoamDimens.spacingTiny),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BasicText(
            text = position.toString(),
            style = FoamTheme.typography.caption,
            modifier = Modifier.width(24.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            BasicText(
                text = track.title,
                style = FoamTheme.typography.body.copy(color = FoamTheme.colors.textPrimary),
                maxLines = 1
            )
            BasicText(
                text = track.artist,
                style = FoamTheme.typography.caption,
                maxLines = 1
            )
        }
    }
}

// --------------------------------------------------------------------- modals

@Composable
private fun MixPickerModal(
    visible: Boolean,
    currentId: String,
    customMixes: List<Mix>,
    untitled: String,
    onSelect: (String) -> Unit,
    onDelete: (String) -> Unit,
    onDismiss: () -> Unit
) {
    FoamBottomModal(visible = visible, onDismissRequest = onDismiss) {
        Column(modifier = Modifier.fillMaxWidth()) {
            BasicText(
                text = stringResource(R.string.settings_mixes),
                style = FoamTheme.typography.titleMedium.copy(textAlign = TextAlign.Center),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(FoamDimens.spacingSmall))

            // Flat list: presets first, then the user's custom mixes.
            MixPresets.all().forEach { preset ->
                PickerRow(
                    label = preset.nameRes?.let { stringResource(it) } ?: preset.name,
                    selected = preset.id == currentId,
                    onClick = { onSelect(preset.id) }
                )
            }

            customMixes.forEach { custom ->
                PickerRow(
                    label = custom.name.ifBlank { untitled },
                    selected = custom.id == currentId,
                    onClick = { onSelect(custom.id) },
                    onDelete = { onDelete(custom.id) }
                )
            }
        }
    }
}

@Composable
private fun PickerRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    onDelete: (() -> Unit)? = null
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
    ) {
        // The label (plus a spacer reserving room for the delete button)
        // drives the row height, so the delete affordance never makes a
        // "my mixes" row thicker than a preset row.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = FoamDimens.spacingMedium,
                    end = FoamDimens.spacingSmall,
                    top = FoamDimens.paddingMedium,
                    bottom = FoamDimens.paddingMedium
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BasicText(
                text = label,
                style = FoamTheme.typography.body.copy(
                    color = FoamTheme.colors.textPrimary,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                ),
                modifier = Modifier.weight(1f)
            )
            if (onDelete != null) {
                Spacer(modifier = Modifier.width(40.dp))
            }
        }

        if (onDelete != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = FoamDimens.spacingSmall)
                    .size(40.dp)
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = ripple(color = FoamTheme.colors.textPrimary),
                        onClick = onDelete
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = stringResource(R.string.delete),
                    tint = FoamTheme.colors.textSecondary,
                    modifier = Modifier.size(FoamDimens.iconMedium)
                )
            }
        }
    }
}

@Composable
private fun MixDeleteConfirmModal(
    name: String?,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    // Keep the name while the sheet slides away after a confirm or dismissal.
    var lastShown by remember { mutableStateOf<String?>(null) }
    SideEffect {
        if (name != null) lastShown = name
    }
    val display = name ?: lastShown

    FoamBottomModal(visible = name != null, onDismissRequest = onDismiss) {
        if (display != null) {
            Column(verticalArrangement = Arrangement.spacedBy(FoamDimens.spacingSmall)) {
                BasicText(
                    text = stringResource(R.string.mixes_delete_title, display),
                    style = FoamTheme.typography.titleMedium,
                    modifier = Modifier.padding(
                        horizontal = FoamDimens.paddingSmall,
                        vertical = FoamDimens.spacingTiny
                    )
                )
                ModalButton(
                    label = stringResource(R.string.delete),
                    filled = true,
                    onClick = onConfirm
                )
                ModalButton(
                    label = stringResource(R.string.cancel),
                    filled = false,
                    onClick = onDismiss
                )
            }
        }
    }
}

private class RegistryEntry(
    val type: String,
    val label: String,
    val description: String,
    val onSelect: () -> Unit
)

@Composable
private fun RegistryPickerModal(
    visible: Boolean,
    title: String,
    entries: List<RegistryEntry>,
    onDismiss: () -> Unit
) {
    FoamBottomModal(visible = visible, onDismissRequest = onDismiss) {
        Column(modifier = Modifier.fillMaxWidth()) {
            BasicText(
                text = title,
                style = FoamTheme.typography.titleMedium.copy(textAlign = TextAlign.Center),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(FoamDimens.spacingSmall))
            entries.forEach { entry ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(FoamDimens.cornerRadiusSmall))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = ripple(color = FoamTheme.colors.textPrimary),
                            onClick = {
                                entry.onSelect()
                                onDismiss()
                            }
                        )
                        .padding(
                            horizontal = FoamDimens.spacingMedium,
                            vertical = FoamDimens.paddingMedium
                        ),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    BasicText(
                        text = entry.label,
                        style = FoamTheme.typography.itemTitle
                    )
                    BasicText(
                        text = entry.description,
                        style = FoamTheme.typography.body
                    )
                }
            }
        }
    }
}
