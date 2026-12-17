package com.nendo.argosy.data.emulator.definitions

import android.content.Context
import com.nendo.argosy.util.Logger
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

private fun readBundledAsset(context: Context): String? =
    runCatching { context.assets.open(TrustedDefinitionStore.ASSET_NAME).use { it.readBytes().decodeToString() } }
        .onFailure { Logger.error("TrustedDefinitionStore", "Failed to read the bundled emulator definitions", it) }
        .getOrNull()

enum class DownloadedReplacement {
    REPLACED,
    OLDER_THAN_BUNDLED,
    NEEDS_NEWER_APP,
    INVALID,
    WRITE_FAILED
}

/**
 * The trusted emulator definitions: the copy downloaded by this [appVersion] of Argosy, or the
 * asset bundled with it. A copy downloaded by another version is dropped, so an app update never
 * runs on definitions older than the ones it ships.
 */
@Singleton
class TrustedDefinitionStore internal constructor(
    private val readBundled: () -> String?,
    private val dir: File,
    private val appVersion: Long
) {
    @Inject
    constructor(@ApplicationContext context: Context) : this(
        readBundled = { readBundledAsset(context) },
        dir = File(context.filesDir, DIR_NAME),
        appVersion = com.nendo.argosy.BuildConfig.VERSION_CODE.toLong()
    )

    private val downloaded: File get() = File(dir, ASSET_NAME)
    private val etagFile: File get() = File(dir, ETAG_NAME)
    private val versionFile: File get() = File(dir, VERSION_NAME)

    /**
     * Reads the downloaded copy, or the bundled asset when there is none, it fails to load, or
     * another app version downloaded it. A downloaded copy that is not used is deleted with its ETag.
     */
    fun load(): DefinitionLoadResult {
        if (downloaded.isFile && downloadedVersion() != appVersion) {
            Logger.info(TAG, "Dropping emulator definitions downloaded by another app version")
            discardDownloaded()
        }
        readDownloaded()?.let { text ->
            if (isOlderThanBundled(text)) {
                Logger.warn(TAG, "Discarding downloaded emulator definitions older than the bundled ones")
                discardDownloaded()
                return@let
            }
            val result = loadTrusted(text)
            if (result.errors.isEmpty()) return result
            Logger.warn(TAG, "Discarding downloaded emulator definitions: ${describe(result)}")
            discardDownloaded()
        }
        val bundled = readBundled() ?: return DefinitionLoadResult.EMPTY
        return loadBundled(bundled).also { result ->
            if (result.errors.isNotEmpty()) Logger.error(TAG, "Bundled emulator definitions: ${describe(result)}")
        }
    }

    fun etag(): String? = runCatching { etagFile.takeIf { it.isFile }?.readText()?.trim() }
        .getOrNull()
        ?.takeIf { it.isNotEmpty() && downloaded.isFile }

    /**
     * Keeps [bytes] as the downloaded copy when they load without an error, through a temporary
     * file that replaces the copy only once complete, and records [etag]. Any outcome other than
     * [DownloadedReplacement.REPLACED] leaves the previous copy in place.
     */
    fun replaceDownloaded(bytes: ByteArray, etag: String?): DownloadedReplacement {
        val text = bytes.decodeToString()
        if (isOlderThanBundled(text)) {
            Logger.warn(TAG, "Refusing downloaded emulator definitions older than the bundled ones")
            return DownloadedReplacement.OLDER_THAN_BUNDLED
        }
        val result = loadTrusted(text)
        if (result.errors.isNotEmpty()) {
            Logger.warn(TAG, "Refusing downloaded emulator definitions: ${describe(result)}")
            val tooNew = result.errors.any { it.code == DefinitionErrorCode.UNSUPPORTED_SCHEMA_VERSION }
            return if (tooNew) DownloadedReplacement.NEEDS_NEWER_APP else DownloadedReplacement.INVALID
        }
        if (!writeAtomically(downloaded, bytes)) return DownloadedReplacement.WRITE_FAILED
        if (!writeAtomically(versionFile, appVersion.toString().toByteArray(Charsets.UTF_8))) {
            discardDownloaded()
            return DownloadedReplacement.WRITE_FAILED
        }
        if (etag.isNullOrBlank()) {
            etagFile.delete()
        } else if (!writeAtomically(etagFile, etag.toByteArray(Charsets.UTF_8))) {
            etagFile.delete()
        }
        return DownloadedReplacement.REPLACED
    }

    private fun readDownloaded(): String? {
        val file = downloaded
        if (!file.isFile) return null
        return runCatching { file.readBytes().decodeToString() }
            .onFailure { Logger.warn(TAG, "Failed to read downloaded emulator definitions", it) }
            .getOrNull()
    }

    private fun isOlderThanBundled(text: String): Boolean {
        val bundled = readBundled()?.let(EmulatorDefinitionLoader::declaredRelease) ?: return false
        val downloaded = EmulatorDefinitionLoader.declaredRelease(text) ?: return false
        return downloaded < bundled
    }

    private fun downloadedVersion(): Long? =
        runCatching { versionFile.takeIf { it.isFile }?.readText()?.trim()?.toLongOrNull() }.getOrNull()

    private fun discardDownloaded() {
        downloaded.delete()
        etagFile.delete()
        versionFile.delete()
    }

    private fun writeAtomically(target: File, bytes: ByteArray): Boolean {
        val temp = File(target.parentFile, "${target.name}$TEMP_SUFFIX")
        val written = runCatching {
            target.parentFile?.mkdirs()
            temp.writeBytes(bytes)
            temp.length() == bytes.size.toLong() && temp.renameTo(target)
        }.onFailure { Logger.warn(TAG, "Failed to write ${target.name}", it) }.getOrDefault(false)
        if (!written) temp.delete()
        return written
    }

    private fun describe(result: DefinitionLoadResult): String =
        result.errors.joinToString { error -> error.code.name + (error.detail?.let { " ($it)" }.orEmpty()) }

    companion object {
        private const val TAG = "TrustedDefinitionStore"
        const val ASSET_NAME = "emulators.jsonc"
        private const val DIR_NAME = "emulator-definitions"
        private const val ETAG_NAME = "emulators.etag"
        private const val VERSION_NAME = "emulators.version"
        private const val TEMP_SUFFIX = ".writing"

        fun loadTrusted(text: String): DefinitionLoadResult =
            EmulatorDefinitionLoader.load(listOf(DefinitionFileContent(ASSET_NAME, text)), DefinitionTier.Trusted)

        /**
         * Loads the asset bundled with this build, which ships with it and so is never too new for it.
         */
        fun loadBundled(text: String): DefinitionLoadResult =
            EmulatorDefinitionLoader.load(
                listOf(DefinitionFileContent(ASSET_NAME, text)),
                DefinitionTier.Trusted,
                appVersion = null
            )
    }
}
