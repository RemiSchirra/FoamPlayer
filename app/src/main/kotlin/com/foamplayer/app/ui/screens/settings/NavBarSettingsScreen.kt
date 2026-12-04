package com.foamplayer.app.ui.screens.settings

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.Icon
import androidx.compose.material.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.foamplayer.app.R
import com.foamplayer.app.constants.NavBarItem
import com.foamplayer.app.constants.NavigationBarMode
import com.foamplayer.app.data.settings.DEFAULT_NAVBAR_PLUGIN_ID
import com.foamplayer.app.data.settings.FoamIconStyle
import com.foamplayer.app.ui.components.FoamCard
import com.foamplayer.app.ui.components.FoamEnumItem
import com.foamplayer.app.ui.components.FoamSliderStateItem
import com.foamplayer.app.ui.components.FoamSwitch
import com.foamplayer.app.ui.components.FoamSwitchItem
import com.foamplayer.app.ui.iconpacks.FoamIconPackRegistry
import com.foamplayer.app.ui.screens.queue.DragDropListState
import com.foamplayer.app.ui.screens.queue.rememberDragDropListState
import com.foamplayer.app.ui.theme.FoamDimens
import com.foamplayer.app.ui.navigation.LocalBottomBarClearance
import com.foamplayer.app.ui.theme.FoamTheme
import com.foamplayer.app.ui.theme.LocalNavBarRoundingPreview
import com.foamplayer.app.ui.theme.foamSurfaceBlend
import com.foamplayer.plugins.PluginKind
import kotlin.math.roundToInt

/** Which of the two bars a drag gesture belongs to. */
private enum class NavBarSection { PRIMARY, SECONDARY }

/** One entry of the navbar shader picker: the default solid look or a plugin. */
private data class NavBarPluginOption(val id: String, val label: String)

/*
 * LazyColumn layout (kept in sync with the items built below):
 *   0      – mode enum item
 *   1      – appearance item (transparent-when-player-open + the dynamic
 *            icons switch with its revealed variant pickers)
 *   2      – "Main bar" section header
 *   3..9   – main bar items (6 screen items + the MORE toggle marker)
 *   10     – "Second bar" section header
 *   11..16 – second bar items (6: the screen items + Stats)
 *   17     – bottom spacer
 */
private const val PRIMARY_SECTION_START = 3
private const val SECONDARY_SECTION_START = 11
private val PRIMARY_SECTION_RANGE = PRIMARY_SECTION_START until SECONDARY_SECTION_START - 1
private val SECONDARY_SECTION_RANGE = SECONDARY_SECTION_START until SECONDARY_SECTION_START + 6

