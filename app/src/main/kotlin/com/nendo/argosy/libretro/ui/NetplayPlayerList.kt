package com.nendo.argosy.libretro.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PersonAdd
import com.nendo.argosy.ui.primitives.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import com.nendo.argosy.R
import com.nendo.argosy.data.social.NetplayPlaceState
import com.nendo.argosy.ui.components.friends.SocialAvatar
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.seconds

private val PING_PAUSE = 1.seconds

/**
 * Someone in a room. [game] is there when players bring different ones.
 */
data class NetplayHudPerson(
    val userId: String?,
    val name: String,
    val avatarColor: String?,
    val isHost: Boolean,
    val avatarUrl: String? = null,
    val game: String? = null
)

/**
 * One player of a room. [pingMs] is there when this device measures the connection to them.
 */
data class NetplayPlayer(
    val person: NetplayHudPerson,
    val state: NetplayPlaceState = NetplayPlaceState.CONNECTED,
    val isSpectating: Boolean = false,
    val pingMs: Int? = null
)

data class NetplayPlayers(val players: List<NetplayPlayer> = emptyList(), val openSpots: Int = 0) {
    val isEmpty: Boolean get() = players.isEmpty() && openSpots == 0

    /**
     * Those who play, for the corner display. Someone who is still connecting isn't there yet.
     */
    val inGame: List<NetplayHudPerson>
        get() = players.filter { it.state != NetplayPlaceState.CONNECTING && !it.isSpectating }.map { it.person }
}

@Composable
fun NetplayPlayerList(shown: NetplayPlayers, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Dimens.radiusControl))
            .background(LocalArgosyTheme.current.surfaceRaised)
            .padding(horizontal = Dimens.spacingMd, vertical = Dimens.spacingSm),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) {
        shown.players.forEach { PlayerRow(it) }
        repeat(shown.openSpots) { OpenSpotRow() }
    }
}

@Composable
private fun PlayerRow(player: NetplayPlayer) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.spacingMd)) {
        Column(modifier = Modifier.weight(1f)) {
            NetplayPersonRow(player.person, type.body, theme.textPrimary, Dimens.iconMd)
            val detail = player.person.game ?: stringResource(R.string.ingame_netplay_player_watching).takeIf { player.isSpectating }
            detail?.let {
                Text(
                    text = it,
                    style = type.caption,
                    color = theme.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = Dimens.iconMd + Dimens.spacingXs)
                )
            }
        }
        ConnectionText(player)
    }
}

@Composable
private fun ConnectionText(player: NetplayPlayer) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val latestPing by rememberUpdatedState(player.pingMs)
    val ping by produceState(player.pingMs) {
        while (true) {
            delay(PING_PAUSE)
            value = latestPing
        }
    }
    when {
        player.state == NetplayPlaceState.CONNECTING ->
            Text(stringResource(R.string.ingame_netplay_progress_connecting), style = type.caption, color = theme.textSecondary)
        player.state == NetplayPlaceState.RECONNECTING ->
            Text(stringResource(R.string.ingame_netplay_reconnecting), style = type.caption, color = theme.statusWarning)
        else -> ping?.let {
            val quality = NetplayQualityInfo.labelForRttMs(it)
            Text(
                text = stringResource(R.string.ingame_netplay_quality_row_ping_known, it, stringResource(quality.labelRes)),
                style = type.fact,
                color = qualityColor(quality)
            )
        }
    }
}

@Composable
private fun OpenSpotRow() {
    val theme = LocalArgosyTheme.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.spacingXs)) {
        Icon(Icons.Filled.PersonAdd, contentDescription = null, tint = theme.textSecondary, modifier = Modifier.size(Dimens.iconMd))
        Text(stringResource(R.string.ingame_netplay_open_spot), style = LocalArgosyType.current.body, color = theme.textSecondary)
    }
}

@Composable
internal fun NetplayPersonRow(person: NetplayHudPerson, nameStyle: TextStyle, nameColor: Color, avatarSize: Dp) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingXs),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SocialAvatar(
            displayName = person.name,
            avatarColor = person.avatarColor,
            size = avatarSize,
            avatarUrl = person.avatarUrl,
            userId = person.userId
        )
        Text(
            text = person.name,
            style = nameStyle,
            color = nameColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )
        if (person.isHost) {
            Text(
                text = stringResource(R.string.ingame_netplay_hud_host_tag),
                style = LocalArgosyType.current.caption,
                color = LocalArgosyTheme.current.accent
            )
        }
    }
}

@Composable
private fun qualityColor(label: NetplayQualityLabel): Color {
    val theme = LocalArgosyTheme.current
    return when (label) {
        NetplayQualityLabel.Excellent, NetplayQualityLabel.Good -> theme.statusGood
        NetplayQualityLabel.Fair, NetplayQualityLabel.Poor -> theme.statusWarning
        NetplayQualityLabel.Bad -> theme.statusCritical
    }
}
