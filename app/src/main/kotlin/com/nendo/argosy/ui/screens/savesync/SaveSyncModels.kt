package com.nendo.argosy.ui.screens.savesync

import com.nendo.argosy.data.local.entity.SaveSyncEntity
import com.nendo.argosy.data.repository.SaveSyncApiClient
import com.nendo.argosy.domain.model.SaveSlotClassifier
import com.nendo.argosy.domain.model.UnifiedSaveEntry
import com.nendo.argosy.data.sync.SyncDirection
import com.nendo.argosy.domain.model.DeviceKind
import java.time.Instant

enum class AttentionAction { KEEP_LOCAL, KEEP_SERVER, SKIP }

sealed class ForceSaveCheckUiState {
    data object Idle : ForceSaveCheckUiState()
    data object Running : ForceSaveCheckUiState()
    data class Complete(
        val inspected: Int,
        val queued: Int,
        val downloaded: Int,
        val message: String?
    ) : ForceSaveCheckUiState()
    data class Failed(val message: String) : ForceSaveCheckUiState()
}

data class SaveAccessNoticeUi(
    val count: Int,
    val emulatorNames: List<String>
)

data class SaveSyncUiState(
    val deviceCard: ThisDeviceCard = ThisDeviceCard(),
    val otherDevices: List<DeviceSummary> = emptyList(),
    val otherDevicesExpanded: Boolean = false,
    val accessNotice: SaveAccessNoticeUi? = null,
    val attentionRows: List<AttentionRow> = emptyList(),
    val inProgressRows: List<InProgressRow> = emptyList(),
    val gameRows: List<GameSaveRow> = emptyList(),
    val focusedRowKey: String? = null,
    val attentionAction: AttentionAction = AttentionAction.SKIP,
    val isLoading: Boolean = true
) {
    val scanRow: ScanRow?
        get() = if (deviceCard.isConnected) ScanRow else null

    val devicesRow: OtherDevicesRow?
        get() = if (otherDevices.isEmpty()) null else OtherDevicesRow

    val waitingRows: List<GameSaveRow>
        get() = gameRows.filter { it.isWaitingToUpload }

    val settledRows: List<GameSaveRow>
        get() = gameRows.filterNot { it.isWaitingToUpload }

    val contentRows: List<SaveSyncRow>
        get() = attentionRows + inProgressRows + waitingRows + settledRows

    val allRows: List<SaveSyncRow>
        get() = listOfNotNull(scanRow, devicesRow) + contentRows

    val focusedRow: SaveSyncRow?
        get() = allRows.find { it.key == focusedRowKey }
            ?: contentRows.firstOrNull()
            ?: devicesRow
            ?: allRows.firstOrNull()

    /**
     * The lazy list index of the focused game or conflict row, or null while a header stop
     * holds focus.
     */
    val focusedListIndex: Int?
        get() {
            val key = focusedRow?.key ?: return null
            val contentIndex = contentRows.indexOfFirst { it.key == key }
            if (contentIndex < 0) return null
            val groupSizes = listOf(attentionRows.size, inProgressRows.size, waitingRows.size, settledRows.size)
            return saveSyncListIndex(groupSizes, contentIndex)
        }

    val verdict: SaveSyncVerdict
        get() = when {
            !deviceCard.isConnected -> SaveSyncVerdict.NOT_CONNECTED
            attentionRows.isNotEmpty() -> SaveSyncVerdict.CONFLICTS
            inProgressRows.isNotEmpty() -> SaveSyncVerdict.SYNCING
            isLoading -> SaveSyncVerdict.LOADING
            waitingSaves > 0 -> SaveSyncVerdict.WAITING
            else -> SaveSyncVerdict.UP_TO_DATE
        }

    val waitingSaves: Int
        get() = gameRows.sumOf { summarizeGameSaves(it.slots).waiting }

    val settledGamesSynced: Boolean
        get() = settledRows.all { summarizeGameSaves(it.slots).state == GameSaveState.SYNCED }

    fun conflictsFor(gameId: Long): Int = attentionRows.count { it.gameId == gameId }

    val focusedIndex: Int
        get() = focusedRow?.let { row -> allRows.indexOfFirst { it.key == row.key } }?.takeIf { it >= 0 } ?: 0

    val presentedGameId: Long?
        get() = focusedRow?.rowGameId ?: contentRows.firstOrNull()?.rowGameId

    private val SaveSyncRow.rowGameId: Long?
        get() = when (this) {
            is AttentionRow -> gameId
            is InProgressRow -> gameId
            is GameSaveRow -> gameId
            OtherDevicesRow, ScanRow -> null
        }

    val isEmpty: Boolean
        get() = attentionRows.isEmpty() && inProgressRows.isEmpty() && gameRows.isEmpty()
}

