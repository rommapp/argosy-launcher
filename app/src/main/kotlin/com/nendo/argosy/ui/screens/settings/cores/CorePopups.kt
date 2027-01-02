package com.nendo.argosy.ui.screens.settings.cores

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.data.emulator.DownloadedCore
import com.nendo.argosy.data.emulator.MissingBios
import com.nendo.argosy.data.emulator.PlatformCores
import com.nendo.argosy.data.local.entity.CoreVersionHistoryEntity
import com.nendo.argosy.libretro.LibretroCoreRegistry
import com.nendo.argosy.libretro.NetplaySupportLevel
import com.nendo.argosy.ui.components.FocusedScroll
import com.nendo.argosy.ui.components.Modal
import com.nendo.argosy.ui.input.ModalInputEffect
import com.nendo.argosy.ui.primitives.ArgosyConfirmModalHost
import com.nendo.argosy.ui.primitives.RowChevron
import com.nendo.argosy.ui.primitives.RowChosenMark
import com.nendo.argosy.ui.primitives.RowValue
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.sections.coreBuildDate
import com.nendo.argosy.ui.screens.settings.sections.formatCoreBuildStamp
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.util.formatBytes
import java.time.ZoneId

@Composable
internal fun CorePopups(viewModel: SettingsViewModel) {
    val state by viewModel.manageCores.state.collectAsState()
    val open = state.popups.lastOrNull()
    val input = remember(viewModel) { CorePopupInput(viewModel) }
    ModalInputEffect(active = open != null, handler = input)
    if (open != null) CorePopupWindow(state, open, viewModel)
    DeleteCoreQuestion(state, viewModel.manageCores)
}

@Composable
private fun CorePopupWindow(state: ManageCoresState, open: OpenCorePopup, viewModel: SettingsViewModel) {
    val popup = open.popup
    val keys = state.keysOf(popup)
    val focusedKey = state.focusedKeyOf(open)
    val listState = rememberLazyListState()
    FocusedScroll(listState = listState, focusedIndex = keys.indexOf(focusedKey))
    Modal(
        title = popupTitle(state, popup),
        subtitle = popupDetail(state, popup),
        baseWidth = Dimens.modalWidthLg,
        centered = true,
        onDismiss = viewModel.manageCores::closePopup
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f, fill = false),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
        ) {
            items(keys, key = { it }) { key ->
                val press = {
                    viewModel.manageCores.focusPopupRow(key)
                    pressCorePopupRow(viewModel, popup, key)
                }
                CorePopupRow(state, popup, key, PopupRowTouch(focused = key == focusedKey, onClick = press))
            }
        }
    }
}

private class PopupRowTouch(val focused: Boolean, val onClick: () -> Unit)

@Composable
private fun popupTitle(state: ManageCoresState, popup: CorePopup): String = when (popup) {
    is CorePopup.Platform -> state.platform(popup.slug)?.name.orEmpty()
    is CorePopup.Core -> ManageCoresState.nameOf(popup.coreId)
    is CorePopup.OlderVersions -> stringResource(R.string.settings_cores_older_title)
}

@Composable
private fun popupDetail(state: ManageCoresState, popup: CorePopup): String? = when (popup) {
    is CorePopup.Platform -> null
    is CorePopup.Core -> state.cores.downloadedCore(popup.coreId)?.let { buildText(it) }
    is CorePopup.OlderVersions -> stringResource(R.string.settings_cores_older_detail)
}

@Composable
private fun buildText(core: DownloadedCore): String? {
    val newer = core.newer
    val skipped = core.skipped
    return listOfNotNull(
        core.version?.let { buildSentence(it, R.string.settings_cores_build_from, R.string.settings_cores_build_named) },
        when {
            newer != null -> buildSentence(newer, R.string.settings_cores_newer_from, R.string.settings_cores_newer_named)
            skipped != null ->
                buildSentence(skipped, R.string.settings_cores_skipped_from, R.string.settings_cores_skipped_named)
            else -> null
        }
    ).joinToString(" ").ifEmpty { null }
}

