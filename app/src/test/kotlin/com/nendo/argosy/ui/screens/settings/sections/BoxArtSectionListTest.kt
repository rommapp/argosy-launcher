package com.nendo.argosy.ui.screens.settings.sections

import com.nendo.argosy.data.cache.GradientExtractionConfig
import com.nendo.argosy.data.cache.GradientPreset
import com.nendo.argosy.data.preferences.BoxArtBorderStyle
import com.nendo.argosy.data.preferences.BoxArtBorderThickness
import com.nendo.argosy.data.preferences.BoxArtInnerEffect
import com.nendo.argosy.data.preferences.BoxArtInnerEffectThickness
import com.nendo.argosy.data.preferences.BoxArtOuterEffect
import com.nendo.argosy.data.preferences.BoxArtOuterEffectThickness
import com.nendo.argosy.data.preferences.BoxArtShape
import com.nendo.argosy.data.preferences.GlowColorMode
import com.nendo.argosy.data.preferences.PlatformIndicatorContent
import com.nendo.argosy.data.preferences.PlatformIndicatorStyle
import com.nendo.argosy.data.preferences.SystemIconPadding
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.primitives.ValueRowKind
import com.nendo.argosy.ui.screens.settings.DisplayState
import com.nendo.argosy.ui.screens.settings.SettingsPreviewGame
import com.nendo.argosy.ui.screens.settings.SettingsSection
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.routeCycleGradientHueDistance
import com.nendo.argosy.ui.screens.settings.routeCycleGradientMinSaturation
import com.nendo.argosy.ui.screens.settings.routeCycleGradientMinValue
import com.nendo.argosy.ui.screens.settings.routeCycleGradientRadius
import com.nendo.argosy.ui.screens.settings.routeCycleGradientSampleGrid
import com.nendo.argosy.ui.screens.settings.routeCycleGradientSaturationBump
import com.nendo.argosy.ui.screens.settings.routeCycleGradientValueClamp
import com.nendo.argosy.ui.screens.settings.routeSetGradientPreset
import com.nendo.argosy.ui.screens.settings.routeToggleGradientAdvancedMode
import com.nendo.argosy.ui.screens.settings.search.SettingsSearchTarget
import com.nendo.argosy.ui.screens.settings.search.buildSettingsSearchIndex
import io.mockk.confirmVerified
import io.mockk.every
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

private const val GENERAL_ROUTER_KT = "com.nendo.argosy.ui.screens.settings.SettingsGeneralRouterKt"

class BoxArtSectionListTest {

    @get:Rule
    val viewModelScopeRule = ViewModelScopeRule()

    private val scope = settingsTestScope
    private val gradient = DisplayState(boxArtBorderStyle = BoxArtBorderStyle.GRADIENT, gradientAdvancedMode = true)
    private val glass = DisplayState(boxArtBorderStyle = BoxArtBorderStyle.GLASS)

    private val baseStyling = listOf("stylingHeader", "shape", "cornerRadius", "borderThickness", "borderStyle")
    private val tuning = listOf(
        "sampleGrid", "sampleRadius", "minSaturation", "minBrightness", "hueDistance", "saturationBoost",
        "brightnessClamp"
    )
    private val icon = listOf("iconHeader", "indicatorStyle", "indicatorContent", "iconPos", "iconPad")
    private val outer = listOf("outerHeader", "outerEffect", "outerThickness", "glowIntensity", "glowColor")
    private val inner = listOf("innerHeader", "innerEffect", "innerThickness")

    private fun ui(display: DisplayState = DisplayState()) = SettingsUiState(display = display)

    private fun visible(display: DisplayState) = boxArtSettings.visibleKeys(ui(display))

    private fun row(key: String, display: DisplayState = DisplayState()) = SectionListHarness(
        SettingsSection.BOX_ART,
        boxArtSettings,
        key,
        ui(display),
        parent = SettingsSection.PRESENTATION_PAGES
    )

    @Test
    fun `styling rows follow the border style`() {
        val rest = icon + outer + inner

        assertEquals(baseStyling + rest, visible(DisplayState()))
        assertEquals(baseStyling + "glassTint" + rest, visible(glass))
        assertEquals(
            baseStyling + "gradientPreset" + "gradientAdvanced" + rest,
            visible(gradient.copy(gradientAdvancedMode = false))
        )
        assertEquals(
            baseStyling + "gradientPreset" + "gradientAdvanced" + "gradientHeader" + tuning + rest,
            visible(gradient)
        )
        assertEquals(baseStyling + rest, visible(DisplayState(gradientAdvancedMode = true)))
    }

