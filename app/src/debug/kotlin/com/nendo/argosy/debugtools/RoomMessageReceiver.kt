package com.nendo.argosy.debugtools

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Base64
import android.util.Log
import com.nendo.argosy.data.social.ArgosSocialService
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import org.json.JSONObject

/**
 * Sends a message about a netplay room to the test server as the signed-in player. The answer is in
 * the debug build's log of social messages. Refused in a build that talks to the live server.
 * Trigger: adb shell am broadcast -n com.nendo.argosy.debug/com.nendo.argosy.debugtools.RoomMessageReceiver --es message <base64 JSON>
 */
class RoomMessageReceiver : BroadcastReceiver() {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface RoomEntryPoint {
        fun socialService(): ArgosSocialService
    }

    override fun onReceive(context: Context, intent: Intent) {
        val message = runCatching { JSONObject(String(Base64.decode(intent.getStringExtra("message"), Base64.DEFAULT))) }.getOrNull()
        val type = message?.optString("type").orEmpty()
        val isAllowed = TestServer.isUsed && (type.startsWith("netplay_") || type.startsWith("get_netplay_"))
        val isSent = isAllowed && EntryPointAccessors.fromApplication(context.applicationContext, RoomEntryPoint::class.java)
            .socialService().sendText(message.toString())
        Log.i("RoomMessage", "type=$type allowed=$isAllowed sent=$isSent")
    }
}