@Composable
private fun buildSentence(raw: String, dateRes: Int, nameRes: Int): String {
    val date = coreBuildDate(raw, ZoneId.systemDefault(), LocalConfiguration.current.locales[0])
    return if (date != null) stringResource(dateRes, date) else stringResource(nameRes, raw)
}

@Composable
private fun CorePopupRow(state: ManageCoresState, popup: CorePopup, key: String, touch: PopupRowTouch) {
    when (popup) {
        is CorePopup.Platform -> {
            val row = state.platform(popup.slug) ?: return
            val core = row.cores.find { it.coreId == key }
            if (core != null) CoreChoiceRow(state, row, core, touch) else BiosRow(row, touch)
        }
        is CorePopup.Core -> state.cores.downloadedCore(popup.coreId)?.let { CoreActionRow(it, key, touch) }
        is CorePopup.OlderVersions -> {
            val builds = state.cores.downloadedCore(popup.coreId)?.older.orEmpty()
            builds.find { it.id.toString() == key }?.let { OlderBuildRow(it, builds, touch) }
        }
    }
}

@Composable
private fun CoreChoiceRow(
    state: ManageCoresState,
    row: PlatformCores,
    core: LibretroCoreRegistry.CoreInfo,
    touch: PopupRowTouch
) {
    val offer = state.offerOf(row, core.coreId)
    val note = when (offer) {
        CoreOffer.BUSY -> state.queue.jobOf(core.coreId)?.let {
            if (state.queue.isDownloading(it)) CoreNote.Downloading(core.displayName, it.percent) else CoreNote.Waiting(core.displayName)
        }
        CoreOffer.TRY_AGAIN -> state.queue.failures[core.coreId]?.let { CoreNote.Failed(core.displayName, it) }
        CoreOffer.DOWNLOAD_AGAIN -> CoreNote.Damaged
        else -> null
    }
    CoreRow(
        text = CoreRowText(core.displayName, choiceFacts(state, row, core, note).ifEmpty { null }, note),
        focused = touch.focused,
        onClick = touch.onClick,
        isInPopup = true
    ) {
        when (offer) {
            CoreOffer.IN_USE ->
                RowChosenMark(contentDescription = stringResource(R.string.settings_cores_choice_in_use_desc))
            CoreOffer.USE -> CoreRowAction(stringResource(R.string.settings_cores_choice_use), touch.focused)
            CoreOffer.DOWNLOAD -> CoreRowAction(stringResource(R.string.settings_cores_choice_download), touch.focused)
            CoreOffer.DOWNLOAD_AGAIN ->
                CoreRowAction(stringResource(R.string.settings_cores_choice_download_again), touch.focused)
            CoreOffer.TRY_AGAIN -> CoreRowAction(stringResource(R.string.settings_cores_choice_try_again), touch.focused)
            CoreOffer.BUSY -> Unit
        }
    }
}

@Composable
private fun choiceFacts(
    state: ManageCoresState,
    row: PlatformCores,
    core: LibretroCoreRegistry.CoreInfo,
    note: CoreNote?
): String {
    val downloaded = state.cores.downloadedCore(core.coreId)
    val size = when {
        note is CoreNote.Downloading || note is CoreNote.Waiting -> null
        downloaded != null -> formatBytes(downloaded.sizeBytes)
        core.estimatedSizeBytes > 0 ->
            stringResource(R.string.settings_cores_choice_about_size, formatBytes(core.estimatedSizeBytes))
        else -> null
    }
    return listOfNotNull(
        when (note) {
            is CoreNote.Downloading -> stringResource(R.string.settings_cores_choice_downloading, note.percent)
            is CoreNote.Waiting -> stringResource(R.string.settings_cores_choice_waiting)
            is CoreNote.Failed -> stringResource(R.string.settings_cores_choice_failed)
            CoreNote.Damaged -> stringResource(R.string.settings_cores_choice_damaged)
            CoreNote.NeedsBios, null -> null
        },
        size,
        stringResource(R.string.settings_cores_choice_default).takeIf { row.defaultId == core.coreId },
        stringResource(R.string.settings_cores_choice_netplay)
            .takeIf { core.netplaySupport == NetplaySupportLevel.SUPPORTED },
        stringResource(R.string.settings_cores_choice_bios_missing).takeIf { core.coreId in row.missingBios }
    ).joinToString(", ")
}

