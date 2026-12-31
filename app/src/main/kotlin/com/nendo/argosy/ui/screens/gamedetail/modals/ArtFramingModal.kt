package com.nendo.argosy.ui.screens.gamedetail.modals

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import com.nendo.argosy.ui.primitives.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.nendo.argosy.R
import com.nendo.argosy.ui.common.rememberFileImageModel
import com.nendo.argosy.ui.components.Modal
import com.nendo.argosy.ui.primitives.OptionItem
import com.nendo.argosy.ui.screens.gamedetail.ArtFraming
import com.nendo.argosy.ui.screens.home.columns.columnsGeometry
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.DimensionTokens
import com.nendo.argosy.ui.util.clickableNoFocus

/**
 * Places a picture for the Columns Home. It shows the picture as the selected column and across the
 * screen; Left, Right or a drag on the column slides it.
 */
@Composable
fun ArtFramingModal(
    gameTitle: String,
    framing: ArtFraming,
    onMove: (Float) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val configuration = LocalConfiguration.current
    val screenWidth = configuration.screenWidthDp.toFloat()
    val screenHeight = configuration.screenHeightDp.toFloat().coerceAtLeast(1f)
    val columnAspect = remember(screenWidth, screenHeight) { columnsGeometry(screenWidth).focusedWidth / screenHeight }
    val screenAspect = screenWidth / screenHeight
    val focusX by rememberUpdatedState(framing.focusX)
    val move by rememberUpdatedState(onMove)

    Modal(
        title = stringResource(R.string.gamedetail_artwork_row_columns),
        subtitle = gameTitle,
        baseWidth = DimensionTokens.Layout.modalWidthXl.dp,
        onDismiss = onDismiss
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = Dimens.spacingMd),
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacingMd)
        ) {
            FramedPicture(
                framing = framing,
                aspect = columnAspect,
                focusX = framing.focusX,
                caption = stringResource(R.string.gamedetail_art_framing_column),
                onStep = { steps -> onMove(framing.moved(steps).focusX) },
                modifier = Modifier
                    .weight(columnAspect)
                    .pointerInput(Unit) {
                        var at = 0f
                        detectHorizontalDragGestures(onDragStart = { at = focusX }) { _, dragged ->
                            at = (at - 2f * dragged / size.width).coerceIn(-1f, 1f)
                            move(at)
                        }
                    }
            )
            FramedPicture(
                framing = framing,
                aspect = screenAspect,
                focusX = 0f,
                caption = stringResource(R.string.gamedetail_art_framing_full_screen),
                onStep = null,
                modifier = Modifier.weight(screenAspect)
            )
        }
        OptionItem(
            icon = Icons.Default.Check,
            label = stringResource(R.string.gamedetail_art_framing_confirm),
            isFocused = true,
            onClick = onConfirm
        )
    }
}

@Composable
private fun FramedPicture(
    framing: ArtFraming,
    aspect: Float,
    focusX: Float,
    caption: String,
    onStep: ((Int) -> Unit)?,
    modifier: Modifier
) {
    val theme = LocalArgosyTheme.current
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        AsyncImage(
            model = rememberFileImageModel(framing.candidate.source),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            alignment = BiasAlignment(focusX, 0f),
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(aspect)
                .clip(RoundedCornerShape(Dimens.radiusControl))
                .background(theme.surfaceRaised)
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = Dimens.spacingXs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (onStep == null) Arrangement.Center else Arrangement.SpaceBetween
        ) {
            onStep?.let { StepArrow(Icons.AutoMirrored.Filled.KeyboardArrowLeft) { it(-1) } }
            Text(text = caption, style = LocalArgosyType.current.body, color = theme.textSecondary)
            onStep?.let { StepArrow(Icons.AutoMirrored.Filled.KeyboardArrowRight) { it(1) } }
        }
    }
}

@Composable
private fun StepArrow(icon: ImageVector, onClick: () -> Unit) {
    Icon(
        imageVector = icon,
        contentDescription = stringResource(R.string.gamedetail_art_framing_hint_move),
        tint = LocalArgosyTheme.current.accentInk,
        modifier = Modifier.clickableNoFocus(onClick = onClick).size(Dimens.iconMd)
    )
}
