package com.nendo.argosy.data.preferences

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Every declared DataStore key is either in [SettingsBackupKeys.EXPORTED] or recorded below under
 * the group that keeps it out of a backup.
 */
class SettingsBackupKeysTest {

    private val credentialsAndIdentity = setOf(
        "romm_token", "romm_url", "romm_username", "romm_user_id", "romm_avatar_path", "romm_profile_updated_at",
        "romm_device_id",
        "romm_device_client_version", "romm_snapshots_server", "romm_snapshots_supported",
        "romm_physical_channels_rejected_servers", "ra_token", "ra_web_api_key", "ra_username", "ra_proxy_enabled",
        "ra_proxy_address", "social_session_token", "social_user_id", "social_username",
        "social_display_name", "jellyfin_access_token", "jellyfin_device_id",
        "jellyfin_server_url", "jellyfin_second_server_url", "jellyfin_server_id", "jellyfin_user_id", "jellyfin_user_name", "navidrome_server_url",
        "navidrome_username", "navidrome_password", "navidrome_server_version",
        "audiobookshelf_server_url", "audiobookshelf_username", "audiobookshelf_access_token",
        "audiobookshelf_refresh_token", "audiobookshelf_server_tokens", "audiobookshelf_device_id", "quaypass_credential",
        "quaypass_credential_expires_at", "quaypass_client_install_id",
        "quaypass_install_key_alias", "quaypass_install_social_user_id", "igdb_client_id",
        "igdb_client_secret"
    )

    private val presenceSharingAndServiceAccounts = setOf(
        "discord_rich_presence_enabled", "jellyfin_share_media_presence",
        "social_online_status_enabled", "social_show_now_playing", "social_notify_friend_online",
        "social_notify_friend_playing", "social_suppress_notifications_in_game",
        "social_hidden_game_ids", "social_hidden_from_friends", "social_avatar_color", "social_avatar_doodle",
        "social_avatar_use_doodle", "social_milestone_notices", "social_milestone_introduction",
        "social_milestone_list", "social_milestone_notice_record", "social_milestone_unsent", "quaypass_enabled", "quaypass_greeting",
        "quaypass_ticket_balance", "quaypass_pending_friend_requests",
        "quaypass_avatar_sync_pending", "quaypass_message_sync_pending",
        "quaypass_avatar_confirmed_for", "quaypass_greeting_confirmed_for"
    )

    private val syncWatermarksAndResume = setOf(
        "last_romm_sync", "romm_changes_watermark", "last_romm_full_sync","last_favorites_sync", "last_favorites_check", "last_negotiate_at",
        "last_state_validation", "sync_resume_completed", "sync_resume_generation", "saves_too_large",
        "social_last_play_session_sync", "emulator_update_last_check",
        "romm_play_session_last_upload", "romm_play_session_last_pull"
    )

    private val oneShotAndVersionMarkers = setOf(
        "builtin_migration_v2", "builtin_ps2_standalone_pin_done", "builtin_priority_pin_done", "first_run_complete", "save_sync_local_rekey_done",
        "save_path_cache_purged", "per_account_prefs_adopted_by", "last_seen_version", "last_whats_new_shown",
        "input_tour_seen", "classic_offer_seen",
        "last_integrity_check_time", "romm_play_session_backfill_done",
        "sibling_split_repair_finished", "sibling_pick_seeded_owners", "sibling_full_pass_done",
        "variant_file_cleanup_done", "sibling_config_carry_over_done", "save_migration_notices_shown",
        "save_names_settled",
        "home_app_default_applied", "last_monthly_recap_shown", "pre_launch_recap_baseline",
        "ra_sign_in_notice_shown"
    )

    private val liveSessionState = setOf(
        "active_session_channel_name", "active_session_core_name", "active_session_emulator",
        "active_session_game_id", "active_session_is_hardcore", "active_session_start_time",
        "active_session_variant_file_id", "active_session_launch_origin", "active_session_netplay_guest",
        "active_session_link_match",
        "active_session_recovery_attempts", "active_session_ra_launch_snapshot",
        "active_session_stream_platform", "active_session_stream_container", "active_session_stream_claimed_at"
    )

    private val saveAndStateSafetyGates = setOf(
        "save_sync_enabled", "state_cache_enabled", "secure_saves",
        "weekly_integrity_check_enabled", "sync_filter_delete_orphans"
    )

    private val filesystemLocations = setOf(
        "rom_storage_path", "media_storage_path", "music_storage_path", "image_cache_path",
        "custom_bios_path", "custom_background_path", "builtin_custom_save_path",
        "builtin_custom_state_path", "font_body_path", "font_body_name", "font_display_path",
        "font_display_name", "gamenative_sync_dir", "peanuts_build_path", "file_logging_path",
        "ambient_audio_uri", "steam_install_volume", "emulator_bios_folders",
        "section_card_art"
    )

    private val hardwareAndUnit = setOf(
        "ambient_led_achievement_flash", "ambient_led_audio_brightness", "ambient_led_audio_colors",
        "ambient_led_brightness", "ambient_led_color_mode", "ambient_led_cover_art_enabled",
        "ambient_led_custom_color", "ambient_led_custom_color_hue", "ambient_led_enabled",
        "ambient_led_screen_enabled", "ambient_led_transition_ms", "display_role_override",
        "dual_screen_enabled", "dual_screen_input_focus", "screen_dimmer_enabled",
        "screen_dimmer_level", "screen_dimmer_timeout_minutes", "lid_sleep_enabled", "ui_scale_step", "reduce_animations",
        "builtin_architecture_override", "builtin_gpu_driver", "grip_auto_controllers", "controller_profiles",
        "screen_layouts", "screen_layouts_unreadable", "lock_screen_art_applied", "live_wallpaper_offered", "home_app_available",
        "games_display_target", "apps_display_target", "performance_saved_mode",
        "performance_tuning", "performance_tuning_applied", "performance_tuning_restore_mode",
        "performance_tuning_restore_fan_mode", "performance_tuning_restore_fan_duty",
        "performance_tuning_restore_refresh_hz",
        "performance_root_granted", "shizuku_access_enabled", "privileged_access_prompt_answered",
        "builtin_mic_permission_asked", "virtual_controllers_enabled"
    )