@Composable
private fun BiosRow(row: PlatformCores, touch: PopupRowTouch) {
    val missing = row.missingBios[row.inUseId] ?: row.missingBios.values.firstOrNull() ?: return
    CoreRow(
        text = CoreRowText(stringResource(R.string.settings_cores_bios_title), biosDetail(missing)),
        focused = touch.focused,
        onClick = touch.onClick,
        isInPopup = true
    ) {
        RowChevron(focused = touch.focused)
    }
}

@Composable
private fun biosDetail(missing: MissingBios): String {
    val names = missing.names.take(BIOS_NAMES_SHOWN)
    return when (names.size) {
        0 -> stringResource(R.string.settings_cores_bios_any)
        1 -> stringResource(R.string.settings_cores_bios_one, names[0])
        2 -> stringResource(R.string.settings_cores_bios_two, names[0], names[1])
        else -> stringResource(R.string.settings_cores_bios_three, names[0], names[1], names[2])
    }
}

@Composable
private fun CoreActionRow(core: DownloadedCore, key: String, touch: PopupRowTouch) {
    val label = when (key) {
        ManageCoresState.KEY_OLDER -> R.string.settings_cores_action_older
        ManageCoresState.KEY_DELETE -> R.string.settings_cores_action_delete
        else -> if (core.newer != null) R.string.settings_cores_action_update else R.string.settings_cores_action_download_again
    }
    val detail = when {
        key == ManageCoresState.KEY_DELETE ->
            stringResource(R.string.settings_cores_action_delete_detail, formatBytes(core.totalBytes))
        key == ManageCoresState.KEY_OLDER || core.newer != null -> null
        core.isDamaged -> stringResource(R.string.settings_cores_action_replaces_damaged)
        else -> stringResource(R.string.settings_cores_action_gets_newest)
    }
    CoreRow(
        text = CoreRowText(stringResource(label), detail),
        focused = touch.focused,
        onClick = touch.onClick,
        isInPopup = true
    ) {
        if (key == ManageCoresState.KEY_OLDER) {
            RowValue(text = core.older.size.toString(), focused = touch.focused)
            RowChevron(focused = touch.focused)
        }
    }
}

@Composable
private fun OlderBuildRow(
    build: CoreVersionHistoryEntity,
    builds: List<CoreVersionHistoryEntity>,
    touch: PopupRowTouch
) {
    val locale = LocalConfiguration.current.locales[0]
    val zone = ZoneId.systemDefault()
    val date = coreBuildDate(build.version, zone, locale)
    val isOnlyOneThatDay = builds.count { coreBuildDate(it.version, zone, locale) == date } == 1
    val label = date?.takeIf { isOnlyOneThatDay } ?: formatCoreBuildStamp(build.version, zone, locale)
    CoreRow(
        text = CoreRowText(label, formatBytes(build.size)),
        focused = touch.focused,
        onClick = touch.onClick,
        isInPopup = true
    ) {
        CoreRowAction(stringResource(R.string.settings_cores_older_go_back), touch.focused)
    }
}

@Composable
private fun DeleteCoreQuestion(state: ManageCoresState, manage: ManageCores) {
    val coreId = state.deletingId
    val platforms = coreId?.let { id -> state.cores.platformsUsing(id).map { it.name } }.orEmpty()
    val use = if (platforms.isEmpty()) {
        stringResource(R.string.settings_cores_delete_unused)
    } else {
        pluralStringResource(R.plurals.settings_cores_delete_used_by, platforms.size, joinedNames(platforms))
    }
    ArgosyConfirmModalHost(
        visible = coreId != null,
        title = stringResource(R.string.settings_cores_delete_title, coreId?.let(ManageCoresState::nameOf).orEmpty()),
        message = stringResource(R.string.settings_cores_delete_message, use),
        confirmLabel = stringResource(R.string.settings_cores_delete_confirm),
        confirmIcon = Icons.Default.Delete,
        onConfirm = manage::delete,
        onDismiss = manage::keep
    )
}

private const val BIOS_NAMES_SHOWN = 3
