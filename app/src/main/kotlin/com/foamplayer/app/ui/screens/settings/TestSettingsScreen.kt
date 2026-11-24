package com.foamplayer.app.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BubbleChart
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.isSpecified
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.foamplayer.app.R
import com.foamplayer.app.ui.components.FoamCard
import com.foamplayer.app.ui.components.FoamSliderItem
import com.foamplayer.app.ui.components.FoamSwitchItem
import com.foamplayer.app.ui.modals.FoamBottomModal
import com.foamplayer.app.ui.modals.ModalButton
import com.foamplayer.app.ui.navigation.LocalBottomBarClearance
import com.foamplayer.app.ui.navigation.LocalNavBarBackdrop
import com.foamplayer.app.ui.navigation.LocalNavBarShader
import com.foamplayer.app.ui.navigation.NavBarBackdropWorlds
import com.foamplayer.app.ui.navigation.drawContentCaptured
import com.foamplayer.app.ui.navigation.drawShaderSurface
import com.foamplayer.app.ui.theme.FoamTheme
import com.foamplayer.app.ui.theme.FoamDimens
import com.foamplayer.app.ui.theme.LocalAccentTintState
import com.foamplayer.app.ui.theme.SurfaceVariantAccentTint
import com.foamplayer.squig.SquigDatabase
import com.foamplayer.squig.SquigLink
import com.foamplayer.squig.SquigSite
import kotlinx.coroutines.launch

/**
 * Developer screen, compiled in only with debug builds (BuildConfig.DEBUG):
 * the UI component demos, plus a developer-tools section with helpers for
 * re-testing the first-run flow and for generating or clearing listening
 * data. In release builds, neither this screen nor its settings entry is
 * compiled into the app.
 */
