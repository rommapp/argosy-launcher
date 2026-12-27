package com.nendo.argosy.data.model

import com.nendo.argosy.data.preferences.GameConfirmAction

enum class GameButton { A, X, Y, SELECT }

enum class GameButtonGesture { PRESS, HOLD }

data class GameButtonSlot(val button: GameButton, val gesture: GameButtonGesture) {
    val token: String get() = "${button.name}_${gesture.name}"

    companion object {
        val ALL: List<GameButtonSlot> = GameButton.entries.flatMap { button ->
            if (button == GameButton.SELECT) listOf(GameButtonSlot(button, GameButtonGesture.PRESS))
            else GameButtonGesture.entries.map { GameButtonSlot(button, it) }
        }

        fun fromToken(token: String): GameButtonSlot? = ALL.find { it.token == token }
    }
}

enum class GameButtonAction {
    PLAY, DETAILS, OPTIONS, FAVORITE, ADD_TO_COLLECTION, SEARCH, FILTER, VIEW_SETTINGS, NOTHING;

    companion object {
        fun fromString(value: String?): GameButtonAction? = entries.find { it.name == value }
    }
}

/**
 * A screen whose lists the button table covers. [MEDIA] lists films and shows, which no collection
 * holds.
 */
enum class GameButtonView(
    val hasFilter: Boolean,
    val hasViewSettings: Boolean,
    val hasCollections: Boolean = true
) {
    HOME(hasFilter = false, hasViewSettings = true),
    LIBRARY(hasFilter = true, hasViewSettings = true),
    COLLECTIONS(hasFilter = true, hasViewSettings = true),
    MEDIA(hasFilter = true, hasViewSettings = false, hasCollections = false);

    val actions: List<GameButtonAction>
        get() = GameButtonAction.entries.filter { action ->
            when (action) {
                GameButtonAction.ADD_TO_COLLECTION -> hasCollections
                GameButtonAction.FILTER -> hasFilter
                GameButtonAction.VIEW_SETTINGS -> hasViewSettings
                else -> true
            }
        }
}

/**
 * What each game button does on a game in a list or grid. [global] binds every slot; each view in
 * [overrides] binds only the slots its player changed, and every other slot follows [global].
 */
