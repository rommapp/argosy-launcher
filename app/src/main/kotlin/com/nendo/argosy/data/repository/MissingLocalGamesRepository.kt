package com.nendo.argosy.data.repository

import com.nendo.argosy.data.local.ALauncherDatabase
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.entity.MissingLocalGame
import com.nendo.argosy.data.metadata.LocalRomFinder
import com.nendo.argosy.data.metadata.RomHashes
import com.nendo.argosy.data.metadata.RomSearchOutcome
import com.nendo.argosy.data.metadata.RomSearchTarget
import com.nendo.argosy.util.SafeCoroutineScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

data class MissingRomCandidates(val gameId: Long, val title: String, val paths: List<String>)

/**
 * The device search for missing games. [singleGameId] names the one game searched for, or is null
 * while [running] covers several. [choices] queues games whose file matched several places.
 */
data class MissingRomSearch(
    val running: Boolean = false,
    val singleGameId: Long? = null,
    val scannedFiles: Int = 0,
    val lastFound: Int? = null,
    val lastSearched: Int = 0,
    val notFoundIds: Set<Long> = emptySet(),
    val choices: List<MissingRomCandidates> = emptyList()
)

/**
 * `LOCAL_ONLY` games whose file is gone. The device search runs in a scope that outlives any
 * screen, one at a time. [delete] removes the game row with its home tiles, queue rows, sync rows
 * and save and snapshot channels; play sessions, cached saves and states, and files stay.
 */
@Singleton
class MissingLocalGamesRepository internal constructor(
    private val scope: CoroutineScope,
    private val store: MissingLocalGameStore,
    private val find: suspend (List<RomSearchTarget>, (Int) -> Unit) -> Map<Long, RomSearchOutcome>,
    private val refreshCounts: suspend (Collection<Long>) -> Unit
) {
    @Inject constructor(
        database: ALauncherDatabase,
        finder: LocalRomFinder,
        counts: PlatformGameCounts
    ) : this(
        SafeCoroutineScope(Dispatchers.IO, TAG),
        RoomMissingLocalGameStore(database),
        { targets, onProgress -> finder.find(targets, onProgress) },
        { ids -> counts.refresh(ids) }
    )

    private val _search = MutableStateFlow(MissingRomSearch())
    val search: StateFlow<MissingRomSearch> = _search.asStateFlow()

    private val searching = AtomicBoolean(false)

    fun observe(): Flow<List<MissingLocalGame>> = store.observe()

    /**
     * Searches the device for [games], relinking every game found at one place. Returns false
     * without starting when a search is already running.
     */
    fun startSearch(games: List<MissingLocalGame>, singleGameId: Long? = null): Boolean {
        if (games.isEmpty() || !searching.compareAndSet(false, true)) return false
        _search.update { it.copy(running = true, singleGameId = singleGameId, scannedFiles = 0, lastFound = null) }
        scope.launch {
            try {
                runSearch(games)
            } finally {
                _search.update { it.copy(running = false, singleGameId = null) }
                searching.set(false)
            }
        }
        return true
    }

    fun pickChoice(gameId: Long, path: String) {
        dropChoice(gameId)
        scope.launch { store.game(gameId)?.let { relink(it, path) } }
    }

    fun skipChoice() {
        _search.update { it.copy(choices = it.choices.drop(1)) }
    }

    suspend fun relink(game: MissingLocalGame, path: String): Boolean {
        val relinked = store.relink(game.id, path)
        if (relinked) refreshCounts(listOf(game.platformId))
        return relinked
    }

    suspend fun delete(games: List<MissingLocalGame>): Int {
        val deleted = games.filter { store.delete(it.id) }
        refreshCounts(deleted.map { it.platformId }.toSet())
        return deleted.size
    }

    private suspend fun runSearch(games: List<MissingLocalGame>) {
        val outcomes = find(games.map { it.toTarget() }) { scanned ->
            _search.update { it.copy(scannedFiles = scanned) }
        }
        val byId = games.associateBy { it.id }
        var relinked = 0
        val choices = mutableListOf<MissingRomCandidates>()
        val notFound = mutableSetOf<Long>()
        outcomes.forEach { (gameId, outcome) ->
            val game = byId[gameId] ?: return@forEach
            when (outcome) {
                is RomSearchOutcome.Found -> if (relink(game, outcome.path)) relinked++
                is RomSearchOutcome.Ambiguous -> choices += MissingRomCandidates(game.id, game.title, outcome.paths)
                RomSearchOutcome.NotFound -> notFound += game.id
            }
        }
        val searched = games.map { it.id }.toSet()
        _search.update { state ->
            state.copy(
                notFoundIds = (state.notFoundIds - searched) + notFound,
                lastFound = relinked,
                lastSearched = games.size,
                choices = state.choices.filterNot { it.gameId in searched } + choices
            )
        }
    }

    private fun dropChoice(gameId: Long) {
        _search.update { state -> state.copy(choices = state.choices.filterNot { it.gameId == gameId }) }
    }

    private fun MissingLocalGame.toTarget() = RomSearchTarget(
        gameId = id,
        platformSlug = platformSlug,
        fileName = localPath?.let { File(it).name },
        hashes = RomHashes(crc = crcHash, md5 = md5Hash, sha1 = sha1Hash)
    )

    private companion object {
        const val TAG = "MissingLocalGames"
    }
}

interface MissingLocalGameStore {
    fun observe(): Flow<List<MissingLocalGame>>
    suspend fun game(gameId: Long): MissingLocalGame?
    suspend fun relink(gameId: Long, path: String): Boolean
    suspend fun delete(gameId: Long): Boolean
}

internal class RoomMissingLocalGameStore(private val database: ALauncherDatabase) : MissingLocalGameStore {
    private val gameDao: GameDao = database.gameDao()

    override fun observe(): Flow<List<MissingLocalGame>> = gameDao.observeMissingLocalGames()

    override suspend fun game(gameId: Long): MissingLocalGame? =
        withContext(Dispatchers.IO) { gameDao.getMissingLocalGame(gameId) }

    override suspend fun relink(gameId: Long, path: String): Boolean =
        withContext(Dispatchers.IO) { gameDao.relinkMissingLocalFile(gameId, path) > 0 }

    override suspend fun delete(gameId: Long): Boolean = LocalGameRemover(database).removeMissing(gameId)
}
