package com.nendo.argosy.data.quaypass

import com.nendo.argosy.data.preferences.SyncPreferences
import com.nendo.argosy.data.social.ArgosSocialService
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

internal fun Flow<SyncPreferences>.pendingFlag(of: (SyncPreferences) -> Boolean): Flow<Boolean> =
    map { of(it) }.distinctUntilChanged()

internal suspend fun ArgosSocialService.sendThenRead(pending: Flow<Boolean>, send: suspend () -> Unit, read: () -> Unit) =
    connectionState.map { it is ArgosSocialService.ConnectionState.Connected }.distinctUntilChanged().collectLatest { connected ->
        if (!connected) return@collectLatest
        if (pending.first()) send()
        read()
        pending.collect { if (it) send() }
    }
