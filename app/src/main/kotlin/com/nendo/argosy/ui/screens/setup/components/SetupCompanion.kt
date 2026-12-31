package com.nendo.argosy.ui.screens.setup.components

import android.text.format.Formatter
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SwapHoriz
import com.nendo.argosy.ui.primitives.Icon
import androidx.compose.material3.LocalContentColor
import com.nendo.argosy.ui.theme.LocalArgosyType
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.data.preferences.BoxArtShape
import com.nendo.argosy.data.preferences.LibraryLayout
import com.nendo.argosy.domain.model.ArgosyPermission
import com.nendo.argosy.domain.model.CoreDownloadProgress
import com.nendo.argosy.domain.model.HomeLayoutSettings
import com.nendo.argosy.domain.model.PermissionAvailability
import com.nendo.argosy.domain.model.ScreenRole
import com.nendo.argosy.ui.common.androidNameRes
import com.nendo.argosy.ui.common.icon
import com.nendo.argosy.ui.common.rowState
import com.nendo.argosy.ui.common.titleRes
import com.nendo.argosy.ui.components.HomeLayoutPreview
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.components.PermissionRow
import com.nendo.argosy.ui.components.ScreenNumberBadge
import com.nendo.argosy.ui.input.ButtonGlyphs
import com.nendo.argosy.ui.primitives.ArgosyProgressBar
import com.nendo.argosy.ui.screens.settings.sections.screenRoleTitleRes
import com.nendo.argosy.ui.screens.setup.AccessibilityContext
import com.nendo.argosy.ui.screens.setup.AccessibilitySteps
import com.nendo.argosy.ui.screens.setup.AccessibilityVariant
import com.nendo.argosy.ui.screens.setup.PermissionContext
import com.nendo.argosy.ui.screens.setup.ProvidersContext
import com.nendo.argosy.ui.screens.setup.RommContext
import com.nendo.argosy.ui.screens.setup.SetupMetadataScan
import com.nendo.argosy.ui.screens.setup.SetupAccessState
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.Motion
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.reducedMotion

/**
 * What the second screen shows for one setup page. Each case carries only values; text resolves
 * on the companion in its own locale.
 */
sealed interface SetupCompanionBody {
    data object Brand : SetupCompanionBody
    data object LibraryContext : SetupCompanionBody
    data object ProvidersContext : SetupCompanionBody
    data class Permission(val permission: ArgosyPermission, val availability: PermissionAvailability) : SetupCompanionBody
    data class Accessibility(@StringRes val purpose: Int?, val access: SetupAccessState) : SetupCompanionBody
    data class Folder(val path: String, val freeBytes: Long?, val totalBytes: Long?, val exists: Boolean) : SetupCompanionBody
    data class SyncDiagram(val server: String) : SetupCompanionBody
    data class Platforms(val selected: Int, val total: Int) : SetupCompanionBody
    data class Screens(val blocks: List<SetupScreenBlock>) : SetupCompanionBody
    data class Controller(
        val reading: PadReading,
        val glyphs: ButtonGlyphs,
        val swapped: Set<InputButton>,
        val showsLastPress: Boolean,
        val testing: Boolean
    ) : SetupCompanionBody
    data class HomePreview(val settings: HomeLayoutSettings) : SetupCompanionBody
    data class LibraryPreview(val layout: LibraryLayout, val shape: BoxArtShape) : SetupCompanionBody
    data class Done(
        val serverName: String,
        val gameCount: Int,
        val romPath: String?,
        val saveSyncOn: Boolean,
        val cores: CoreDownloadProgress,
        val localLibrary: Boolean,
        val scan: SetupMetadataScan
    ) : SetupCompanionBody
}

data class SetupScreenBlock(val number: Int, val role: ScreenRole)

data class SetupCompanionState(
    @StringRes val title: Int,
    val body: SetupCompanionBody
)

/**
 * The setup page on the second screen: the page title and the page's context body at glance
 * size. It takes no input.
 */
@Composable
fun SetupCompanion(state: SetupCompanionState, modifier: Modifier = Modifier) {
    val theme = LocalArgosyTheme.current
    val reduced = reducedMotion()
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(Dimens.spacingXl),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingLg),
    ) {
        Text(
            text = stringResource(state.title),
            style = LocalArgosyType.current.sectionTitle,
            color = theme.textPrimary,
        )
        AnimatedContent(
            targetState = state.body,
            modifier = Modifier.fillMaxWidth().weight(1f),
            transitionSpec = {
                if (reduced) {
                    fadeIn(snap()) togetherWith fadeOut(snap())
                } else {
                    fadeIn(tween(Motion.durationContent)) togetherWith fadeOut(tween(Motion.durationContent))
                }
            },
            contentKey = { it::class },
            label = "setup-companion-body",
        ) { body ->
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CompanionBody(body)
            }
        }
    }
}

