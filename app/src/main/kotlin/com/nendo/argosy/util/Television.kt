package com.nendo.argosy.util

import android.content.Context
import android.content.pm.PackageManager

fun Context.isTelevision(): Boolean = packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
