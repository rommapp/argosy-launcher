package com.nendo.argosy.data.preferences

import android.content.Context
import com.nendo.argosy.domain.model.ReadyMadePattern
import com.nendo.argosy.domain.model.readyMadePatternsFromJson
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import javax.inject.Inject
import javax.inject.Singleton

private const val ASSET = "ready-made-patterns.json"

/**
 * The patterns that come with Argosy.
 */
@Singleton
class ReadyMadePatterns @Inject constructor(@ApplicationContext private val context: Context) {
    private val loaded: List<ReadyMadePattern> by lazy {
        readyMadePatternsFromJson(context.assets.open(ASSET).bufferedReader().use { it.readText() })
    }

    val all: Flow<List<ReadyMadePattern>> = flow { emit(loaded) }.flowOn(Dispatchers.IO)
}
