package com.nendo.argosy.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Folder
import com.nendo.argosy.ui.primitives.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.nendo.argosy.ui.theme.blur
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.nendo.argosy.R
import com.nendo.argosy.domain.model.HomeTile
import com.nendo.argosy.ui.common.nativeCover
import com.nendo.argosy.ui.common.rememberFileImageModel
import com.nendo.argosy.ui.common.rememberResolvedCoverPath
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.ModalInputEffect
import androidx.compose.ui.unit.dp
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.LocalBoxArtStyle
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.util.clickableNoFocus

/**
 * A folder opened as a glass panel over the grid. It takes the input stack while composed. A tap
 * on a member focuses it and a tap on the focused member activates it. [onRemoveFocused] is null
 * where no member can be taken out; [isFocusLifted] marks the focused member as lifted.
 */
@Composable
fun FolderOverlay(
    title: String,
    countLabel: String?,
    members: List<HomeTile>,
    contentFor: (HomeTile) -> CustomGridTileContent?,
    focusIndex: Int,
    isLoading: Boolean,
    isAuto: Boolean,
    columns: Int,
    accent: Color,
    backdropPath: String?,
    blurBackdrop: Boolean,
    inputHandler: InputHandler,
    isFocusLifted: Boolean,
    onFocusMember: (Int) -> Unit,
    onActivateFocused: () -> Unit,
    onRemoveFocused: (() -> Unit)?,
    onDismiss: () -> Unit
) {
    ModalInputEffect(active = true, handler = inputHandler)
    val removeLabel = stringResource(R.string.ui_folder_overlay_hint_remove)
    val gridState = rememberLazyGridState()
    GridFocusedScroll(gridState = gridState, focusedIndex = if (focusIndex in members.indices) focusIndex else -1)
    val folderBackdrop = if (backdropPath != null) rememberFrostedBackdrop() else null
    Box(modifier = Modifier.fillMaxSize()) {
        if (backdropPath != null && folderBackdrop != null) {
            coil.compose.AsyncImage(
                model = rememberFileImageModel(backdropPath),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .frostedBackdropSource(folderBackdrop)
                    .then(if (blurBackdrop) Modifier.blur(Dimens.gameArtBackdropBlur) else Modifier)
            )
        }
        CompositionLocalProvider(
            LocalFrostedBackdrop provides (folderBackdrop ?: LocalFrostedBackdrop.current)
        ) {
            FolderPanel(
                title = title,
                countLabel = countLabel,
                members = members,
                contentFor = contentFor,
                focusIndex = focusIndex,
                isLoading = isLoading,
                isAuto = isAuto,
                columns = columns,
                accent = accent,
                gridState = gridState,
                removeLabel = removeLabel,
                isFocusLifted = isFocusLifted,
                onFocusMember = onFocusMember,
                onActivateFocused = onActivateFocused,
                onRemoveFocused = onRemoveFocused,
                onDismiss = onDismiss
            )
        }
    }
}

