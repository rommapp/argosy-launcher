package com.nendo.argosy.util

import kotlinx.coroutines.sync.Mutex
import java.util.concurrent.ConcurrentHashMap

class KeyedMutex {
    private val locks = ConcurrentHashMap<String, Mutex>()

    operator fun get(key: String): Mutex = locks.computeIfAbsent(key) { Mutex() }
}