data class GameButtons(
    val global: Map<GameButtonSlot, GameButtonAction> = DEFAULT_GLOBAL,
    val overrides: Map<GameButtonView, Map<GameButtonSlot, GameButtonAction>> = emptyMap()
) {
    /**
     * The action a press of [slot] runs in [view]: its override, else the global binding, and
     * Nothing where [view] has no such action. A null [view] is a list on the global table.
     */
    fun actionFor(slot: GameButtonSlot, view: GameButtonView?): GameButtonAction =
        view?.let { overrides[it]?.get(slot) } ?: inheritedAction(slot, view)

    /**
     * The action [slot] runs in [view] with no override there. An A press bound to Add to
     * Collection plays where there are no collections.
     */
    fun inheritedAction(slot: GameButtonSlot, view: GameButtonView?): GameButtonAction {
        val action = globalAction(slot)
        val runs = view?.let { action in it.actions } ?: (action !in VIEW_ONLY_ACTIONS)
        return when {
            runs -> action
            slot == A_PRESS && action == GameButtonAction.ADD_TO_COLLECTION -> GameButtonAction.PLAY
            else -> GameButtonAction.NOTHING
        }
    }

    /**
     * The action bound to [slot] in the global table, whether or not every view has it.
     */
    fun globalAction(slot: GameButtonSlot): GameButtonAction = global[slot] ?: GameButtonAction.NOTHING

    fun resolved(view: GameButtonView?): Map<GameButtonSlot, GameButtonAction> =
        GameButtonSlot.ALL.associateWith { actionFor(it, view) }

    fun withGlobal(slot: GameButtonSlot, action: GameButtonAction): GameButtons? {
        val next = copy(global = global + (slot to action))
        return next.takeIf { it.isValid() }
    }

    fun withOverride(view: GameButtonView, slot: GameButtonSlot, action: GameButtonAction?): GameButtons? {
        if (action != null && action !in view.actions) return null
        val current = overrides[view].orEmpty()
        val updated = if (action == null) current - slot else current + (slot to action)
        val next = copy(overrides = if (updated.isEmpty()) overrides - view else overrides + (view to updated))
        return next.takeIf { it.isValid() }
    }

    fun isValid(): Boolean = (listOf<GameButtonView?>(null) + GameButtonView.entries).all { view ->
        val resolved = resolved(view)
        resolved[A_PRESS] != GameButtonAction.NOTHING && GameButtonAction.OPTIONS in resolved.values
    }

    fun encodeGlobal(): String = encode(global)

    fun encodeOverride(view: GameButtonView): String? = overrides[view]?.takeIf { it.isNotEmpty() }?.let(::encode)

    companion object {
        val A_PRESS = GameButtonSlot(GameButton.A, GameButtonGesture.PRESS)
        val A_HOLD = GameButtonSlot(GameButton.A, GameButtonGesture.HOLD)
        val X_PRESS = GameButtonSlot(GameButton.X, GameButtonGesture.PRESS)
        val X_HOLD = GameButtonSlot(GameButton.X, GameButtonGesture.HOLD)
        val Y_PRESS = GameButtonSlot(GameButton.Y, GameButtonGesture.PRESS)
        val Y_HOLD = GameButtonSlot(GameButton.Y, GameButtonGesture.HOLD)
        val SELECT_PRESS = GameButtonSlot(GameButton.SELECT, GameButtonGesture.PRESS)

        val VIEW_ONLY_ACTIONS =
            setOf(GameButtonAction.SEARCH, GameButtonAction.FILTER, GameButtonAction.VIEW_SETTINGS)

        val DEFAULT_GLOBAL: Map<GameButtonSlot, GameButtonAction> =
            GameButtonSlot.ALL.associateWith { GameButtonAction.NOTHING } + mapOf(
                A_PRESS to GameButtonAction.PLAY,
                A_HOLD to GameButtonAction.DETAILS,
                X_PRESS to GameButtonAction.FAVORITE,
                Y_PRESS to GameButtonAction.DETAILS,
                SELECT_PRESS to GameButtonAction.OPTIONS
            )

        /**
         * Reads the stored table. With no table stored, [legacyConfirm] (the "Confirm on a Game"
         * value an earlier version saved) decides A press and A hold. An unknown token, a missing
         * slot or a table that fails the guards falls back to the defaults for what it lost.
         */
        fun decode(
            global: String?,
            overrides: Map<GameButtonView, String?>,
            legacyConfirm: GameConfirmAction?
        ): GameButtons {
            val storedGlobal = global?.let(::decodeSlots)
            val baseGlobal = storedGlobal?.let { DEFAULT_GLOBAL + it } ?: legacyGlobal(legacyConfirm)
            val decodedOverrides = overrides.mapNotNull { (view, raw) ->
                val slots = raw?.let(::decodeSlots)?.filterValues { it in view.actions }
                slots?.takeIf { it.isNotEmpty() }?.let { view to it }
            }.toMap()
            val globalOnly = GameButtons(baseGlobal).takeIf { it.isValid() } ?: GameButtons()
            return decodedOverrides.entries.fold(globalOnly) { buttons, (view, slots) ->
                val withView = buttons.copy(overrides = buttons.overrides + (view to slots))
                if (withView.isValid()) withView else buttons
            }
        }

        private fun legacyGlobal(legacyConfirm: GameConfirmAction?): Map<GameButtonSlot, GameButtonAction> =
            when (legacyConfirm) {
                GameConfirmAction.DETAILS -> DEFAULT_GLOBAL + mapOf(
                    A_PRESS to GameButtonAction.DETAILS,
                    A_HOLD to GameButtonAction.PLAY
                )
                else -> DEFAULT_GLOBAL
            }

        private fun encode(slots: Map<GameButtonSlot, GameButtonAction>): String =
            GameButtonSlot.ALL.mapNotNull { slot -> slots[slot]?.let { "${slot.token}:${it.name}" } }
                .joinToString(";")

        private fun decodeSlots(raw: String): Map<GameButtonSlot, GameButtonAction> =
            raw.split(';').mapNotNull { pair ->
                val slot = GameButtonSlot.fromToken(pair.substringBefore(':')) ?: return@mapNotNull null
                val action = GameButtonAction.fromString(pair.substringAfter(':', "")) ?: return@mapNotNull null
                slot to action
            }.toMap()
    }
}
