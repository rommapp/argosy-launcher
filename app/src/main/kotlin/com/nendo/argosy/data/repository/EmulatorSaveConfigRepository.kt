package com.nendo.argosy.data.repository

import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.emulator.RetroArchPathResolver
import com.nendo.argosy.data.emulator.SavePathConfig
import com.nendo.argosy.data.emulator.SavePathRegistry
import com.nendo.argosy.data.emulator.savepath.EmulatorConfigSaveFolders
import com.nendo.argosy.data.local.dao.EmulatorSaveConfigDao
import com.nendo.argosy.data.local.entity.EmulatorSaveConfigEntity
import com.nendo.argosy.data.platform.PlatformDefinitions
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import java.io.File
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class EmulatorSaveConfigRepository @Inject constructor(
    private val emulatorSaveConfigDao: EmulatorSaveConfigDao,
    private val configSaveFolders: EmulatorConfigSaveFolders
) {
    private val _savePathChanges = MutableSharedFlow<String>(extraBufferCapacity = CHANGE_BUFFER)

    /**
     * The save-config id of every user save path set or cleared, as it is written.
     */
    val savePathChanges: SharedFlow<String> = _savePathChanges.asSharedFlow()

    suspend fun getByEmulator(emulatorId: String): EmulatorSaveConfigEntity? =
        emulatorSaveConfigDao.getByEmulator(emulatorId)

    /**
     * The ROM's folder when [config]'s saves live beside the ROM: the user switched that on, or
     * the emulator saves there by default and the user has chosen no folder of their own.
     */
    suspend fun besideRomDir(config: SavePathConfig, platformSlug: String?, romPath: String?): String? {
        if (romPath == null || !savesBesideRom(config, platformSlug)) return null
        return File(romPath).parent
    }

    suspend fun savesBesideRom(config: SavePathConfig, platformSlug: String?): Boolean {
        if (userSavesBesideRom(config.emulatorId, platformSlug)) return true
        return config.savesBesideRom &&
            (config.emulatorId == EmulatorRegistry.BUILTIN_ID ||
                storedUserSavePath(config.emulatorId, platformSlug) == null)
    }

    /**
     * Whether the user switched on saving beside the ROM for [emulatorId] on [platformSlug].
     */
    suspend fun userSavesBesideRom(emulatorId: String, platformSlug: String?): Boolean =
        rowInCharge(rowsOf(emulatorId), scopeOf(emulatorId, platformSlug))?.savesBesideRom == true

    /**
     * Whether the folder [emulatorId] saves [platformSlug] games in is one the user picked for that
     * emulator, for this platform or for one it follows.
     */
    suspend fun hasUserSavePath(emulatorId: String, platformSlug: String?): Boolean =
        rowInCharge(rowsOf(emulatorId), scopeOf(emulatorId, platformSlug))?.hasUserFolder == true

    private suspend fun rowsOf(emulatorId: String): List<EmulatorSaveConfigEntity> =
        listOfNotNull(emulatorSaveConfigDao.getByEmulator(emulatorId)) + emulatorSaveConfigDao.getPlatformRows(emulatorId)

    private fun rowInCharge(rows: List<EmulatorSaveConfigEntity>, scope: String): EmulatorSaveConfigEntity? =
        rows.platformRow(scope)
            ?: rows.filter { it.holdsChoice && it.suits(scope) }
                .minWithOrNull(compareBy({ it.platformSlug.isNotEmpty() }, { it.id }))

    private fun EmulatorSaveConfigEntity.suits(scope: String): Boolean = when {
        scope.isEmpty() -> true
        platformSlug.isEmpty() -> !SavePathRegistry.isOtherPlatformsFolder(emulatorId, scope, savePathPattern)
        else -> SavePathRegistry.sharesSaveFolder(emulatorId, platformSlug, scope)
    }

    private fun List<EmulatorSaveConfigEntity>.platformRow(scope: String): EmulatorSaveConfigEntity? =
        if (scope.isEmpty()) null else firstOrNull { it.platformSlug == scope }

    private val EmulatorSaveConfigEntity.hasUserFolder: Boolean
        get() = isUserOverride && savePathPattern.isNotBlank()

    private val EmulatorSaveConfigEntity.holdsChoice: Boolean
        get() = hasUserFolder || savesBesideRom

    private fun scopeOf(emulatorId: String, platformSlug: String?): String = when {
        platformSlug.isNullOrBlank() -> ""
        emulatorId == EmulatorRegistry.BUILTIN_ID || RetroArchPathResolver.isRetroArch(emulatorId) -> ""
        else -> PlatformDefinitions.getCanonicalSlug(platformSlug)
    }

    private suspend fun platformRowToEdit(emulatorId: String, scope: String): EmulatorSaveConfigEntity {
        val rows = rowsOf(emulatorId)
        rows.platformRow(scope)?.let { return it }
        val followed = rowInCharge(rows, scope)
        return EmulatorSaveConfigEntity(
            emulatorId = emulatorId,
            platformSlug = scope,
            savePathPattern = followed?.takeIf { it.hasUserFolder }?.savePathPattern.orEmpty(),
            isAutoDetected = false,
            isUserOverride = followed?.hasUserFolder == true,
            savesBesideRom = followed?.savesBesideRom == true
        )
    }

    /**
     * The save path a user set for [emulatorId] on [platformSlug], or on a platform it follows,
     * else one set for a sibling build of the same emulator, such as `ppsspp_gold` for `ppsspp`.
     * Null when there is none. A save-config id such as `dolphin_wii` has no siblings.
     */
    suspend fun resolveUserSavePath(emulatorId: String, platformSlug: String?, emulatorPackage: String?): String? =
        storedUserSavePath(emulatorId, platformSlug)?.let { SavePathRegistry.pathForPackage(it, emulatorPackage) }

    /**
     * Clears the user choice [resolveUserSavePath] answers with for [emulatorId], including one
     * inherited from a sibling build of the same emulator.
     */
    suspend fun resetUserSavePath(emulatorId: String, platformSlug: String?) {
        val source = userSavePathSource(emulatorId, platformSlug) ?: return
        resetSavePath(source.emulatorId, platformSlug)
    }

    private suspend fun storedUserSavePath(emulatorId: String, platformSlug: String?): String? =
        userSavePathSource(emulatorId, platformSlug)?.savePathPattern

    private suspend fun userSavePathSource(emulatorId: String, platformSlug: String?): EmulatorSaveConfigEntity? {
        val scope = scopeOf(emulatorId, platformSlug)
        val rows = rowsOf(emulatorId)
        rowInCharge(rows, scope)?.takeIf { it.hasUserFolder }?.let { return it }
        if (rows.platformRow(scope) != null) return null

        if (EmulatorRegistry.getById(emulatorId) == null) return null

        val slug = platformSlug?.takeIf { it.isNotBlank() } ?: return null
        val base = EmulatorRegistry.familyBaseIdFor(emulatorId)
        val siblings = EmulatorRegistry.getForPlatform(slug)
            .map { it.id }
            .filter { it != emulatorId && EmulatorRegistry.familyBaseIdFor(it) == base }
            .toSet()
        if (siblings.isEmpty()) return null

        return emulatorSaveConfigDao.getAll()
            .filter { it.emulatorId in siblings }
            .groupBy { it.emulatorId }
            .values
            .firstNotNullOfOrNull { rows -> rowInCharge(rows, scope)?.takeIf { it.hasUserFolder } }
    }

    /**
     * The folder Argosy uses for [emulatorId] when no user choice exists: the one the installed
     * emulator reports in its own settings, else the packaged folder Argosy settled on, which
     * [setEvaluatedSavePath] writes once and only [resetSavePath] clears.
     */
    suspend fun resolveEvaluatedSavePath(emulatorId: String, platformSlug: String?, emulatorPackage: String?): String? =
        configSaveFolders.saveRootFor(emulatorId, emulatorPackage)
            ?: storedEvaluatedSavePath(emulatorId, platformSlug, emulatorPackage)

    /**
     * The folder the installed emulator reports in its own settings, or null when it reports none
     * Argosy can read.
     */
    suspend fun resolveConfigSavePath(emulatorId: String, emulatorPackage: String?): String? =
        configSaveFolders.saveRootFor(emulatorId, emulatorPackage)

    /**
     * The memory card settings a PCSX2-family emulator keeps where only root can read them, or
     * null when there are none Argosy can read.
     */
    suspend fun privateCardSettings(emulatorPackage: String?): String? =
        configSaveFolders.privateCardSettings(emulatorPackage)

    private suspend fun storedEvaluatedSavePath(
        emulatorId: String,
        platformSlug: String?,
        emulatorPackage: String?
    ): String? {
        val rows = rowsOf(emulatorId)
        val scope = scopeOf(emulatorId, platformSlug)
        return listOfNotNull(
            rows.platformRow(scope),
            rows.firstOrNull { it.platformSlug.isEmpty() && it.suits(scope) }
        )
            .firstOrNull { it.isAutoDetected && !it.isUserOverride && it.savePathPattern.isNotBlank() }
            ?.let { SavePathRegistry.pathForPackage(it.savePathPattern, emulatorPackage) }
    }

    /**
     * The base folder every save-path consumer should use: the user's choice first, then the
     * evaluated default, each moved to [emulatorPackage]'s own data folder when it names another
     * build of the same emulator. Null means the packaged candidates still decide.
     */
    suspend fun resolveEffectiveSavePath(emulatorId: String, platformSlug: String?, emulatorPackage: String?): String? =
        resolveUserSavePath(emulatorId, platformSlug, emulatorPackage)
            ?: resolveEvaluatedSavePath(emulatorId, platformSlug, emulatorPackage)

    private fun hasFolderApart(emulatorId: String, scope: String): Boolean =
        scope.isNotEmpty() && EmulatorRegistry.getById(emulatorId)?.supportedPlatforms.orEmpty()
            .any { !SavePathRegistry.sharesSaveFolder(emulatorId, scope, it) }

    suspend fun setEvaluatedSavePath(emulatorId: String, platformSlug: String?, path: String) {
        val rows = rowsOf(emulatorId)
        val scope = scopeOf(emulatorId, platformSlug)
        val shared = rows.firstOrNull { it.platformSlug.isEmpty() }
        val own = rows.platformRow(scope)
        val isApart = hasFolderApart(emulatorId, scope)
        val existing = when {
            isApart -> own
            shared?.isUserOverride == true -> own ?: return
            else -> shared
        }
        if (existing?.isUserOverride == true) return
        val base = existing ?: EmulatorSaveConfigEntity(
            emulatorId = emulatorId,
            platformSlug = if (isApart) scope else "",
            savePathPattern = path,
            isAutoDetected = true
        )
        emulatorSaveConfigDao.upsert(
            base.copy(
                savePathPattern = path,
                isAutoDetected = true,
                isUserOverride = false,
                lastVerifiedAt = Instant.now()
            )
        )
    }

    suspend fun getAll(): List<EmulatorSaveConfigEntity> =
        emulatorSaveConfigDao.getAll()

    /**
     * Stores the user's save folder for [emulatorId] on [platformSlug]. Platforms with no folder of
     * their own keep following the first one chosen. RetroArch has one folder for every platform.
     */
    suspend fun setSavePath(emulatorId: String, platformSlug: String?, path: String) {
        val scope = scopeOf(emulatorId, platformSlug)
        val base = if (scope.isNotEmpty()) {
            platformRowToEdit(emulatorId, scope)
        } else {
            emulatorSaveConfigDao.getByEmulator(emulatorId) ?: EmulatorSaveConfigEntity(
                emulatorId = emulatorId,
                savePathPattern = path,
                isAutoDetected = false
            )
        }
        emulatorSaveConfigDao.upsert(
            base.copy(
                savePathPattern = path,
                isAutoDetected = false,
                isUserOverride = true,
                lastVerifiedAt = Instant.now()
            )
        )
        _savePathChanges.emit(emulatorId)
    }

    suspend fun setSavesBesideRom(emulatorId: String, platformSlug: String?, enabled: Boolean) {
        val scope = scopeOf(emulatorId, platformSlug)
        val base = if (scope.isNotEmpty()) {
            platformRowToEdit(emulatorId, scope)
        } else {
            emulatorSaveConfigDao.getByEmulator(emulatorId) ?: EmulatorSaveConfigEntity(
                emulatorId = emulatorId,
                savePathPattern = "",
                isAutoDetected = true
            )
        }
        emulatorSaveConfigDao.upsert(
            base.copy(
                savesBesideRom = enabled,
                lastVerifiedAt = Instant.now()
            )
        )
    }

    /**
     * Puts [platformSlug] back on the default folder. Other platforms of [emulatorId] keep theirs,
     * unless none was ever chosen apart, when they share one folder and it is cleared for all.
     */
    suspend fun resetSavePath(emulatorId: String, platformSlug: String?) {
        val scope = scopeOf(emulatorId, platformSlug)
        val rows = rowsOf(emulatorId)
        val shared = rows.firstOrNull { it.platformSlug.isEmpty() }
        val platformRows = rows - listOfNotNull(shared).toSet()
        if (scope.isEmpty() || platformRows.isEmpty()) {
            if (shared == null) return
            resetSharedSavePath(shared)
        } else {
            val own = platformRows.platformRow(scope)
            if (rows.any { it != own && it.holdsChoice }) {
                val base = own ?: platformRowToEdit(emulatorId, scope)
                emulatorSaveConfigDao.upsert(
                    base.copy(savePathPattern = "", isAutoDetected = false, isUserOverride = false, savesBesideRom = false)
                )
            } else {
                emulatorSaveConfigDao.deletePlatformRow(emulatorId, scope)
            }
            if (shared != null && !shared.holdsChoice) resetSharedSavePath(shared)
        }
        _savePathChanges.emit(emulatorId)
    }

    private suspend fun resetSharedSavePath(existing: EmulatorSaveConfigEntity) {
        if (existing.isUserStateOverride && existing.statePathPattern != null) {
            emulatorSaveConfigDao.upsert(
                existing.copy(
                    savePathPattern = "",
                    isAutoDetected = true,
                    isUserOverride = false
                )
            )
        } else {
            emulatorSaveConfigDao.delete(existing.emulatorId)
        }
    }

    suspend fun setStatePath(emulatorId: String, path: String) {
        val existing = emulatorSaveConfigDao.getByEmulator(emulatorId)
        val base = existing ?: EmulatorSaveConfigEntity(
            emulatorId = emulatorId,
            savePathPattern = "",
            isAutoDetected = true
        )
        emulatorSaveConfigDao.upsert(
            base.copy(
                statePathPattern = path,
                isUserStateOverride = true,
                lastVerifiedAt = Instant.now()
            )
        )
    }

    suspend fun resetStatePath(emulatorId: String) {
        val existing = emulatorSaveConfigDao.getByEmulator(emulatorId) ?: return
        val hasSavePath = existing.savePathPattern.isNotEmpty()
        if (hasSavePath) {
            emulatorSaveConfigDao.upsert(
                existing.copy(
                    statePathPattern = null,
                    isUserStateOverride = false
                )
            )
        } else {
            emulatorSaveConfigDao.delete(emulatorId)
        }
    }

    /**
     * The memory card the player picked for [emulatorId], under whichever of its app's ids it was
     * stored: NetherSX2 and AetherSX2 are one app with two.
     */
    suspend fun selectedMemcardPath(emulatorId: String): String? =
        (listOf(emulatorId) + otherIdsOfSameApp(emulatorId))
            .firstNotNullOfOrNull { id -> emulatorSaveConfigDao.getByEmulator(id)?.selectedMemcardPath?.takeIf { it.isNotBlank() } }

    private fun otherIdsOfSameApp(emulatorId: String): List<String> {
        val packageName = EmulatorRegistry.getById(emulatorId)?.packageName ?: return emptyList()
        return EmulatorRegistry.getForPlatform(MEMCARD_PLATFORM)
            .filter { it.id != emulatorId && it.packageName == packageName }
            .map { it.id }
    }

    suspend fun setMemcardPath(emulatorId: String, cardPath: String) {
        otherIdsOfSameApp(emulatorId).forEach { clearMemcardPathOf(it) }
        val existing = emulatorSaveConfigDao.getByEmulator(emulatorId)
        val base = existing ?: EmulatorSaveConfigEntity(
            emulatorId = emulatorId,
            savePathPattern = "",
            isAutoDetected = true
        )
        emulatorSaveConfigDao.upsert(
            base.copy(
                selectedMemcardPath = cardPath,
                lastVerifiedAt = Instant.now()
            )
        )
    }

    suspend fun clearMemcardPath(emulatorId: String) {
        (listOf(emulatorId) + otherIdsOfSameApp(emulatorId)).forEach { clearMemcardPathOf(it) }
    }

    private suspend fun clearMemcardPathOf(emulatorId: String) {
        val existing = emulatorSaveConfigDao.getByEmulator(emulatorId) ?: return
        val hasOtherState = existing.isUserOverride ||
            existing.savePathPattern.isNotEmpty() ||
            existing.isUserStateOverride ||
            existing.statePathPattern != null
        if (hasOtherState) {
            emulatorSaveConfigDao.upsert(existing.copy(selectedMemcardPath = null))
        } else {
            emulatorSaveConfigDao.delete(emulatorId)
        }
    }

    private companion object {
        const val CHANGE_BUFFER = 8
        const val MEMCARD_PLATFORM = "ps2"
    }
}
