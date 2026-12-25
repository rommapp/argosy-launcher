package com.nendo.argosy.data.netplay

internal class NetplayRoomRevisions {
    private data class Seen(val revision: Long, val hasEnded: Boolean)

    private val seen = HashMap<String, Seen>()

    @Synchronized
    fun accepts(sessionId: String, revision: Long, isEnd: Boolean = false): Boolean {
        val last = seen[sessionId]
        val isStale = last != null && (revision < last.revision || last.hasEnded && revision == last.revision)
        if (isStale) return false
        seen[sessionId] = Seen(revision, isEnd)
        return true
    }
}
