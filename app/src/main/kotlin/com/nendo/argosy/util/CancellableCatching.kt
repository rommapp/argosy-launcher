package com.nendo.argosy.util

import kotlinx.coroutines.CancellationException

/**
 * [runCatching] for suspending work: every failure becomes a [Result] except coroutine
 * cancellation, which is rethrown.
 */
inline fun <T> runCatchingCancellable(block: () -> T): Result<T> =
    runCatching(block).onFailure { if (it is CancellationException) throw it }