@Composable
private fun FolderPanel(
    title: String,
    countLabel: String?,
    members: List<HomeTile>,
    contentFor: (HomeTile) -> CustomGridTileContent?,
    focusIndex: Int,
    isLoading: Boolean,
    isAuto: Boolean,
    columns: Int,
    accent: Color,
    gridState: LazyGridState,
    removeLabel: String,
    isFocusLifted: Boolean,
    onFocusMember: (Int) -> Unit,
    onActivateFocused: () -> Unit,
    onRemoveFocused: (() -> Unit)?,
    onDismiss: () -> Unit
) {
    val type = LocalArgosyType.current
    Modal(
        title = title,
        titleContent = {
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)) {
                Text(text = title, style = type.sectionTitle, color = accent)
                if (countLabel != null && members.isNotEmpty()) {
                    Text(
                        text = countLabel,
                        style = type.fact,
                        color = LocalArgosyTheme.current.textSecondary
                    )
                }
            }
        },
        baseWidth = ComponentDefaults.CustomGrid.folderPanelWidthDp.dp,
        onDismiss = onDismiss,
        footerHints = if (onRemoveFocused != null && members.isNotEmpty()) {
            listOf(InputButton.X to removeLabel)
        } else {
            null
        },
        onHintClick ={ button -> if (button == InputButton.X) onRemoveFocused?.invoke() }
    ) {
        if (members.isEmpty()) {
            Text(
                text = stringResource(
                    when {
                        isLoading -> R.string.ui_folder_overlay_loading
                        isAuto -> R.string.ui_folder_overlay_empty_auto
                        else -> R.string.ui_folder_overlay_empty
                    }
                ),
                style = type.body,
                color = LocalArgosyTheme.current.textSecondary,
                modifier = Modifier.padding(vertical = Dimens.spacingLg)
            )
            return@Modal
        }
        val memberGap = ComponentDefaults.CustomGrid.folderMemberGapDp.dp
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            state = gridState,
            modifier = Modifier.weight(1f, fill = false),
            contentPadding = PaddingValues(Dimens.spacingSm),
            horizontalArrangement = Arrangement.spacedBy(memberGap),
            verticalArrangement = Arrangement.spacedBy(memberGap)
        ) {
            itemsIndexed(members, key = { _, member -> member.id }) { index, member ->
                FolderMemberCell(
                    content = contentFor(member),
                    isFocused = index == focusIndex,
                    isLifted = isFocusLifted && index == focusIndex,
                    accent = accent,
                    onClick = {
                        if (index == focusIndex) onActivateFocused() else onFocusMember(index)
                    }
                )
            }
        }
    }
}

@Composable
private fun FolderMemberCell(
    content: CustomGridTileContent?,
    isFocused: Boolean,
    isLifted: Boolean,
    accent: Color,
    onClick: () -> Unit
) {
    val theme = LocalArgosyTheme.current
    val boxArtStyle = LocalBoxArtStyle.current
    val game = content?.game
    val customCover = content?.customCoverPath
    val wholeCover = if (game != null) {
        Modifier.nativeCover(customCover ?: game.coverPath, game.id.takeIf { customCover == null })
    } else {
        Modifier
    }
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(boxArtStyle.aspectRatio)
                .then(wholeCover)
                .clickableNoFocus(onClick = onClick)
                .boxArtFrame(
                    isFocused = isFocused,
                    focusScale = if (isLifted) ComponentDefaults.Focus.scaleFocused else 1f,
                    artworkGradient = accent to accent,
                    background = SolidColor(tileFrameFill(theme.surfaceRaised))
                ),
            contentAlignment = Alignment.Center
        ) {
            val gameCover = game?.let { rememberResolvedCoverPath(it.id, it.coverPath) }
            val coverPath = customCover
                ?: gameCover
                ?: content?.coverPath
                ?: content?.decor?.path
            val appIcon = content?.packageName?.let { com.nendo.argosy.ui.coil.AppIconData(it) }
            val poster = content?.posterUrl?.takeIf { it.isNotBlank() }
            when {
                appIcon != null -> coil.compose.AsyncImage(
                    model = appIcon,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize().padding(Dimens.spacingSm)
                )
                poster != null -> coil.compose.AsyncImage(
                    model = poster,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                coverPath != null -> coil.compose.AsyncImage(
                    model = rememberFileImageModel(coverPath),
                    contentDescription = null,
                    contentScale = if (content?.decor?.isSticker == true) ContentScale.Fit else ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                else -> Icon(
                    imageVector = Icons.Outlined.Folder,
                    contentDescription = null,
                    tint = theme.textSecondary,
                    modifier = Modifier.size(Dimens.iconMd)
                )
            }
        }
        Text(
            text = content?.label.orEmpty(),
            style = LocalArgosyType.current.caption,
            color = if (isFocused) theme.textPrimary else theme.textSecondary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.clickableNoFocus(onClick = onClick)
        )
    }
}
