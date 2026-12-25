package com.nendo.argosy.ui.common.savechannel

import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.data.repository.ActiveVersionRepository
import com.nendo.argosy.data.sync.SaveVersion
import com.nendo.argosy.data.sync.VersionNames
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import kotlinx.coroutines.flow.update
import javax.inject.Inject

/**
 * The version the save manager is on: what the list of versions shows, and which one its cursor
 * is at. The list opens over either saves view.
 */
class SaveVersionDelegate @Inject constructor(
    private val holder: SaveChannelStateHolder,
    private val activeVersions: ActiveVersionRepository,
    private val versionNames: VersionNames
) {
    /**
     * Puts the save manager on the version Play starts for [gameId].
     */
    suspend fun load(gameId: Long): SaveVersion {
        val active = activeVersions.of(gameId)
        val versions = versionNames.of(gameId).takeIf { it.size > 1 }.orEmpty().map {
            SaveVersionUi(it.variantFileId, it.name, it.fileName, isActive = it.version == active)
        }
        holder.currentVersion = active
        holder.state.update { it.copy(versions = versions, versionPickerIndex = null, isVersionFocused = false) }
        return active
    }

    /**
     * Opens the list of versions, unless the game has only one or an action on its saves is running.
     */
    fun open() {
        if (holder.isSaveActionRunning) return
        holder.state.update { state ->
            if (state.versionName == null) state
            else state.copy(versionPickerIndex = state.versions.indexOfFirst { it.isActive }.coerceAtLeast(0))
        }
    }

    fun close() = holder.state.update { it.copy(versionPickerIndex = null) }

    fun move(delta: Int) = holder.state.update { state ->
        val index = state.versionPickerIndex ?: return@update state
        state.copy(versionPickerIndex = (index + delta).mod(state.versions.size))
    }

    /**
     * Makes the version at [index] the one Play starts. False when it already was, or while an
     * action on the game's saves is running.
     */
    suspend fun choose(index: Int): Boolean {
        val chosen = holder.state.value.versions.getOrNull(index)
        close()
        if (chosen == null || chosen.isActive || holder.isSaveActionRunning) return false
        activeVersions.makeActive(holder.currentGameId, chosen.variantFileId)
        return true
    }
}

/**
 * Gamepad input while the list of versions is open. Every press stays with the list.
 */
class SaveVersionInputHandler(
    private val versions: SaveVersionDelegate,
    private val onConfirmFocused: () -> Unit
) : InputHandler {
    override fun onUp(): InputResult = move(-1)
    override fun onDown(): InputResult = move(1)
    override fun onLeft(): InputResult = InputResult.HANDLED
    override fun onRight(): InputResult = InputResult.HANDLED
    override fun onConfirm(): InputResult {
        onConfirmFocused()
        return InputResult.HANDLED
    }
    override fun onBack(): InputResult {
        versions.close()
        return InputResult.handled(SoundType.CLOSE_MODAL)
    }
    override fun onMenu(): InputResult = InputResult.HANDLED
    override fun onSelect(): InputResult = InputResult.HANDLED
    override fun onSecondaryAction(): InputResult = InputResult.HANDLED
    override fun onContextMenu(): InputResult = InputResult.HANDLED
    override fun onLongConfirm(): InputResult = InputResult.HANDLED
    override fun onPrevSection(): InputResult = InputResult.HANDLED
    override fun onNextSection(): InputResult = InputResult.HANDLED

    private fun move(delta: Int): InputResult {
        versions.move(delta)
        return InputResult.HANDLED
    }
}
