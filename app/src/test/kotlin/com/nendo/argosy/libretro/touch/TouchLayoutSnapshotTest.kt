package com.nendo.argosy.libretro.touch

import android.content.res.Configuration.ORIENTATION_LANDSCAPE
import android.content.res.Configuration.ORIENTATION_PORTRAIT
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.nendo.argosy.data.local.entity.HotkeyAction
import com.nendo.argosy.libretro.LibretroCoreRegistry
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import java.util.Locale

/**
 * Records where the touch controls and both editors put every control on phone screens, as SVG
 * drawings, so a change to a size or a place shows up as a diff and as a picture.
 */
class TouchLayoutSnapshotTest {

    private fun specFor(slug: String) = TouchLayoutRegistry.forPlatform(slug).let { spec ->
        val cores = LibretroCoreRegistry.getCoresForPlatform(slug).map { it.coreId }
        spec.copy(hotkeys = touchHotkeysFor(slug, cores, hwCoreSaveStatesEnabled = false))
    }

    private fun withEveryHotkey(spec: TouchLayoutSpec, orientation: Int, stage: TouchStage): ResolvedLayout {
        val draft = LayoutDefaults.forOrientation(spec, orientation).let { TouchLayoutDraft(it, it) }
        draft.stage = stage
        spec.hotkeys.forEach { draft.addHotkey(it, spec) }
        return draft.layout
    }

    private fun Float.short() = String.format(Locale.ROOT, "%.1f", this)

    private fun StringBuilder.rect(x: Float, y: Float, size: DpSize, look: String) = appendLine(
        """<rect x="${x.short()}" y="${y.short()}" width="${size.width.value.short()}" """ +
            """height="${size.height.value.short()}" $look/>"""
    )

    private fun StringBuilder.controls(controls: List<TouchControl>, editor: Boolean) = controls.forEach { control ->
        val round = if (editor) 0f else minOf(control.size.width, control.size.height).value / 2f
        val fill = when (control.kind) {
            TouchControlKind.DPAD, TouchControlKind.LEFT_STICK, TouchControlKind.RIGHT_STICK -> "#5574B5"
            TouchControlKind.HOTKEY -> "#3A6FC8"
            else -> "#1A1A1A"
        }
        rect(
            control.offset.x.value,
            control.offset.y.value,
            control.size,
            """rx="${round.short()}" fill="$fill" stroke="#E6E6E6" stroke-width="2""""
        )
        appendLine(
            """<text x="${control.centerX.value.short()}" y="${(control.centerY.value + 3f).short()}">""" +
                "${labelOf(control)}</text>"
        )
    }

    private fun labelOf(control: TouchControl): String = when (control.hotkey) {
        HotkeyAction.FAST_FORWARD -> "FF"
        HotkeyAction.REWIND -> "REW"
        HotkeyAction.QUICK_SAVE -> "SAVE"
        HotkeyAction.QUICK_LOAD -> "LOAD"
        HotkeyAction.IN_GAME_MENU -> "MENU"
        HotkeyAction.NEXT_SCREEN_LAYOUT -> "NEXT"
        else -> control.key.replace("_", " ").lowercase()
    }

