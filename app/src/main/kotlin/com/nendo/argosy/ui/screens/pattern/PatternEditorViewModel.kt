package com.nendo.argosy.ui.screens.pattern

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nendo.argosy.data.preferences.ReadyMadePatterns
import com.nendo.argosy.data.preferences.RetroPatternsRepository
import com.nendo.argosy.data.repository.GameRepository
import com.nendo.argosy.data.repository.PlatformRepository
import com.nendo.argosy.domain.model.PatternColors
import com.nendo.argosy.domain.model.PatternInk
import com.nendo.argosy.domain.model.PatternUse
import com.nendo.argosy.domain.model.PatternUseKind
import com.nendo.argosy.domain.model.retroPatternsFromJson
import com.nendo.argosy.domain.model.retroPatternsToJson
import com.nendo.argosy.ui.retro.PatternGame
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.inject.Inject

private const val SEARCH_SETTLES_MS = 150L
private const val KEY_DRAFT = "draft"

private val heldButtons = setOf(
    PatternToolButton.PEN, PatternToolButton.LINE, PatternToolButton.FILL, PatternToolButton.MOVE,
    PatternToolButton.SHAPE, PatternToolButton.HALF, PatternToolButton.BACK
)

@HiltViewModel
class PatternEditorViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val patterns: RetroPatternsRepository,
    private val readyMade: ReadyMadePatterns,
    private val games: GameRepository,
    private val platforms: PlatformRepository
) : ViewModel() {

    private val patternId: String? = savedStateHandle["patternId"]
    private val isCopy: Boolean = savedStateHandle.get<String>("copy").toBoolean()
    private val startGame: Long? = savedStateHandle.get<String>("gameId")?.toLongOrNull()
    private val startPlatform: String? = savedStateHandle["platform"]

    private val _state = MutableStateFlow(PatternEditorState())
    val state: StateFlow<PatternEditorState> = _state.asStateFlow()

    private val _closed = Channel<Unit>(Channel.CONFLATED)
    val closed = _closed.receiveAsFlow()

    private var library = PatternLibrary()
    private var coverJob: Job? = null
    private var searchJob: Job? = null

    init {
        viewModelScope.launch { load() }
    }

    private suspend fun load() {
        val own = patternId?.let { id -> patterns.patterns.first().firstOrNull { it.id == id } }
        val ready = patternId?.takeIf { own == null }
            ?.let { id -> readyMade.all.first().firstOrNull { it.id == id }?.asDrawn }
        val saved = own ?: ready
        library = withContext(Dispatchers.Default) {
            PatternLibrary(
                games = games.getNames().map { PatternGame(it.id, it.title, it.franchises, it.platformSlug) },
                platformNames = platforms.getAllPlatforms().associate { it.slug to it.name }
            )
        }
        val draft = retroPatternsFromJson(savedStateHandle[KEY_DRAFT]).firstOrNull()
        val shown = draft ?: saved
        if (shown != null) {
            _state.update {
                it.copy(
                    sketch = it.sketch.copy(drawing = shown.grid.drawing),
                    spacing = shown.grid.spacing,
                    offset = shown.grid.offset,
                    colors = shown.colors,
                    saved = saved.takeUnless { isCopy }
                )
            }
        }
        _state.update { it.copy(isLoaded = true) }
        val use = shown?.uses?.firstOrNull()
        val isPicked = !isCopy || draft != null || ready != null
        when {
            use != null -> show(use, isPicked)
            saved == null || isCopy -> firstUse()?.let { show(it, isPicked = !isCopy) }
        }
        viewModelScope.launch { keepDraft() }
    }

    private suspend fun keepDraft() = _state
        .map { state -> state.pattern(state.saved?.id ?: KEY_DRAFT).takeIf { state.hasChanges } }
        .distinctUntilChanged()
        .collect { draft -> savedStateHandle[KEY_DRAFT] = draft?.let { retroPatternsToJson(listOf(it)) } }

    private suspend fun firstUse(): PatternUse? {
        startPlatform?.let { slug ->
            library.games.firstOrNull { it.platformSlug == slug }
                ?.let { return library.useFrom(it, PatternUseKind.PLATFORM) }
        }
        val id = startGame ?: games.getRecentlyPlayed(1).firstOrNull()?.id
        val game = library.games.firstOrNull { it.id == id } ?: library.games.firstOrNull() ?: return null
        return library.useFrom(game, PatternUseKind.GAME)
    }

    private fun sketch(change: PatternSketch.() -> PatternSketch) =
        _state.update { it.copy(sketch = it.sketch.change()) }

    fun focus(focus: PatternFocus) = _state.update {
        it.copy(focus = focus, editing = null, sketch = if (focus == PatternFocus.Canvas) it.sketch else it.sketch.lifted())
    }

    fun stepCursor(move: PatternMove) = sketch { step(move.dx, move.dy) }

    fun pressCanvas() = sketch { pressed() }

    fun lift() = sketch { lifted() }

    fun touch(x: Int, y: Int) {
        focus(PatternFocus.Canvas)
        sketch { touched(x, y) }
    }

    fun drag(x: Int, y: Int) = sketch { dragged(x, y) }

    fun endTouch() = sketch { released() }

    fun cycleTool() = sketch { withTool(PatternTool.entries[(tool.ordinal + 1).mod(PatternTool.entries.size)]) }

    fun cycleInk() = sketch { withInk(PatternInk.entries[(ink.ordinal - 1).mod(PatternInk.entries.size)]) }

    fun undo() = sketch { undone() }

    fun redo() = sketch { redone() }

    /**
     * Presses a button beside the canvas. A tool or a color takes the cursor back to the canvas with it.
     */
    fun press(button: PatternToolButton) {
        when (button) {
            PatternToolButton.STAMPS -> focus(PatternFocus.Stamp(_state.value.sketch.stamp))
            PatternToolButton.OPTIONS -> focus(PatternFocus.Option(PatternOption.GAME))
            PatternToolButton.DISCARD -> leave()
            PatternToolButton.DONE -> finish()
            else -> sketch { after(button) }
        }
        if (button in heldButtons) focus(PatternFocus.Canvas)
    }

    /**
     * Takes the stamp at [index] to the canvas.
     */
    fun holdStamp(index: Int) {
        sketch { withStamp(index) }
        focus(PatternFocus.Canvas)
    }

    private fun PatternSketch.after(button: PatternToolButton): PatternSketch =
        when (button) {
            PatternToolButton.SMALL_STAMP -> copy(stampScale = STAMP_SCALES.first())
            PatternToolButton.LARGE_STAMP -> copy(stampScale = STAMP_SCALES.last())
            PatternToolButton.FLIP -> flipped()
            PatternToolButton.PEN -> withTool(PatternTool.PEN)
            PatternToolButton.LINE -> withTool(PatternTool.LINE)
            PatternToolButton.FILL -> withTool(PatternTool.FILL)
            PatternToolButton.MOVE -> withTool(PatternTool.MOVE)
            PatternToolButton.SHAPE -> withInk(PatternInk.SHAPE)
            PatternToolButton.HALF -> withInk(PatternInk.HALF)
            PatternToolButton.BACK -> withInk(PatternInk.BACK)
            PatternToolButton.INVERT -> inverted()
            PatternToolButton.CLEAR -> cleared()
            PatternToolButton.UNDO -> undone()
            PatternToolButton.REDO -> redone()
            PatternToolButton.STAMPS, PatternToolButton.OPTIONS, PatternToolButton.DISCARD, PatternToolButton.DONE -> this
        }

    fun press(option: PatternOption) {
        when (option) {
            PatternOption.GAME -> chooseKind(PatternUseKind.GAME)
            PatternOption.SERIES -> chooseKind(PatternUseKind.SERIES)
            PatternOption.NAME -> chooseKind(PatternUseKind.NAME)
            PatternOption.PLATFORM -> chooseKind(PatternUseKind.PLATFORM)
            PatternOption.PICK -> openPicker()
            PatternOption.SPACING, PatternOption.OFFSET ->
                _state.update { it.copy(editing = option.takeIf { _ -> it.editing != option }, focus = PatternFocus.Option(option)) }
            PatternOption.CONSOLE -> _state.update { it.copy(colors = PatternColors.CONSOLE) }
            PatternOption.COVER -> _state.update { it.copy(colors = PatternColors.COVER) }
            PatternOption.DARK -> _state.update { it.copy(isDark = true) }
            PatternOption.LIGHT -> _state.update { it.copy(isDark = false) }
            PatternOption.DISCARD -> leave()
            PatternOption.DONE -> finish()
        }
    }

    fun stepValue(option: PatternOption, delta: Int) = _state.update { it.stepped(option, delta) }

    fun endEditing() = _state.update { it.copy(editing = null) }

    private fun chooseKind(kind: PatternUseKind) {
        val state = _state.value
        if (state.kind == kind && state.use != null) return
        val use = state.sample?.let { library.useFrom(it, kind) }
        if (use != null) return show(use)
        _state.update { it.copy(kind = kind, use = null) }
        openPicker()
    }

    private fun show(use: PatternUse, isPicked: Boolean = true) {
        val kept = _state.value.sample?.id
        viewModelScope.launch {
            val matches = withContext(Dispatchers.Default) { library.matching(use) }
            _state.update { it.copy(kind = use.kind, use = use.takeIf { isPicked }, matches = matches) }
            showSample(matches.indexOfFirst { it.id == kept }.coerceAtLeast(0))
        }
    }

    fun flipSample(delta: Int) {
        val state = _state.value
        if (state.matches.isNotEmpty()) showSample((state.sampleIndex + delta).mod(state.matches.size))
    }

    private fun showSample(index: Int) {
        val game = _state.value.matches.getOrNull(index)
        _state.update {
            it.copy(sampleIndex = index, samplePlatform = game?.let { shown -> library.platformName(shown.platformSlug) }.orEmpty())
        }
        coverJob?.cancel()
        coverJob = viewModelScope.launch {
            val cover = game?.let { games.coverPath(it.id) }
            _state.update { it.copy(sampleCover = cover) }
        }
    }

    private fun openPicker() {
        _state.update { it.copy(picker = PatternPicker(it.kind)) }
        search("")
    }

    fun closePicker() {
        searchJob?.cancel()
        _state.update { it.copy(picker = null) }
    }

    private fun picker(change: PatternPicker.() -> PatternPicker) = _state.update { it.copy(picker = it.picker?.change()) }

    fun openKeyboard() = picker { copy(searchFocused = true, keyboardOpen = true) }

    fun closeKeyboard() = picker { copy(keyboardOpen = false) }

    fun search(query: String) {
        picker { copy(query = query, focusIndex = 0) }
        val kind = _state.value.picker?.kind ?: return
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            if (query.isNotEmpty()) delay(SEARCH_SETTLES_MS)
            val choices = withContext(Dispatchers.Default) { library.choices(kind, query) }
            val ids = choices.filter { it.use.kind == PatternUseKind.GAME }.mapNotNull { it.use.key.toLongOrNull() }
            val art = if (ids.isEmpty()) emptyMap() else games.getArt(ids).mapValues { it.value.coverPath }
            picker { copy(choices = choices, covers = art) }
        }
    }

    fun movePicker(delta: Int) = picker {
        when {
            searchFocused && delta > 0 && rowCount > 0 -> copy(searchFocused = false, focusIndex = 0)
            searchFocused -> this
            focusIndex + delta < 0 -> copy(searchFocused = true)
            else -> copy(focusIndex = (focusIndex + delta).coerceAtMost((rowCount - 1).coerceAtLeast(0)))
        }
    }

    fun confirmPicker() {
        val picker = _state.value.picker ?: return
        if (picker.searchFocused) openKeyboard() else pick(picker.focusIndex)
    }

    /**
     * Takes the picker's row at [index]. Any row under a typed name takes the name.
     */
    fun pick(index: Int) {
        val picker = _state.value.picker ?: return
        val chosen = when {
            picker.takesQuery -> PatternUse(PatternUseKind.NAME, picker.query.trim())
            else -> picker.choices.getOrNull(index)?.use ?: return
        }
        closePicker()
        show(if (picker.kind == PatternUseKind.NAME) chosen.copy(kind = PatternUseKind.NAME, key = chosen.label) else chosen)
    }

    /**
     * Closes the editor, asking first when there is something to lose.
     */
    fun leave() {
        if (_state.value.hasChanges) _state.update { it.copy(discardFocus = KEEP_EDITING) } else _closed.trySend(Unit)
    }

    fun moveDiscard(delta: Int) = _state.update { it.copy(discardFocus = it.discardFocus?.plus(delta)?.coerceIn(DISCARD, KEEP_EDITING)) }

    fun answerDiscard(choice: Int? = _state.value.discardFocus) {
        _state.update { it.copy(discardFocus = null) }
        if (choice == DISCARD) _closed.trySend(Unit)
    }

    fun finish() {
        val state = _state.value
        if (!state.canFinish) return
        viewModelScope.launch {
            patterns.save(state.pattern(state.saved?.id ?: UUID.randomUUID().toString()))
            _closed.trySend(Unit)
        }
    }

    companion object {
        const val DISCARD = 0
        const val KEEP_EDITING = 1
    }
}
