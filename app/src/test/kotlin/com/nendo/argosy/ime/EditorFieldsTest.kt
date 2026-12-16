package com.nendo.argosy.ime

import android.text.InputType
import android.view.inputmethod.EditorInfo
import com.nendo.argosy.R
import com.nendo.argosy.ui.components.keyboard.KeyboardFieldType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EditorFieldsTest {

    private val text = InputType.TYPE_CLASS_TEXT

    @Test
    fun `password variations get the password keyboard`() {
        listOf(
            InputType.TYPE_TEXT_VARIATION_PASSWORD,
            InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
            InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD
        ).forEach { assertEquals(KeyboardFieldType.PASSWORD, keyboardFieldTypeFor(text or it)) }
    }

    @Test
    fun `email, address and number fields map to their keyboards`() {
        assertEquals(KeyboardFieldType.EMAIL, keyboardFieldTypeFor(text or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS))
        assertEquals(KeyboardFieldType.URI, keyboardFieldTypeFor(text or InputType.TYPE_TEXT_VARIATION_URI))
        assertEquals(KeyboardFieldType.NUMBER, keyboardFieldTypeFor(InputType.TYPE_CLASS_NUMBER))
        assertEquals(KeyboardFieldType.NUMBER, keyboardFieldTypeFor(InputType.TYPE_CLASS_PHONE))
        assertEquals(KeyboardFieldType.TEXT, keyboardFieldTypeFor(text or InputType.TYPE_TEXT_VARIATION_PERSON_NAME))
        assertEquals(KeyboardFieldType.TEXT, keyboardFieldTypeFor(InputType.TYPE_NULL))
    }

    @Test
    fun `only text fields flagged multi-line take new lines`() {
        assertTrue(isMultiLineField(text or InputType.TYPE_TEXT_FLAG_MULTI_LINE))
        assertFalse(isMultiLineField(text))
        assertFalse(isMultiLineField(InputType.TYPE_CLASS_NUMBER or InputType.TYPE_TEXT_FLAG_MULTI_LINE))
    }

    @Test
    fun `Enter runs the field's action unless it asks for none`() {
        assertEquals(EditorInfo.IME_ACTION_SEND, editorActionFor(EditorInfo.IME_ACTION_SEND))
        assertNull(editorActionFor(EditorInfo.IME_ACTION_UNSPECIFIED))
        assertNull(editorActionFor(EditorInfo.IME_ACTION_NONE))
        assertNull(editorActionFor(EditorInfo.IME_ACTION_SEND or EditorInfo.IME_FLAG_NO_ENTER_ACTION))
    }

    @Test
    fun `Enter is labelled for the action`() {
        assertEquals(R.string.ui_keyboard_key_enter_search, enterLabelFor(EditorInfo.IME_ACTION_SEARCH))
        assertEquals(R.string.ui_keyboard_key_enter_default, enterLabelFor(EditorInfo.IME_ACTION_DONE))
        assertEquals(R.string.ui_keyboard_key_enter_default, enterLabelFor(null))
    }
}
