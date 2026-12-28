package com.nendo.argosy.libretro.linkplay

import com.nendo.argosy.data.emulator.config.ConfigBackupStore
import com.nendo.argosy.data.netplay.AgreedSaveFiles
import com.nendo.argosy.data.storage.AtomicFiles
import org.json.JSONObject
import java.io.File
import java.io.IOException

/**
 * Who a match is played with. [number] tells the matches in one [room] apart, and both devices count
 * them the same.
 */
data class LinkMatchPartner(val room: String, val number: Int, val isHost: Boolean, val partnerId: String, val partnerName: String)

/**
 * What a match needs to put its result into this player's save at [savePath]. [saveHash] and
 * [saveSize] are the save's as the match began, or null and 0 without one.
 */
data class LinkMatch(
    val with: LinkMatchPartner,
    val gameId: Long,
    val variantFileId: Long?,
    val coreName: String?,
    val savePath: String,
    val startedAtMs: Long,
    val saveHash: String? = null,
    val saveSize: Int = 0
) {
    val key: String get() = "${File(with.room).name}-${with.number}"

    fun toJson(): JSONObject = JSONObject()
        .put("room", with.room).put("number", with.number).put("is_host", with.isHost)
        .put("partner_id", with.partnerId).put("partner_name", with.partnerName)
        .put("game_id", gameId).put("variant_file_id", variantFileId ?: JSONObject.NULL).put("core_name", coreName ?: JSONObject.NULL)
        .put("save_path", savePath).put("started_at", startedAtMs)
        .put("save_hash", saveHash ?: JSONObject.NULL).put("save_size", saveSize)

    companion object {
        fun of(json: JSONObject) = LinkMatch(
            with = LinkMatchPartner(
                room = json.getString("room"),
                number = json.getInt("number"),
                isHost = json.getBoolean("is_host"),
                partnerId = json.getString("partner_id"),
                partnerName = json.getString("partner_name")
            ),
            gameId = json.getLong("game_id"),
            variantFileId = if (json.isNull("variant_file_id")) null else json.getLong("variant_file_id"),
            coreName = if (json.isNull("core_name")) null else json.getString("core_name"),
            savePath = json.getString("save_path"),
            startedAtMs = json.getLong("started_at"),
            saveHash = if (json.isNull("save_hash")) null else json.getString("save_hash"),
            saveSize = json.getInt("save_size")
        )
    }
}

/**
 * One match's folder, kept from before the match until its result is in the player's save and the
 * partner can know it. It holds this player's saves only.
 */
class LinkMatchFolder(val folder: File) {

    /**
     * Where the match's save is. It is in the history when the player saved elsewhere since. In doubt,
     * only the host knows whether the last one counts, and it is in the history until then. Not kept,
     * a backup failed and nothing was written.
     */
    enum class Settled { IN_PLACE, IN_HISTORY, IN_DOUBT, NOT_KEPT }

    val saves = AgreedSaveFiles(folder)
    private val record = File(folder, "match.json")
    private val setAside = File(folder, "live.sav")
    private val placed = File(folder, "placed")
    private val filed = File(folder, "filed")
    private val applied = File(folder, "applied")
    private val heard = File(folder, "host-word")

    val match: LinkMatch?
        get() = record.takeIf(File::isFile)?.let { runCatching { LinkMatch.of(JSONObject(it.readText())) }.getOrNull() }

    val isApplied: Boolean get() = applied.exists()

    /**
     * The host's final word on which frame counts, null inside when none does.
     */
    class HostWord(val frame: Long?)

    val hostWord: HostWord? get() = heard.textOrNull()?.let { HostWord(it.toLongOrNull()) }

    /**
     * Keeps the first final word, so it holds whatever is heard later.
     */
    fun hear(frame: Long?) {
        if (!heard.exists()) write(heard, (frame?.toString() ?: NO_FRAME).toByteArray())
    }

    fun begin(match: LinkMatch, live: ByteArray?): LinkMatch {
        folder.mkdirs()
        val full = match.copy(saveHash = live?.let(ConfigBackupStore::sha256), saveSize = live?.size ?: 0)
        write(record, full.toJson().toString().toByteArray())
        return full
    }

