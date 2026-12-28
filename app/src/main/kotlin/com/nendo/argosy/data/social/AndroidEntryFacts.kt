package com.nendo.argosy.data.social

import com.nendo.argosy.data.local.dao.AppCategoryDao
import com.nendo.argosy.data.local.dao.GameArtDao
import com.nendo.argosy.data.local.entity.GameArtEntity
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.model.ArtSlot
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.remote.playstore.PlayStoreImage
import com.nendo.argosy.data.repository.AppsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * What the Social server needs to tell an Android game from an app. Null means unknown and is left
 * out of [toWire], as is everything for a game from another platform.
 */
data class AndroidEntryFacts(val category: String? = null, val hasImage: Boolean? = null) {

    fun toWire(): Map<String, Any> = buildMap {
        category?.let { put(ANDROID_CATEGORY, it) }
        hasImage?.let { put(HAS_IMAGE, it) }
    }

    companion object {
        private const val ANDROID_CATEGORY = "android_category"
        private const val HAS_IMAGE = "has_image"
        private const val GAME = "game"
        private const val STORE_GAME_PREFIX = "game_"

        val NONE = AndroidEntryFacts()

        fun fromWire(json: JSONObject): AndroidEntryFacts = AndroidEntryFacts(
            category = if (json.isNull(ANDROID_CATEGORY)) null else json.getString(ANDROID_CATEGORY),
            hasImage = if (json.isNull(HAS_IMAGE)) null else json.getBoolean(HAS_IMAGE)
        )

        /**
         * One category from the two sources: "game" when either says so, else the store's, else
         * the one the app declares to Android.
         */
        fun categoryOf(store: String?, declared: String?): String? {
            val fromStore = store?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
                ?.let { if (it.startsWith(STORE_GAME_PREFIX)) GAME else it }
            return if (declared == GAME) GAME else fromStore ?: declared
        }

        /**
         * Whether [cover] resolves to a picture that isn't the app's own icon or a stand-in from
         * its store page.
         */
        fun isRealCover(cover: GameArtEntity?): Boolean {
            if (cover == null || cover.resolvedPath.isNullOrBlank()) return false
            if (!cover.overridePath.isNullOrBlank()) return true
            val cached = cover.cachedPath?.takeIf { it.isNotBlank() }
            if (cached != null && File(cached).name.startsWith(APP_ICON_FILE_PREFIX)) return false
            val source = (if (cached != null) cover.cachedFromUrl else null) ?: cover.sourceUrl
            return source == null || !PlayStoreImage.isFromStore(source)
        }

        const val APP_ICON_FILE_PREFIX = "appicon_"
    }
}

val GameEntity.isAndroidEntry: Boolean
    get() = source == GameSource.ANDROID_APP || platformSlug == "android"

/**
 * Gathers [AndroidEntryFacts] from what is already on the device, without the network.
 */
@Singleton
class AndroidEntryFactsReader @Inject constructor(
    private val appsRepository: AppsRepository,
    private val appCategoryDao: AppCategoryDao,
    private val gameArtDao: GameArtDao
) {
    suspend fun of(game: GameEntity): AndroidEntryFacts = withContext(Dispatchers.IO) {
        if (!game.isAndroidEntry) return@withContext AndroidEntryFacts.NONE
        val packageName = game.packageName?.takeIf { it.isNotBlank() }
        AndroidEntryFacts(
            category = packageName?.let {
                AndroidEntryFacts.categoryOf(
                    store = appCategoryDao.getByPackageName(it)?.category,
                    declared = appsRepository.declaredCategory(it)
                )
            },
            hasImage = AndroidEntryFacts.isRealCover(gameArtDao.get(game.id, ArtSlot.COVER.name))
        )
    }
}