data class ThisDeviceCard(
    val deviceName: String? = null,
    val deviceIdShort: String? = null,
    val kind: DeviceKind = DeviceKind.UNKNOWN,
    val client: String? = null,
    val clientVersion: String? = null,
    val serverVersion: String? = null,
    val saveCount: Int = 0,
    val isConnected: Boolean = false
)

data class DeviceSummary(
    val deviceId: String?,
    val deviceName: String,
    val kind: DeviceKind,
    val client: String?,
    val clientVersion: String?,
    val saveCount: Int,
    val latestSyncAt: Instant?
)

sealed interface SaveSyncRow {
    val key: String
}

data object OtherDevicesRow : SaveSyncRow {
    override val key: String get() = "devices"
}

data object ScanRow : SaveSyncRow {
    override val key: String get() = "scan"
}

enum class SaveSyncVerdict { NOT_CONNECTED, CONFLICTS, SYNCING, LOADING, WAITING, UP_TO_DATE }

enum class GameSaveState { NONE, SYNCED, WAITING_UPLOAD, SERVER_NEWER, CONFLICT }

/**
 * One game's saves as a single row states them. [lastDeviceName] is null when the last write
 * came from this device or from a device the server did not name. [heldOnThisDevice] is true when
 * every slot has a local copy with a known time.
 */
data class GameSaveSummary(
    val state: GameSaveState,
    val waiting: Int,
    val newestAt: Instant?,
    val playthroughs: Int,
    val lastDeviceName: String?,
    val lastWriteThisDevice: Boolean,
    val heldOnThisDevice: Boolean
)

internal fun summarizeGameSaves(slots: List<SaveSlotEntry>, conflicts: Int = 0): GameSaveSummary {
    val waiting = slots.count {
        it.syncStatus == SaveSyncEntity.STATUS_LOCAL_NEWER || it.syncStatus == SaveSyncEntity.STATUS_PENDING_UPLOAD
    }
    val state = when {
        conflicts > 0 -> GameSaveState.CONFLICT
        slots.isEmpty() -> GameSaveState.NONE
        waiting > 0 -> GameSaveState.WAITING_UPLOAD
        slots.any { it.syncStatus == SaveSyncEntity.STATUS_SERVER_NEWER } -> GameSaveState.SERVER_NEWER
        else -> GameSaveState.SYNCED
    }
    val latest = slots.maxByOrNull { it.lastSyncedAt ?: Instant.MIN }
    val thisDevice = latest?.isLastSyncThisDevice == true
    return GameSaveSummary(
        state = state,
        waiting = waiting,
        newestAt = slots.mapNotNull { it.savedAt }.maxOrNull(),
        playthroughs = slots.size + conflicts,
        lastDeviceName = latest?.lastSyncDeviceName
            ?.takeIf { it.isNotBlank() && !thisDevice }
            ?.let(DeviceKind::withoutRepeatedManufacturer),
        lastWriteThisDevice = thisDevice,
        heldOnThisDevice = slots.isNotEmpty() && slots.all { it.localUpdatedAt != null }
    )
}

enum class GameRowTrailingFact { NONE, PLAYTHROUGHS, THIS_DEVICE_HAS_IT }

internal fun gameRowTrailingFact(summary: GameSaveSummary): GameRowTrailingFact = when {
    summary.playthroughs > 1 -> GameRowTrailingFact.PLAYTHROUGHS
    summary.state == GameSaveState.SYNCED && summary.heldOnThisDevice && !summary.lastWriteThisDevice ->
        GameRowTrailingFact.THIS_DEVICE_HAS_IT
    else -> GameRowTrailingFact.NONE
}

internal fun saveSyncListIndex(groupSizes: List<Int>, contentIndex: Int): Int {
    var rowsAbove = 0
    var headers = 0
    for (size in groupSizes) {
        if (size == 0) continue
        headers++
        if (contentIndex < rowsAbove + size) break
        rowsAbove += size
    }
    return contentIndex + headers
}

/**
 * The devices named in the header group: [named] other devices, most recently synced first,
 * and [more], the count left to the full list.
 */