    @Test
    fun `icon, outer and inner rows follow their own first row`() {
        val base = DisplayState()

        assertEquals(
            baseStyling + "iconHeader" + "indicatorStyle" + outer + inner,
            visible(base.copy(platformIndicatorStyle = PlatformIndicatorStyle.OFF))
        )
        assertEquals(
            baseStyling + icon + "outerHeader" + "outerEffect" + inner,
            visible(base.copy(boxArtOuterEffect = BoxArtOuterEffect.OFF))
        )
        assertEquals(
            baseStyling + icon + "outerHeader" + "outerEffect" + "outerThickness" + inner,
            visible(base.copy(boxArtOuterEffect = BoxArtOuterEffect.SHADOW))
        )
        assertEquals(
            baseStyling + icon + outer + "innerHeader" + "innerEffect",
            visible(base.copy(boxArtInnerEffect = BoxArtInnerEffect.OFF))
        )
    }

    private class ChoiceStep(
        val key: String,
        val display: DisplayState,
        val atEnd: DisplayState,
        val write: SectionListHarness.() -> Unit
    )

    private val choices = listOf(
        ChoiceStep(
            "shape",
            DisplayState(boxArtShape = BoxArtShape.STANDARD),
            DisplayState(boxArtShape = BoxArtShape.NATIVE)
        ) { delegate.setBoxArtShape(scope, BoxArtShape.SQUARE) },
        ChoiceStep(
            "borderThickness",
            DisplayState(boxArtBorderThickness = BoxArtBorderThickness.MEDIUM),
            DisplayState(boxArtBorderThickness = BoxArtBorderThickness.THICK)
        ) { delegate.setBoxArtBorderThickness(scope, BoxArtBorderThickness.THICK) },
        ChoiceStep(
            "borderStyle",
            DisplayState(boxArtBorderStyle = BoxArtBorderStyle.SOLID),
            DisplayState(boxArtBorderStyle = BoxArtBorderStyle.GRADIENT)
        ) { delegate.setBoxArtBorderStyle(scope, BoxArtBorderStyle.GLASS) },
        ChoiceStep(
            "indicatorStyle",
            DisplayState(platformIndicatorStyle = PlatformIndicatorStyle.TAB),
            DisplayState(platformIndicatorStyle = PlatformIndicatorStyle.SPINE)
        ) { delegate.setPlatformIndicatorStyle(scope, PlatformIndicatorStyle.SPINE) },
        ChoiceStep(
            "indicatorContent",
            DisplayState(platformIndicatorContent = PlatformIndicatorContent.entries.first()),
            DisplayState(platformIndicatorContent = PlatformIndicatorContent.entries.last())
        ) { delegate.setPlatformIndicatorContent(scope, PlatformIndicatorContent.entries[1]) },
        ChoiceStep(
            "iconPad",
            DisplayState(systemIconPadding = SystemIconPadding.entries.first()),
            DisplayState(systemIconPadding = SystemIconPadding.entries.last())
        ) { delegate.setSystemIconPadding(scope, SystemIconPadding.entries[1]) },
        ChoiceStep(
            "outerEffect",
            DisplayState(boxArtOuterEffect = BoxArtOuterEffect.entries.first()),
            DisplayState(boxArtOuterEffect = BoxArtOuterEffect.entries.last())
        ) { delegate.setBoxArtOuterEffect(scope, BoxArtOuterEffect.entries[1]) },
        ChoiceStep(
            "outerThickness",
            DisplayState(boxArtOuterEffectThickness = BoxArtOuterEffectThickness.entries.first()),
            DisplayState(boxArtOuterEffectThickness = BoxArtOuterEffectThickness.entries.last())
        ) { delegate.setBoxArtOuterEffectThickness(scope, BoxArtOuterEffectThickness.entries[1]) },
        ChoiceStep(
            "glowColor",
            DisplayState(glowColorMode = GlowColorMode.entries.first()),
            DisplayState(glowColorMode = GlowColorMode.entries.last())
        ) { vm.setGlowColorMode(GlowColorMode.entries[1]) },
        ChoiceStep(
            "innerThickness",
            DisplayState(boxArtInnerEffectThickness = BoxArtInnerEffectThickness.entries.first()),
            DisplayState(boxArtInnerEffectThickness = BoxArtInnerEffectThickness.entries.last())
        ) { delegate.setBoxArtInnerEffectThickness(scope, BoxArtInnerEffectThickness.entries[1]) }
    )

