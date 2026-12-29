package com.nendo.argosy.hardware.vpad

/**
 * File names and tokens shared by the app, the root parent loop and the gatekeeper daemon, all
 * under `filesDir/vpad/`.
 */
object VpadFiles {
    const val DIR = "vpad"
    const val STATUS = "status.json"
    const val CONFIG = "config.json"
    const val CONFIG_LOCK = "config.lock"
    const val LOOP_STATE = "loop.state"
    const val LAUNCH_ENV = "launch.env"
    const val LOOP_SCRIPT = "loop.sh"
    const val HEARTBEAT = "hb"
    const val DAEMON_LOG = "daemon.log"
    const val BREAKER = "breaker"
    const val LEGACY_DRIVER_RETIRED = "legacy_driver_retired"
    const val OWNER_DIR = "/data/local/tmp/argosy-vpad"
    const val OWNER = "$OWNER_DIR/owner"
    const val DAEMON_CLASS = "com.nendo.argosy.hardware.vpad.VpadDaemonMain"
    const val IDC_PARENT = "/data/system/devices"
    const val IDC_DIR = "$IDC_PARENT/idc"
    const val IDC_NO_WAKE = "keyboard.doNotWakeByDefault = 1"

    fun idcFileName(vendor: Int, product: Int): String =
        "Vendor_%04x_Product_%04x.idc".format(vendor, product)

    const val EXIT_STOPPED = 0
    const val EXIT_FAILED = 1
    const val EXIT_RESTART = 75
    const val EXIT_SUSPENDED = 76
    const val EXIT_UPDATED = 77
}

/**
 * The `state` tokens of `status.json` and `loop.state`.
 */
object VpadState {
    const val STARTING = "starting"
    const val RUNNING = "running"
    const val STOPPED = "stopped"
    const val SUSPENDED = "suspended"
    const val FAILED = "failed"
    const val STALE_APK = "stale_apk"
    const val PACKAGE_GONE = "package_gone"
    const val OWNED_BY_OTHER_BUILD = "owned_by_other_build"
}

/**
 * The `lastError` tokens of `status.json`.
 */
object VpadError {
    const val UINPUT_FAILED = "uinput_failed"
    const val ACTION_CODES_MAPPED = "action_codes_mapped"
    const val LOOP_GONE = "loop_gone"
    const val WEDGED = "wedged"
}
