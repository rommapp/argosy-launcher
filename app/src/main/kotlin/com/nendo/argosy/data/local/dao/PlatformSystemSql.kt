package com.nendo.argosy.data.local.dao

import com.nendo.argosy.data.platform.LocalPlatformIds

private const val LOCAL_ROM_CEILING_SQL = "${LocalPlatformIds.LOCAL_ROM_CEILING}"

internal const val PLATFORM_SYSTEM_MEMBER_SQL =
    "(member.id = anchor.id OR (member.slug = anchor.slug " +
        "AND (anchor.id > 0 OR anchor.id <= $LOCAL_ROM_CEILING_SQL) " +
        "AND (member.id > 0 OR member.id <= $LOCAL_ROM_CEILING_SQL) " +
        "AND (SELECT COUNT(*) FROM platforms server WHERE server.slug = anchor.slug AND server.id > 0) <= 1))"

internal const val SYSTEM_PLATFORM_IDS_SQL =
    "SELECT member.id FROM platforms member JOIN platforms anchor ON anchor.id = :platformId " +
        "WHERE $PLATFORM_SYSTEM_MEMBER_SQL"

private const val ENABLED_MEMBER_SQL = "member.id IN (SELECT id FROM platforms WHERE $PLATFORM_ENABLED_SQL)"

internal const val LISTED_SYSTEM_PLATFORM_SQL =
    "(games.platformId = :platformId OR games.platformId IN (" +
        "SELECT member.id FROM platforms member JOIN platforms anchor ON anchor.id = :platformId " +
        "WHERE $PLATFORM_SYSTEM_MEMBER_SQL AND $ENABLED_MEMBER_SQL))"

internal const val LISTED_SYSTEM_PLATFORMS_SQL =
    "games.platformId IN (" +
        "SELECT member.id FROM platforms member JOIN platforms anchor ON anchor.id IN (:platformIds) " +
        "WHERE member.id = anchor.id OR ($PLATFORM_SYSTEM_MEMBER_SQL AND $ENABLED_MEMBER_SQL))"

internal const val PLATFORM_SYSTEM_IDS_SQL =
    "SELECT anchor.id AS platformId, (SELECT MIN(member.id) FROM platforms member " +
        "WHERE $PLATFORM_SYSTEM_MEMBER_SQL) AS systemId FROM platforms anchor"

private const val CANDIDATE_COLUMNS_SQL =
    "member.id AS id, " +
        "EXISTS(SELECT 1 FROM emulator_configs c WHERE c.platformId = member.id AND c.gameId IS NULL " +
        "AND c.isDefault = 1) AS hasEmulatorDefault, " +
        "(EXISTS(SELECT 1 FROM emulator_configs c WHERE c.platformId = member.id AND c.gameId IS NULL) " +
        "OR EXISTS(SELECT 1 FROM platform_libretro_settings l WHERE l.platformId = member.id) " +
        "OR EXISTS(SELECT 1 FROM emulator_launch_args a WHERE a.platformId = member.id)) AS hasSettings"

internal const val PLATFORM_SETTINGS_CANDIDATES_SQL =
    "SELECT $CANDIDATE_COLUMNS_SQL FROM platforms member JOIN platforms anchor ON anchor.id = :platformId " +
        "WHERE $PLATFORM_SYSTEM_MEMBER_SQL"

internal const val ALL_PLATFORM_SETTINGS_CANDIDATES_SQL =
    "SELECT anchor.id AS platformId, $CANDIDATE_COLUMNS_SQL FROM platforms anchor " +
        "JOIN platforms member ON $PLATFORM_SYSTEM_MEMBER_SQL"