    @Test
    fun `choices step in edit mode, stop at the end and do nothing on A alone`() {
        choices.forEach { choice ->
            row(choice.key, choice.display).adjusts(1, InputResult.HANDLED) {
                verify(exactly = 1) { choice.write(this@adjusts) }
            }
            row(choice.key, choice.atEnd).adjusts(1, boundaryResult) { confirmVerified(delegate) }
            row(choice.key, choice.display).confirms(silentResult) { confirmVerified(delegate) }
        }
    }

    @Test
    fun `the gradient preset steps between its three choices`() {
        fun at(preset: GradientPreset) = row("gradientPreset", gradient.copy(gradientPreset = preset))
        withStaticMock(GENERAL_ROUTER_KT) {
            every { routeSetGradientPreset(any(), any()) } returns Unit

            at(GradientPreset.VIBRANT).adjusts(1, InputResult.HANDLED) {
                verify(exactly = 1) { routeSetGradientPreset(vm, GradientPreset.BALANCED) }
            }
            at(GradientPreset.SUBTLE).adjusts(1, boundaryResult) {
                verify(exactly = 0) { routeSetGradientPreset(vm, any()) }
            }
            at(GradientPreset.VIBRANT).confirms(silentResult) {
                verify(exactly = 0) { routeSetGradientPreset(vm, any()) }
            }
        }
    }

    @Test
    fun `the advanced switch flips on A and ignores Right`() {
        withStaticMock(GENERAL_ROUTER_KT) {
            every { routeToggleGradientAdvancedMode(any()) } returns Unit
            row("gradientAdvanced", gradient).confirms(toggleResult) {
                verify(exactly = 1) { routeToggleGradientAdvancedMode(vm) }
            }
            assertEquals(InputResult.UNHANDLED, row("gradientAdvanced", gradient).handler.onRight())
        }
    }

    private val lists = mapOf<String, SectionListHarness.(Int) -> Unit>(
        "cornerRadius" to { delegate.cycleBoxArtCornerRadius(scope, it) },
        "glassTint" to { delegate.cycleGlassBorderTint(scope, it) },
        "iconPos" to { delegate.cycleSystemIconPosition(scope, it) },
        "glowIntensity" to { delegate.cycleBoxArtGlowStrength(scope, it) },
        "innerEffect" to { delegate.cycleBoxArtInnerEffect(scope, it) }
    )

    @Test
    fun `lists open on A and cycle in edit mode`() {
        lists.forEach { (key, cycle) ->
            row(key, glass).confirms(openListResult) {
                verify(exactly = 1) { vm.requestEnumPicker(key) }
                confirmVerified(delegate)
            }
            listOf(1, -1).forEach { direction ->
                row(key, glass).adjusts(direction, InputResult.HANDLED) {
                    verify(exactly = 1) { cycle(this@adjusts, direction) }
                }
            }
        }
    }

    @Test
    fun `a picked option moves by its distance from the current one`() {
        val picked = row("innerEffect", DisplayState(boxArtInnerEffect = BoxArtInnerEffect.SHADOW))
        val target = BoxArtInnerEffect.entries.indexOf(BoxArtInnerEffect.OFF)
        val current = BoxArtInnerEffect.entries.indexOf(BoxArtInnerEffect.SHADOW)

        boxArtSettings.listChoice("innerEffect").selectAt(picked.vm, picked.state.value, target)

        verify(exactly = 1) { picked.delegate.cycleBoxArtInnerEffect(scope, target - current) }
    }

    @Test
    fun `gradient tuning lists show the value in use, open on A and cycle in edit mode`() {
        val shown = mapOf(
            "sampleGrid" to "10x15",
            "sampleRadius" to "3",
            "minSaturation" to "35%",
            "minBrightness" to "20%",
            "hueDistance" to "40deg",
            "saturationBoost" to "+45%",
            "brightnessClamp" to ">=80%"
        )
        val steps = mapOf<String, (SettingsViewModel, Int) -> Unit>(
            "sampleGrid" to { vm, places -> routeCycleGradientSampleGrid(vm, places) },
            "sampleRadius" to { vm, places -> routeCycleGradientRadius(vm, places) },
            "minSaturation" to { vm, places -> routeCycleGradientMinSaturation(vm, places) },
            "minBrightness" to { vm, places -> routeCycleGradientMinValue(vm, places) },
            "hueDistance" to { vm, places -> routeCycleGradientHueDistance(vm, places) },
            "saturationBoost" to { vm, places -> routeCycleGradientSaturationBump(vm, places) },
            "brightnessClamp" to { vm, places -> routeCycleGradientValueClamp(vm, places) }
        )
        val config = GradientExtractionConfig(
            samplesX = 10,
            samplesY = 15,
            radius = 3,
            minSaturation = 0.35f,
            minValue = 0.20f,
            minHueDistance = 40,
            saturationBump = 0.45f,
            valueClamp = 0.80f
        )
        val tuned = ui(gradient).copy(gradientConfig = config)

        assertEquals(tuning.toSet(), steps.keys)
        withStaticMock(GENERAL_ROUTER_KT) {
            steps.forEach { (key, step) ->
                val list = boxArtSettings.listChoice(key)
                assertEquals(key, shown[key], list.current(tuned))
                assertEquals(key, true, shown[key] in list.options(tuned))
                row(key, gradient).confirms(openListResult) { verify(exactly = 1) { vm.requestEnumPicker(key) } }
                row(key, gradient).adjusts(1, InputResult.HANDLED) { verify(exactly = 1) { step(vm, 1) } }
                row(key, gradient).adjusts(-1, InputResult.HANDLED) { verify(exactly = 1) { step(vm, -1) } }
            }
        }
    }

