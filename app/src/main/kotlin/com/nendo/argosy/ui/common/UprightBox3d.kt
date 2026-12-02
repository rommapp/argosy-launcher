package com.nendo.argosy.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.nendo.argosy.ui.coil.UprightBox3dImage
import java.io.File

/**
 * A Coil model for the 3D box image at [path]. A local box drawn from below, with its spine under
 * the front, loads as its cached upright redraw with the spine on its left; any other image loads
 * unchanged.
 */
@Composable
fun rememberBox3dImageModel(path: String?): Any? = remember(path) {
    when {
        path == null -> null
        path.startsWith("/") -> UprightBox3dImage(File(path))
        else -> path
    }
}
