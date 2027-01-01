package com.nendo.argosy.data.preferences

import android.content.Context
import android.content.SharedPreferences
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ForeignAppFlagTest {

    private val stored = mutableMapOf<String, Any>()
    private val editor: SharedPreferences.Editor = mockk {
        every { putBoolean(any(), any()) } answers {
            stored[firstArg()] = secondArg<Boolean>()
            this@mockk
        }
        every { putInt(any(), any()) } answers {
            stored[firstArg()] = secondArg<Int>()
            this@mockk
        }
        every { commit() } returns true
    }
    private val context: Context = mockk {
        every { getSharedPreferences(any(), any()) } returns mockk {
            every { edit() } returns editor
            every { getBoolean(any(), any()) } answers { stored[firstArg()] as Boolean? ?: secondArg() }
            every { getInt(any(), any()) } answers { stored[firstArg()] as Int? ?: secondArg() }
        }
    }

    private fun onBoot(count: Int) = SessionStateStore(context) { count }

    @Test
    fun `another app keeps the second screen when Argosy itself restarts`() {
        onBoot(4).setForeignAppOnSecondary(true)

        assertTrue(onBoot(4).isForeignAppOnSecondary())
    }

    @Test
    fun `no app holds the second screen after the device restarts`() {
        onBoot(4).setForeignAppOnSecondary(true)

        assertFalse(onBoot(5).isForeignAppOnSecondary())
    }

    @Test
    fun `a flag from before the device's starts were noted doesn't count`() {
        stored["foreign_app_on_secondary"] = true

        assertFalse(onBoot(4).isForeignAppOnSecondary())
    }

    @Test
    fun `a cleared flag stays cleared`() {
        onBoot(4).setForeignAppOnSecondary(true)
        onBoot(4).setForeignAppOnSecondary(false)

        assertFalse(onBoot(4).isForeignAppOnSecondary())
    }
}
