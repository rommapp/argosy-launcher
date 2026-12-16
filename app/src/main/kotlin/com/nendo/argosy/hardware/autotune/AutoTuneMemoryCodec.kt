package com.nendo.argosy.hardware.autotune

/**
 * [AutoTuneMemory] as one line of text: each unit's floor as `step,busy,strength` or `-`, joined
 * by `;`, then `|`, then each unit's settled step or `-`. Text that does not parse decodes to null.
 */
object AutoTuneMemoryCodec {
    private const val UNITS = ";"
    private const val FIELDS = ","
    private const val PARTS = "|"
    private const val NONE = "-"

    fun encode(memory: AutoTuneMemory): String =
        memory.floors.joinToString(UNITS) { floor ->
            floor?.let { listOf(it.step, it.busyAtFloor, it.strength).joinToString(FIELDS) } ?: NONE
        } + PARTS + memory.settledSteps.joinToString(UNITS) { it?.toString() ?: NONE }

    fun decode(text: String?): AutoTuneMemory? {
        val parts = text?.split(PARTS)?.takeIf { it.size == 2 } ?: return null
        val floors = units(parts[0]).map { unit ->
            if (unit == NONE) return@map null
            val fields = unit.split(FIELDS).map { it.toIntOrNull() ?: return null }
            if (fields.size != 3) return null
            UnitFloor(fields[0], fields[1], fields[2])
        }
        val settled = units(parts[1]).map { unit -> if (unit == NONE) null else unit.toIntOrNull() ?: return null }
        return AutoTuneMemory(floors, settled)
    }

    private fun units(part: String): List<String> = if (part.isEmpty()) emptyList() else part.split(UNITS)
}
