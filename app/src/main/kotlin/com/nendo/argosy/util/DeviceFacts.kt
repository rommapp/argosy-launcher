package com.nendo.argosy.util

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.Environment
import android.os.StatFs
import java.util.Locale

private const val INITIALS_MAX_LENGTH = 3
private val nameThenNumber = Regex("^(\\p{L}{3,})(\\d+)$")

data class DeviceFacts(
    val maker: String,
    val model: String,
    val androidVersion: String,
    val securityPatch: String,
    val processor: String?,
    val memoryBytes: Long,
    val storageFreeBytes: Long,
    val storageTotalBytes: Long
)

fun readDeviceFacts(context: Context): DeviceFacts {
    val memory = ActivityManager.MemoryInfo()
    context.getSystemService(ActivityManager::class.java).getMemoryInfo(memory)
    val storage = StatFs(Environment.getDataDirectory().path)
    return DeviceFacts(
        maker = makerLabel(Build.MANUFACTURER),
        model = modelLabel(Build.MANUFACTURER, Build.MODEL),
        androidVersion = Build.VERSION.RELEASE,
        securityPatch = Build.VERSION.SECURITY_PATCH,
        processor = processorModel(),
        memoryBytes = memory.totalMem,
        storageFreeBytes = storage.availableBytes,
        storageTotalBytes = storage.totalBytes
    )
}

/**
 * The processor's model name, null where Android doesn't tell. Before Android 12 it never does.
 */
fun processorModel(): String? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
    return Build.SOC_MODEL.takeIf { it.isNotBlank() && it != Build.UNKNOWN }
}

internal fun makerLabel(manufacturer: String): String {
    val name = manufacturer.trim()
    return if (name.length <= INITIALS_MAX_LENGTH) name.uppercase(Locale.ROOT) else name.replaceFirstChar { it.uppercase(Locale.ROOT) }
}

internal fun modelLabel(manufacturer: String, model: String): String {
    val maker = manufacturer.trim()
    val own = if (maker.isNotEmpty() && model.startsWith("$maker ", ignoreCase = true)) {
        model.substring(maker.length).trim()
    } else {
        model.trim()
    }
    return own.split(" ").joinToString(" ") { it.replace(nameThenNumber, "$1 $2") }
}