@Composable
fun NavBarSettingsScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val settings by viewModel.settings.collectAsState()
    val plugins by viewModel.plugins.collectAsState()
    val lazyListState = rememberLazyListState()

    // Live preview: the attached bar follows the slider in real time; the
    // setting itself commits on release (see MiniPlayerRoundingPreviewState).
    val navBarRoundingPreview = LocalNavBarRoundingPreview.current
    DisposableEffect(Unit) {
        onDispose { navBarRoundingPreview.clear() }
    }

    // Installed navbar shader plugins, plus the built-in solid "Default" look.
    val navbarPluginOptions = listOf(
        NavBarPluginOption(DEFAULT_NAVBAR_PLUGIN_ID, stringResource(R.string.navbar_plugin_default))
    ) + plugins
        .filter { it.kind == PluginKind.NAVBAR && it.enabled }
        .map { NavBarPluginOption(it.namespace, it.manifest.name) }
    val selectedNavbarPluginOption = navbarPluginOptions.firstOrNull {
        it.id == settings.navbarPlugin
    } ?: navbarPluginOptions.first()

    var displayedPrimaryOrder by remember { mutableStateOf(settings.navBarPrimaryOrder) }
    var displayedSecondaryOrder by remember { mutableStateOf(settings.navBarSecondaryOrder) }
    var draggedSection by remember { mutableStateOf<NavBarSection?>(null) }

    // Placement animations are enabled only once the user starts dragging. Until
    // then, the order swap from the default value to the loaded settings (and any
    // later external sync) must not animate when the screen opens.
    var animatePlacement by remember { mutableStateOf(false) }

    // Transitions stay off until the user first toggles the dynamic-icons
    // switch, so the revealed variant pickers never animate on entry (the
    // settings convention).
    var animateChanges by remember { mutableStateOf(false) }

    // Same convention for the mode enum: the corner-radius slider's
    // expand/shrink stays off until the user picks a bar mode.
    var animateModeChanges by remember { mutableStateOf(false) }

    LaunchedEffect(settings.navBarPrimaryOrder) {
        if (draggedSection != NavBarSection.PRIMARY) {
            displayedPrimaryOrder = settings.navBarPrimaryOrder
        }
    }

    LaunchedEffect(settings.navBarSecondaryOrder) {
        if (draggedSection != NavBarSection.SECONDARY) {
            displayedSecondaryOrder = settings.navBarSecondaryOrder
        }
    }

    val dragDropListState = rememberDragDropListState(
        lazyListState = lazyListState,
        canMove = { from, to ->
            (from in PRIMARY_SECTION_RANGE && to in PRIMARY_SECTION_RANGE) ||
                    (from in SECONDARY_SECTION_RANGE && to in SECONDARY_SECTION_RANGE)
        },
        onMove = { from, to ->
            when {
                from in PRIMARY_SECTION_RANGE && to in PRIMARY_SECTION_RANGE -> {
                    val fromIdx = from - PRIMARY_SECTION_START
                    val toIdx = to - PRIMARY_SECTION_START
                    displayedPrimaryOrder = displayedPrimaryOrder.toMutableList().apply {
                        add(toIdx, removeAt(fromIdx))
                    }
                }
                from in SECONDARY_SECTION_RANGE && to in SECONDARY_SECTION_RANGE -> {
                    val fromIdx = from - SECONDARY_SECTION_START
                    val toIdx = to - SECONDARY_SECTION_START
                    displayedSecondaryOrder = displayedSecondaryOrder.toMutableList().apply {
                        add(toIdx, removeAt(fromIdx))
                    }
                }
            }
        }
    )

    fun persistDraggedOrder() {
        when (draggedSection) {
            NavBarSection.PRIMARY -> viewModel.setNavBarPrimaryOrder(displayedPrimaryOrder)
            NavBarSection.SECONDARY -> viewModel.setNavBarSecondaryOrder(displayedSecondaryOrder)
            null -> {}
        }
    }

    SettingsPage(
        title = stringResource(R.string.navigation_bar),
        onBack = onBack
    ) {
        LazyColumn(
            state = lazyListState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = SettingsHeaderZoneHeight,
                bottom = LocalBottomBarClearance.current
            )
        ) {
            item {
                FoamEnumItem(
                    title = stringResource(R.string.navbar_mode),
                    options = NavigationBarMode.entries.toTypedArray(),
                    selectedOption = settings.navigationBarMode,
                    onOptionSelected = {
                        animateModeChanges = true
                        viewModel.setNavigationBarMode(it)
                    },
                    getLabel = { mode ->
                        when (mode) {
                            NavigationBarMode.DOCKED -> stringResource(R.string.navbar_mode_docked)
                            NavigationBarMode.FLOATING -> stringResource(R.string.navbar_mode_floating)
                            NavigationBarMode.ATTACHED -> stringResource(R.string.navbar_mode_attached)
                        }
                    }
                )
                Spacer(modifier = Modifier.height(FoamDimens.spacingLarge))
                FoamEnumItem(
                    title = stringResource(R.string.navbar_plugin),
                    options = navbarPluginOptions,
                    selectedOption = selectedNavbarPluginOption,
                    onOptionSelected = { viewModel.setNavBarPlugin(it.id) },
                    getLabel = { it.label }
                )
                Spacer(modifier = Modifier.height(FoamDimens.spacingLarge))
            }

            item {
                Column(modifier = Modifier.padding(horizontal = FoamDimens.paddingMedium)) {
                    SettingsSectionTitle(text = stringResource(R.string.appearance))
                    Spacer(modifier = Modifier.height(FoamDimens.spacingMedium))
                    FoamCard(modifier = Modifier.fillMaxWidth()) {
                        Column {
                            FoamSwitchItem(
                                title = stringResource(R.string.transparent_when_player_open),
                                checked = settings.navBarTransparentWhenPlayerOpen,
                                onCheckedChange = { viewModel.setNavBarTransparentWhenPlayerOpen(it) }
                            )
                            SettingsSectionDivider()
                            FoamSwitchItem(
                                title = stringResource(R.string.bubble_mode),
                                checked = settings.navBarBubbleMode,
                                onCheckedChange = { viewModel.setNavBarBubbleMode(it) },
                                verticalPadding = FoamDimens.spacingTiny
                            )
                            SettingsSectionDivider()
                            FoamSwitchItem(
                                title = stringResource(R.string.dynamic_icons),
                                checked = settings.dynamicNavIcons,
                                onCheckedChange = {
                                    animateChanges = true
                                    viewModel.setDynamicNavIcons(it)
                                },
                                verticalPadding = FoamDimens.spacingTiny
                            )
                            // The revealed pickers ride the settings expand/shrink
                            // + fade; the spacer lives inside so its height animates
                            // too (see BackgroundSettingsScreen).
                            SettingsExpandVisibility(
                                visible = settings.dynamicNavIcons,
                                animate = animateChanges
                            ) {
                                Column(
                                    modifier = Modifier.padding(
                                        top = FoamDimens.spacingSmall,
                                        start = FoamDimens.spacingStandard,
                                        end = FoamDimens.spacingStandard,
                                        bottom = FoamDimens.spacingStandard
                                    )
                                ) {
                                    // Only the variants the selected pack actually
                                    // draws -- the navbar renders its icons.
                                    val availableVariants =
                                        FoamIconPackRegistry.byId(settings.iconPackId).variants
                                    NavbarVariantPills(
                                        title = stringResource(R.string.nav_icon_active_variant),
                                        variants = availableVariants,
                                        selectedVariant = settings.navIconActiveVariant,
                                        onVariantSelected = viewModel::setNavIconActiveVariant
                                    )
                                    Spacer(modifier = Modifier.height(FoamDimens.spacingMedium))
                                    NavbarVariantPills(
                                        title = stringResource(R.string.nav_icon_inactive_variant),
                                        variants = availableVariants,
                                        selectedVariant = settings.navIconInactiveVariant,
                                        onVariantSelected = viewModel::setNavIconInactiveVariant
                                    )
                                }
                            }
                            // The attached bar's corner radius rides the mode
                            // change's expand/shrink + fade; the divider lives
                            // inside so it animates with the slider (the
                            // settings convention).
                            SettingsExpandVisibility(
                                visible = settings.navigationBarMode == NavigationBarMode.ATTACHED,
                                animate = animateModeChanges
                            ) {
                                Column {
                                    SettingsSectionDivider()
                                    FoamSliderStateItem(
                                        title = stringResource(R.string.navbar_corner_radius),
                                        initialValue = settings.navBarRounding.toFloat(),
                                        onValueChangeFinished = {
                                            viewModel.setNavBarRounding(it.roundToInt())
                                        },
                                        onValueChange = {
                                            navBarRoundingPreview.navBarRounding = it.roundToInt()
                                        },
                                        steps = 9,
                                        valueRange = 0f..100f,
                                        formatValue = { "${it.roundToInt()}%" },
                                        minMaxDisplay = stringResource(R.string.square) to
                                                stringResource(R.string.round)
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(FoamDimens.spacingLarge))
            }

            item(key = "header_primary") {
                NavBarSectionHeader(
                    title = stringResource(R.string.navbar_main_bar),
                    description = stringResource(R.string.navbar_main_bar_desc)
                )
            }

            itemsIndexed(
                items = displayedPrimaryOrder,
                key = { _, item -> "primary_${item.name}" }
            ) { index, item ->
                NavBarDraggableItem(
                    item = item,
                    section = NavBarSection.PRIMARY,
                    lazyColumnIndex = index + PRIMARY_SECTION_START,
                    // The MORE marker has no switch: it is visible exactly while the
                    // second bar is non-empty, so mirror that state here.
                    isEnabled = if (item == NavBarItem.MORE) {
                        settings.secondaryNavBarItems.isNotEmpty()
                    } else {
                        item in settings.navBarPrimaryEnabled
                    },
                    onEnabledChange = { viewModel.setNavBarPrimaryItemEnabled(item, it) },
                    lazyListState = lazyListState,
                    dragDropListState = dragDropListState,
                    animatePlacement = animatePlacement,
                    onDragStart = {
                        animatePlacement = true
                        draggedSection = it
                    },
                    onDragEnd = {
                        dragDropListState.onDragEnd()
                        persistDraggedOrder()
                        draggedSection = null
                    },
                    onDragCancel = {
                        dragDropListState.onDragCancel()
                        displayedPrimaryOrder = settings.navBarPrimaryOrder
                        displayedSecondaryOrder = settings.navBarSecondaryOrder
                        draggedSection = null
                    }
                )
            }

            item(key = "header_secondary") {
                NavBarSectionHeader(
                    title = stringResource(R.string.navbar_second_bar),
                    description = stringResource(R.string.navbar_second_bar_desc)
                )
            }

            itemsIndexed(
                items = displayedSecondaryOrder,
                key = { _, item -> "secondary_${item.name}" }
            ) { index, item ->
                NavBarDraggableItem(
                    item = item,
                    section = NavBarSection.SECONDARY,
                    lazyColumnIndex = index + SECONDARY_SECTION_START,
                    isEnabled = item in settings.navBarSecondaryEnabled,
                    onEnabledChange = { viewModel.setNavBarSecondaryItemEnabled(item, it) },
                    lazyListState = lazyListState,
                    dragDropListState = dragDropListState,
                    animatePlacement = animatePlacement,
                    onDragStart = {
                        animatePlacement = true
                        draggedSection = it
                    },
                    onDragEnd = {
                        dragDropListState.onDragEnd()
                        persistDraggedOrder()
                        draggedSection = null
                    },
                    onDragCancel = {
                        dragDropListState.onDragCancel()
                        displayedPrimaryOrder = settings.navBarPrimaryOrder
                        displayedSecondaryOrder = settings.navBarSecondaryOrder
                        draggedSection = null
                    }
                )
            }

            item {
                Spacer(modifier = Modifier.height(FoamDimens.spacingExtraLarge))
            }
        }
    }
}

@Composable
private fun NavBarSectionHeader(
    title: String,
    description: String,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.padding(horizontal = FoamDimens.paddingMedium)) {
        SettingsSectionTitle(text = title)
        Spacer(modifier = Modifier.height(FoamDimens.spacingTiny))
        BasicText(
            text = description,
            style = FoamTheme.typography.body
        )
    }
    Spacer(modifier = Modifier.height(FoamDimens.spacingStandard))
}

/**
 * One reorderable entry of a nav-bar settings list. Must be called from inside a
 * [LazyColumn] item scope ([LazyItemScope]) so the item can animate while reordering.
 */
@Composable
private fun LazyItemScope.NavBarDraggableItem(
    item: NavBarItem,
    section: NavBarSection,
    lazyColumnIndex: Int,
    isEnabled: Boolean,
    onEnabledChange: (Boolean) -> Unit,
    lazyListState: LazyListState,
    dragDropListState: DragDropListState,
    animatePlacement: Boolean,
    onDragStart: (NavBarSection) -> Unit,
    onDragEnd: () -> Unit,
    onDragCancel: () -> Unit
) {
    val isDragging = dragDropListState.isItemDragging(lazyColumnIndex)
    val currentIndex = rememberUpdatedState(lazyColumnIndex)
    val dragKey = "${section.name}_${item.name}"

    val elevation by animateDpAsState(if (isDragging) 8.dp else 0.dp, label = "navBarItemElevation")

    val dragHandleModifier = Modifier.pointerInput(dragKey) {
        detectDragGestures(
            onDragStart = {
                onDragStart(section)
                dragDropListState.onDragStart(currentIndex.value)
            },
            onDrag = { change, dragAmount ->
                change.consume()
                dragDropListState.onDrag(dragAmount)
            },
            onDragEnd = onDragEnd,
            onDragCancel = onDragCancel
        )
    }

    Column(
        modifier = Modifier
            .padding(horizontal = FoamDimens.paddingMedium)
            .let { if (isDragging || !animatePlacement) it else it.animateItem() }
            .zIndex(if (isDragging) 1f else 0f)
            .graphicsLayer {
                translationY = if (isDragging) {
                    val itemInfo = lazyListState.layoutInfo.visibleItemsInfo
                        .firstOrNull { it.index == currentIndex.value }
                    if (itemInfo != null) {
                        dragDropListState.draggingItemTop - itemInfo.offset
                    } else 0f
                } else {
                    0f
                }
                shadowElevation = elevation.toPx()
            }
    ) {
        NavBarSettingsItem(
            item = item,
            isEnabled = isEnabled,
            onEnabledChange = onEnabledChange,
            isDragging = isDragging,
            dragHandleModifier = dragHandleModifier
        )
        Spacer(modifier = Modifier.height(FoamDimens.spacingSmall))
    }
}

@Composable
private fun NavBarSettingsItem(
    item: NavBarItem,
    isEnabled: Boolean,
    onEnabledChange: (Boolean) -> Unit,
    isDragging: Boolean,
    dragHandleModifier: Modifier
) {
    // Drag feedback blends surface -> surfaceVariant as a float; the blend and
    // its accent tint are resolved in the draw pass (see [foamSurfaceBlend]),
    // so neither the drag animation nor an animating accent recomposes the row.
    val dragBlend by animateFloatAsState(
        targetValue = if (isDragging) 1f else 0f,
        label = "navBarItemDragBackgroundBlend"
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(FoamDimens.itemRounding))
            .foamSurfaceBlend(dragBlend)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                // Rows without a switch (MORE) otherwise collapse to the icon
                // height; keep every row as tall as the switch's touch target.
                .heightIn(min = 48.dp)
                .padding(horizontal = FoamDimens.spacingMedium),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = FoamTheme.icons.current.dragHandle,
                contentDescription = stringResource(R.string.reorder),
                modifier = dragHandleModifier.size(20.dp),
                tint = if (isEnabled) FoamTheme.colors.textSecondary else FoamTheme.colors.textSecondary.copy(alpha = 0.6f)
            )
            Spacer(modifier = Modifier.width(FoamDimens.spacingMedium))
            Icon(
                imageVector = when (item) {
                    NavBarItem.HOME -> FoamTheme.icons.current.home
                    NavBarItem.PLAYLISTS -> FoamTheme.icons.current.playlists
                    NavBarItem.SEARCH -> FoamTheme.icons.current.search
                    NavBarItem.STATS -> FoamTheme.icons.current.stats
                    NavBarItem.EQUALIZER -> FoamTheme.icons.current.equalizer
                    NavBarItem.SETTINGS -> FoamTheme.icons.current.settings
                    NavBarItem.MORE -> FoamTheme.icons.current.more
                },
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = if (isEnabled) FoamTheme.accentColor else FoamTheme.colors.textSecondary.copy(alpha = 0.6f)
            )
            Spacer(modifier = Modifier.width(FoamDimens.spacingMedium))
            BasicText(
                text = navBarItemLabel(item),
                style = FoamTheme.typography.body.copy(
                    fontWeight = FontWeight.Medium,
                    color = if (isEnabled) FoamTheme.colors.textPrimary else FoamTheme.colors.textSecondary.copy(alpha = 0.6f)
                ),
                modifier = Modifier.weight(1f)
            )
            // The MORE marker has no switch: it appears automatically while the
            // second bar is non-empty and disappears when it is empty.
            if (item != NavBarItem.MORE) {
                FoamSwitch(
                    checked = isEnabled,
                    onCheckedChange = onEnabledChange
                )
            }
        }
    }
}

