package com.nendo.argosy.data.emulator

import com.nendo.argosy.util.ProcessUptime

enum class OrphanVerdict { RESUME, RECHECK, END }

fun orphanVerdict(onScreen: Boolean?, msSinceProcessStart: Long): OrphanVerdict = when {
    onScreen != false -> OrphanVerdict.RESUME
    ProcessUptime.insideVerdictGrace(msSinceProcessStart) -> OrphanVerdict.RECHECK
    else -> OrphanVerdict.END
}
