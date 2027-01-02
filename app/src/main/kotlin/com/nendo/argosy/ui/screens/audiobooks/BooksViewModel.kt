package com.nendo.argosy.ui.screens.audiobooks

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nendo.argosy.R
import com.nendo.argosy.core.notification.NotificationDuration
import com.nendo.argosy.core.notification.NotificationManager
import com.nendo.argosy.core.notification.NotificationText
import com.nendo.argosy.data.audiobook.AudiobookRepository
import com.nendo.argosy.data.download.AudiobookDownloadManager
import com.nendo.argosy.data.model.AudiobookServer
import com.nendo.argosy.data.preferences.DisplayPreferencesRepository
import com.nendo.argosy.data.preferences.QuickNavigationSource
import com.nendo.argosy.ui.audio.book.AudiobookPlayer
import com.nendo.argosy.ui.audio.book.BookChapter
import com.nendo.argosy.ui.audio.book.BookTimeline
import com.nendo.argosy.ui.common.serverName
import com.nendo.argosy.ui.gamesview.GamesViewDirection
import com.nendo.argosy.ui.screens.home.games.toGamesViewSettings
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val FACES_FORWARD_FOR_MS = 350L

@HiltViewModel
class BooksViewModel @Inject constructor(
    private val repository: AudiobookRepository,
    private val player: AudiobookPlayer,
    private val downloads: AudiobookDownloadManager,
    private val quickNavigation: QuickNavigationSource,
    private val notifications: NotificationManager,
    displayPreferences: DisplayPreferencesRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(BooksUiState())
    val uiState: StateFlow<BooksUiState> = _uiState.asStateFlow()

    val filter = BookFilterDelegate()

    val quickNavigationEnabled: StateFlow<Boolean> get() = quickNavigation.enabled

    /**
     * The chapters of the book facing forward on the bookcase, once it has faced forward for a moment.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    val shelfChapters: Flow<List<BookChapter>> = _uiState
        .map { state -> (state.focusedTile as? BookTile.Book)?.book?.key.takeIf { state.isBookcase } }
        .distinctUntilChanged()
        .transformLatest { key ->
            emit(emptyList())
            if (key == null) return@transformLatest
            delay(FACES_FORWARD_FOR_MS)
            if (repository.observeBook(key.serverId, key.itemId).first()?.files.isNullOrEmpty()) {
                repository.refreshBook(key.serverId, key.itemId)
            }
            emitAll(
                repository.observeBook(key.serverId, key.itemId)
                    .map { found -> found?.let { BookTimeline(it.files, it.chapters).chapters }.orEmpty() }
                    .distinctUntilChanged()
            )
        }

    private val shelves = MutableStateFlow<BookShelves?>(null)
    private var syncing: Job? = null
    private val askedToSignIn = mutableSetOf<String>()

    init {
        viewModelScope.launch {
            val onDevice = downloads.downloads
                .map { all -> all.filter { it.isOnDevice }.associate { BookKey(it.ref.serverId, it.ref.itemId) to it.folder } }
                .distinctUntilChanged()
            combine(repository.library, repository.progress, repository.servers, onDevice) { library, progress, servers, stored ->
                val byId = servers.associateBy { it.id }
                bookShelvesOf(library, progress, stored, bookServersOf(servers)) { book, bookFolder ->
                    byId[book.serverId]?.let { repository.coverUrl(it, book, bookFolder) }
                }
            }.distinctUntilChanged().flowOn(Dispatchers.Default).collect { loaded ->
                shelves.value = loaded
                filter.setGenres(bookGenresOf(loaded.books))
                refreshSearch()
            }
        }
        viewModelScope.launch {
            val choices = combine(_uiState.map { it.choice }, filter.state.map { it.panel.filters }) { choice, filters ->
                choice.copy(filters = filters)
            }.distinctUntilChanged()
            combine(shelves, choices) { loaded, choice -> loaded?.let { bookListingOf(it, choice) } }
                .flowOn(Dispatchers.Default)
                .collect { listing -> if (listing != null) _uiState.update { it.withListing(listing) } }
        }
        viewModelScope.launch {
            repository.servers.collect { servers ->
                filter.setServers(bookServersOf(servers))
                _uiState.update { it.copy(isSignedIn = servers.isNotEmpty()) }
            }
        }
        viewModelScope.launch {
            repository.hasSquareCovers.collect { square -> _uiState.update { it.copy(hasSquareCovers = square) } }
        }
        viewModelScope.launch {
            displayPreferences.preferences.collect { prefs ->
                val grid = prefs.homeLayout.autoGrid.toGamesViewSettings(boxArt3d = false)
                _uiState.update { it.copy(density = grid.density) }
            }
        }
    }

    /**
     * Brings the libraries and the places in them up to date with their servers.
     */
    fun refresh() {
        if (syncing?.isActive == true) return
        syncing = viewModelScope.launch {
            _uiState.update { it.copy(isSyncing = true, hasSyncFailed = false) }
            val answers = repository.servers.first().filterNot { it.needsSignIn }
                .map { async { repository.sync(it.id) } }
                .awaitAll()
            _uiState.update { it.copy(isSyncing = false, hasSyncFailed = answers.any { answer -> answer.isFailure }) }
            repository.servers.first().filter { it.needsSignIn }.forEach(::askToSignIn)
        }
    }

    private fun askToSignIn(server: AudiobookServer) {
        if (!askedToSignIn.add(server.id)) return
        notifications.show(
            title = NotificationText.Res(R.string.books_sign_in_again_title),
            subtitle = NotificationText.Res(R.string.books_sign_in_again_message, listOf(serverName(server.address))),
            duration = NotificationDuration.LONG
        )
    }

    fun setColumns(columns: Int) {
        if (columns > 0) _uiState.update { if (it.columns == columns) it else it.copy(columns = columns) }
    }

    fun move(direction: GamesViewDirection): Boolean {
        var hasMoved = false
        _uiState.update { state ->
            val next = state.moved(direction)
            hasMoved = next != null
            next ?: state
        }
        return hasMoved
    }

    fun jumpSection(delta: Int): Boolean {
        val next = _uiState.value.jumped(delta) ?: return false
        _uiState.update { it.copy(tileIndex = next.tileIndex, zone = BooksZone.LIBRARY) }
        return true
    }

    fun tapSection(label: String) {
        val start = _uiState.value.listing.sections.firstOrNull { it.label == label } ?: return
        focusTile(start.index)
    }

    fun focusTile(index: Int) = _uiState.update { it.copy(zone = BooksZone.LIBRARY, tileIndex = index) }

    fun focusListening(index: Int) = _uiState.update { it.copy(zone = BooksZone.LISTENING, listeningIndex = index) }

    fun enterContent(): Boolean {
        val next = _uiState.value.enteredContent() ?: return false
        _uiState.update { it.copy(zone = next.zone) }
        return true
    }

    fun pressHeaderButton(button: BooksHeaderButton) = when (button) {
        BooksHeaderButton.SWITCHER -> _uiState.update { state ->
            if (state.isBookcase) state.enteredContent() ?: state else state.copy(isSwitcherOpen = true)
        }
        BooksHeaderButton.FILTER -> openFilter()
        BooksHeaderButton.SEARCH -> _uiState.update { it.copy(search = BookSearchUi()) }
    }

    fun openFilter() {
        _uiState.update { if (it.zone == BooksZone.JUMP_LIST) it.copy(zone = BooksZone.LIBRARY) else it }
        filter.open()
    }

    fun closeSwitcher() = _uiState.update { it.copy(isSwitcherOpen = false) }

    fun chooseView(view: BooksView) = _uiState.update {
        it.copy(choice = BookChoice(view), returnTo = null, isSwitcherOpen = false, zone = BooksZone.LIBRARY)
    }

    fun cycleView(delta: Int) {
        val state = _uiState.value
        chooseView(state.views[(state.views.indexOf(state.choice.view) + delta).mod(state.views.size)])
    }

    /**
     * Switches between the Classic bookcase and the Modern page, which has no shelf for every book.
     */
    fun setBookcase(isBookcase: Boolean) {
        if (_uiState.value.isBookcase == isBookcase) return
        _uiState.update { it.copy(isBookcase = isBookcase) }
        if (!isBookcase && _uiState.value.choice.view == BooksView.BOOKS) chooseView(BooksView.LISTENING)
    }

    fun stepOnShelf(delta: Int): Boolean {
        var hasMoved = false
        _uiState.update { state ->
            val next = state.steppedOnShelf(delta)
            hasMoved = next != null
            next ?: state
        }
        return hasMoved
    }

    fun openGroup(group: BookGroupUi) = _uiState.update {
        it.copy(choice = it.choice.copy(groupName = group.name), returnTo = null, zone = BooksZone.LIBRARY)
    }

    /**
     * Goes back one level. False when the page has nothing of its own to leave.
     */
    fun back(): Boolean {
        val state = _uiState.value
        val group = state.choice.groupName
        when {
            state.search != null -> _uiState.update { it.copy(search = null) }
            group != null -> _uiState.update {
                it.copy(
                    choice = it.choice.copy(groupName = null),
                    returnTo = BookTile.groupKey(group),
                    zone = BooksZone.LIBRARY
                )
            }
            state.choice.view != BooksView.LISTENING -> chooseView(BooksView.LISTENING)
            else -> return false
        }
        return true
    }

    fun play(book: BookUi) = player.start(book.key.serverId, book.key.itemId)

    fun setSearchDraft(text: String) {
        updateSearch { it.copy(draft = text, focusedIndex = 0) }
        refreshSearch()
    }

    fun openKeyboard() = updateSearch { it.copy(onField = true, keyboardOpen = true) }

    fun closeKeyboard() = updateSearch { it.copy(keyboardOpen = false) }

    fun submitSearch() = updateSearch { it.copy(keyboardOpen = false, onField = it.results.isEmpty()) }

    fun focusResult(index: Int) = updateSearch { it.copy(onField = false, focusedIndex = index) }

    private fun refreshSearch() {
        val books = shelves.value?.books.orEmpty()
        updateSearch { it.withResults(booksMatching(books, it.draft)) }
    }

    private fun updateSearch(transform: (BookSearchUi) -> BookSearchUi) =
        _uiState.update { state -> state.copy(search = state.search?.let(transform)) }
}
