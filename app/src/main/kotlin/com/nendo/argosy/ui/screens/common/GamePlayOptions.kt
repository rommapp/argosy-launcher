package com.nendo.argosy.ui.screens.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.nendo.argosy.DualScreenManagerHolder
import com.nendo.argosy.data.repository.DownloadFileStatusRepository
import com.nendo.argosy.data.repository.GameRepository
import com.nendo.argosy.hardware.DisplayBadgeSize
import com.nendo.argosy.ui.common.isRommGame
import com.nendo.argosy.ui.common.needsAndroidInstall
import com.nendo.argosy.ui.common.resolveDownloaded
import com.nendo.argosy.ui.components.AppLaunchTarget
import com.nendo.argosy.ui.gameoptions.GameOptionId
import com.nendo.argosy.ui.gameoptions.GameOptionRow
import com.nendo.argosy.ui.screens.home.GameDownloadIndicator
import com.nendo.argosy.ui.screens.stream.StreamLaunchController
import com.nendo.argosy.ui.screens.stream.StreamLaunchHost
import com.nendo.argosy.ui.screens.stream.StreamOffer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * The screens a game can be started on, numbered as their badges number them.
 */
fun playableScreens(): List<AppLaunchTarget> =
    DualScreenManagerHolder.instance?.focusableDisplays().orEmpty().map { AppLaunchTarget(it.displayId, it.number) }

/**
 * What a game's Options menu offers beyond Play and Details: a stream, the screens it can start
 * on, and a choice of variant. [isDownloadPaused] makes its download row resume.
 */
data class GamePlayRows(
    val stream: StreamOffer? = null,
    val screens: List<AppLaunchTarget> = emptyList(),
    val hasSiblingGroup: Boolean = false,
    val isDownloadPaused: Boolean = false
) {
    val screenNumbers: List<Int> get() = screens.map { it.number }
}

/**
 * The play rows of one game as its menu opens. [canStream] holds for a server game with nothing
 * on the device, and one with a download under way counts as on the device for stream-first.
 */
suspend fun gamePlayRows(
    gameId: Long,
    platformSlug: String,
    canStream: Boolean,
    indicator: GameDownloadIndicator,
    streamLauncher: StreamLaunchController,
    siblingChoice: SiblingChoiceDelegate
) = GamePlayRows(
    stream = if (canStream) streamLauncher.offerFor(gameId, platformSlug, isOnDevice = indicator.isShown) else null,
    screens = playableScreens(),
    hasSiblingGroup = siblingChoice.hasChoice(gameId),
    isDownloadPaused = indicator.isPaused
)

/**
 * The rows of one screen's game Options menu that start, stream or swap the game. Each
 * screen holds its own instance and draws [GamePlayOptionsHost].
 */
class GamePlayOptions private constructor(
    private val scope: CoroutineScope,
    private val deps: Factory
) {
    class Factory @Inject constructor(
        val gameRepository: GameRepository,
        val downloadFileStatusRepository: DownloadFileStatusRepository,
        val downloadIndicatorSource: DownloadIndicatorSource,
        val siblingChoice: SiblingChoiceDelegate,
        val streamLaunch: StreamLaunchController.Factory
    ) {
        fun create(scope: CoroutineScope) = GamePlayOptions(scope, this)
    }

    val streamLauncher = deps.streamLaunch.create(scope)

    val siblingChoiceState get() = deps.siblingChoice.state

    suspend fun rowsFor(gameId: Long): GamePlayRows = withContext(Dispatchers.IO) {
        val game = deps.gameRepository.getById(gameId) ?: return@withContext GamePlayRows()
        val isDownloaded = game.resolveDownloaded(deps.downloadFileStatusRepository)
        gamePlayRows(
            gameId = gameId,
            platformSlug = game.platformSlug,
            canStream = game.isRommGame && !isDownloaded && !game.needsAndroidInstall,
            indicator = deps.downloadIndicatorSource.indicators.value[gameId] ?: GameDownloadIndicator.NONE,
            streamLauncher = streamLauncher,
            siblingChoice = deps.siblingChoice
        )
    }

    /**
     * What these rows do for [gameId]. [onVariantShown] receives the game that stands for the group
     * after a new pick.
     */
    fun handlers(
        gameId: Long,
        rows: GamePlayRows,
        play: PlayGameRoute,
        onVariantShown: (Long) -> Unit = {}
    ): Map<GameOptionId, (GameOptionRow) -> Unit> = mapOf(
        GameOptionId.STREAM to { _ -> streamLauncher.open(gameId) },
        GameOptionId.RESUME to { _ -> play(gameId) },
        GameOptionId.PLAY to { _ -> play(gameId) },
        GameOptionId.DOWNLOAD to { _ -> play.start(GamePlayRequest(gameId, allowStream = false)) },
        GameOptionId.PLAY_ON_DISPLAY to { row ->
            rows.screens.getOrNull(row.slot)?.let { play.start(GamePlayRequest(gameId, displayId = it.displayId)) }
        },
        GameOptionId.ACTIVE_VARIANT to { _ ->
            deps.siblingChoice.openActiveVariant(scope, gameId, onVariantShown)
        }
    )

    fun moveVariantFocus(delta: Int) = deps.siblingChoice.moveFocus(delta)

    fun focusVariant(index: Int) = deps.siblingChoice.setFocus(index)

    fun confirmVariant() = deps.siblingChoice.confirm(scope)

    fun dismissVariant() = deps.siblingChoice.dismiss()
}

/**
 * The stream sheet and the variant chooser [options] opens, and the number badges on each screen
 * while [menuRows], the rows of the open Options menu, offer more than one screen.
 */
@Composable
fun GamePlayOptionsHost(options: GamePlayOptions, menuRows: GamePlayRows?) {
    ScreenNumbersEffect(shown = (menuRows?.screens?.size ?: 0) > 1)
    StreamLaunchHost(options.streamLauncher)
    val siblingChoice by options.siblingChoiceState.collectAsState()
    SiblingChoiceModalHost(
        state = siblingChoice,
        onMove = options::moveVariantFocus,
        onFocus = options::focusVariant,
        onConfirm = options::confirmVariant,
        onDismiss = options::dismissVariant
    )
}

/**
 * Shows each screen's number badge while [shown].
 */
@Composable
fun ScreenNumbersEffect(shown: Boolean) {
    DisposableEffect(shown) {
        val manager = DualScreenManagerHolder.instance.takeIf { shown }
        manager?.showScreenNumbers(DisplayBadgeSize.SMALL)
        onDispose { manager?.hideScreenNumbers() }
    }
}
