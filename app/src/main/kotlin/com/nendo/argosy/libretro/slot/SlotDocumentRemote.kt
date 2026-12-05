package com.nendo.argosy.libretro.slot

import android.os.Bundle
import androidx.core.os.bundleOf
import com.nendo.argosy.ui.screens.gamedetail.GameDocument
import com.nendo.argosy.ui.screens.gamedetail.components.DocumentRemote

/**
 * A slot process's [DocumentRemote]: the main process lists, downloads and tracks reading
 * progress over [SlotHostService], and the game reads the downloaded file from the cache both
 * processes share.
 */
class SlotDocumentRemote(private val link: RemoteGameSessionLink) : DocumentRemote {

    override suspend fun documents(gameId: Long): List<GameDocument> =
        link.request(SlotProtocol.DOCUMENTS, bundleOf(SlotProtocol.KEY_GAME_ID to gameId), LIST_TIMEOUT_MS)
            ?.let(::documentsFromBundle)
            .orEmpty()

    override suspend fun fetched(document: GameDocument): GameDocument {
        if (document.localPath != null) return document
        val path = link.request(
            SlotProtocol.DOCUMENT_FETCH,
            bundleOf(SlotProtocol.KEY_DOCUMENT to document.toBundle()),
            FETCH_TIMEOUT_MS
        )?.getString(SlotProtocol.KEY_PATH)
        return if (path != null) document.copy(localPath = path) else document
    }

    override suspend fun readingProgress(romId: Long, fileId: Long): Float? =
        link.request(
            SlotProtocol.DOCUMENT_PROGRESS,
            bundleOf(SlotProtocol.KEY_ROM_ID to romId, SlotProtocol.KEY_FILE_ID to fileId),
            PROGRESS_TIMEOUT_MS
        )?.takeIf { it.containsKey(SlotProtocol.KEY_PROGRESS) }?.getFloat(SlotProtocol.KEY_PROGRESS)

    override suspend fun saveReadingProgress(romId: Long, fileId: Long, progress: Float, lastPage: Int?) =
        link.post(
            SlotProtocol.DOCUMENT_PROGRESS_SAVE,
            bundleOf(
                SlotProtocol.KEY_ROM_ID to romId,
                SlotProtocol.KEY_FILE_ID to fileId,
                SlotProtocol.KEY_PROGRESS to progress,
                SlotProtocol.KEY_LAST_PAGE to (lastPage ?: NO_PAGE)
            )
        )

    private companion object {
        const val LIST_TIMEOUT_MS = 10_000L
        const val FETCH_TIMEOUT_MS = 120_000L
        const val PROGRESS_TIMEOUT_MS = 10_000L
    }
}

internal const val NO_PAGE = -1

private const val DOC_FILE_NAME = "fileName"
private const val DOC_TITLE = "title"
private const val DOC_CATEGORY = "category"
private const val DOC_ROMM_FILE_ID = "rommFileId"
private const val DOC_REMOTE_URL = "remoteUrl"
private const val DOC_SOURCE = "source"
private const val DOC_LOCAL_PATH = "localPath"
private const val DOC_SIZE = "sizeBytes"

internal fun GameDocument.toBundle(): Bundle = bundleOf(
    DOC_FILE_NAME to fileName,
    DOC_TITLE to title,
    DOC_CATEGORY to category,
    DOC_ROMM_FILE_ID to (rommFileId ?: SlotProtocol.NONE),
    DOC_REMOTE_URL to remoteUrl,
    DOC_SOURCE to source,
    DOC_LOCAL_PATH to localPath,
    DOC_SIZE to sizeBytes
)

internal fun Bundle.toGameDocument(): GameDocument? {
    val fileName = getString(DOC_FILE_NAME) ?: return null
    return GameDocument(
        fileName = fileName,
        title = getString(DOC_TITLE) ?: fileName,
        category = getString(DOC_CATEGORY) ?: return null,
        rommFileId = getLong(DOC_ROMM_FILE_ID, SlotProtocol.NONE).takeIf { it != SlotProtocol.NONE },
        remoteUrl = getString(DOC_REMOTE_URL),
        source = getString(DOC_SOURCE),
        localPath = getString(DOC_LOCAL_PATH),
        sizeBytes = getLong(DOC_SIZE)
    )
}

internal fun documentsToBundle(documents: List<GameDocument>): Bundle =
    bundleOf(SlotProtocol.KEY_DOCUMENTS to ArrayList(documents.map { it.toBundle() }))

internal fun documentsFromBundle(data: Bundle): List<GameDocument> =
    androidx.core.os.BundleCompat.getParcelableArrayList(data, SlotProtocol.KEY_DOCUMENTS, Bundle::class.java)
        .orEmpty()
        .mapNotNull { it.toGameDocument() }
