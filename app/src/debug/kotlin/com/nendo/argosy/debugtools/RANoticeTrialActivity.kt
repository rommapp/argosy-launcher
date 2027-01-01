package com.nendo.argosy.debugtools

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.nendo.argosy.libretro.ui.AchievementUnlock
import com.nendo.argosy.libretro.ui.RAConnectionInfo
import com.nendo.argosy.libretro.ui.RANoticeStack
import com.nendo.argosy.ui.theme.Dimens
import dagger.hilt.android.AndroidEntryPoint

/**
 * Debug-only screen that shows the RetroAchievements notices over and over,
 * `am start -n <pkg>/.debugtools.RANoticeTrialActivity`. `badge` is the path of the unlock's picture.
 */
@AndroidEntryPoint
class RANoticeTrialActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val badge = intent.getStringExtra("badge")
        setContent {
            var round by remember { mutableIntStateOf(0) }
            Box(Modifier.fillMaxSize().background(Color.DarkGray)) {
                RANoticeStack(
                    connectionInfo = RAConnectionInfo(isHardcore = false, earnedCount = 11, totalCount = 89 + round),
                    onConnectionDismissed = {},
                    unlock = AchievementUnlock(round.toLong(), "Rupee Hoarder", null, 5, badge, isHardcore = round % 2 == 0),
                    onUnlockDismissed = { round++ },
                    modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(Dimens.spacingMd)
                )
            }
        }
    }
}
