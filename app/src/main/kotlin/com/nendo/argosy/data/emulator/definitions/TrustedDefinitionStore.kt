package com.nendo.argosy.data.emulator.definitions

import android.content.Context
import com.nendo.argosy.BuildConfig
import com.nendo.argosy.data.remote.github.VersionInfo
import com.nendo.argosy.util.Logger
import dagger.hilt.android.qualifiers.ApplicationContext
import org.json.JSONObject
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * One of the files Argosy ships in its assets and refreshes from the main branch. [baseName] names
 * the asset and the files the downloaded copy is kept in.
 */
enum class TrustedFile(private val baseName: String) {
    EMULATORS("emulators"),
    SAVE_RULES("save-rules");

    val assetName: String get() = "$baseName.jsonc"
    val etagName: String get() = "$baseName.etag"
    val versionName: String get() = "$baseName.version"
}

private fun readBundledAsset(context: Context, file: TrustedFile): String? =
    runCatching { context.assets.open(file.assetName).use { it.readBytes().decodeToString() } }
        .onFailure { Logger.error("TrustedDefinitionStore", "Failed to read the bundled ${file.assetName}", it) }
        .getOrNull()

enum class DownloadedReplacement {
    REPLACED,
    OLDER_THAN_BUNDLED,
    NEEDS_NEWER_APP,
    INVALID,
    WRITE_FAILED
}

/**
 * The trusted emulator definitions and save rules: for each [TrustedFile], the copy downloaded by
 * this [appVersion] of Argosy, or the asset bundled with it. A copy downloaded by another version
 * is dropped, so an app update never runs on files older than the ones it ships.
 */
