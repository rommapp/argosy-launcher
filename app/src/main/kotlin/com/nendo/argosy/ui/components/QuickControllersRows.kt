package com.nendo.argosy.ui.components

import android.os.Build
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.core.input.pads.JoyCons
import com.nendo.argosy.core.input.physicalDeviceOf
import com.nendo.argosy.ui.common.ControllerArt
import com.nendo.argosy.ui.common.PadArt
import com.nendo.argosy.ui.screens.settings.components.PadBattery
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme

@Composable
internal fun QuickControllerSeatRow(seat: QuickSeatUi) {
    val theme = LocalArgosyTheme.current
    val context = LocalContext.current
    val device = remember(seat.descriptor) { seat.descriptor?.let(::physicalDeviceOf) }
    val kind = remember(device, seat.controllerId) { ControllerArt.kindOf(context, seat.controllerId, device) }
    val padName = when {
        seat.controllerId == null -> stringResource(R.string.ui_quick_settings_controllers_open_seat)
        seat.builtIn -> Build.MODEL
        else -> seat.name?.takeIf { it.isNotBlank() } ?: stringResource(R.string.ui_quick_settings_controllers_default_name)
    }
    QuickDetailRow(
        icon = Icons.Default.SportsEsports,
        label = stringResource(R.string.ui_quick_settings_controllers_player, seat.player),
        isFocused = false,
        onClick = null,
        valueText = padName,
        leading = { icon ->
            if (seat.controllerId == null) {
                icon()
            } else {
                PadArt(iconRes = kind.iconRes, ink = theme.textSecondary, modifier = Modifier.size(Dimens.iconMd))
            }
        },
        trailing = {
            if (device != null) {
                Spacer(modifier = Modifier.width(Dimens.spacingSm))
                PadBattery(devices = remember(device) { JoyCons.devicesOf(device) }, tint = theme.textSecondary)
            }
        }
    )
}