@Composable
fun TestSettingsScreen(
    onBack: () -> Unit,
    onOnboardingReset: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    var switchState by remember { mutableStateOf(false) }
    var sliderValue by remember { mutableFloatStateOf(0.5f) }
    var snappedSliderValue by remember { mutableFloatStateOf(0.5f) }

    // Auto EQ (squig.link) demo: live sites() and database() fetches.
    val scope = rememberCoroutineScope()
    var autoEqSites by remember { mutableStateOf<List<SquigSite>>(emptyList()) }
    var autoEqDatabase by remember { mutableStateOf<SquigDatabase?>(null) }
    var autoEqError by remember { mutableStateOf<String?>(null) }
    var autoEqLoading by remember { mutableStateOf(false) }

    // Destructive action awaiting its confirmation sheet (null = none).
    var confirmAction by remember { mutableStateOf<DevAction?>(null) }

    SettingsPage(
        title = stringResource(R.string.test_components),
        onBack = onBack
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
            // ------------------------------------------------ developer tools
            item {
                BasicText(
                    text = stringResource(R.string.dev_tools_section),
                    style = FoamTheme.typography.titleMedium
                )
                Spacer(modifier = Modifier.height(FoamDimens.spacingMedium))
            }

            item {
                FoamCard(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(FoamDimens.paddingMedium)
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        ModalButton(
                            label = stringResource(R.string.dev_reset_onboarding),
                            filled = false,
                            onClick = { confirmAction = DevAction.RESET_ONBOARDING }
                        )
                        Spacer(modifier = Modifier.height(FoamDimens.spacingSmall))
                        ModalButton(
                            label = stringResource(R.string.dev_clear_song_stats),
                            filled = false,
                            onClick = { confirmAction = DevAction.CLEAR_SONG_STATS }
                        )
                        Spacer(modifier = Modifier.height(FoamDimens.spacingSmall))
                        ModalButton(
                            label = stringResource(R.string.dev_generate_random_data),
                            filled = false,
                            onClick = { confirmAction = DevAction.GENERATE_RANDOM_DATA }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(FoamDimens.spacingLarge))
            }

            // ------------------------------------------------ component demos
            item {
                BasicText(text = stringResource(R.string.switches), style = FoamTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(FoamDimens.spacingMedium))
                FoamCard(modifier = Modifier.fillMaxWidth()) {
                    FoamSwitchItem(
                        title = stringResource(R.string.test_switch),
                        description = stringResource(R.string.test_switch_desc),
                        checked = switchState,
                        onCheckedChange = { switchState = it }
                    )
                }
                Spacer(modifier = Modifier.height(FoamDimens.spacingLarge))
            }

            item {
                BasicText(text = stringResource(R.string.sliders), style = FoamTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(FoamDimens.spacingMedium))

                FoamCard(modifier = Modifier.fillMaxWidth()) {
                    Column {
                        FoamSliderItem(
                            title = stringResource(R.string.test_slider_continuous),
                            value = sliderValue,
                            onValueChange = { sliderValue = it },
                            valueDisplay = "${(sliderValue * 100).toInt()}%"
                        )
                        SettingsSectionDivider()
                        FoamSliderItem(
                            title = stringResource(R.string.test_slider_snapped),
                            value = snappedSliderValue,
                            onValueChange = { snappedSliderValue = it },
                            steps = 4,
                            valueDisplay = stringResource(R.string.test_slider_step, (snappedSliderValue * 5).toInt()),
                            minMaxDisplay = "0" to "5"
                        )
                    }
                }
                Spacer(modifier = Modifier.height(FoamDimens.spacingLarge))
            }

            // Auto EQ
            item {
                BasicText(text = stringResource(R.string.test_autoeq), style = FoamTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(FoamDimens.spacingMedium))

                FoamCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(FoamDimens.paddingMedium)) {
                        autoEqError?.let { error ->
                            BasicText(
                                text = error,
                                style = FoamTheme.typography.caption
                            )
                            Spacer(modifier = Modifier.height(FoamDimens.spacingSmall))
                        }

                        if (autoEqSites.isEmpty()) {
                            ModalButton(
                                label = stringResource(R.string.test_autoeq_load_sites),
                                filled = !autoEqLoading,
                                onClick = {
                                    if (!autoEqLoading) {
                                        autoEqLoading = true
                                        scope.launch {
                                            runCatching { SquigLink.sites() }
                                                .onSuccess { sites -> autoEqSites = sites }
                                                .onFailure { error -> autoEqError = error.message }
                                            autoEqLoading = false
                                        }
                                    }
                                }
                            )
                        } else {
                            BasicText(
                                text = stringResource(R.string.test_autoeq_site_count, autoEqSites.size),
                                style = FoamTheme.typography.body
                            )
                            Spacer(modifier = Modifier.height(FoamDimens.spacingSmall))
                            autoEqSites.take(6).forEach { site ->
                                BasicText(
                                    text = "${site.name} · ${site.dbs.joinToString { it.type }}",
                                    style = FoamTheme.typography.caption
                                )
                            }
                            if (autoEqSites.size > 6) {
                                BasicText(text = "…", style = FoamTheme.typography.caption)
                            }
                            Spacer(modifier = Modifier.height(FoamDimens.spacingMedium))

                            val database = autoEqDatabase
                            if (database == null) {
                                ModalButton(
                                    label = stringResource(R.string.test_autoeq_load_database),
                                    filled = true,
                                    onClick = {
                                        val first = autoEqSites.firstOrNull() ?: return@ModalButton
                                        val firstDb = first.dbs.firstOrNull() ?: return@ModalButton
                                        scope.launch {
                                            runCatching { SquigLink.database(first, firstDb) }
                                                .onSuccess { autoEqDatabase = it }
                                                .onFailure { error -> autoEqError = error.message }
                                        }
                                    }
                                )
                            } else {
                                BasicText(
                                    text = stringResource(
                                        R.string.test_autoeq_database_count,
                                        database.site.name,
                                        database.db.type,
                                        database.devices.size,
                                        database.targets.size
                                    ),
                                    style = FoamTheme.typography.body
                                )
                                Spacer(modifier = Modifier.height(FoamDimens.spacingSmall))
                                BasicText(
                                    text = database.dataUrl,
                                    style = FoamTheme.typography.caption
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(FoamDimens.spacingExtraLarge))
            }

            // Shader circle
            item {
                BasicText(
                    text = stringResource(R.string.test_shader_circle),
                    style = FoamTheme.typography.titleMedium
                )
                Spacer(modifier = Modifier.height(FoamDimens.spacingMedium))

                ShaderCircleDemo(modifier = Modifier.fillMaxWidth())
                Spacer(modifier = Modifier.height(FoamDimens.spacingLarge))
            }
        }
    }

    DevConfirmSheet(
        action = confirmAction,
        onDismiss = { confirmAction = null },
        onConfirm = { action ->
            confirmAction = null
            when (action) {
                // The onboarding lives on its own route: reset the flag, then
                // navigate there from a cleared back stack (the nav layer
                // closes the settings stack in the same navigation).
                DevAction.RESET_ONBOARDING -> {
                    viewModel.setOnboardingCompleted(false)
                    onOnboardingReset()
                }
                DevAction.CLEAR_SONG_STATS -> viewModel.clearAllSongStats()
                DevAction.GENERATE_RANDOM_DATA -> viewModel.generateRandomStats()
            }
        }
    )
}

private enum class DevAction { RESET_ONBOARDING, CLEAR_SONG_STATS, GENERATE_RANDOM_DATA }

/** Confirmation sheet for the developer tools' destructive actions. */
@Composable
private fun DevConfirmSheet(
    action: DevAction?,
    onDismiss: () -> Unit,
    onConfirm: (DevAction) -> Unit
) {
    FoamBottomModal(
        visible = action != null,
        onDismissRequest = onDismiss
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(FoamDimens.spacingSmall)) {
            BasicText(
                text = when (action) {
                    DevAction.RESET_ONBOARDING -> stringResource(R.string.dev_reset_onboarding_title)
                    DevAction.CLEAR_SONG_STATS -> stringResource(R.string.dev_clear_song_stats_title)
                    DevAction.GENERATE_RANDOM_DATA -> stringResource(R.string.dev_generate_random_data_title)
                    null -> ""
                },
                style = FoamTheme.typography.titleMedium,
                modifier = Modifier.padding(
                    horizontal = FoamDimens.paddingSmall,
                    vertical = FoamDimens.spacingTiny
                )
            )
            BasicText(
                text = when (action) {
                    DevAction.RESET_ONBOARDING -> stringResource(R.string.dev_reset_onboarding_message)
                    DevAction.CLEAR_SONG_STATS -> stringResource(R.string.dev_clear_song_stats_message)
                    DevAction.GENERATE_RANDOM_DATA -> stringResource(R.string.dev_generate_random_data_message)
                    null -> ""
                },
                style = FoamTheme.typography.body,
                modifier = Modifier.padding(horizontal = FoamDimens.paddingSmall)
            )
            ModalButton(
                label = stringResource(R.string.ok),
                filled = true,
                onClick = { action?.let(onConfirm) }
            )
            ModalButton(
                label = stringResource(R.string.cancel),
                filled = false,
                onClick = onDismiss
            )
        }
    }
}

/** Demo filler for the shader circle's square zone. */
private const val LoremIpsum =
    "Lorem ipsum dolor sit amet, consectetur adipiscing elit, sed do eiusmod tempor " +
            "incididunt ut labore et dolore magna aliqua. Ut enim ad minim veniam, quis nostrud " +
            "exercitation ullamco laboris nisi ut aliquip ex ea commodo consequat. Duis aute irure " +
            "dolor in reprehenderit in voluptate velit esse cillum dolore eu fugiat nulla pariatur. " +
            "Excepteur sint occaecat cupidatat non proident, sunt in culpa qui officia deserunt " +
            "mollit anim id est laborum. Sed ut perspiciatis unde omnis iste natus error sit " +
            "voluptatem accusantium doloremque laudantium, totam rem aperiam, eaque ipsa quae ab " +
            "illo inventore veritatis et quasi architecto beatae vitae dicta sunt explicabo. Nemo " +
            "enim ipsam voluptatem quia voluptas sit aspernatur aut odit aut fugit, sed quia " +
            "consequuntur magni dolores eos qui ratione voluptatem sequi nesciunt. Neque porro " +
            "quisquam est, qui dolorem ipsum quia dolor sit amet, consectetur, adipisci velit."

/** Scale applied to the lorem text's titleMedium font size and line height. */
private const val LoremTextScale = 0.85f

/** The shader circle's size, as a fraction of the demo's square. */
private const val ShaderCircleSizeFraction = 0.8f

/**
 * The circle size the shader is meant to be rendered at, as a fraction of the
 * square: the circle is drawn at [ShaderCircleSizeFraction] but must look like
 * this smaller circle, zoomed in.
 */
private const val ShaderCircleReferenceFraction = 0.3f

/**
 * Zoom applied to the shader circle: the shader is drawn on a surface this many
 * times smaller, then scaled up, so the circle looks like the reference circle
 * zoomed in rather than a bigger circle.
 */
private const val ShaderCircleZoom = ShaderCircleSizeFraction / ShaderCircleReferenceFraction

/**
 * The shader-circle demo: a square zone (full width, square height) filled
 * with lorem ipsum, with a circle in its middle rendering through the current
 * navbar shader — the bubble look — and a soap-bubbles icon in its middle. With no
 * shader plugin selected (or below Android 13) the circle renders the solid
 * look.
 *
 * The glass reads what is behind the circle from the lorem text's own
 * recording, not from the app's screens layer: this demo is part of the
 * screen content the screens layer is recording, so sampling that layer here
 * would draw a layer into its own recording — a display-list cycle. The text
 * records itself first (it draws before the circle in this Box) and the glass
 * reads the app's base and backdrop layers — recorded in an earlier pass —
 * plus that recording.
 */
@Composable
private fun ShaderCircleDemo(modifier: Modifier = Modifier) {
    val shaderState = LocalNavBarShader.current
    val appWorlds = LocalNavBarBackdrop.current
    val shaderActive = shaderState != null && appWorlds != null &&
            shaderState.canRenderSurfaceShader

    // titleMedium, justified, scaled down a bit (font size and line height).
    val loremStyle = FoamTheme.typography.titleMedium.let { base ->
        base.copy(
            textAlign = TextAlign.Justify,
            fontSize = if (base.fontSize.isSpecified) base.fontSize * LoremTextScale else base.fontSize,
            lineHeight = if (base.lineHeight.isSpecified) base.lineHeight * LoremTextScale else base.lineHeight
        )
    }

    // The lorem text's recording — the chrome sample the circle's glass reads.
    val textSnapshot = rememberGraphicsLayer()
    var textOrigin by remember { mutableStateOf(Offset.Zero) }
    // The worlds the glass reads: the app's base and backdrop layers with the
    // text's recording as the screens world.
    val glassWorlds = remember(appWorlds, textSnapshot) {
        appWorlds?.let {
            NavBarBackdropWorlds(it.baseLayer, it.backdropLayer, textSnapshot)
        }
    }

    Box(modifier = modifier.fillMaxWidth().aspectRatio(1f)) {
        BasicText(
            text = LoremIpsum,
            style = loremStyle,
            modifier = Modifier
                .fillMaxSize()
                .padding(FoamDimens.paddingMedium)
                .onGloballyPositioned { textOrigin = it.positionInRoot() }
                .drawWithContent {
                    // With the shader look on, record the text for the glass
                    // circle (drawn after this in the same Box) and show the
                    // recording; without it, draw as usual.
                    drawContentCaptured(textSnapshot, shaderActive)
                }
        )
        ShaderBubbleCircle(
            worlds = glassWorlds,
            screensOrigin = textOrigin,
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxSize(ShaderCircleSizeFraction)
        )
    }
}

/**
 * The circle at 0.8 of the square's size, drawn through the current navbar shader
 * (the same backdrop composite the navbar bubble samples, masked to a circle
 * via its fully rounded radius) with a soap-bubbles icon in its middle. The solid
 * look is the fallback while no shader plugin is active.
 */
@Composable
private fun ShaderBubbleCircle(
    worlds: NavBarBackdropWorlds?,
    screensOrigin: Offset,
    modifier: Modifier = Modifier
) {
    var rootPosition by remember { mutableStateOf(Offset.Zero) }

    val shaderState = LocalNavBarShader.current
    val appWorlds = LocalNavBarBackdrop.current
    // The shader contract's surface color: the app's surfaceVariant, not
    // tinted (read in composition; drawBehind is not composable).
    val shaderSurfaceColor = FoamTheme.colors.surfaceVariant
    // The recorded chrome composite's base: the plain theme background.
    val compositeBase = FoamTheme.colors.background
    val accentTint = LocalAccentTintState.current
    val shaderSurfaceLayer = rememberGraphicsLayer()

    Box(
        modifier = modifier
            .onGloballyPositioned { rootPosition = it.positionInRoot() }
            .drawBehind {
                if (shaderState != null && worlds != null && appWorlds != null &&
                    shaderState.canRenderSurfaceShader
                ) {
                    // Plugin look: the glass composites what's behind the
                    // circle and replaces the solid surface entirely. Fully
                    // rounded corners mask the circle — the bubble's radius.
                    worlds.backdropOrigin = appWorlds.backdropOrigin
                    worlds.screensOrigin = screensOrigin

                    // Zoom look: the shader is drawn on a surface `zoom` times
                    // smaller (so its edge, refraction and blur behave as on a
                    // small bubble), then the result is scaled up around the
                    // circle's center to fill the real circle.
                    val zoom = ShaderCircleZoom
                    val smallW = size.width / zoom
                    val smallH = size.height / zoom

                    withTransform({
                        scale(scaleX = zoom, scaleY = zoom, pivot = center)
                    }) {
                        drawShaderSurface(
                            worlds = worlds,
                            shaderState = shaderState,
                            surfaceLayer = shaderSurfaceLayer,
                            localLeft = (size.width - smallW) / 2f,
                            localTop = (size.height - smallH) / 2f,
                            width = smallW,
                            height = smallH,
                            radiusPx = minOf(smallW, smallH) / 2f,
                            blurPx = shaderState.pipelineBlurPx(shaderState.surfaceShader),
                            alpha = 1f,
                            rootCropOffset = rootPosition,
                            accentColor = accentTint.color,
                            surfaceColor = shaderSurfaceColor,
                            compositeBaseColor = compositeBase
                        )
                    }
                } else {
                    // Default solid look; also the shader look's fallback
                    // before the geometry is measured.
                    drawCircle(
                        color = accentTint.resolve(
                            shaderSurfaceColor,
                            SurfaceVariantAccentTint
                        )
                    )
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Rounded.BubbleChart,
            contentDescription = null,
            tint = FoamTheme.colors.textPrimary,
            modifier = Modifier.fillMaxSize(0.7f)
        )
    }
}