    private val perDeviceScreenChoices = setOf(
        "app_display_targets"
    )

    private val localRowIdsAndSets = setOf(
        "library_default_platform_id", "library_default_regions", "quick_menu_top_new_not_interested",
        "bios_skipped_firmware_ids", "screensaver_collection"
    )

    private val derivedAndGenerated = setOf(
        "recommendation_penalties", "recommended_game_ids", "last_recommendation_generation",
        "last_penalty_decay_week", "storage_attribution_snapshot", "library_recent_searches",
        "platform_order_customised"
    )

    private val diagnostics = setOf(
        "file_logging_enabled", "file_log_level", "save_debug_logging_enabled",
        "debug_update_checks_enabled"
    )

    private val installPermissions = setOf("allow_remote_installs")

    private val setupConfirmations = setOf(
        "romm_library_confirmed", "local_library_confirmed", "rom_storage_path_confirmed", "save_sync_answered",
        "default_home_declined", "usage_access_declined", "legacy_setup_migrated", "setup_flow_finished",
        "setup_pages_seen"
    )

    private val recordedPermissionState = setOf(
        "permissions_acknowledged", "permissions_revocations_noticed", "play_time_access_told",
        "usage_access_turned_off"
    )

    private val serverFeatureChoices = setOf("romm_not_on_device_action")

    private val excluded: Set<String> =
        credentialsAndIdentity + presenceSharingAndServiceAccounts + syncWatermarksAndResume +
            oneShotAndVersionMarkers + liveSessionState + saveAndStateSafetyGates +
            filesystemLocations + hardwareAndUnit + perDeviceScreenChoices + localRowIdsAndSets +
            derivedAndGenerated + diagnostics + installPermissions + setupConfirmations +
            recordedPermissionState + serverFeatureChoices

    private val credentialShapes = listOf(
        "token", "credential", "password", "api_key", "username", "user_name", "user_id", "device_id",
        "install_", "server_url", "active_session", "quaypass_", "romm_", "_path", "_uri",
        "migration", "first_run", "snapshot", "recommend"
    )

    private val declarationPattern = Regex(
        "(string|boolean|int|long|float|double|stringSet)PreferencesKey\\(\"([A-Za-z0-9_]+)\"\\)"
    )

    private fun declaredKeys(): Map<String, String> {
        val roots = listOf(File("src/main/kotlin"), File("app/src/main/kotlin"))
        val root = roots.firstOrNull { it.isDirectory }
        assertTrue("Could not locate the main source tree", root != null)
        return root!!.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .flatMap { declarationPattern.findAll(it.readText()) }
            .associate { it.groupValues[2] to it.groupValues[1] }
    }

    private fun registryType(type: SettingsBackupType): String = when (type) {
        SettingsBackupType.BOOLEAN -> "boolean"
        SettingsBackupType.INT -> "int"
        SettingsBackupType.LONG -> "long"
        SettingsBackupType.FLOAT -> "float"
        SettingsBackupType.STRING -> "string"
    }

    @Test
    fun `every declared preference key is classified`() {
        val exported = SettingsBackupKeys.BY_NAME.keys
        val unclassified = declaredKeys().keys - exported - excluded
        assertTrue(
            "New preference keys are neither exported nor recorded as excluded: " +
                "${unclassified.sorted()}. Add each to SettingsBackupKeys.EXPORTED or to the " +
                "group in this test that keeps it out.",
            unclassified.isEmpty()
        )
    }

    @Test
    fun `no key is both exported and excluded`() {
        val overlap = SettingsBackupKeys.BY_NAME.keys.intersect(excluded)
        assertTrue("Keys claimed by both lists: ${overlap.sorted()}", overlap.isEmpty())
    }

    @Test
    fun `every exported key exists and matches its declared type`() {
        val declared = declaredKeys()
        val wrong = SettingsBackupKeys.EXPORTED.filter { entry ->
            declared[entry.name] != registryType(entry.type)
        }
        assertTrue(
            "Exported keys missing from the source or declared with another type: " +
                "${wrong.map { it.name }.sorted()}",
            wrong.isEmpty()
        )
    }

    @Test
    fun `no exported key looks like a credential or a device identifier`() {
        val offenders = SettingsBackupKeys.EXPORTED
            .map { it.name }
            .filter { name -> credentialShapes.any { name.contains(it) } }
        assertTrue("Excluded key shapes present in the allowlist: $offenders", offenders.isEmpty())
    }

    @Test
    fun `the retroachievements web api key is held out as a credential`() {
        assertTrue("ra_web_api_key" in credentialsAndIdentity)
        assertTrue("ra_web_api_key" !in SettingsBackupKeys.BY_NAME)
        assertTrue("ra_web_api_key" in declaredKeys())
    }

    @Test
    fun `exported names are unique`() {
        val names = SettingsBackupKeys.EXPORTED.map { it.name }
        assertEquals(names.size, names.toSet().size)
        assertEquals(names.size, SettingsBackupKeys.BY_NAME.size)
    }
}
