package com.nendo.argosy.data.storage

import java.util.concurrent.ConcurrentHashMap

internal class AndroidDataClaims {

    data class Claim(val key: String, val isTree: Boolean) {
        fun covers(other: String): Boolean = when {
            other == key -> true
            isTree -> other.startsWith("$key/")
            else -> other.substringBeforeLast('/') == key
        }

        fun touches(other: String): Boolean = covers(other) || key.startsWith("$other/")
    }

    private val claims: MutableSet<Claim> = ConcurrentHashMap.newKeySet()

    fun add(added: Collection<Claim>) {
        claims += added
    }

    fun remove(removed: Collection<Claim>) {
        claims -= removed.toSet()
    }

    fun all(): Set<Claim> = claims.toSet()

    fun covering(key: String): Claim? =
        claims.filter { it.covers(key) }.maxWithOrNull(compareBy({ it.isTree }, { it.key.length }))

    fun touching(keys: Collection<String>): List<Claim> =
        claims.filter { claim -> keys.any(claim::touches) }.sortedWith(compareBy({ it.key.length }, { it.isTree }))
}
