package com.nendo.argosy.ui.input

import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Lets a screen that opens another app for an answer, such as the system file picker, keep its
 * modals when Argosy resumes. Every other resume closes them.
 */
class ResumeResetGate {
    private var keepOnNextResume = false

    fun keepModalsOnNextResume() {
        keepOnNextResume = true
    }

    fun cancelKeep() {
        keepOnNextResume = false
    }

    fun consumeKeep(): Boolean {
        val keep = keepOnNextResume
        keepOnNextResume = false
        return keep
    }
}

val LocalResumeResetGate = staticCompositionLocalOf { ResumeResetGate() }
