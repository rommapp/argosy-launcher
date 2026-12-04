package com.nendo.argosy.data.platform

import com.nendo.argosy.data.local.entity.PlatformEntity
import com.nendo.argosy.data.model.PlatformSystem

data class PlatformSettingsCandidate(
    val id: Long,
    val hasEmulatorDefault: Boolean,
    val hasSettings: Boolean
)

data class SystemSettingsCandidate(
    val platformId: Long,
    val id: Long,
    val hasEmulatorDefault: Boolean,
    val hasSettings: Boolean
)

data class SettingsRehome(
    val from: Long,
    val to: Long,
    val fromWins: Boolean
)

data class PlatformSystemId(
    val platformId: Long,
    val systemId: Long
)

/**
 * Rules for platform rows that hold one system. A RomM row and the local scan rows of the same
 * slug are one system while the slug has a single RomM row; store rows with fixed ids and RomM
 * slugs split across several rows stay on their own.
 */
object PlatformSystems {

    private val settingsPrecedence = compareBy<PlatformSettingsCandidate>(
        { it.hasEmulatorDefault },
        { it.hasSettings },
        { LocalPlatformIds.isLocalRomPlatform(it.id) },
        { it.id }
    )

    /**
     * The row whose per-platform settings apply to every row of the system: the row holding an
     * emulator default, else a row holding any other platform setting, else the local scan row,
     * else the RomM row. [candidates] are the rows of [platformId]'s system; with none,
     * [platformId] itself.
     */
    fun settingsPlatformId(platformId: Long, candidates: List<PlatformSettingsCandidate>): Long =
        candidates.maxWithOrNull(settingsPrecedence)?.id ?: platformId

    fun settingsPlatformIds(rows: List<SystemSettingsCandidate>): Map<Long, Long> =
        rows.groupBy { it.platformId }.mapValues { (platformId, members) ->
            settingsPlatformId(
                platformId,
                members.map { PlatformSettingsCandidate(it.id, it.hasEmulatorDefault, it.hasSettings) }
            )
        }

    /**
     * Where the settings of [platformId] go when the rows in [leaving] are deleted: to the row of
     * its system that would hold the settings once they are gone. [SettingsRehome.fromWins] is set
     * when [platformId] holds the settings in force today. Null when it holds none or no row of its
     * system stays.
     */
    fun settingsRehome(
        platformId: Long,
        candidates: List<PlatformSettingsCandidate>,
        leaving: Set<Long>
    ): SettingsRehome? {
        val own = candidates.firstOrNull { it.id == platformId } ?: return null
        if (!own.hasEmulatorDefault && !own.hasSettings) return null
        val heir = candidates.filter { it.id !in leaving }.maxWithOrNull(settingsPrecedence) ?: return null
        return SettingsRehome(platformId, heir.id, fromWins = settingsPlatformId(platformId, candidates) == platformId)
    }

    /**
     * Folds [rows] into one entry per system, in the order of each system's standing row: the RomM
     * row where one is listed, else the first listed row. A row missing from [systemIds] stands
     * alone.
     */
    fun group(rows: List<PlatformEntity>, systemIds: List<PlatformSystemId>): List<PlatformSystem> {
        val systemOf = systemIds.associate { it.platformId to it.systemId }
        val position = rows.withIndex().associate { it.value.id to it.index }
        return rows.groupBy { systemOf[it.id] ?: it.id }.values
            .map { members ->
                val standing = members.firstOrNull { it.id > 0 } ?: members.first()
                PlatformSystem(
                    platform = standing.copy(gameCount = members.sumOf { it.gameCount }),
                    memberIds = members.map { it.id }
                )
            }
            .sortedBy { position.getValue(it.platform.id) }
    }
}