data class SaveSyncDeviceGroup(val named: List<DeviceSummary>, val more: Int)

internal fun saveSyncDeviceGroup(others: List<DeviceSummary>, namedLimit: Int = 1): SaveSyncDeviceGroup {
    val named = others.take(namedLimit)
    return SaveSyncDeviceGroup(named = named, more = others.size - named.size)
}

data class AttentionRow(
    val conflictId: Long,
    val gameId: Long,
    val title: String,
    val platformDisplayName: String,
    val coverPath: String?,
    val channelName: String?,
    val channelDisplay: String,
    val localTime: Instant?,
    val serverTime: Instant?,
    val localDeviceName: String?,
    val serverDeviceName: String?,
    val isLocalNewer: Boolean,
    val versionName: String? = null
) : SaveSyncRow {
    override val key: String get() = "attention:$conflictId"
}

data class InProgressRow(
    val gameId: Long,
    val title: String,
    val platformDisplayName: String,
    val coverPath: String?,
    val direction: SyncDirection,
    val progress: Float,
    val statusLabel: String
) : SaveSyncRow {
    override val key: String get() = "progress:$gameId:$direction"
}

data class SaveSlotEntry(
    val saveSyncId: Long,
    val channelName: String?,
    val channelDisplay: String,
    val syncStatus: String,
    val lastSyncedAt: Instant?,
    val localUpdatedAt: Instant?,
    val serverUpdatedAt: Instant?,
    val lastSyncDeviceName: String?,
    val isLastSyncThisDevice: Boolean,
    val isJustSynced: Boolean,
    val romFileId: Long = 0L,
    val versionName: String? = null
) {
    val savedAt: Instant?
        get() = when (syncStatus) {
            SaveSyncEntity.STATUS_SYNCED, SaveSyncEntity.STATUS_SERVER_NEWER ->
                serverUpdatedAt ?: localUpdatedAt
            SaveSyncEntity.STATUS_LOCAL_NEWER, SaveSyncEntity.STATUS_PENDING_UPLOAD ->
                localUpdatedAt ?: serverUpdatedAt
            else -> listOfNotNull(serverUpdatedAt, localUpdatedAt).maxOrNull()
        }
}

/**
 * The focused game's detail: which of its playthroughs is shown, that playthrough's saves newest
 * first, and where focus sits inside it. [playthroughFocused] is the playthrough choice, and
 * [focusedEntry] a save; both are off while focus is on the list. [pickerRequest] rises each time
 * Confirm lands on the playthrough choice.
 */
data class SaveDetailUi(
    val gameId: Long? = null,
    val playthroughIndex: Int = 0,
    val history: List<UnifiedSaveEntry> = emptyList(),
    val playthroughFocused: Boolean = false,
    val focusedEntry: Int? = null,
    val pickerRequest: Int = 0
) {
    val isFocused: Boolean get() = playthroughFocused || focusedEntry != null
}

internal fun hasPlaythroughChoice(row: GameSaveRow): Boolean = row.slots.size > 1

internal fun playthroughHistory(entries: List<UnifiedSaveEntry>, slot: SaveSlotEntry): List<UnifiedSaveEntry> {
    val key = SaveSlotClassifier.slotKeyOf(
        channelName = slot.channelName ?: SaveSyncApiClient.AUTOSAVE_SLOT_NAME,
        isLatest = false,
        isArchival = false
    )
    return entries
        .filter { entry ->
            !entry.isArchival && SaveSlotClassifier.slotKeyOf(
                channelName = entry.channelName,
                isLatest = entry.isLatest,
                isArchival = entry.isArchival
            )?.equals(key, ignoreCase = true) == true
        }
        .sortedByDescending { it.timestamp }
}

/**
 * One game and every save slot synced for it. A slot in conflict is not listed here; it stands as
 * its own [AttentionRow] until it is resolved, then joins the rest.
 */
data class GameSaveRow(
    val gameId: Long,
    val title: String,
    val platformDisplayName: String,
    val coverPath: String?,
    val slots: List<SaveSlotEntry>
) : SaveSyncRow {
    override val key: String get() = "game:$gameId"

    val lastSyncedAt: Instant? get() = slots.mapNotNull { it.lastSyncedAt }.maxOrNull()

    val isJustSynced: Boolean get() = slots.any { it.isJustSynced }

    val isWaitingToUpload: Boolean get() = summarizeGameSaves(slots).state == GameSaveState.WAITING_UPLOAD
}
