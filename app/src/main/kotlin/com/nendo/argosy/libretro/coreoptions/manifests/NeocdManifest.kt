package com.nendo.argosy.libretro.coreoptions.manifests

import com.nendo.argosy.libretro.coreoptions.CoreOptionDef
import com.nendo.argosy.libretro.coreoptions.CoreOptionManifest

object NeocdManifest : CoreOptionManifest {
    override val coreId = "neocd"
    override val options = listOf(
        CoreOptionDef(
            key = "neocd_region",
            displayName = "Console Region",
            values = listOf("Japan", "USA", "Europe"),
            defaultValue = "Japan",
            description = "Region of the emulated console, which some games read to pick their language"
        ),
        CoreOptionDef(
            key = "neocd_per_content_saves",
            displayName = "Per-Game Saves",
            values = listOf("On", "Off"),
            defaultValue = "On",
            coreDefault = "Off",
            description = "Gives each game its own backup RAM; off shares one backup RAM across every game. Takes effect on restart"
        ),
        CoreOptionDef(
            key = "neocd_aspect_ratio",
            displayName = "Aspect Ratio",
            values = listOf("1:1 PAR", "45:44 PAR", "4:3 DAR"),
            defaultValue = "1:1 PAR",
            description = "Pixel or display aspect ratio of the picture"
        ),
        CoreOptionDef(
            key = "neocd_overscan_h",
            displayName = "Horizontal Overscan Mask",
            values = listOf("8", "4", "0", "12", "16"),
            defaultValue = "8",
            description = "Pixels hidden at the left and right edges",
            valueLabels = mapOf("0" to "Off", "4" to "4 px", "8" to "8 px", "12" to "12 px", "16" to "16 px")
        ),
        CoreOptionDef(
            key = "neocd_cdspeedhack",
            displayName = "CD Speed Hack",
            values = listOf("Off", "On"),
            defaultValue = "Off",
            description = "Reads the CD faster than the real drive"
        ),
        CoreOptionDef(
            key = "neocd_loadskip",
            displayName = "Skip CD Loading",
            values = listOf("On", "Off"),
            defaultValue = "On",
            description = "Skips the CD loading screens"
        ),
        CoreOptionDef(
            key = "neocd_cpu_overclock",
            displayName = "CPU Overclock",
            values = listOf("100%", "110%", "125%", "150%", "200%"),
            defaultValue = "100%",
            description = "Runs the 68000 faster to reduce slowdown"
        )
    )
}
