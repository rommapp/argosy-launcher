package com.nendo.argosy.ui.screens.setup.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import com.nendo.argosy.ui.theme.LocalArgosyType

@Composable
internal fun setupRowTitleStyle(): TextStyle =
    LocalArgosyType.current.body.copy(fontWeight = FontWeight.SemiBold)

@Composable
internal fun setupValueStyle(): TextStyle =
    LocalArgosyType.current.row.copy(fontWeight = FontWeight.Normal)

@Composable
internal fun setupLabelStyle(): TextStyle =
    LocalArgosyType.current.caption.copy(fontWeight = FontWeight.SemiBold)
