package com.nendo.argosy.data.emulator

import com.nendo.argosy.util.Logger
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "SwitchContentReader"
private const val SIGIL_SWITCH_SLUG = "switch"
private const val PATCH_SUFFIX = "800"

/**
 * What a Switch-family package holds, read from inside the file: the application id it belongs
 * to, the native app that plays that id, and whether it is the game itself, an update, add-on
 * content or a native build.
 */
data class SwitchPackage(
    val applicationId: String,
    val app: NativeBuildApp,
    val kind: Kind,
    val fromBinary: Boolean
) {
    enum class Kind { APPLICATION, UPDATE, ADD_ON, BUILD }

    val isAddOn: Boolean get() = kind == Kind.UPDATE || kind == Kind.ADD_ON
}

/**
 * Reads [SwitchPackage]s from dumps (nsp, xci, nsz, xcz) and native builds (nup), cached per file
 * stamp (path, size, modification time). A build counts only when its id came from the file's
 * contents; its name never decides the id. Blocking: call off the main thread.
 */
@Singleton
class SwitchContentReader @Inject constructor(
    private val titleIdExtractor: TitleIdExtractor
) {
    private class Entry(val pkg: SwitchPackage?)

    private val byStamp = ConcurrentHashMap<String, Entry>()

    fun read(file: File): SwitchPackage? {
        if (!isNativeBuildFile(file) && !isSwitchDumpFile(file)) return null
        val stamp = "${file.absolutePath}|${file.lastModified()}|${file.length()}"
        byStamp[stamp]?.let { return it.pkg }
        val pkg = runCatching { extract(file) }
            .onFailure { Logger.warn(TAG, "could not read ${file.name}", it) }
            .getOrNull()
        byStamp[stamp] = Entry(pkg)
        return pkg
    }

    private fun extract(file: File): SwitchPackage? {
        val result = titleIdExtractor.extractTitleIdWithSource(file, SIGIL_SWITCH_SLUG) ?: return null
        val isBuild = isNativeBuildFile(file)
        if (isBuild && !result.fromBinary) return null
        val raw = result.rawSerial.ifBlank { result.titleId }.trim().uppercase()
        val app = NativeBuildApp.forTitleId(raw) ?: NativeBuildApp.forTitleId(result.titleId) ?: return null
        val applicationId = app.applicationId(raw) ?: app.applicationId(result.titleId) ?: return null
        val kind = when {
            isBuild -> SwitchPackage.Kind.BUILD
            result.switchContent == TitleIdResult.SwitchContent.PATCH -> SwitchPackage.Kind.UPDATE
            result.switchContent == TitleIdResult.SwitchContent.ADD_ON -> SwitchPackage.Kind.ADD_ON
            result.switchContent == TitleIdResult.SwitchContent.APPLICATION -> SwitchPackage.Kind.APPLICATION
            raw == applicationId -> SwitchPackage.Kind.APPLICATION
            raw.endsWith(PATCH_SUFFIX) -> SwitchPackage.Kind.UPDATE
            else -> SwitchPackage.Kind.ADD_ON
        }
        return SwitchPackage(applicationId, app, kind, result.fromBinary)
    }
}
