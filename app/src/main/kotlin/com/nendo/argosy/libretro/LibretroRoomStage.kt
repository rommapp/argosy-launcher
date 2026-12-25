package com.nendo.argosy.libretro

import com.nendo.argosy.data.netplay.LibretroRoomGame
import com.nendo.argosy.data.netplay.NetplayDriver
import com.nendo.argosy.data.netplay.NetplaySessionRules
import com.nendo.argosy.data.netplay.RoomGame
import com.nendo.argosy.data.netplay.RoomStage
import com.swordfish.libretrodroid.GLRetroView
import com.swordfish.libretrodroid.LibretroDroid

internal class LibretroRoomStage(
    private val retroView: GLRetroView,
    private val rules: NetplaySessionRules
) : RoomStage {
    override val game: RoomGame = LibretroRoomGame(retroView)
    @Volatile private var running: NetplayDriver? = null

    override suspend fun begin(driver: NetplayDriver, isHost: Boolean) {
        running = driver
        rules.apply(NetplaySessionRules.ApplyContext(if (isHost) NetplaySessionRules.Role.Host else NetplaySessionRules.Role.Guest))
        if (running == null) rules.release()
        if (running !== driver) return
        runCatching { LibretroDroid.setNetplayActive(true) }
        retroView.netplayTick = driver::tick
    }

    override fun end() {
        running = null
        retroView.netplayTick = null
        runCatching { LibretroDroid.setNetplayActive(false) }
        rules.release()
        runCatching { retroView.resumeEmulation() }
    }
}
