package com.nendo.argosy.data.wallpaper

import android.app.WallpaperManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.view.Display
import android.view.Surface
import com.nendo.argosy.data.emulator.ActiveSession
import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.emulator.PlaySessionTracker
import com.nendo.argosy.data.preferences.DisplayPreferencesRepository
import com.nendo.argosy.data.repository.GameRepository
import com.nendo.argosy.util.Logger
import com.nendo.argosy.util.PermissionHelper
import com.nendo.argosy.util.SafeCoroutineScope
import com.nendo.argosy.util.SecondaryHomeComponent
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "LockScreenArt"
private const val COVER_LOAD_BATCH = 8
private const val LAUNCH_DRAW_BUDGET_MS = 2_000L
private const val SLEEP_UPDATE_BUDGET_MS = 8_000L
private const val SLEEP_DRAW_BUDGET_MS = 3_000L
private const val STEAM_READ_BUDGET_MS = 7_000L
private const val WAKE_LOCK_TAG = "argosy:lockscreen"
internal const val PREVIEW_RETRY_MS = 2_000L

@Singleton
class LockScreenArtManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val displayPrefs: DisplayPreferencesRepository,
    private val gameRepository: GameRepository,
    private val playSessionTracker: PlaySessionTracker,
    private val scenes: LockScreenScenes,
    private val inGame: InGameLockScreen,
    private val composer: InGameComposer,
    private val images: LockScreenImages,
    private val permissionHelper: PermissionHelper
) {
    private val scope = SafeCoroutineScope(Dispatchers.IO, TAG)
    private val mutex = Mutex()
    private var shownKey: String? = null
    @Volatile private var libraryRefresh: Job? = null
    @Volatile private var shownGame: InGameArt? = null
    @Volatile private var onHoldGame: OnHoldGame? = null
    @Volatile private var sleepUpdate: Job? = null
    @Volatile private var lastShot: SessionShot? = null

    private val steamReadOnSleep = SteamReadOnSleep(STEAM_READ_BUDGET_MS)

    @Volatile private var shownLive = false

    private class LoadedArt<T>(val art: Pair<String, T?>?)

    private class LoadedScene(val scene: LockScreenScene, val game: InGameArt?)

    private class OnHoldGame(val art: InGameArt, val key: String?)

    companion object {
        internal fun gameInFrontAtSleep(emulatorPackage: String, isStream: Boolean, emulatorOnScreen: Boolean?): Boolean =
            isStream || emulatorPackage == EmulatorRegistry.BUILTIN_PACKAGE || emulatorOnScreen != false

        internal fun mayDraw(gameId: Long?, shownKey: String?, isLaunch: Boolean): Boolean =
            isLaunch || gameId == null || shownKey?.startsWith("game:$gameId:") == true

        internal suspend fun showWhenReady(
            scenes: LockScreenScenes,
            retryMs: Long,
            build: suspend () -> LockScreenScene?
        ) {
            while (scenes.scene.value == null) {
                build()?.let(scenes::show)
                if (scenes.scene.value == null) delay(retryMs)
            }
        }
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> onSleep()
                Intent.ACTION_USER_PRESENT -> steamReadOnSleep.onPlay()
            }
        }
    }

    private fun onSleep() {
        val sleptAt = System.currentTimeMillis()
        sleepUpdate?.cancel()
        val session = playSessionTracker.activeSession.value
        sleepUpdate = scope.launch {
            if (session == null) {
                refresh()
                return@launch
            }
            if (!isInFront(session)) {
                Logger.debug(TAG, "onSleep: the game is not in front, the session is on hold | gameId=${session.gameId}")
                holdGameArt(session)
                refresh(gameId = null)
                return@launch
            }
            updateInGame(session, sleptAt)
        }
    }

    private fun isInFront(session: ActiveSession): Boolean {
        val isStream = session.streamClaim != null
        val external = !isStream && session.emulatorPackage != EmulatorRegistry.BUILTIN_PACKAGE
        val onScreen = if (external) permissionHelper.isPackageOnScreenOrRecent(context, session.emulatorPackage) else null
        return gameInFrontAtSleep(session.emulatorPackage, isStream, onScreen)
    }

    private suspend fun holdGameArt(session: ActiveSession) = mutex.withLock {
        val shown = shownGame?.takeIf { it.gameId == session.gameId } ?: return@withLock
        onHoldGame = OnHoldGame(shown, shownKey)
    }

    private suspend fun gameArtFor(session: ActiveSession): InGameArt? = mutex.withLock {
        shownGame?.takeIf { it.gameId == session.gameId }?.let { return@withLock it }
        val held = onHoldGame?.takeIf { it.art.gameId == session.gameId } ?: return@withLock null
        onHoldGame = null
        shownGame = held.art
        shownKey = held.key
        held.art
    }

    private suspend fun drawGameArt(session: ActiveSession): InGameArt? {
        Logger.debug(TAG, "onSleep: no art for the game in front yet, drawing it | gameId=${session.gameId}")
        if (!refresh(session.gameId, artLoadBudgetMs = SLEEP_DRAW_BUDGET_MS)) return null
        return mutex.withLock { shownGame?.takeIf { it.gameId == session.gameId } }
    }

    private suspend fun updateInGame(session: ActiveSession, sleptAt: Long) {
        val wakeLock = context.getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, WAKE_LOCK_TAG)
        wakeLock.acquire(SLEEP_UPDATE_BUDGET_MS)
        try {
            val game = gameArtFor(session) ?: drawGameArt(session) ?: return
            coroutineScope {
                val steamRead = async {
                    steamReadOnSleep.read(
                        isDue = { inGame.asksSteam(session.gameId) },
                        ask = { inGame.readSteam(session.gameId) }
                    )
                }
                val details = inGame.detailsOf(session, game)
                val earlier = lastShot?.takeIf { it.belongsTo(session) }?.bitmap
                if (!showInGame(game, composer.compose(game, details, shot = earlier))) return@coroutineScope
                val fresh = inGame.shotOf(session, sleptAt, game.layout)
                if (fresh != null) {
                    lastShot = SessionShot(session.gameId, session.startTime, fresh)
                    showInGame(game, composer.compose(game, details, fresh))
                }
                val shot = fresh ?: earlier
                if (steamRead.await()) showInGame(game, composer.compose(game, inGame.detailsOf(session, game), shot))
            }
        } finally {
            if (wakeLock.isHeld) wakeLock.release()
        }
    }

    private suspend fun showInGame(game: InGameArt, scene: LockScreenScene): Boolean = mutex.withLock {
        currentCoroutineContext().ensureActive()
        if (shownGame !== game) return@withLock false
        scenes.show(scene)
        true
    }

    fun start() {
        context.registerReceiver(
            screenReceiver,
            IntentFilter(Intent.ACTION_SCREEN_OFF).apply { addAction(Intent.ACTION_USER_PRESENT) }
        )
        scope.launch {
            displayPrefs.preferences
                .map { it.lockScreen.showsArt }
                .distinctUntilChanged()
                .collect { enabled -> if (!enabled) mutex.withLock { clearIfApplied(removeLiveWallpaper = true) } }
        }
        scope.launch {
            displayPrefs.preferences
                .map { it.lockScreen.style }
                .distinctUntilChanged()
                .drop(1)
                .collect { refresh() }
        }
        scope.launch {
            playSessionTracker.activeSession
                .map { it?.gameId }
                .distinctUntilChanged()
                .drop(1)
                .collect { gameId ->
                    if (gameId == null) {
                        onHoldGame = null
                        libraryRefresh = scope.launch { refresh(gameId = null) }
                    }
                }
        }
    }

    /**
     * Hands the game's art to the live lock screen before its game screen opens, within a fixed
     * load budget.
     */
    suspend fun showBeforeLaunch(gameId: Long) {
        libraryRefresh?.cancel()
        sleepUpdate?.cancel()
        steamReadOnSleep.onPlay()
        val startedAt = SystemClock.elapsedRealtime()
        val drawn = withContext(Dispatchers.IO) { refresh(gameId, artLoadBudgetMs = LAUNCH_DRAW_BUDGET_MS) }
        Logger.debug(TAG, "showBeforeLaunch: gameId=$gameId drawn=$drawn elapsedMs=${SystemClock.elapsedRealtime() - startedAt}")
    }

    fun showLibraryAfterCancelledLaunch() {
        libraryRefresh = scope.launch { refresh(gameId = null) }
    }

    private suspend fun refresh(
        gameId: Long? = playSessionTracker.activeSession.value?.gameId,
        artLoadBudgetMs: Long? = null
    ): Boolean = mutex.withLock {
        if (!mayDraw(gameId, shownKey, isLaunch = artLoadBudgetMs != null)) {
            Logger.debug(TAG, "refresh: the launch did not set this game's art; leaving the lock screen during play | gameId=$gameId")
            return@withLock false
        }
        val enabled = displayPrefs.preferences.first().lockScreen.showsArt
        val isHome = SecondaryHomeComponent.isDefaultHome(context)
        if (!enabled || !isHome) {
            Logger.debug(TAG, "refresh: not drawing | enabled=$enabled, isHome=$isHome")
            clearIfApplied(removeLiveWallpaper = true)
            return@withLock false
        }
        val wallpaperManager = WallpaperManager.getInstance(context)
        if (!wallpaperManager.isWallpaperSupported || !wallpaperManager.isSetWallpaperAllowed) {
            Logger.debug(TAG, "refresh: wallpaper changes are not allowed on this device")
            return@withLock false
        }
        val (width, height) = screenSize() ?: return@withLock false

        val live = LockScreenScenes.isLiveActive(context)
        if (live != shownLive) {
            shownKey = null
            shownLive = live
        }
        if (!live) {
            Logger.debug(TAG, "refresh: the live lock screen is not active; leaving the wallpaper alone")
            clearIfApplied()
            return@withLock false
        }
        showLive(gameId, width, height, artLoadBudgetMs)
    }

    private suspend fun <T> withinBudget(
        budgetMs: Long?,
        gameId: Long?,
        load: suspend () -> Pair<String, T?>?
    ): LoadedArt<T>? {
        if (budgetMs == null) return LoadedArt(load())
        return withTimeoutOrNull(budgetMs) { LoadedArt(load()) } ?: run {
            Logger.debug(TAG, "refresh: art not ready within ${budgetMs}ms; leaving the lock screen as it is | gameId=$gameId")
            null
        }
    }

    private suspend fun showLive(gameId: Long?, width: Int, height: Int, budgetMs: Long?): Boolean {
        releaseStaticLockForLive()
        val loadScene: suspend () -> Pair<String, LoadedScene?>? = {
            gameId?.let { gameArt(it, width, height, isLaunch = budgetMs != null) }
                ?: libraryArt(width, height)?.let { (key, library) -> key to library?.let { LoadedScene(it, game = null) } }
        }
        val (key, loaded) = withinBudget(budgetMs, gameId, loadScene)?.art ?: return false
        if (loaded == null) return false
        shownGame = loaded.game
        scenes.show(loaded.scene)
        shownKey = key
        Logger.debug(TAG, "showLive: sent the live wallpaper a new scene | key=$key")
        return true
    }

    private suspend fun libraryArt(width: Int, height: Int): Pair<String, LockScreenScene?>? {
        val style = displayPrefs.preferences.first().lockScreen.style
        val plan = LibraryPlan.of(style, width, height)
        val sources = gameRepository.coversOnePerTitle().distinct()
        val key = "library:${style.name}:${sources.size}:${sources.take(plan.coverHeights.size * 2).hashCode()}:${width}x$height"
        if (key == shownKey) return key to null
        return libraryScene(plan, sources)?.let { key to it }
    }

    private suspend fun releaseStaticLockForLive() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return
        val wallpaperManager = WallpaperManager.getInstance(context)
        if (wallpaperManager.getWallpaperId(WallpaperManager.FLAG_LOCK) < 0) return
        runCatching { wallpaperManager.clear(WallpaperManager.FLAG_LOCK) }
            .onSuccess {
                Logger.debug(TAG, "releaseStaticLockForLive: cleared the still lock image so the live wallpaper shows")
                displayPrefs.setLockScreenArtApplied(false)
            }
            .onFailure { Logger.warn(TAG, "releaseStaticLockForLive: could not clear the lock wallpaper | ${it.message}") }
    }

    fun onLiveWallpaperBound() {
        libraryRefresh = scope.launch { refresh() }
    }

    /**
     * Builds the library art for the wallpaper picker's preview, retrying until the library has covers
     * to draw. The caller cancels the returned job when its preview engine goes away.
     */
    fun prepareLivePreview(): Job = scope.launch {
        showWhenReady(scenes, PREVIEW_RETRY_MS) {
            screenSize()?.let { (width, height) ->
                val style = displayPrefs.preferences.first().lockScreen.style
                libraryScene(LibraryPlan.of(style, width, height), gameRepository.coversOnePerTitle().distinct())
            }
        }
    }

    private suspend fun libraryScene(plan: LibraryPlan, sources: List<String>): LockScreenScene.Library? =
        loadCovers(sources, plan.coverHeights)
            .takeIf { it.isNotEmpty() }
            ?.let { LockScreenScene.Library(plan.compose(it)) }

    private suspend fun gameArt(gameId: Long, width: Int, height: Int, isLaunch: Boolean): Pair<String, LoadedScene?>? {
        val key = "game:$gameId:${width}x$height"
        if (key == shownKey && !isLaunch) return key to null
        val game = inGame.artOf(gameId, width, height) ?: return null
        return key to LoadedScene(composer.compose(game, InGameDetails.none, shot = null), game)
    }

    private suspend fun loadCovers(sources: List<String>, heights: List<Int>): List<Bitmap> {
        val covers = mutableListOf<Bitmap>()
        for (batch in sources.chunked(COVER_LOAD_BATCH)) {
            val height = heights.getOrNull(covers.size) ?: break
            val width = (height * COVER_ASPECT).toInt()
            covers += coroutineScope {
                batch.map { source -> async { images.load(source, width, height) } }
                    .awaitAll()
                    .filterNotNull()
            }
        }
        return covers.take(heights.size)
    }

    private suspend fun clearIfApplied(removeLiveWallpaper: Boolean = false) {
        val liveSlots = LockScreenScenes.liveSlots(context)
        if (liveSlots != 0) {
            scenes.clear()
            shownKey = null
            shownGame = null
            if (removeLiveWallpaper) {
                runCatching { WallpaperManager.getInstance(context).clear(liveSlots) }
                    .onFailure { Logger.warn(TAG, "clearIfApplied: could not remove the live wallpaper | ${it.message}") }
            }
        }
        if (!displayPrefs.isLockScreenArtApplied()) return
        runCatching { WallpaperManager.getInstance(context).clear(WallpaperManager.FLAG_LOCK) }
            .onFailure { Logger.warn(TAG, "clearIfApplied: could not clear the lock wallpaper | ${it.message}") }
        shownKey = null
        displayPrefs.setLockScreenArtApplied(false)
    }

    private fun screenSize(): Pair<Int, Int>? {
        val display = context.getSystemService(DisplayManager::class.java)
            ?.getDisplay(Display.DEFAULT_DISPLAY) ?: return null
        val mode = display.mode
        val sideways = display.rotation == Surface.ROTATION_90 || display.rotation == Surface.ROTATION_270
        return if (sideways) mode.physicalHeight to mode.physicalWidth else mode.physicalWidth to mode.physicalHeight
    }
}
