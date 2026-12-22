package com.nendo.argosy.ui.common

import androidx.annotation.StringRes
import com.nendo.argosy.R
import com.nendo.argosy.data.emulator.savepath.SavePathProblem

@get:StringRes
val SavePathProblem.messageRes: Int
    get() = when (this) {
        SavePathProblem.NOT_A_FOLDER -> R.string.settings_save_path_problem_not_a_folder
        SavePathProblem.NOT_A_WII_NAND -> R.string.settings_save_path_problem_wii
        SavePathProblem.GAMECUBE_REGION_FOLDER -> R.string.settings_save_path_problem_gc_region
        SavePathProblem.NO_GAMECUBE_CARDS -> R.string.settings_save_path_problem_gc_cards
        SavePathProblem.NO_PSP_SAVEDATA -> R.string.settings_save_path_problem_psp
        SavePathProblem.NO_NINTENDO_3DS_FOLDER -> R.string.settings_save_path_problem_3ds
    }
