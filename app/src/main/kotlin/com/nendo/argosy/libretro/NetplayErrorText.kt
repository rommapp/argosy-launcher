package com.nendo.argosy.libretro

import androidx.annotation.StringRes
import com.nendo.argosy.R

@StringRes
internal fun netplayErrorText(reason: String): Int = when (reason) {
    "protocol_version_mismatch" -> R.string.ingame_netplay_error_version
    "rate_limited" -> R.string.ingame_netplay_error_rate_limited
    "send_failed" -> R.string.ingame_netplay_error_offline
    "ready_timeout", "handshake_timeout" -> R.string.ingame_netplay_error_timeout
    "disconnected", "host_disconnected" -> R.string.ingame_netplay_error_lost
    "kicked_by_host" -> R.string.ingame_netplay_error_removed
    "confirmation_required", "age_attestation_required" -> R.string.ingame_netplay_error_people
    "candidate_pair_failed", "no_candidates", "handshake_failed", "connection_failed" -> R.string.ingame_netplay_error_no_path
    "quality_rejected" -> R.string.ingame_netplay_error_quality
    "not_found", "host_changed_activity" -> R.string.ingame_netplay_error_not_found
    "not_friend" -> R.string.ingame_netplay_error_not_friend
    "session_full", "session_busy", "already_filled", "already_joined" -> R.string.ingame_netplay_error_full
    "already_open" -> R.string.ingame_netplay_error_already_open
    "disabled" -> R.string.ingame_netplay_error_disabled
    "core_unsupported" -> R.string.ingame_netplay_error_core
    "self_join" -> R.string.ingame_netplay_error_self
    "host_install_failed", "guest_install_failed", "socket_bind_failed" -> R.string.ingame_netplay_error_start
    "invalid_payload", "invalid_state", "db_error", "internal_error" -> R.string.ingame_netplay_error_server
    "host_declined" -> R.string.ingame_netplay_error_declined
    "not_invited" -> R.string.ingame_netplay_error_not_invited
    else -> R.string.ingame_netplay_error_unknown
}