@Composable
private fun navBarItemLabel(item: NavBarItem): String = when (item) {
    NavBarItem.HOME -> stringResource(R.string.home)
    NavBarItem.PLAYLISTS -> stringResource(R.string.playlists)
    NavBarItem.SEARCH -> stringResource(R.string.search)
    NavBarItem.STATS -> stringResource(R.string.statistics)
    NavBarItem.EQUALIZER -> stringResource(R.string.equalizer_dsp)
    NavBarItem.SETTINGS -> stringResource(R.string.settings)
    NavBarItem.MORE -> stringResource(R.string.navbar_item_more)
}

/**
 * One navbar variant picker: [title] over a row of [variants] pills, mirroring
 * the pack sections' pill row. Each pill previews the resolved icon set for
 * the variant (the play role), not any raw pack's.
 */
@Composable
internal fun NavbarVariantPills(
    title: String,
    variants: List<FoamIconStyle>,
    selectedVariant: FoamIconStyle,
    onVariantSelected: (FoamIconStyle) -> Unit
) {
    Column {
        BasicText(
            text = title,
            style = FoamTheme.typography.body
        )
        Spacer(modifier = Modifier.height(FoamDimens.spacingTiny))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(FoamDimens.spacingTiny)
        ) {
            variants.forEach { variant ->
                PackVariantPill(
                    variant = variant,
                    icon = FoamTheme.icons.setFor(variant).play,
                    isSelected = variant == selectedVariant,
                    onSelected = { onVariantSelected(variant) }
                )
            }
        }
    }
}

/** One variant pill: the pack's own sample play icon for [variant] over its label. */
@Composable
internal fun PackVariantPill(
    variant: FoamIconStyle,
    icon: ImageVector,
    isSelected: Boolean,
    onSelected: () -> Unit
) {
    val interactions = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(FoamDimens.cornerRadiusSmall))
            .background(
                if (isSelected) FoamTheme.accentColor
                else FoamTheme.tintedSurfaceVariant
            )
            .clickable(
                interactionSource = interactions,
                indication = ripple(color = FoamTheme.colors.textPrimary),
                onClick = onSelected
            )
            .padding(horizontal = FoamDimens.spacingSmall, vertical = FoamDimens.spacingTiny)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(FoamDimens.iconSmall),
                tint = if (isSelected) FoamTheme.tintedBackground else FoamTheme.colors.textPrimary
            )
            Spacer(modifier = Modifier.width(FoamDimens.spacingTiny))
            BasicText(
                text = variant.label,
                style = FoamTheme.typography.caption.copy(
                    color = if (isSelected) FoamTheme.tintedBackground else FoamTheme.colors.textPrimary,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                )
            )
        }
    }
}