    @Test
    fun `Left and Right outside edit mode never reach a value row`() {
        val kinds = choices.associate { it.key to ValueRowKind.Adjust } + lists.mapValues { ValueRowKind.Picker }
        kinds.forEach { (key, kind) ->
            val focused = row(key, glass)
            focused.claim(kind)
            assertEquals(key, InputResult.UNHANDLED, focused.handler.onRight())
            confirmVerified(focused.delegate)
        }
    }

    @Test
    fun `shoulders step the shape from any row and stop at the ends`() {
        fun at(shape: BoxArtShape) = row("innerEffect", DisplayState(boxArtShape = shape)).also { harness ->
            harness.state.value = harness.state.value.let {
                it.copy(controls = it.controls.copy(quickNavigation = false))
            }
        }
        val next = at(BoxArtShape.STANDARD)
        assertEquals(InputResult.HANDLED, next.handler.onNextSection())
        verify(exactly = 1) { next.delegate.setBoxArtShape(scope, BoxArtShape.SQUARE) }
        val previous = at(BoxArtShape.STANDARD)
        assertEquals(InputResult.HANDLED, previous.handler.onPrevSection())
        verify(exactly = 1) { previous.delegate.setBoxArtShape(scope, BoxArtShape.TALL) }

        val first = at(BoxArtShape.TALL)
        assertEquals(boundaryResult, first.handler.onPrevSection())
        val last = at(BoxArtShape.NATIVE)
        assertEquals(boundaryResult, last.handler.onNextSection())
        confirmVerified(first.delegate, last.delegate)
    }

    @Test
    fun `triggers step the preview game and wrap`() {
        val games = listOf(previewGame(1), previewGame(2))
        val harness = row("shape")
        harness.state.value = harness.state.value.let {
            it.copy(
                controls = it.controls.copy(quickNavigation = false),
                previewGames = games,
                previewGame = games.first()
            )
        }

        assertEquals(InputResult.HANDLED, harness.handler.onNextTrigger())
        assertEquals(games[1], harness.state.value.previewGame)
        assertEquals(InputResult.HANDLED, harness.handler.onNextTrigger())
        assertEquals(games[0], harness.state.value.previewGame)
        assertEquals(InputResult.HANDLED, harness.handler.onPrevTrigger())
        assertEquals(games[1], harness.state.value.previewGame)
    }

    private fun previewGame(id: Long) = SettingsPreviewGame(
        id = id,
        title = "Game $id",
        platformId = 1,
        platformSlug = "snes",
        genre = null,
        isFavorite = false,
        isDownloaded = false,
        coverPath = null
    )

    @Test
    fun `X and Y do nothing on this page`() {
        listOf("shape", "cornerRadius", "iconPos").forEach { key ->
            assertEquals(key, InputResult.UNHANDLED, row(key).handler.onContextMenu())
            assertEquals(key, InputResult.UNHANDLED, row(key).handler.onSecondaryAction())
        }
    }

    @Test
    fun `every focusable row is covered here and found by search`() {
        val covered = choices.map { it.key }.toSet() + lists.keys + tuning + "gradientPreset" + "gradientAdvanced"
        val shown = listOf(gradient, glass).flatMap { boxArtSettings.focusableKeys(ui(it)) }.toSet()
        assertEquals(covered, shown)

        listOf(gradient, glass).forEach { display ->
            val found = buildSettingsSearchIndex(ui(display)).mapNotNull { it.target as? SettingsSearchTarget.Row }
                .filter { it.section == SettingsSection.BOX_ART }
                .map { it.key }
            assertEquals(boxArtSettings.focusableKeys(ui(display)), found)
        }
    }
}