@Singleton
class TrustedDefinitionStore internal constructor(
    private val readBundled: (TrustedFile) -> String?,
    private val dir: File,
    private val appVersion: Long
) {
    @Inject
    constructor(@ApplicationContext context: Context) : this(
        readBundled = { file -> readBundledAsset(context, file) },
        dir = File(context.filesDir, DIR_NAME),
        appVersion = BuildConfig.VERSION_CODE.toLong()
    )

    /**
     * Reads each file's downloaded copy, or its bundled asset when there is none, it is older than
     * the asset, or another app version downloaded it. When the files do not load together, every
     * downloaded copy is deleted with its ETag and the bundled pair loads.
     */
    fun load(): DefinitionLoadResult {
        val downloaded = TrustedFile.entries.associateWith(::usableDownload)
        if (downloaded.values.any { it != null }) {
            val result = loadFiles { file -> downloaded[file] ?: bundled(file) }
            if (result.errors.isEmpty()) return result
            Logger.warn(TAG, "Discarding downloaded definitions: ${describe(result.errors)}")
            TrustedFile.entries.forEach(::discardDownloaded)
        }
        return loadFiles(::bundled).also { result ->
            if (result.errors.isNotEmpty()) Logger.error(TAG, "Bundled definitions: ${describe(result.errors)}")
        }
    }

    fun etag(file: TrustedFile): String? = runCatching { stored(file.etagName).takeIf { it.isFile }?.readText()?.trim() }
        .getOrNull()
        ?.takeIf { it.isNotEmpty() && stored(file.assetName).isFile }

    /**
     * Keeps [bytes] as the downloaded copy of [file] when they load without an error beside the
     * other file in use, through a temporary file that replaces the copy only once complete, and
     * records [etag]. Any outcome other than [DownloadedReplacement.REPLACED] leaves the previous
     * copy in place.
     */
    fun replaceDownloaded(file: TrustedFile, bytes: ByteArray, etag: String?): DownloadedReplacement {
        val candidate = read(file, bytes.decodeToString(), BuildConfig.VERSION_NAME)
        if (isOlderThanBundled(file, candidate)) {
            Logger.warn(TAG, "Refusing a downloaded ${file.assetName} older than the bundled one")
            return DownloadedReplacement.OLDER_THAN_BUNDLED
        }
        val result = loadFiles { other -> if (other == file) candidate else usableDownload(other) ?: bundled(other) }
        if (result.errors.isNotEmpty()) {
            Logger.warn(TAG, "Refusing a downloaded ${file.assetName}: ${describe(result.errors)}")
            val tooNew = result.errors.any { it.code == DefinitionErrorCode.UNSUPPORTED_SCHEMA_VERSION }
            return if (tooNew) DownloadedReplacement.NEEDS_NEWER_APP else DownloadedReplacement.INVALID
        }
        if (!writeAtomically(stored(file.assetName), bytes)) return DownloadedReplacement.WRITE_FAILED
        if (!writeAtomically(stored(file.versionName), appVersion.toString().toByteArray(Charsets.UTF_8))) {
            discardDownloaded(file)
            return DownloadedReplacement.WRITE_FAILED
        }
        val etagFile = stored(file.etagName)
        if (etag.isNullOrBlank() || !writeAtomically(etagFile, etag.toByteArray(Charsets.UTF_8))) etagFile.delete()
        return DownloadedReplacement.REPLACED
    }

    private fun stored(name: String) = File(dir, name)

    private fun bundled(file: TrustedFile): TrustedText? = readBundled(file)?.let { read(file, it, appVersion = null) }

    private fun usableDownload(file: TrustedFile): TrustedText? {
        val copy = stored(file.assetName)
        if (!copy.isFile) return null
        if (downloadedVersion(file) != appVersion) {
            Logger.info(TAG, "Dropping the ${file.assetName} downloaded by another app version")
            discardDownloaded(file)
            return null
        }
        val text = runCatching { copy.readBytes().decodeToString() }
            .onFailure { Logger.warn(TAG, "Failed to read the downloaded ${file.assetName}", it) }
            .getOrNull() ?: return null
        val parsed = read(file, text, BuildConfig.VERSION_NAME)
        if (!isOlderThanBundled(file, parsed)) return parsed
        Logger.warn(TAG, "Discarding a downloaded ${file.assetName} older than the bundled one")
        discardDownloaded(file)
        return null
    }

    private fun isOlderThanBundled(file: TrustedFile, copy: TrustedText): Boolean {
        val bundled = readBundled(file)?.let(::headerRelease) ?: return false
        val downloaded = copy.root?.opt(SCHEMA_VERSION)?.let(EmulatorDefinitionLoader::releaseOf) ?: return false
        return downloaded < bundled
    }

    private fun headerRelease(text: String): VersionInfo? {
        val match = SCHEMA_VERSION_FIELD.find(text) ?: return null
        val (release, number) = match.destructured
        return EmulatorDefinitionLoader.releaseOf(release.ifEmpty { number.toIntOrNull() })
    }

    private fun downloadedVersion(file: TrustedFile): Long? =
        runCatching { stored(file.versionName).takeIf { it.isFile }?.readText()?.trim()?.toLongOrNull() }.getOrNull()

    private fun discardDownloaded(file: TrustedFile) {
        listOf(file.assetName, file.etagName, file.versionName).forEach { stored(it).delete() }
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

    private class TrustedText(val root: JSONObject?, val error: DefinitionLoadError?, val appVersion: String?)

    companion object {
        private const val TAG = "TrustedDefinitionStore"
        private const val DIR_NAME = "emulator-definitions"
        private const val TEMP_SUFFIX = ".writing"
        private const val SCHEMA_VERSION = "schemaVersion"
        private val SCHEMA_VERSION_FIELD = Regex(""""$SCHEMA_VERSION"\s*:\s*(?:"([^"]*)"|(\d+))""")

        /**
         * Loads [emulators] with [saveRules] as this build loads a downloaded pair. A null
         * [saveRules] stands for a file with no rules.
         */
        fun loadTrusted(emulators: String, saveRules: String? = null): DefinitionLoadResult =
            loadTexts(emulators, saveRules, BuildConfig.VERSION_NAME)

        /**
         * Loads the assets bundled with this build, which ship with it and so are never too new for it.
         */
        fun loadBundled(emulators: String, saveRules: String?): DefinitionLoadResult =
            loadTexts(emulators, saveRules, appVersion = null)

        private fun loadTexts(emulators: String, saveRules: String?, appVersion: String?): DefinitionLoadResult {
            val texts = mapOf(TrustedFile.EMULATORS to emulators, TrustedFile.SAVE_RULES to saveRules)
            return loadFiles { file -> texts[file]?.let { read(file, it, appVersion) } }
        }

        private fun read(file: TrustedFile, text: String, appVersion: String?): TrustedText {
            val (root, error) = EmulatorDefinitionLoader.readObject(file.assetName, text)
            return TrustedText(root, error, appVersion)
        }

        private fun loadFiles(source: (TrustedFile) -> TrustedText?): DefinitionLoadResult {
            val rulesName = TrustedFile.SAVE_RULES.assetName
            val rulesText = source(TrustedFile.SAVE_RULES)
            val rules = when {
                rulesText == null -> ParsedSaveRules.EMPTY
                rulesText.root == null -> ParsedSaveRules(errors = listOfNotNull(rulesText.error))
                else -> SaveRulesLoader.parse(rulesName, rulesText.root, rulesText.appVersion)
            }
            val emulatorsText = source(TrustedFile.EMULATORS)
            val loaded = when {
                emulatorsText == null -> DefinitionLoadResult.EMPTY
                emulatorsText.root == null ->
                    DefinitionLoadResult.EMPTY.copy(folderErrors = listOfNotNull(emulatorsText.error))
                else -> EmulatorDefinitionLoader.loadTrusted(
                    TrustedFile.EMULATORS.assetName, emulatorsText.root, rules, emulatorsText.appVersion
                )
            }
            val definedIds = loaded.definitions.map { it.id }.toSet()
            val (saveRules, saveErrors) = SaveRulesLoader.standalone(rulesName, rules, definedIds)
            return loaded.copy(
                folderErrors = loaded.folderErrors + rules.errors + saveErrors,
                saveRules = saveRules
            )
        }

        private fun describe(errors: List<DefinitionLoadError>): String = errors.joinToString { error ->
            "${error.fileName}: ${error.code.name}${error.detail?.let { " ($it)" }.orEmpty()}"
        }
    }
}
