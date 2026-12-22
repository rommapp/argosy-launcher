package com.nendo.argosy.libretro.slot

import android.os.Bundle
import androidx.core.os.bundleOf
import com.nendo.argosy.data.repository.MappingJson
import com.nendo.argosy.hardware.pad.PadSessionReport
import org.json.JSONObject

internal object PadSessionWire {
    fun toBundle(report: PadSessionReport): Bundle = bundleOf(
        SlotProtocol.KEY_GAME_ID to report.gameId,
        SlotProtocol.KEY_PLATFORM to report.platformSlug,
        SlotProtocol.KEY_DISPLAY_ID to report.displayId,
        SlotProtocol.KEY_IN_FRONT to report.inFront,
        SlotProtocol.KEY_SUSPENDED to report.suspended,
        SlotProtocol.KEY_MAPPINGS to JSONObject().apply {
            report.mappings.forEach { (controllerId, mapping) -> put(controllerId, MappingJson.encode(mapping)) }
        }.toString()
    )

    fun fromBundle(data: Bundle): PadSessionReport? = runCatching {
        val mappings = JSONObject(data.getString(SlotProtocol.KEY_MAPPINGS) ?: "{}")
        PadSessionReport(
            gameId = data.getLong(SlotProtocol.KEY_GAME_ID),
            platformSlug = data.getString(SlotProtocol.KEY_PLATFORM),
            displayId = data.getInt(SlotProtocol.KEY_DISPLAY_ID),
            inFront = data.getBoolean(SlotProtocol.KEY_IN_FRONT),
            suspended = data.getBoolean(SlotProtocol.KEY_SUSPENDED),
            mappings = mappings.keys().asSequence().associateWith { MappingJson.decode(mappings.getJSONObject(it)) }
        )
    }.getOrNull()
}
