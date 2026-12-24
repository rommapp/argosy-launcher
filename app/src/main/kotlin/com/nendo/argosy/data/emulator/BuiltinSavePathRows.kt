package com.nendo.argosy.data.emulator

import com.nendo.argosy.data.local.dao.SaveOwnershipDao
import com.nendo.argosy.data.local.dao.SaveSyncDao
import com.nendo.argosy.data.local.dao.SigilSyncStateDao
import com.nendo.argosy.data.local.entity.PlatformEntity
import com.nendo.argosy.data.sync.platform.SigilSaveHandler
import com.nendo.sigil.Sigil
import java.io.File
import javax.inject.Inject

/**
 * Every database row that stores a path inside the built-in player's saves root.
 */
class BuiltinSavePathRows @Inject constructor(
    private val saveSyncDao: SaveSyncDao,
    private val saveOwnershipDao: SaveOwnershipDao,
    private val sigilSyncStateDao: SigilSyncStateDao
) {
    /**
     * Repoints the rows of [platform]'s games, and its save sync state, from [root] to [folder].
     */
    suspend fun repoint(platform: PlatformEntity, root: File, folder: File) {
        saveSyncDao.repointPlatform(platform.id, root.absolutePath, folder.absolutePath)
        saveOwnershipDao.repointPlatform(platform.id, root.absolutePath, folder.absolutePath)
        sigilSyncStateDao.repointPlatform(sigilSlug(platform.slug), root.absolutePath, folder.absolutePath)
    }

    private fun sigilSlug(slug: String): String =
        SigilSaveHandler.sigilPlatformSlug(slug).let { name -> runCatching { Sigil.platformSlug(name) }.getOrDefault(name) }
}
