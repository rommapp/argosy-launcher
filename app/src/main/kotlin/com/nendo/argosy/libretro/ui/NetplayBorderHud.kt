package com.nendo.argosy.libretro.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.data.social.NetplaySessionMode
import com.nendo.argosy.ui.common.OverlayPlacement
import com.nendo.argosy.ui.common.edgeClearance
import com.nendo.argosy.ui.common.overlayAlignment
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType

/**
 * Where the player list sits over a game. It stands flat against the screen's side unless it is
 * [isFloating], as the game overlay does.
 */
fun BoxScope.playerListPlace(placement: OverlayPlacement, isFloating: Boolean): Modifier = Modifier
    .align(placement.corner.overlayAlignment)
    .padding(placement.edgeClearance())
    .padding(horizontal = if (isFloating) Dimens.spacingXs else 0.dp, vertical = Dimens.spacingXs)

@Composable
fun NetplayBorderHud(
    gameTitle: String,
    sessionMode: NetplaySessionMode?,
    averagePingMs: Int?,
    players: List<NetplayHudPerson>,
    spectators: List<NetplayHudPerson>,
    modifier: Modifier = Modifier
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val statusColor = Color.White.copy(alpha = 0.4f)
    val tagColor = Color.White.copy(alpha = 0.35f)
    val headerColor = Color.White.copy(alpha = 0.35f)
    val personColor = Color.White.copy(alpha = 0.6f)
    val accentColor = theme.accent
    val textStyle = type.caption
    val pingStyle = type.caption.copy(fontFamily = type.fact.fontFamily)
    val seats = remember(players) { PLAYER_HEADERS.zip(players) }

    val modeLabel = when (sessionMode) {
        NetplaySessionMode.OPEN -> stringResource(R.string.ingame_netplay_hud_mode_open)
        NetplaySessionMode.PRIVATE -> stringResource(R.string.ingame_netplay_hud_mode_private)
        NetplaySessionMode.INVITE_ONLY ->
            stringResource(R.string.ingame_netplay_hud_mode_invite_only)
        null -> null
    }

    val pingColor = when {
        averagePingMs == null -> statusColor
        averagePingMs < 80 -> theme.statusGood
        averagePingMs < 200 -> theme.statusWarning
        else -> theme.statusCritical
    }

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(Dimens.radiusSmall))
            .background(Color.Black.copy(alpha = 0.35f))
    ) {
        Box(
            modifier = Modifier
                .width(Dimens.borderMedium)
                .heightIn(min = Dimens.spacingXl)
                .background(accentColor)
        )
        Column(
            modifier = Modifier.padding(horizontal = Dimens.spacingSm, vertical = Dimens.spacingXs),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs / 2)
        ) {
            Text(
                text = gameTitle,
                style = textStyle,
                color = Color.White.copy(alpha = 0.7f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (modeLabel != null) {
                    Text(
                        text = modeLabel,
                        style = textStyle,
                        color = statusColor,
                        maxLines = 1
                    )
                }
                if (averagePingMs != null) {
                    if (modeLabel != null) Text(text = " | ", style = textStyle, color = statusColor)
                    Text(
                        text = "${averagePingMs}ms",
                        style = pingStyle,
                        color = pingColor,
                        maxLines = 1
                    )
                }
            }
            Text(
                text = pluralStringResource(
                    R.plurals.ingame_netplay_hud_players,
                    players.size,
                    players.size
                ),
                style = textStyle,
                color = tagColor,
                maxLines = 1
            )
            seats.forEach { (header, player) ->
                Spacer(modifier = Modifier.height(Dimens.spacingXs))
                Text(text = stringResource(header), style = textStyle, color = headerColor)
                NetplayPersonRow(player, textStyle, personColor, Dimens.iconSm)
                player.game?.let {
                    Text(
                        text = it,
                        style = textStyle,
                        color = statusColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = Dimens.iconSm + Dimens.spacingXs)
                    )
                }
            }
            if (spectators.isNotEmpty()) {
                Spacer(modifier = Modifier.height(Dimens.spacingXs))
                Text(
                    text = stringResource(R.string.ingame_netplay_hud_observers),
                    style = textStyle,
                    color = headerColor
                )
                spectators.forEach { NetplayPersonRow(it, textStyle, personColor, Dimens.iconSm) }
            }
        }
    }
}

/**
 * [NetplayBorderHud] with two made-up players, to show its place while no session runs.
 */
@Composable
fun NetplayBorderHudSample(modifier: Modifier = Modifier) = NetplayBorderHud(
    gameTitle = stringResource(R.string.overlay_page_group_players),
    sessionMode = null,
    averagePingMs = null,
    players = PLAYER_HEADERS.take(2).mapIndexed { index, header ->
        NetplayHudPerson(userId = null, name = stringResource(header), avatarColor = null, isHost = index == 0)
    },
    spectators = emptyList(),
    modifier = modifier
)

internal val PLAYER_HEADERS = listOf(
    R.string.ingame_netplay_hud_player1_header,
    R.string.ingame_netplay_hud_player2_header,
    R.string.ingame_netplay_hud_player3_header,
    R.string.ingame_netplay_hud_player4_header
)
