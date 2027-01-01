package com.nendo.argosy.libretro.slot

import android.os.Bundle

internal object SlotProtocol {
    const val REGISTER = 1
    const val START_SESSION = 2
    const val RESUMED = 3
    const val PAUSED = 4
    const val UPDATE_HARDCORE = 5
    const val SAVE_WRITTEN = 6
    const val CACHE_FOR_QUIT = 7
    const val END_SESSION = 8
    const val SHOW_RESUME = 9
    const val DOCUMENTS = 10
    const val DOCUMENT_FETCH = 11
    const val DOCUMENT_PROGRESS = 12
    const val DOCUMENT_PROGRESS_SAVE = 13
    const val TUNING_CALL = 14
    const val CONTENT_FPS = 15
    const val MENU_PAUSE = 16
    const val PAD_SESSION = 17
    const val SOCIAL_SEND = 18
    const val SOCIAL_FRIENDS_WANTED = 19
    const val SPECTATING = 20
    const val MILESTONE_NOTICE_ENDED = 21
    const val BOOK_CALL = 22
    const val BOOK_REFRESH = 23

    const val SESSION_STATE = 101
    const val SAVE_WRITTEN_PUSH = 102
    const val REPLY = 103
    const val SAVE_AND_CLOSE = 104
    const val GUIDE_KEY = 105
    const val NOTICE = 106
    const val RESUME_CLOSED = 107
    const val TUNING_STATE = 108
    const val SOCIAL_CONNECTION = 109
    const val SOCIAL_MESSAGE = 110
    const val SOCIAL_FRIENDS = 111
    const val OPEN_OVERLAY = 112
    const val BOOK_STATE = 113

    const val TUNING_PICK = "pick"
    const val TUNING_SET_LIMITS = "setLimits"
    const val TUNING_SAVE_AS_NEW = "saveAsNew"
    const val TUNING_SET_THIS_GAME = "setThisGame"
    const val TUNING_SAVE_DEVICE = "saveDevice"
    const val TUNING_SET_AUTO = "setAuto"
    const val TUNING_SET_AUTO_TARGET = "setAutoTarget"

    const val KEY_SLOT = "slot"
    const val KEY_PID = "pid"
    const val KEY_TASK_ID = "taskId"
    const val KEY_GAME_ID = "gameId"
    const val KEY_VARIANT_FILE_ID = "variantFileId"
    const val KEY_STARTED_AT = "startedAt"
    const val KEY_PLATFORM = "platform"
    const val KEY_HARDCORE = "hardcore"
    const val KEY_CORE_NAME = "coreName"
    const val KEY_NEW_GAME = "newGame"
    const val KEY_NETPLAY_GUEST = "netplayGuest"
    const val KEY_ORIGIN = "origin"
    const val KEY_SKIP_SAVE_SYNC = "skipSaveSync"
    const val KEY_REQUEST_ID = "requestId"
    const val KEY_SESSION_START = "sessionStart"
    const val KEY_PRESSED = "pressed"
    const val KEY_DISPLAY_ID = "displayId"
    const val KEY_SHOWN = "shown"
    const val KEY_DOCUMENTS = "documents"
    const val KEY_DOCUMENT = "document"
    const val KEY_ROM_ID = "romId"
    const val KEY_FILE_ID = "fileId"
    const val KEY_PROGRESS = "progress"
    const val KEY_LAST_PAGE = "lastPage"
    const val KEY_PATH = "path"
    const val KEY_TUNING_OP = "tuningOp"
    const val KEY_TUNING_PANEL = "tuningPanel"
    const val KEY_TUNING_TARGETS = "tuningTargets"
    const val KEY_PROFILE_ID = "profileId"
    const val KEY_LIMITS = "limits"
    const val KEY_NAME = "name"
    const val KEY_ENABLED = "enabled"
    const val KEY_FPS = "fps"
    const val KEY_OK = "ok"
    const val KEY_IN_FRONT = "inFront"
    const val KEY_SUSPENDED = "suspended"
    const val KEY_MAPPINGS = "mappings"
    const val KEY_HOTKEY_COMBOS = "hotkeyCombos"
    const val KEY_SEAT_SCREEN = "seatScreen"
    const val KEY_CONNECTED = "connected"
    const val KEY_TEXT = "text"
    const val KEY_NOTICE_ID = "noticeId"
    const val KEY_NAMED = "named"

    const val NONE = -1L
    const val NO_FPS = -1

    fun Bundle.optionalLong(key: String): Long? = getLong(key, NONE).takeIf { it != NONE }
}
