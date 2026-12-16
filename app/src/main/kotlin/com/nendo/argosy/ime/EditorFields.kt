package com.nendo.argosy.ime

import android.text.InputType
import android.view.inputmethod.EditorInfo
import androidx.annotation.StringRes
import com.nendo.argosy.R
import com.nendo.argosy.ui.components.keyboard.KeyboardFieldType

fun keyboardFieldTypeFor(inputType: Int): KeyboardFieldType {
    val variation = inputType and InputType.TYPE_MASK_VARIATION
    return when (inputType and InputType.TYPE_MASK_CLASS) {
        InputType.TYPE_CLASS_NUMBER, InputType.TYPE_CLASS_PHONE -> KeyboardFieldType.NUMBER
        InputType.TYPE_CLASS_TEXT -> when (variation) {
            InputType.TYPE_TEXT_VARIATION_PASSWORD,
            InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
            InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD -> KeyboardFieldType.PASSWORD
            InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,
            InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS -> KeyboardFieldType.EMAIL
            InputType.TYPE_TEXT_VARIATION_URI -> KeyboardFieldType.URI
            else -> KeyboardFieldType.TEXT
        }
        else -> KeyboardFieldType.TEXT
    }
}

fun isMultiLineField(inputType: Int): Boolean =
    inputType and InputType.TYPE_MASK_CLASS == InputType.TYPE_CLASS_TEXT &&
        inputType and InputType.TYPE_TEXT_FLAG_MULTI_LINE != 0

/**
 * The editor action Enter runs, or null when the field asks for none and Enter types a plain
 * Enter key.
 */
fun editorActionFor(imeOptions: Int): Int? {
    if (imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION != 0) return null
    return when (val action = imeOptions and EditorInfo.IME_MASK_ACTION) {
        EditorInfo.IME_ACTION_UNSPECIFIED, EditorInfo.IME_ACTION_NONE -> null
        else -> action
    }
}

@StringRes
fun enterLabelFor(action: Int?): Int = when (action) {
    EditorInfo.IME_ACTION_GO -> R.string.ui_keyboard_key_enter_go
    EditorInfo.IME_ACTION_SEARCH -> R.string.ui_keyboard_key_enter_search
    EditorInfo.IME_ACTION_SEND -> R.string.ui_keyboard_key_enter_send
    EditorInfo.IME_ACTION_NEXT -> R.string.ui_keyboard_key_enter_next
    EditorInfo.IME_ACTION_PREVIOUS -> R.string.ui_keyboard_key_enter_previous
    else -> R.string.ui_keyboard_key_enter_default
}