    /**
     * Puts the agreed save into the player's own, after [keep] put the one there into the save
     * history. [keepUncertain] does the same for a save that may not count. Safe to call again after
     * the app died anywhere in it.
     */
    suspend fun settle(keep: suspend (LinkMatch) -> Boolean, keepUncertain: suspend (LinkMatch) -> Boolean): Settled {
        val match = match ?: return Settled.IN_PLACE
        putLiveBack(match)
        if (isApplied) return Settled.IN_PLACE
        val settled = place(match, keep)
        if (settled == Settled.NOT_KEPT) return settled
        if (!match.with.isHost && saves.preparedFrames.isNotEmpty()) {
            return if (fileUncertain(keep, keepUncertain)) Settled.IN_DOUBT else Settled.NOT_KEPT
        }
        write(applied, ByteArray(0))
        return settled
    }

    /**
     * Puts the last save that may not count into the save history, and leaves the player's own alone.
     */
    suspend fun fileUncertain(keep: suspend (LinkMatch) -> Boolean, keepUncertain: suspend (LinkMatch) -> Boolean): Boolean {
        val match = match ?: return true
        val frame = saves.preparedFrames.lastOrNull() ?: return true
        if (filed.textOrNull() == frame.toString()) return true
        val save = ownSize(match, saves.preparedSave(frame)) ?: return true
        val isOwn = save.contentEquals(File(match.savePath).bytesOrNull())
        if (!keep(match) || !isOwn && !keepBeside(match, save, keepUncertain)) return false
        write(filed, frame.toString().toByteArray())
        return true
    }

    private suspend fun place(match: LinkMatch, keep: suspend (LinkMatch) -> Boolean): Settled {
        val frame = saves.decidedFrame ?: return Settled.IN_PLACE
        val result = ownSize(match, saves.decidedSave()) ?: return Settled.IN_PLACE
        val live = File(match.savePath)
        val current = live.bytesOrNull()
        val (placedFrame, placedHash) = placed.textOrNull()?.split(' ') ?: listOf(null, null)
        if (placedFrame == frame.toString()) return Settled.IN_PLACE
        val currentHash = current?.let(ConfigBackupStore::sha256)
        val isAlreadyThere = current.contentEquals(result)
        val isUntouched = isAlreadyThere || currentHash == match.saveHash || currentHash != null && currentHash == placedHash
        if (!isAlreadyThere && !keep(match)) return Settled.NOT_KEPT
        if (isUntouched) {
            live.parentFile?.mkdirs()
            write(live, result)
        } else if (!keepBeside(match, result, keep)) {
            return Settled.NOT_KEPT
        }
        write(placed, "$frame ${ConfigBackupStore.sha256(result)}".toByteArray())
        return if (isUntouched) Settled.IN_PLACE else Settled.IN_HISTORY
    }

    private suspend fun keepBeside(match: LinkMatch, save: ByteArray, keep: suspend (LinkMatch) -> Boolean): Boolean {
        val live = File(match.savePath)
        live.parentFile?.mkdirs()
        write(setAside, live.bytesOrNull() ?: NO_SAVE)
        return try {
            write(live, save)
            keep(match)
        } finally {
            putLiveBack(match)
        }
    }

    private fun putLiveBack(match: LinkMatch) {
        val own = setAside.bytesOrNull() ?: return
        val live = File(match.savePath)
        if (own.contentEquals(NO_SAVE)) live.delete() else write(live, own)
        setAside.delete()
    }

    fun delete() {
        folder.deleteRecursively()
    }

    private fun ownSize(match: LinkMatch, save: ByteArray?): ByteArray? =
        save?.takeIf { it.isNotEmpty() }?.let { LinkedSaveFormat.toOwnSize(it, match.saveSize) }

    private fun File.bytesOrNull(): ByteArray? = takeIf(File::isFile)?.readBytes()

    private fun File.textOrNull(): String? = takeIf(File::isFile)?.readText()

    private fun write(target: File, bytes: ByteArray) {
        if (!AtomicFiles.write(target, bytes)) throw IOException("couldn't write ${target.name}")
    }

    private companion object {
        const val NO_FRAME = "none"
        val NO_SAVE = ByteArray(0)
    }
}
