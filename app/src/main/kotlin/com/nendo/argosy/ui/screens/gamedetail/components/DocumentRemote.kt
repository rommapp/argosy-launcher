package com.nendo.argosy.ui.screens.gamedetail.components

import com.nendo.argosy.data.remote.romm.RomMRepository
import com.nendo.argosy.data.repository.GameRepository
import com.nendo.argosy.ui.screens.gamedetail.GameDocument
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * What a document reader needs from the RomM server. A game in a slot process has no RomM
 * connection of its own and reaches the main process's through this.
 */
interface DocumentRemote {
    suspend fun documents(gameId: Long): List<GameDocument>

    /**
     * [document] as this process can open it: with [GameDocument.localPath] set once the file is
     * on this device, else unchanged.
     */
    suspend fun fetched(document: GameDocument): GameDocument

    suspend fun readingProgress(romId: Long, fileId: Long): Float?

    suspend fun saveReadingProgress(romId: Long, fileId: Long, progress: Float, lastPage: Int?)
}

class RomMDocumentRemote(
    private val gameRepository: GameRepository,
    private val romMRepository: RomMRepository
) : DocumentRemote {

    override suspend fun documents(gameId: Long): List<GameDocument> = withContext(Dispatchers.IO) {
        gameDocuments(gameRepository.getById(gameId), gameRepository.getGameFilesForGame(gameId), romMRepository)
    }

    override suspend fun fetched(document: GameDocument): GameDocument = document

    override suspend fun readingProgress(romId: Long, fileId: Long): Float? =
        romMRepository.getDocumentProgress(romId, fileId)?.progress

    override suspend fun saveReadingProgress(romId: Long, fileId: Long, progress: Float, lastPage: Int?) {
        romMRepository.updateDocumentProgress(romId = romId, fileId = fileId, progress = progress, lastPage = lastPage)
    }
}