@Composable
private fun CompanionBody(body: SetupCompanionBody) {
    val theme = LocalArgosyTheme.current
    when (body) {
        SetupCompanionBody.Brand -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                painter = painterResource(R.drawable.ic_helm),
                contentDescription = null,
                tint = theme.accentInk,
                modifier = Modifier.size(Dimens.iconXl),
            )
            Text(
                text = stringResource(R.string.setup_companion_brand),
                style = LocalArgosyType.current.row,
                color = theme.textSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = Dimens.spacingMd),
            )
        }
        SetupCompanionBody.LibraryContext -> CompanionContextText { RommContext() }
        SetupCompanionBody.ProvidersContext -> CompanionContextText { ProvidersContext() }
        is SetupCompanionBody.Permission -> Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingMd),
        ) {
            val permission = body.permission
            PermissionRow(
                icon = permission.icon,
                title = stringResource(permission.titleRes),
                androidName = permission.androidNameRes?.let { stringResource(it) }.orEmpty(),
                state = body.availability.rowState,
                isFocused = false,
                onClick = null,
                modifier = Modifier.fillMaxWidth(),
            )
            CompanionContextText { PermissionContext(permission) }
        }
        is SetupCompanionBody.Accessibility -> Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingMd),
        ) {
            body.purpose?.let { CompanionContextText { Text(stringResource(it)) } }
            AccessibilitySteps(access = body.access, focus = null, onTap = null)
            if (body.access.variant != AccessibilityVariant.ROOTED) {
                CompanionContextText { AccessibilityContext(body.access.variant) }
            }
        }
        is SetupCompanionBody.Folder -> FolderBody(body)
        is SetupCompanionBody.SyncDiagram -> Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingMd),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacingMd),
            ) {
                Text(
                    text = stringResource(R.string.setup_save_sync_context_device),
                    style = LocalArgosyType.current.sectionTitle,
                    color = theme.textPrimary,
                )
                Icon(
                    imageVector = Icons.Default.SwapHoriz,
                    contentDescription = null,
                    tint = theme.accentInk,
                    modifier = Modifier.size(Dimens.iconXl),
                )
                Text(text = body.server, style = LocalArgosyType.current.sectionTitle, color = theme.textPrimary)
            }
            Text(
                text = stringResource(R.string.setup_save_sync_context_when),
                style = LocalArgosyType.current.row,
                color = theme.textSecondary,
                textAlign = TextAlign.Center,
            )
        }
        is SetupCompanionBody.Platforms -> Text(
            text = pluralStringResource(R.plurals.setup_companion_platforms_selected, body.total, body.selected, body.total),
            style = LocalArgosyType.current.sectionTitle,
            color = theme.textPrimary,
            textAlign = TextAlign.Center,
        )
        is SetupCompanionBody.Done -> SetupDoneSummary(
            serverName = body.serverName,
            gameCount = body.gameCount,
            romPath = body.romPath,
            saveSyncOn = body.saveSyncOn,
            cores = body.cores,
            localLibrary = body.localLibrary,
            scan = body.scan,
        )
        is SetupCompanionBody.Screens -> Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingLg),
        ) {
            body.blocks.forEach { block -> ScreenBlock(block) }
        }
        is SetupCompanionBody.Controller -> Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingMd),
        ) {
            BoxWithConstraints(modifier = Modifier.weight(1f, fill = false)) {
                FullControllerDiagram(
                    reading = body.reading,
                    glyphs = body.glyphs,
                    swapped = body.swapped,
                    artWidth = minOf(ComponentDefaults.Setup.padArtWidthDp.dp, maxWidth, fullControllerWidthFor(maxHeight)),
                )
            }
            if (body.showsLastPress) {
                ButtonCheckLastPress(lastPress = body.reading.lastPress, testing = body.testing)
            }
        }
        is SetupCompanionBody.HomePreview -> HomeLayoutPreview(settings = body.settings)
        is SetupCompanionBody.LibraryPreview -> LibraryLookPreview(
            layout = body.layout,
            shape = body.shape,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun FolderBody(body: SetupCompanionBody.Folder) {
    val theme = LocalArgosyTheme.current
    val context = LocalContext.current
    val free = body.freeBytes
    val total = body.totalBytes
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm),
    ) {
        Text(
            text = body.path,
            style = LocalArgosyType.current.row,
            fontFamily = FontFamily.Monospace,
            color = theme.textPrimary,
        )
        if (free != null && total != null && total > 0) {
            ArgosyProgressBar(progress = 1f - free.toFloat() / total.toFloat())
            Text(
                text = stringResource(
                    R.string.setup_folders_free_of_total,
                    Formatter.formatShortFileSize(context, free),
                    Formatter.formatShortFileSize(context, total)
                ),
                style = LocalArgosyType.current.row,
                color = theme.textSecondary,
            )
            if (!body.exists) {
                Text(
                    text = stringResource(R.string.setup_folders_creates),
                    style = LocalArgosyType.current.row,
                    color = theme.textSecondary,
                )
            }
        }
    }
}

@Composable
private fun ScreenBlock(block: SetupScreenBlock) {
    val theme = LocalArgosyTheme.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingLg),
    ) {
        ScreenNumberBadge(number = block.number)
        Column(verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)) {
            Text(
                text = stringResource(screenRoleTitleRes(block.role)),
                style = LocalArgosyType.current.sectionTitle,
                color = theme.textPrimary,
            )
            screenRoleBlurbRes(block.role)?.let { blurb ->
                Text(
                    text = stringResource(blurb),
                    style = LocalArgosyType.current.row,
                    color = theme.textSecondary,
                )
            }
        }
    }
}

@Composable
private fun CompanionContextText(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalContentColor provides LocalArgosyTheme.current.textSecondary) {
        ProvideTextStyle(LocalArgosyType.current.row, content)
    }
}

@StringRes
internal fun screenRoleDetailRes(role: ScreenRole): Int? = when (role) {
    ScreenRole.PRIMARY -> R.string.setup_screens_role_menus
    ScreenRole.PRESENTATION -> R.string.setup_screens_role_games
    ScreenRole.APP_TARGET, ScreenRole.OFF -> null
}

@StringRes
internal fun screenRoleBlurbRes(role: ScreenRole): Int? = when (role) {
    ScreenRole.PRIMARY -> R.string.setup_screens_companion_menus_blurb
    ScreenRole.PRESENTATION -> R.string.setup_screens_companion_games_blurb
    ScreenRole.APP_TARGET, ScreenRole.OFF -> null
}
