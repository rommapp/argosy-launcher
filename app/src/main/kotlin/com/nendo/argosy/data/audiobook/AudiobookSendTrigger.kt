package com.nendo.argosy.data.audiobook

import android.content.Context
import com.nendo.argosy.data.download.AndroidDownloadConnectivity
import com.nendo.argosy.util.SafeCoroutineScope
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Sends waiting audiobook progress each time a network becomes available.
 */
@Singleton
class AudiobookSendTrigger @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: AudiobookRepository
) {
    private val scope = SafeCoroutineScope(Dispatchers.IO, "AudiobookSendTrigger")

    fun start() {
        scope.launch {
            AndroidDownloadConnectivity(context).availability()
                .filter { it }
                .conflate()
                .collect { repository.sendPending() }
        }
    }
}
