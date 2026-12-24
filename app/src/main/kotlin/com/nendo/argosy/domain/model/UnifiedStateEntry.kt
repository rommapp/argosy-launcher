package com.nendo.argosy.domain.model

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

data class UnifiedStateEntry(
    val localCacheId: Long? = null,
    val serverStateId: Long? = null,
    val slotNumber: Int,
    val timestamp: Instant,
    val size: Long,
    val channelName: String? = null,
    val screenshotPath: String? = null,
    val source: Source,
    val isActive: Boolean = false,
    val isLocked: Boolean = false,
    val syncStatus: SyncStatus = SyncStatus.LOCAL_ONLY
) {
    enum class Source { LOCAL, SERVER, BOTH }
    enum class SyncStatus { LOCAL_ONLY, SYNCED, PENDING_UPLOAD, SERVER_ONLY }

    val isAutoSlot: Boolean get() = slotNumber == -1
    val isEmpty: Boolean get() = localCacheId == null && serverStateId == null
    val canRestore: Boolean get() = localCacheId != null
    val canBindToChannel: Boolean get() = localCacheId != null && channelName == null

    val timestampFormatted: String
        get() = TIMESTAMP_FORMATTER.format(timestamp)

    companion object {
        private val TIMESTAMP_FORMATTER = DateTimeFormatter.ofPattern("MMM d, HH:mm")
            .withZone(ZoneId.systemDefault())

        fun empty(slotNumber: Int): UnifiedStateEntry = UnifiedStateEntry(
            slotNumber = slotNumber,
            timestamp = Instant.EPOCH,
            size = 0,
            source = Source.LOCAL
        )
    }
}
