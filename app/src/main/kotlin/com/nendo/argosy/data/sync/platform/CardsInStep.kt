package com.nendo.argosy.data.sync.platform

import android.content.Context
import com.nendo.argosy.data.sync.SaveVersion

internal class CardsInStep(context: Context) {

    private val prefs = context.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE)

    fun of(version: SaveVersion): String? = prefs.getString(keyOf(version), null)?.takeIf { it.isNotBlank() }

    fun remember(version: SaveVersion, card: String) {
        if (of(version) != card) prefs.edit().putString(keyOf(version), card).apply()
    }

    private fun keyOf(version: SaveVersion): String = "${version.gameId}:${version.romFileId}"

    private companion object {
        const val FILE_NAME = "ps2_cards_in_step"
    }
}
