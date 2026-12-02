package com.nendo.argosy.data.repository

import com.nendo.argosy.data.local.entity.FirmwareEntity

internal object SwitchFirmwareFiles {
    private val prodKeysName = Regex("prod.*\\.keys", RegexOption.IGNORE_CASE)
    private val versionPattern = Regex("\\d+(?:\\.\\d+)*")

    fun prodKeys(rows: List<FirmwareEntity>): FirmwareEntity? =
        rows.firstOrNull { it.localPath != null && prodKeysName.matches(it.fileName) }

    fun newestFirmwareZip(rows: List<FirmwareEntity>): FirmwareEntity? =
        rows.filter { it.localPath != null && it.fileName.endsWith(".zip", ignoreCase = true) }
            .maxWithOrNull(compareBy<FirmwareEntity, List<Int>>(VersionOrder) { versionOf(it.fileName) }
                .thenBy { it.fileName })

    internal fun versionOf(fileName: String): List<Int> =
        versionPattern.findAll(fileName)
            .map { match -> match.value.split('.').map { it.toIntOrNull() ?: 0 } }
            .maxWithOrNull(VersionOrder)
            .orEmpty()

    private object VersionOrder : Comparator<List<Int>> {
        override fun compare(a: List<Int>, b: List<Int>): Int {
            for (i in 0 until maxOf(a.size, b.size)) {
                val diff = a.getOrElse(i) { 0 }.compareTo(b.getOrElse(i) { 0 })
                if (diff != 0) return diff
            }
            return 0
        }
    }
}
