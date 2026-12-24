package com.nendo.argosy.data.sync.fixtures

import android.content.Context
import android.content.SharedPreferences
import com.nendo.argosy.data.sync.RemovedVersionRows
import io.mockk.every
import io.mockk.mockk

fun removedVersionRows(): RemovedVersionRows {
    val stored = mutableMapOf<String, String>()
    val editor = mockk<SharedPreferences.Editor>()
    every { editor.putString(any(), any()) } answers { stored[firstArg()] = secondArg(); editor }
    every { editor.remove(any()) } answers { stored.remove(firstArg<String>()); editor }
    every { editor.commit() } returns true
    every { editor.apply() } returns Unit
    val prefs = mockk<SharedPreferences>()
    every { prefs.edit() } returns editor
    every { prefs.all } answers { stored.toMap() }
    val context = mockk<Context>()
    every { context.getSharedPreferences(any(), any()) } returns prefs
    return RemovedVersionRows(context)
}
