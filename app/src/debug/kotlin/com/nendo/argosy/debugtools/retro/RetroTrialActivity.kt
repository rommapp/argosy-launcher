package com.nendo.argosy.debugtools.retro

import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * A test page for the 16-bit look: whether pixel text, windows and covers stay sharp, and whether
 * movement stays smooth. Left and Right shoulder change the page.
 */
class RetroTrialActivity : ComponentActivity() {

    private var page by mutableIntStateOf(0)
    private var row by mutableIntStateOf(0)
    private var cover by mutableIntStateOf(0)
    private var fills by mutableIntStateOf(0)
    private var covers by mutableStateOf<List<PixelCover>>(emptyList())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        page = intent.getIntExtra("page", 0)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        lifecycleScope.launch { covers = withContext(Dispatchers.IO) { loadCovers() } }
        setContent {
            val keySink = remember { FocusRequester() }
            LaunchedEffect(Unit) { keySink.requestFocus() }
            PixelGrid(Modifier.background(RetroColors.ground).focusRequester(keySink).focusable()) {
                Box(Modifier.size(SCREEN_WIDTH.dp, GRID_HEIGHT.dp).align(Alignment.Center)) {
                    when (page) {
                        0 -> SettingsTrial(row)
                        1 -> CoversTrial(covers, cover, fills)
                        else -> TextTrial()
                    }
                }
            }
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        when (keyCode) {
            KeyEvent.KEYCODE_BUTTON_L1 -> page = (page - 1).mod(PAGES)
            KeyEvent.KEYCODE_BUTTON_R1 -> page = (page + 1).mod(PAGES)
            KeyEvent.KEYCODE_DPAD_UP -> row = (row - 1).mod(TRIAL_ROWS.size)
            KeyEvent.KEYCODE_DPAD_DOWN -> row = (row + 1).mod(TRIAL_ROWS.size)
            KeyEvent.KEYCODE_DPAD_LEFT -> cover = (cover - 1).coerceAtLeast(0)
            KeyEvent.KEYCODE_DPAD_RIGHT -> cover = (cover + 1).coerceAtMost((covers.size - 1).coerceAtLeast(0))
            KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_DPAD_CENTER -> fills++
            else -> return super.onKeyDown(keyCode, event)
        }
        return true
    }

    private fun loadCovers(): List<PixelCover> =
        File(filesDir, "images/snes/covers").listFiles().orEmpty()
            .filter { it.length() > MIN_COVER_BYTES }
            .sortedBy { it.name }
            .take(COVER_COUNT)
            .mapNotNull { PixelCover.load(it, COVER_WIDTH, COVER_HEIGHT) }

    private companion object {
        const val PAGES = 3
        const val COVER_COUNT = 24
        const val MIN_COVER_BYTES = 8_000L
    }
}

const val SCREEN_WIDTH = 640
const val COVER_WIDTH = 140
const val COVER_HEIGHT = 128