    private fun svg(screen: DpSize, body: StringBuilder.() -> Unit): String = buildString {
        appendLine(
            """<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 ${screen.width.value.short()} """ +
                """${screen.height.value.short()}" font-family="sans-serif" font-size="11" text-anchor="middle">"""
        )
        appendLine("""<style>text{fill:#fff}</style>""")
        rect(0f, 0f, screen, """fill="#000"""")
        body()
        appendLine("</svg>")
    }

    private fun held(phone: TestPhone, slug: String, orientation: Int, sizeScale: Float, editor: Boolean): String {
        val screen = phone.screen(orientation)
        val insets = phone.insets(orientation)
        val area = fitTouchStage(screen, insets, orientation).area
        val spec = specFor(slug)
        val stage = TouchStage(area, sizeScale)
        val left = screen.width - area.width
        val top = screen.height - area.height
        return svg(screen) {
            appendLine("""<g transform="translate(${left.value.short()} ${top.value.short()})">""")
            rect(0f, 0f, area, """fill="#202020"""")
            controls(layoutTouchControls(spec, withEveryHotkey(spec, orientation, stage), stage), editor)
            appendLine("</g>")
        }
    }

    private fun turned(phone: TestPhone, slug: String, heldAs: Int, sizeScale: Float): String {
        val screen = phone.screen(heldAs)
        val edited = if (heldAs == ORIENTATION_PORTRAIT) ORIENTATION_LANDSCAPE else ORIENTATION_PORTRAIT
        val fit = fitTouchStage(screen, phone.insets(heldAs), edited)
        val shown = fit.area * fit.zoom
        val spec = specFor(slug)
        val stage = TouchStage(fit.area, sizeScale)
        val left = if (edited == ORIENTATION_PORTRAIT) screen.width - shown.width else (screen.width - shown.width) / 2
        val top = if (edited == ORIENTATION_PORTRAIT) (screen.height - shown.height) / 2 else screen.height - shown.height
        return svg(screen) {
            appendLine(
                """<g transform="translate(${left.value.short()} ${top.value.short()}) """ +
                    """scale(${String.format(Locale.ROOT, "%.4f", fit.zoom)})">"""
            )
            rect(0f, 0f, fit.area, """fill="#202020"""")
            controls(layoutTouchControls(spec, withEveryHotkey(spec, edited, stage), stage), editor = true)
            appendLine("</g>")
        }
    }

    private fun matchGolden(name: String, actual: String) {
        val folder = listOf(File("src/test/resources"), File("app/src/test/resources"))
            .first { it.isDirectory }
            .resolve("touch-layouts")
        val golden = folder.resolve(name)
        if (System.getenv(RECORD) == "1") {
            folder.mkdirs()
            golden.writeText(actual)
        }
        assertEquals(name, golden.takeIf { it.isFile }?.readText(), actual)
    }

    @Test
    fun `controls and editors match the recorded drawings on phones`() {
        for (phone in DRAWN_PHONES) {
            for ((orientation, side) in SIDES) {
                for (slug in listOf("snes", "psx", "nds")) {
                    matchGolden(
                        "${phone.name}-$side-$slug-game.svg",
                        held(phone, slug, orientation, sizeScale = 1f, editor = false)
                    )
                }
                matchGolden(
                    "${phone.name}-$side-psx-game-140.svg",
                    held(phone, "psx", orientation, sizeScale = 1.4f, editor = false)
                )
                matchGolden(
                    "${phone.name}-$side-psx-editor.svg",
                    held(phone, "psx", orientation, sizeScale = 1f, editor = true)
                )
                matchGolden(
                    "${phone.name}-$side-psx-editor-turned.svg",
                    turned(phone, "psx", orientation, sizeScale = 1f)
                )
            }
        }
    }

    @Test
    fun `the editor shows a control at the size it has in the game when the phone is held that way`() {
        for (phone in DRAWN_PHONES) {
            for ((orientation, _) in SIDES) {
                assertEquals(1f, fitTouchStage(phone.screen(orientation), phone.insets(orientation), orientation).zoom, 0f)
            }
        }
    }

    @Test
    fun `the default d-pad measures 19 mm on phones`() {
        val spec = TouchLayoutRegistry.forPlatform("snes")
        for (phone in DRAWN_PHONES) {
            val area = fitTouchStage(phone.screen(ORIENTATION_PORTRAIT), DpSize.Zero, ORIENTATION_PORTRAIT).area
            val dpad = layoutTouchControls(
                spec,
                LayoutDefaults.forOrientation(spec, ORIENTATION_PORTRAIT),
                TouchStage(area)
            ).first { it.kind == TouchControlKind.DPAD }
            assertEquals(phone.name, 19.2f, dpad.size.width.value * phone.mmPerUnit, 0.2f)
        }
    }

    private companion object {
        const val RECORD = "ARGOSY_RECORD_GOLDEN"
        val SIDES = listOf(ORIENTATION_PORTRAIT to "portrait", ORIENTATION_LANDSCAPE to "landscape")
    }
}
