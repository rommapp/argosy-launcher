package com.nendo.argosy.libretro.ui

import com.nendo.argosy.ui.input.GamepadEvent
import com.nendo.argosy.ui.input.GamepadInput
import com.nendo.argosy.ui.input.InputDispatcher
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Test

class LibretroGamepadInputHandlerTest {

    private val received = mutableListOf<String>()
    private var editing = true
    private var promptOpen = false

    private fun handlerNamed(name: String) = object : InputHandler {
        override fun onBack(): InputResult {
            received += name
            return InputResult.HANDLED
        }
    }

    private val editorDispatcher = InputDispatcher().apply { pushModal(handlerNamed("editor")) }
    private val prompt = handlerNamed("prompt")
    private val handler = LibretroGamepadInputHandler(
        menuInputHandler = mockk(relaxed = true),
        dispatcher = InputDispatcher(),
        getActiveHandler = { prompt },
        touchEditorDispatcher = { editorDispatcher.takeIf { editing } },
        isPromptOverEditor = { promptOpen }
    )

    private fun back() = handler.dispatch(GamepadInput(GamepadEvent.Back))

    @Test
    fun `back goes to the touch editor while it is open`() {
        back()
        assertEquals(listOf("editor"), received)
    }

    @Test
    fun `a prompt over the touch editor gets back first`() {
        promptOpen = true
        back()
        promptOpen = false
        back()
        assertEquals(listOf("prompt", "editor"), received)
    }

    @Test
    fun `a menu gets back when the editor is closed`() {
        editing = false
        back()
        assertEquals(listOf("prompt"), received)
    }
}
