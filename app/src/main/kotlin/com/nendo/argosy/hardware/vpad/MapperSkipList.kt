package com.nendo.argosy.hardware.vpad

import android.content.Context
import android.view.InputDevice
import com.nendo.argosy.core.input.ControllerDetector
import com.nendo.argosy.util.Logger
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * The names a handheld's key mapper leaves alone, as the mapper itself keeps them. [build] is null
 * where the mapper is missing or its calls aren't known, and then nothing else is asked of it.
 */
interface MapperNames {
    val build: String?
    fun list(): List<String>?
    fun add(name: String): Boolean
    fun remove(name: String): Boolean
}

/**
 * How a Joy-Con the mapper has taken over can be used again: by [RECONNECT]ing it, or not at all
 * while the mapper is [UNKNOWN].
 */
enum class HeldJoyCon { RECONNECT, UNKNOWN }

/**
 * Asks the mapper to leave Joy-Cons alone, and Argosy's virtual pads while they exist. Its copy of a
 * right Joy-Con has no stick, and a copied Argosy Pn stops being one. Only names added here are
 * ever removed, and a build that doesn't keep a name isn't asked again. Blocking.
 */
class MapperSkipList internal constructor(private val mapper: MapperNames, private val file: File) {
    private data class Kept(val added: Set<String> = emptySet(), val confirmedBuild: String = "", val refusedBuild: String = "")

    constructor(context: Context) : this(
        HandheldMapperBlacklist.names(context),
        File(VpadLauncher.directory(context), FILE_NAME)
    )

    @Synchronized
    fun sync(withVirtualPads: Boolean) {
        val build = mapper.build ?: return
        val kept = read()
        if (kept.refusedBuild == build) return
        val current = mapper.list() ?: return
        val wanted = if (withVirtualPads) JOY_CONS + VIRTUAL_PADS else JOY_CONS
        val missing = wanted - current.toSet()
        val obsolete = kept.added - wanted
        if (missing.isEmpty() && obsolete.isEmpty() && kept.confirmedBuild == build) return
        write(kept.copy(added = kept.added + missing))
        missing.forEach(mapper::add)
        obsolete.filter { it in current }.forEach(mapper::remove)
        val after = mapper.list()?.toSet() ?: return
        val holds = after.containsAll(wanted)
        write(
            Kept(
                added = (kept.added + missing) intersect after,
                confirmedBuild = if (holds) build else "",
                refusedBuild = if (holds) "" else build
            )
        )
        Logger.info(TAG, "mapper $build | added=$missing removed=$obsolete kept=$holds")
    }

    /**
     * What to tell a player about a Joy-Con the mapper holds, or null while it holds none.
     */
    fun heldJoyCon(devices: List<InputDevice> = connected()): HeldJoyCon? {
        if (devices.none { ControllerDetector.isMapperId(it.vendorId, it.productId) && it.name in JOY_CONS }) return null
        val build = mapper.build
        return if (build != null && read().confirmedBuild == build) HeldJoyCon.RECONNECT else HeldJoyCon.UNKNOWN
    }

    private fun connected(): List<InputDevice> = InputDevice.getDeviceIds().toList().mapNotNull { InputDevice.getDevice(it) }

    private fun read(): Kept {
        val json = runCatching { JSONObject(file.readText()) }.getOrNull() ?: return Kept()
        val names = json.optJSONArray("added")
        return Kept(
            added = (0 until (names?.length() ?: 0)).mapNotNullTo(mutableSetOf()) { names?.optString(it) },
            confirmedBuild = json.optString("confirmedBuild"),
            refusedBuild = json.optString("refusedBuild")
        )
    }

    private fun write(kept: Kept) {
        file.parentFile?.mkdirs()
        val json = JSONObject()
            .put("added", JSONArray(kept.added.sorted()))
            .put("confirmedBuild", kept.confirmedBuild)
            .put("refusedBuild", kept.refusedBuild)
        runCatching { file.writeText(json.toString()) }.onFailure { Logger.warn(TAG, "skip list not remembered", it) }
    }

    companion object {
        private const val TAG = "MapperSkipList"
        private const val FILE_NAME = "mapper_skip.json"

        /**
         * What the kernel's hid-nintendo driver has named the two halves over the years.
         */
        val JOY_CONS = setOf("Nintendo Switch Left Joy-Con", "Nintendo Switch Right Joy-Con", "Joy-Con (L)", "Joy-Con (R)")
        val VIRTUAL_PADS = (1..VirtualPadLayout.PAD_COUNT).mapTo(mutableSetOf(), VirtualPadLayout::padName) + VirtualPadLayout.KEYS_NAME
    }
}
