package com.nendo.argosy.data.emulator.savepath

import com.nendo.argosy.data.storage.FileAccessLayer
import com.nendo.argosy.data.storage.FileInfo

/**
 * The memory cards in a PCSX2-family cards folder, for an emulator whose settings don't say which
 * one slot 1 uses.
 */
data class Pcsx2CardsOnDisk(val folderCards: List<FileInfo>, val fileCards: List<FileInfo>) {

    /**
     * Whether only the player can say which card is in use: a folder card they made, beside
     * another card.
     */
    val needsChoice: Boolean get() = folderCards.isNotEmpty() && folderCards.size + fileCards.size > 1

    /**
     * The card to use without asking, or null for the emulator's own default. A folder card beside
     * the default card is left for the player to choose.
     */
    val withoutAsking: FileInfo?
        get() = when {
            (folderCards + fileCards).any { it.name.equals(DEFAULT_CARD, ignoreCase = true) } -> null
            folderCards.isNotEmpty() -> folderCards.maxByOrNull { it.lastModified }
            else -> fileCards.singleOrNull()
        }

    companion object {
        const val DEFAULT_CARD = "Mcd001.ps2"
        private const val CARD_SUFFIX = ".ps2"
        private const val SUPERBLOCK = "_pcsx2_superblock"

        fun list(cardsDir: String, fal: FileAccessLayer): Pcsx2CardsOnDisk {
            val (folders, files) = fal.listFilesUnion(cardsDir).partition { it.isDirectory }
            return Pcsx2CardsOnDisk(
                folderCards = folders.filter { fal.exists("${it.path}/$SUPERBLOCK") },
                fileCards = files.filter { it.name.endsWith(CARD_SUFFIX, ignoreCase = true) }
            )
        }
    }
}
