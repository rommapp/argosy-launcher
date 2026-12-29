package com.nendo.argosy.libretro.touch

import android.content.res.Configuration.ORIENTATION_LANDSCAPE
import android.view.KeyEvent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nendo.argosy.data.local.entity.HotkeyAction
import com.swordfish.libretrodroid.GLRetroView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TouchControlsGestureTest {

    @get:Rule
    val compose = createComposeRule()

    private val spec = TouchLayoutRegistry.forPlatform("psx").copy(hotkeys = listOf(HotkeyAction.REWIND))
    private val stage = TouchStage(DpSize(1366.dp, 659.dp), sizeScale = 1.4f)
    private val layout = LayoutDefaults.forOrientation(spec, ORIENTATION_LANDSCAPE)
    private val controls = layoutTouchControls(spec, layout, stage)
    private val motions = mutableListOf<Triple<Int, Float, Float>>()
    private val keys = mutableListOf<Pair<Int, Int>>()
    private val shown = mutableStateOf(true)

    private fun showStage(content: @Composable () -> Unit) = compose.setContent {
        MaterialTheme {
            CompositionLocalProvider(LocalDensity provides Density(PX_PER_UNIT)) {
                Box(Modifier.requiredSize(stage.size).testTag(STAGE)) { content() }
            }
        }
    }

    private fun showControls() = showStage {
        if (shown.value) {
            OnScreenControls(
                spec = spec,
                layout = layout,
                sizeScale = stage.sizeScale,
                haptic = false,
                actions = TouchControlActions(
                    onKey = { action, keyCode -> keys += action to keyCode },
                    onHotkey = { _, _ -> },
                    onMotion = { source, x, y -> motions += Triple(source, x, y) }
                )
            )
        }
    }

    private fun onStage(gesture: TouchInjectionScope.() -> Unit) =
        compose.onNodeWithTag(STAGE).performTouchInput(gesture)

    private fun pointOn(key: String, rightBy: Float = 0f, downBy: Float = 0f): Offset {
        val control = controls.first { it.key == key }
        return Offset(
            (control.centerX.value + control.size.width.value * rightBy) * PX_PER_UNIT,
            (control.centerY.value + control.size.height.value * downBy) * PX_PER_UNIT
        )
    }

    @Test
    fun theMiddleOfTheRightStickIsNotCoveredByTheFaceButtons() {
        showControls()
        onStage { down(pointOn("RIGHT_STICK", downBy = -0.1f)) }
        compose.runOnIdle {
            assertEquals(GLRetroView.MOTION_SOURCE_ANALOG_RIGHT, motions.single().first)
            assertTrue(keys.isEmpty())
        }
    }

    @Test
    fun aFingerSlidesFromOneButtonToTheNext() {
        showControls()
        onStage {
            down(pointOn("face_1"))
            moveTo(pointOn("face_3"))
            up()
        }
        val first = spec.faceSlots[1].androidKeyCode
        val second = spec.faceSlots[3].androidKeyCode
        compose.runOnIdle {
            assertEquals(
                listOf(
                    KeyEvent.ACTION_DOWN to first,
                    KeyEvent.ACTION_UP to first,
                    KeyEvent.ACTION_DOWN to second,
                    KeyEvent.ACTION_UP to second
                ),
                keys
            )
        }
    }

    @Test
    fun whatIsHeldIsLetGoWhenTheControlsGoAway() {
        showControls()
        onStage {
            down(0, pointOn("DPAD", rightBy = 0.4f))
            down(1, pointOn("RIGHT_STICK", downBy = 0.3f))
            down(2, pointOn("face_3"))
        }
        compose.runOnIdle {
            assertNotEquals(0f, motions.last().third)
            shown.value = false
        }
        compose.runOnIdle {
            for (source in listOf(GLRetroView.MOTION_SOURCE_DPAD, GLRetroView.MOTION_SOURCE_ANALOG_RIGHT)) {
                assertEquals(Triple(source, 0f, 0f), motions.last { it.first == source })
            }
            assertEquals(KeyEvent.ACTION_UP, keys.last().first)
        }
    }

    @Test
    fun aTapThatWobblesStillSelectsAHotkeyButton() {
        val placed = layout.copy(hotkeys = mapOf(HotkeyAction.REWIND to GroupPlacement(0.5f, 0.5f)))
        val draft = TouchLayoutDraft(placed, layout)
        showStage { TouchLayoutEditor(draft, spec, stage, mirrored = false) }
        onStage {
            down(center)
            moveBy(Offset(2f, 1f))
            moveBy(Offset(-1f, 1f))
            up()
        }
        compose.mainClock.advanceTimeBy(1_000)
        compose.runOnIdle {
            assertEquals(HotkeyAction.REWIND, draft.selectedHotkey)
            assertEquals(placed, draft.layout)
        }
    }

    private companion object {
        const val STAGE = "stage"
        const val PX_PER_UNIT = 0.75f
    }
}
