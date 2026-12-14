# Ledger

Every screen and view a player can see in Argosy, with the skill file that holds its rules and the plan for it, so that none is left on the old UI when the overhaul ends.
The State column is filled in by the build. Its values are blank, rebuilt, restyled or deleted, each with the cycle that did it. The build is finished when every row has a final state.

Entry point paths are relative to `app/src/main/kotlin/com/nendo/argosy/`. Plan values: "rebuild" where the skill has rules for a redesigned view, "restyle" where `coverage.md` says it stays as shipped and only moves onto the new components, "not reviewed" where no skill file covers it, and "delete" where a ruling drops the view. `foundations.md`, `input.md`, `content-general.md`, `motion.md` and `containers-settings.md` apply to every row and are named only where they hold the row's main rule.

## Home

| View | Entry point | Rules in | Plan | State |
|---|---|---|---|---|
| Home host (route `home`, layout switch, status) | `ui/screens/home/HomeScreen.kt` | `structure.md` | rebuild | |
| Columns Home | `ui/screens/home/columns/HomeColumnsSurface.kt` (was `ui/screens/home/HomeColumnsSurface.kt`) | `structure.md`, `motion.md` (Columns Home, Backdrop and orbs) | rebuild | rebuilt, Columns cycle; not yet on a device |
| Columns takeover | `ui/screens/home/columns/ColumnsVideoTakeover.kt` for the video; the launch widens the focused window in `columns/ColumnsStrip.kt` on the progress in `ui/screens/home/HomeLaunchTakeover.kt` (was `ui/screens/home/HomeColumnsTakeover.kt`) | `structure.md`, `motion.md` (Columns Home, Launch) | rebuild | rebuilt, Columns cycle; not yet on a device |
| Carousel Home | `ui/screens/home/carousel/HomeCarouselSurface.kt` | `structure.md`, `motion.md` (the three Carousel sections) | rebuild | rebuilt, carousel cycle |
| Games grid Home (auto grid) | `ui/screens/home/games/HomeGamesSurface.kt` (draws `ui/gamesview/GamesView.kt`; was `ui/components/HomeAutoGrid.kt`) | `structure.md` (Games grid) | rebuild | rebuilt on the games view, Games layout cycle; not yet on a device; media doors leave this layout |
| Custom grid Home | `ui/components/HomeCustomGrid.kt` | `structure.md` (Custom grid) | rebuild | part rebuilt, custom grid cycle: card-stack rows, inputs, wide tile facts; see `owed.md` |
| Custom grid editor, single screen | `ui/screens/home/HomeGridEditorHost.kt` | `structure.md` (Inputs and edit mode) | rebuild | restyled, custom grid cycle: arrangement as shipped, cards on the fill focus, rows refuse taller than wide |
| Folder overlay | `ui/components/FolderOverlay.kt` | `structure.md` (Folders) | rebuild | rebuilt, custom grid cycle |
| Tile picker, full screen | `ui/components/FullScreenPicker.kt` | `structure.md` (Custom grid) | rebuild | restyled, custom grid cycle: on `Overlay` as a drawer or takeover, rows as shipped |
| Custom tile menu | `ui/components/CustomTileMenuModal.kt` | `structure.md` (Tiles and shape) | rebuild | part rebuilt, custom grid cycle: row menu and Edit Home on every tile; rows as shipped |
| Media tile setup | `ui/components/MediaTileSetupModal.kt` | `structure.md` (Widgets) | rebuild | |
| Launch overlay (game art as the launch screen) | `ui/components/LaunchOverlay.kt` | `motion.md` (Launch) | rebuild | |
| Monthly recap | `ui/components/recap/MonthlyRecapOverlay.kt` | `content-recap-and-play-time.md` | rebuild | rebuilt from `RecapSplitBWide` and `RecapSplitBNarrow`, boards pass 2026-12-11: card at the board's size, headline beside the calendar, two top lists side by side at both widths, the reveal row and detail panel back under Unlocks in The Full Month, awards as a fact line; still on its own scrim; not compared with its boards on a device; see `owed.md` |

## Library and games

| View | Entry point | Rules in | Plan | State |
|---|---|---|---|---|
| Library (route `library`, landing, filter, Options) | `ui/screens/library/LibraryScreen.kt` | `content-library-and-collections.md` | rebuild | rebuilt, Library cycle |
| Library platform landing | `ui/screens/library/LibraryLanding.kt` | `content-library-and-collections.md` (Landing) | rebuild | rebuilt, Library cycle |
| Library games view, grid | `ui/gamesview/GamesViewContent.kt` | `content-library-and-collections.md` (Games view) | rebuild | rebuilt, Library cycle |
| Library games view, list | `ui/gamesview/GamesViewContent.kt` | `content-library-and-collections.md` (Games view) | rebuild | rebuilt, Library cycle |
| Collections (route `collections`) | `ui/screens/collections/CollectionsScreen.kt` | `content-library-and-collections.md` (Collections) | rebuild | rebuilt from the boards `SetsCollectionsWide` and `SetsGenresWide`: shelves with cover focus stops, the jump list on long sections, game buttons on a cover; not compiled, not yet on a device |
| Collection detail (route `collection/{collectionId}`) | `ui/screens/collections/CollectionDetailScreen.kt` | `content-library-and-collections.md` (Collections) | rebuild | games on the games view body and the filter drawer, Library cycle; header on `GameSetHeader` (screen-title step, fact line, icon buttons), smaller screens cycle; hints and options owed; not compiled |
| Virtual browser (route `virtual/{type}`) | `ui/screens/collections/VirtualBrowserScreen.kt` | `content-library-and-collections.md` (Collections) | rebuild | replaced by the Collections sections, Library cycle; the screen stays for restored routes until deleted |
| Virtual category (route `virtual/{type}/{category}`) | `ui/screens/collections/VirtualCategoryScreen.kt` | `content-library-and-collections.md` (Collections) | rebuild | games on the games view body and the filter drawer, Library cycle; header on `GameSetHeader`, download-all progress on `Modal`, smaller screens cycle; hints and options owed; not compiled |
| Search (route `search`) | `ui/screens/search/SearchScreen.kt` (view in `GameSearchView.kt`) | `screens-standalone.md` (Game search) | rebuild | rebuilt from `boards/L3SearchWide.dc.html`, smaller screens cycle: the shared game search view on the games view, five covers across with a read-only pane, recent searches as a chip row, the standard game buttons with the short Options set; not compiled, not yet on a device |
| Downloads (route `downloads`) | `ui/screens/downloads/DownloadsScreen.kt` (row and focus rules in `DownloadRowModel.kt`) | `notices-icons-packs.md` (Downloads screen) | rebuild | rebuilt, Downloads and notices cycle; not yet on a device |
| Apps (route `apps`) | `ui/screens/apps/AppsScreen.kt` (group and focus rules in `AppsGroups.kt`) | `screens-resume-apps.md` (Apps) | rebuild | rebuilt, smaller screens cycle: Games and Apps groups, System Apps and Reorder header buttons, Add to Home on the top face button, the hidden list gone; not yet on a device |
| Resume (route `running`) | `ui/screens/running/RunningAppsScreen.kt` | `screens-resume-apps.md` (Resume) | rebuild | rebuilt, smaller screens cycle: Close on the top face button, Close All in Options, Options on `Modal`, type steps; focus opens on the game in front over a game only; not yet on a device |
| Letter jump overlay | `ui/components/LetterJumpOverlay.kt` | `content-library-and-collections.md` (jump list), `structure.md` (Jump list) | rebuild | dropped from the Library, Library cycle; still drawn by collection detail, the category screen and Music |

## Game Details

| View | Entry point | Rules in | Plan | State |
|---|---|---|---|---|
| Game Details (route `game/{gameId}`) | `ui/screens/gamedetail/GameDetailScreen.kt` (layout in `ui/screens/gamedetail/layout/GameDetailLayout.kt`) | `content-game-details.md` | rebuild | rebuilt, Game Details cycle; RomM notes owed |
| Options panel | `ui/screens/gamedetail/modals/MoreOptionsModal.kt` (draws `ui/gameoptions/GameOptionsMenu.kt`) | `content-game-details.md` (Options panel), `containers-settings.md` | rebuild | rebuilt, Options menu cycle; left-list actions moved in, Game Details cycle |
| Achievements list | `ui/screens/gamedetail/layout/AchievementsSection.kt` (was `components/AchievementListOverlay.kt`) | `content-game-details.md` (Achievements) | rebuild | rebuilt as a section, Game Details cycle; overlay deleted |
| Reviews list | `ui/screens/gamedetail/layout/ReviewsSection.kt` (was `components/ReviewListOverlay.kt`) | `content-game-details.md` (Sections) | rebuild | rebuilt as a section, Game Details cycle; overlay deleted |
| Review editor | `ui/screens/gamedetail/components/ReviewEditorOverlay.kt` | `content-game-details.md` (Sections) | rebuild | |
| Document reader | `ui/screens/gamedetail/components/DocumentReaderOverlay.kt` | `content-game-details.md` (Documents and RomM notes) | rebuild | |
| Screenshot viewer | `ui/screens/gamedetail/components/ScreenshotViewerOverlay.kt` | `content-game-details.md` (Sections) | rebuild | |

## Settings sections

One row per `SettingsSection` value (`ui/screens/settings/SettingsModels.kt:101`, 57 values), all hosted by `ui/screens/settings/SettingsScreen.kt` on the route `settings`. `content-settings.md` defines the frame and the standard rows only. A one-off layout inside a section is "not reviewed" by `coverage.md` and is designed during the build.

| View | Entry point | Rules in | Plan | State |
|---|---|---|---|---|
| Settings frame and search | `ui/screens/settings/frame/SettingsFrame.kt`, `frame/SettingsRailPane.kt`, `SettingsRail.kt` (hosted by `SettingsScreen.kt`) | `content-settings.md`, `containers-settings.md` | rebuild | rebuilt, Settings frame cycle; not yet on a device |
| MAIN (hosts the Search and Android Settings rail entries) | `ui/screens/settings/sections/MainSettingsSection.kt` | `content-settings.md` (Frame: the opening list is dropped for the rail) | rebuild | rebuilt, Settings frame cycle; the opening list is gone |
| ACCOUNTS | `ui/screens/settings/sections/AccountsSection.kt` | `content-settings.md` | rebuild | in the rail frame, Settings frame cycle; rows as shipped |
| ROMM | `ui/screens/settings/sections/RomMSection.kt` | `content-settings.md` | rebuild | in the rail frame, Settings frame cycle; rows as shipped |
| SAVES | `ui/screens/settings/sections/SavesSection.kt` | `content-settings.md` | rebuild | in the rail frame, Settings frame cycle; rows as shipped |
| SYNC_SETTINGS | `ui/screens/settings/sections/SyncSettingsSection.kt` | `content-settings.md` | rebuild | in the rail frame, Settings frame cycle; rows as shipped |
| STEAM_SETTINGS | `ui/screens/settings/sections/SteamSection.kt` | `content-settings.md`, `content-storage.md` (Steam & PC) | rebuild | in the rail frame, Settings frame cycle; rows as shipped |
| JELLYFIN | `ui/screens/settings/sections/JellyfinSection.kt` | `content-settings.md` | rebuild | in the rail frame, Settings frame cycle; rows as shipped |
| NAVIDROME | `ui/screens/settings/sections/NavidromeSection.kt` | `content-settings.md` | rebuild | in the rail frame, Settings frame cycle; rows as shipped |
| NETWORK_BLUETOOTH | `ui/screens/settings/sections/NetworkSection.kt` | `content-settings.md` | rebuild | in the rail frame, Settings frame cycle; rows as shipped |
| RETRO_ACHIEVEMENTS | `ui/screens/settings/sections/RASettingsSection.kt` | `content-settings.md` | rebuild | in the rail frame, Settings frame cycle; rows as shipped |
| METADATA_PROVIDERS | `ui/screens/settings/sections/MetadataProvidersSection.kt` | `content-settings.md` | rebuild | in the rail frame, Settings frame cycle; rows as shipped |
| MISSING_ROMS | `ui/screens/settings/sections/MissingRomsSection.kt` | `content-settings.md` | rebuild | in the rail frame, Settings frame cycle; rows as shipped |
| STORAGE | `ui/screens/settings/sections/StorageSection.kt` | `content-storage.md` (Overview, Download settings) | rebuild | rebuilt, Storage and stats cycle: Recompute in the head, fill-focus category rows, chart colours, danger icons; Music Storage and the Steam fact line not built; not yet on a device |
| STORAGE_GAMES | `ui/screens/settings/sections/StorageGamesSection.kt` | `content-storage.md` (Games Storage) | rebuild | rebuilt, Storage and stats cycle: stepped bar with ticks and a scale line, Sort as a header button; not yet on a device |
| STORAGE_MEDIA | `ui/screens/settings/sections/StorageMediaSection.kt` | `content-storage.md` (no rule; this is downloaded video, Music Storage is a view not yet built) | rebuild | restyled, Storage and stats cycle: rows on the shared frame, every row a focus stop; not yet on a device |
| STORAGE_PLATFORM_GAMES | `ui/screens/settings/sections/StoragePlatformGamesSection.kt`, `StoragePlatformGameDetail.kt` | `content-storage.md` (Platform games) | rebuild | rebuilt, Storage and stats cycle: list and file groups side by side, a takeover modal when narrow; not yet on a device |
| STORAGE_CACHES | `ui/screens/settings/sections/StorageCachesSection.kt` | `content-storage.md` (Caches & System) | rebuild | rebuilt, Storage and stats cycle: three groups, Clear button on every clearable row, information rows as focus stops; boards pass 2026-12-11: the two columns of `StorageCachesWide` at 16:9 with Left and Right between them; not compared with its board on a device |
| PLAY_TIME | `ui/screens/settings/sections/PlayTimeSection.kt`, `PlayTimeTabs.kt`, `PlayTimeOverviewCards.kt` | `content-recap-and-play-time.md` | rebuild | rebuilt from the `PlayTime*` boards, boards pass 2026-12-11: every tab is one card that fills the height under the tabs, Platforms and Devices as a share band over rows, Games as captioned cover tiles beside their two numbers, Calendar and Hours sized from the card, 4:3 forms; on the shared type and fills; not compared with its boards on a device |
| PLAY_TIME_PLATFORMS | `ui/screens/settings/sections/PlayTimeListSection.kt` | `content-recap-and-play-time.md` | rebuild | restyled, boards pass 2026-12-11: no board of its own, takes the Play by Game row and head line |
| PLAY_TIME_DEVICES | `ui/screens/settings/sections/PlayTimeListSection.kt` | `content-recap-and-play-time.md` (Play Time devices) | rebuild | restyled, boards pass 2026-12-11: no board of its own, takes the Play by Game row; rows that share a name carry a last-played date |
| PLAY_TIME_GAMES | `ui/screens/settings/sections/PlayTimeListSection.kt` | `content-recap-and-play-time.md` (Play by Game) | rebuild | rebuilt from `PlayByGameWide`, boards pass 2026-12-11: count and total with Sort in the head line, filled rows with cover, fact line, time and bar, a red Delete Records button under the list that Right reaches; not compared with its board on a device |
| BIOS | `ui/screens/settings/sections/BiosSection.kt` | `content-settings.md` | rebuild | in the rail frame, Settings frame cycle; rows as shipped |
| THEME | `ui/screens/settings/sections/ThemeSection.kt` | `content-settings.md`, `notices-icons-packs.md` (Customization and packs) | rebuild | in the rail frame, Settings frame cycle; rows as shipped |
| AUDIO | `ui/screens/settings/sections/AudioSection.kt` | `content-settings.md` | rebuild | in the rail frame, Settings frame cycle; rows as shipped |
| THEME_SOUNDS | `ui/screens/settings/sections/ThemeSoundsSection.kt` | `content-settings.md` | rebuild | in the rail frame, Settings frame cycle; rows as shipped |
| THEME_MUSIC | `ui/screens/settings/sections/ThemeMusicSection.kt` | `content-settings.md` | rebuild | in the rail frame, Settings frame cycle; rows as shipped |
| THEME_FONTS | `ui/screens/settings/sections/ThemeFontsSection.kt` | `content-settings.md` | rebuild | in the rail frame, Settings frame cycle; rows as shipped |
| THEME_BACKDROP | `ui/screens/settings/sections/ThemeBackdropSection.kt` | `content-settings.md`, `motion.md` (Backdrop and orbs) | rebuild | in the rail frame, Settings frame cycle; rows as shipped |
| INTERFACE | `ui/screens/settings/sections/InterfaceSection.kt` | `content-settings.md` | rebuild | in the rail frame, Settings frame cycle; rows as shipped |
| BOX_ART | `ui/screens/settings/sections/BoxArtSection.kt` | `containers-settings.md` (Box Art, Cover crop) | rebuild | rebuilt, Settings frame cycle; the square crop is still the centre crop |
| CONTROLLER_GRIP | `ui/screens/settings/sections/ControllerGripSection.kt` | `content-settings.md` | rebuild | in the rail frame, Settings frame cycle; rows as shipped |
| HOME_SCREEN | `ui/screens/settings/sections/HomeScreenSection.kt` | `content-settings.md`, `structure.md` (Rules for every Home layout) | rebuild | in the rail frame, Settings frame cycle; rows as shipped |
| PRESENTATION | `ui/screens/settings/sections/PresentationSection.kt` | `dual-screen.md` (Views that stay as shipped; loses the Journal choice) | restyle | in the rail frame, Settings frame cycle; Journal choice removed and group headers on the group header step, dual-screen cycle |
| LIBRARY_VIEW | `ui/screens/settings/sections/LibrarySection.kt` | `content-settings.md` | rebuild | in the rail frame, Settings frame cycle; rows as shipped |
| DISPLAYS | `ui/screens/settings/sections/DisplaysSection.kt` | `content-settings.md` | rebuild | in the rail frame, Settings frame cycle; rows as shipped |
| SCREENS (the Screen Layout map) | `ui/screens/settings/sections/ScreensSection.kt` | `dual-screen.md` (Views that stay as shipped) | restyle | in the rail frame at full column width, Settings frame cycle; map as shipped, cards on the raised and sunken surfaces and the role picker on `Modal`, dual-screen cycle |
| LAUNCH_TARGETS | `ui/screens/settings/sections/LaunchTargetsSection.kt` | `content-settings.md` | rebuild | in the rail frame, Settings frame cycle; rows as shipped |
| AMBIENT_LED | `ui/screens/settings/sections/AmbientLedSection.kt` | `content-settings.md` | rebuild | in the rail frame, Settings frame cycle; rows as shipped |
| NAVIGATION | `ui/screens/settings/sections/NavigationSection.kt` | `content-settings.md`, `input.md` | rebuild | in the rail frame, Settings frame cycle; rows as shipped |
| PLATFORMS | `ui/screens/settings/sections/EmulatorsSection.kt` | `content-settings.md` | rebuild | in the rail frame, Settings frame cycle; rows as shipped |
| BUILTIN_EMULATOR | `ui/screens/settings/sections/BuiltinEmulatorSection.kt` | `content-settings.md` | rebuild | in the rail frame, Settings frame cycle; rows as shipped |
| BUILTIN_VIDEO | `ui/screens/settings/sections/BuiltinVideoSection.kt` | `content-settings.md` | rebuild | in the rail frame, Settings frame cycle; rows as shipped |
| BUILTIN_CONTROLS | `ui/screens/settings/sections/BuiltinControlsSection.kt` | `content-settings.md` | rebuild | in the rail frame, Settings frame cycle; rows as shipped |
| BUILTIN_SAVES | `ui/screens/settings/sections/BuiltinSavesSection.kt` | `content-settings.md` | rebuild | in the rail frame, Settings frame cycle; rows as shipped |
| SHADER_STACK (Custom Shaders) | `ui/screens/settings/sections/ShaderStackSection.kt` | `content-custom-shaders.md` | rebuild | rebuilt from the boards `ShaderTabs*` and `ShaderChainInTopWide`: tab row, preview, values, catalogue in the values column, tab Options menu, 4:3 drawer; full screen outside the rail frame; not compiled, not yet on a device |
| FRAME_PICKER | `ui/screens/settings/sections/FrameSection.kt` | `content-settings.md` | rebuild | full screen outside the rail frame, as shipped |
| CORE_MANAGEMENT | `ui/screens/settings/sections/CoreManagementSection.kt` | `content-settings.md` | rebuild | in the rail frame, Settings frame cycle; rows as shipped |
| CORE_OPTIONS | `ui/screens/settings/sections/CoreOptionsSection.kt` | `content-settings.md` | rebuild | in the rail frame, Settings frame cycle; rows as shipped |
| PLATFORM_DETAIL | `ui/screens/settings/sections/PlatformDetailSection.kt` | `content-settings.md` | rebuild | in the rail frame, Settings frame cycle; rows as shipped |
| EMULATOR_OPTIONS | `ui/screens/settings/sections/EmulatorOptionsSection.kt` | `content-settings.md` | rebuild | in the rail frame, Settings frame cycle; rows as shipped |
| SOCIAL | `ui/screens/settings/sections/SocialSection.kt` | `content-settings.md` | rebuild | in the rail frame, Settings frame cycle; rows as shipped |
| PERMISSIONS | `ui/screens/settings/sections/PermissionsSection.kt` | `content-settings.md` | rebuild | in the rail frame, Settings frame cycle; rows as shipped |
| DRIVERS | `ui/screens/settings/sections/DriversSection.kt` | `content-settings.md` | rebuild | in the rail frame, Settings frame cycle; rows as shipped |
| PERFORMANCE_PROFILES | `ui/screens/settings/sections/PerformanceProfilesSection.kt` | `content-settings.md` | rebuild | in the rail frame, Settings frame cycle; rows as shipped |
| PERFORMANCE_PROFILE_EDITOR | `ui/screens/settings/sections/PerformanceProfilesSection.kt` | `content-settings.md` | rebuild | in the rail frame, Settings frame cycle; rows as shipped |
| MANAGED_INSTALLERS | `ui/screens/settings/sections/ManagedInstallersSection.kt` | `content-settings.md` | rebuild | in the rail frame, Settings frame cycle; rows as shipped |
| ABOUT | `ui/screens/settings/sections/AboutSection.kt` | `content-settings.md` | rebuild | in the rail frame, Settings frame cycle; rows as shipped |
| BGM playlist manager (opened from Settings, no route) | `ui/screens/settings/BgmPlaylistManagerScreen.kt` | none | not reviewed | restyled, Music cycle: rows on the shared frame, type steps, Add on `ActionButton`; layout as shipped; not yet on a device |
| Music browser (opened from Settings, no route) | `ui/screens/musicbrowser/MusicBrowserScreen.kt` | none | not reviewed | restyled, Music cycle: rows on the shared frame, filters on `ChoiceChip`, the facet list on `OptionItem` and `StepperControl`; layout as shipped; not yet on a device |
| Touch layout editor, Settings modal | `ui/screens/touchlayout/TouchLayoutEditorModal.kt` | `screens-standalone.md` (Touch layout editor) | restyle | |

## Saves and sync

| View | Entry point | Rules in | Plan | State |
|---|---|---|---|---|
| Save sync (route `save_sync`) | `ui/screens/savesync/SaveSyncScreen.kt` | `content-saves-and-sync.md` (Overview of saves across all games) | rebuild | part rebuilt, saves and sync cycle: verdict, header Scan button, devices group and modal, shared rows; no detail pane; not yet on a device |
| Library sync (route `sync_monitor`) | `ui/screens/syncmonitor/SyncMonitorScreen.kt` | `content-saves-and-sync.md` (Library sync screen) | rebuild | rebuilt from the four `LibrarySync*` boards: status word and fact line, header Sync Everything button, one-line rows with Done while a sync runs, detail pane with Sync Now at wide widths and a detail modal below them; no Enabled toggle, Stop, per-platform last sync or covers (`owed.md`); not compiled, not yet on a device |
| Building your Library (route `building_library`) | `ui/screens/buildinglibrary/BuildingLibraryScreen.kt` | `content-saves-and-sync.md` (Building your Library) | restyle | |
| Save timeline (route `save_timeline/{gameId}`) | `ui/screens/savetimeline/SaveTimelineScreen.kt` | `screens-standalone.md` (Save timeline), `content-saves-and-sync.md` (Save history) | delete (replaced by the saves drawer) | kept, saves and sync cycle: the saves view still opens it |
| Save management, saves and states | `ui/common/savechannel/SaveChannelModal.kt` | `content-saves-and-sync.md` (Save history, Save pictures) | rebuild | part rebuilt, saves and sync cycle: drawer or takeover on `Overlay`, vertical save timeline, confirms on `Modal` with danger buttons; the 4:3 takeover draws the focused save's panel from `SavesTakeoverNarrow`, with the detail sheet still the way to act; action row takes no gamepad focus; not compiled, not yet on a device |
| Save conflict at launch | `ui/components/SaveConflictModal.kt` (state in `ui/conflict/SaveConflictPrompts.kt`) | `content-saves-and-sync.md` (Save conflicts) | rebuild | restyled, saves and sync cycle: choices as shipped on `Modal` |
| Background sync conflict | `ui/components/BackgroundSyncConflictDialog.kt` | `content-saves-and-sync.md` (Save conflicts) | rebuild | restyled, saves and sync cycle: choices as shipped on `Modal` |
| Sync progress overlay | `ui/components/SyncOverlay.kt` | none | not reviewed | restyled, saves and sync cycle: content on `OverlayPanel`, blocked buttons in one row |
| State screenshot viewer | `ui/common/StateScreenshotViewer.kt` | none | not reviewed | |

## Social

| View | Entry point | Rules in | Plan | State |
|---|---|---|---|---|
| Social, Feed tab (route `social`) | `ui/screens/social/SocialScreen.kt` (cards in `SocialParts.kt`, focus rules in `SocialNavModels.kt`) | `content-social.md` (Tabs and header, Feed) | rebuild | rebuilt, Social cycle: tab strip, rail, post cards; not yet on a device |
| Social, Friends tab | `ui/screens/social/FriendsTabContent.kt` | `content-social.md` (Friends) | rebuild | rebuilt, Social cycle: grouped list and peek; This Week owed; not yet on a device |
| Social, Alerts tab | `ui/screens/social/NotificationsTabContent.kt` | `content-social.md` (Alerts) | rebuild | rebuilt, Social cycle; not yet on a device |
| Social, Profile tab | `ui/screens/social/ProfileTabContent.kt` (layout in `ProfileContent.kt`) | `content-social.md` (Profile) | rebuild | rebuilt, Social cycle: two columns; posts come from the loaded feed; not yet on a device |
| User profile (route `social/profile/{userId}`) | `ui/screens/social/UserProfileScreen.kt` | `content-social.md` (Profile) | rebuild | rebuilt on the Profile layout, Social cycle; not yet on a device |
| Social event detail (route `social/event/{eventId}`) | `ui/screens/social/FeedEventDetailScreen.kt` | `content-social.md` (Post page), `screens-standalone.md` (Social event detail) | rebuild | rebuilt as the post page, Social cycle; not yet on a device |
| Create Post (route `post_editor`) | `ui/screens/social/PostEditorScreen.kt` | `content-social.md` (Create Post) | rebuild | rebuilt, Social cycle; game colour tint owed; not yet on a device |
| Doodle editor (routes `doodle` and `doodle/avatar`) | `ui/screens/doodle/DoodleScreen.kt` | `content-social.md` (Doodle editor) | rebuild | rebuilt, Social cycle: layout and button map; not yet on a device |
| QuayPass Check-In (route `quaypass`) | `ui/screens/quaypass/QuayPassCheckInScreen.kt` | `screens-standalone.md` (QuayPass Check-In) | rebuild | rebuilt, smaller screens cycle: three cards across with the last game's cover, fill focus, Greeting header button; status wording as shipped; not yet on a device |

## Music and media

| View | Entry point | Rules in | Plan | State |
|---|---|---|---|---|
| Music (route `music`) | `ui/screens/music/MusicScreen.kt` | `screens-music.md` (Music screen, Search on the Music screen) | rebuild | rebuilt in part, Music cycle: the two header buttons and the tab row of groupings as focus stops, search (`MusicSearchView.kt`) over albums, artists and playlists; From Your Games and track search not built; not yet on a device |
| Music contents (soundtrack and artist pages) | `ui/screens/music/MusicContentsView.kt` | `screens-music.md` (Soundtrack and artist pages) | rebuild | restyled to the boards' frame, Music cycle: kicker, title, facts, Play and Shuffle as focus stops, Tracks heading; the game backdrop, Composer row, play time, Top Songs, biography and In Your Library not built; not yet on a device |
| Music stats (route `music_stats`) | `ui/screens/musicstats/MusicStatsScreen.kt` | `screens-music.md` (Music stats) | restyle | the three fixes built, Music cycle: shoulders switch tabs, empty states without their sentences, covers on the Box Art frame; the tab strip takes no d-pad focus; not yet on a device |
| Now Playing (route `now_playing`) | `ui/screens/nowplaying/NowPlayingScreen.kt` | `coverage.md` (the music player is not redesigned) | restyle | |
| Resume player card | `ui/components/resumeplayer/ResumePlayerCard.kt` | `screens-resume-apps.md` (Resume player card), `coverage.md` | restyle | |
| Media library and Shows (route `media_library`) | `ui/screens/media/MediaLibraryScreen.kt` | `screens-media.md` (Media library) | rebuild | rebuilt, media cycle, from the boards `MediaLibraryWide`, `MediaMoviesWide` and `MediaShowsWide`: header with Search, Up Next shelves, poster grid, Shows on the Home columns strip; not compiled, not yet on a device |
| Media detail (route `media_item/{itemId}`) | `ui/screens/media/MediaDetailScreen.kt` | `screens-media.md` (Media detail page, Episodes and downloads) | rebuild | rebuilt, media cycle, from the boards `MediaDetailWide`, `MediaDetailMovieWide` and `MediaEpisodesWide`, on the shared detail frame in `ui/detail/`; not compiled, not yet on a device |
| Video player | `ui/screens/player/PlayerScreen.kt` (host `ui/screens/player/PlayerActivity.kt`) | `screens-media.md` (Video player) | restyle | type steps ported, media cycle; layout and transport bar as shipped; not yet on a device |

## Overlays and menus

| View | Entry point | Rules in | Plan | State |
|---|---|---|---|---|
| Navigation drawer | `ui/components/MainDrawer.kt` | `structure.md` (Nav drawer), `motion.md` (Navigation drawer) | rebuild | rebuilt, nav drawer cycle |
| Floating nav bar | `ui/components/FloatingNavBar.kt` | none | not reviewed | |
| L3 menu (quick menu) shell and tab strip | `ui/quickmenu/QuickMenuOverlay.kt` | `content-in-game-and-l3-menus.md` (L3 menu) | rebuild | rebuilt, smaller screens cycle: every form a takeover on `Overlay`, focusable tab strip with a fill, the standard game buttons; the phone sheet's bottom strip takes no d-pad focus; Add to Collection owed; not yet on a device |
| L3 menu, Search tab | `ui/quickmenu/components/QuickMenuSearchContent.kt` | `screens-standalone.md` (Game search), `content-in-game-and-l3-menus.md` | rebuild | rebuilt from `boards/L3SearchWide.dc.html`, smaller screens cycle: hosts `GameSearchView`; the field opens the Search screen, a focused recent search shows its results as tap-only covers, recently added games are a focusable grid; not compiled, not yet on a device |
| L3 menu, Random tab | `ui/quickmenu/components/QuickMenuRandomContent.kt` | `content-in-game-and-l3-menus.md` (L3 menu) | rebuild | rebuilt, smaller screens cycle: Roll Again then the main action, pool filters as stacked rows under a pool line, Platform as a list enum; not yet on a device |
| L3 menu, list tabs (Most played, Top unplayed, Recent, Favorites) | `ui/quickmenu/components/QuickMenuLists.kt` | `content-in-game-and-l3-menus.md` (L3 menu) | rebuild | rebuilt, smaller screens cycle: header enums through `enumForm`, the focused game's line on the grid tabs, rows and a read-only pane on the type steps, covers on the shared lift; not yet on a device |
| Quick panel shell and Quick page | `ui/components/QuickSettingsPanel.kt` (over-app host `ui/quickpanel/QuickPanelOverlay.kt`) | `content-settings.md` (Quick panel), `containers-settings.md` (System overlays) | rebuild | rebuilt, quick panel cycle |
| Quick panel, Friends page | `ui/components/friends/QuickSettingsFriendsPage.kt` | `content-settings.md` (Quick panel) | rebuild | |
| Quick panel, Activity page | `ui/components/QuickActivityRows.kt` | `content-settings.md` (Quick panel) | rebuild | |
| Quick panel, Performance page | `ui/components/QuickSettingsPanel.kt` | `content-settings.md` (Quick panel) | rebuild | |
| Quick panel, Connections page | `ui/components/connections/QuickSettingsConnectionsPage.kt` | `content-settings.md` (Quick panel) | rebuild | |
| Quick panel, Music page | `ui/components/musicplayer/QuickSettingsMusicPage.kt` | `screens-music.md` (Music tab of the R3 menu, Add Tracks view); its player part stays as shipped | rebuild | rebuilt, Music cycle: one Add Tracks row, Up Next rows with cover, game or artist and length, the Add Tracks view in `QuickMusicAddTracks.kt` on the music library; the player part untouched; not yet on a device |
| Quick panel, Power page | `ui/components/QuickPowerRows.kt` | `content-settings.md` (Quick panel) | rebuild | |
| Game Options menu (Home, Library, L3 menu, Game Details) | `ui/gameoptions/GameOptionsMenu.kt` | `content-general.md` (Game buttons, Actions in a detail), `containers-settings.md`, `structure.md` (Rules for every Home layout) | rebuild | rebuilt, Options menu cycle |
| Old game actions menu | `ui/components/GameActionsMenu.kt` | none | delete | deleted, Options menu cycle |
| App launch menu | `ui/components/AppLaunchMenu.kt` | none | not reviewed | |
| Running game menu and close prompt | `ui/screens/running/RunningGameMenu.kt` | `screens-resume-apps.md` (Resume) | rebuild | as shipped; the prompt is already on the confirm modal |
| Resume overlay over a game | `ui/screens/running/ResumeOverlay.kt` | `screens-resume-apps.md` (Resume), `containers-settings.md` (System overlays) | rebuild | draws the rebuilt Resume content, smaller screens cycle; the window and its backdrop as shipped |
| Notice band | `ui/notification/NoticeBand.kt` (host `ui/notification/NotificationHost.kt`) | `notices-icons-packs.md` (The band) | rebuild | restyled, Downloads and notices cycle: type steps, colour roles, the Argosy mark removed; design kept; not yet on a device |
| Notice over another app | `ui/notification/OverAppNoticeWindow.kt` | `notices-icons-packs.md` (The band) | rebuild | restyled with the band, Downloads and notices cycle |
| Screen set prompt | `ui/notification/ScreenSetPrompt.kt` | none | not reviewed | restyled, Downloads and notices cycle: type steps, overlay colour, Container radius; layout as shipped |
| QuayPass arrival notification | `ui/screens/quaypass/QuayPassArrivalNotification.kt` | none | not reviewed | |
| Controller keyboard | `ui/components/keyboard/ControllerKeyboardSheet.kt` | `input.md` (On-screen keyboard) | rebuild | |
| Screen dimmer | `ui/components/ScreenDimmerOverlay.kt` | none | not reviewed | |

## Modals

`coverage.md` lists "Modals, across screens" as not reviewed. `motion.md` (Modals, Danger actions) and `containers-settings.md` (Tiers) give the shared look and container, so a row is "not reviewed" unless a screen file has rules for that modal. Only the first sixteen rows are built on `primitives/ModalScaffold.kt` or `primitives/ConfirmModal.kt` today. The rest use the older `ui/components/Modal.kt` or their own surface.

| View | Entry point | Rules in | Plan | State |
|---|---|---|---|---|
| Confirm modal (primitive and its host) | `ui/primitives/ConfirmModal.kt` | `content-general.md` (Confirming a destructive action), `motion.md` (Modals, Danger actions) | rebuild | |
| Modal scaffold (primitive) | `ui/primitives/ModalScaffold.kt` | `motion.md` (Modals, Overlay glass) | rebuild | |
| Permission needs sheet | `ui/components/permissions/PermissionNeedsSheet.kt` | none | not reviewed | |
| Update prompt | `ui/components/update/UpdatePromptOverlay.kt` | none | not reviewed | |
| Media detail Options | `ui/screens/media/modals/MediaDetailMenuModal.kt` | `screens-media.md` (Media detail page) | rebuild | rebuilt on `Modal`, media cycle; holds Details, Start Over, Mark Watched, the episode and season downloads, Refresh and Go to Library; not yet on a device |
| Media download and episode picker | `ui/screens/media/modals/MediaDownloadModal.kt` | `screens-media.md` (Episodes and downloads) | rebuild | type steps only, media cycle; not on the `Modal` chrome |
| Media resume prompt | `ui/screens/media/modals/MediaResumeModal.kt` | none | not reviewed | type steps only, media cycle |
| Music Options, filter and playlist dialogs | `ui/screens/music/MusicModals.kt` | `screens-music.md` | rebuild | |
| Music stats modal | `ui/screens/musicstats/MusicStatsScreen.kt` | `screens-music.md` (Music stats) | restyle | |
| Now Playing modal | `ui/screens/nowplaying/NowPlayingScreen.kt` | `coverage.md` (player not redesigned) | restyle | |
| About tools overlays | `ui/screens/settings/components/AboutToolsOverlays.kt` | none | not reviewed | |
| Release changelog | `ui/screens/settings/components/ReleaseChangelogModal.kt` | none | not reviewed | |
| Licenses | `ui/screens/settings/dialogs/LicensesDialog.kt` | none | not reviewed | |
| Root script | `ui/screens/settings/dialogs/RootScriptDialog.kt` | none | not reviewed | |
| BIOS modals | `ui/screens/settings/sections/BiosSection.kt` | none | not reviewed | |
| Stream launch dialog | `ui/screens/stream/StreamLaunchHost.kt` | `screens-standalone.md` (Streaming) | restyle | restyled, smaller screens cycle: Start Fresh is a danger button, type steps, copy reworded in English |
| Enum picker (an enum's full list) | `ui/components/EnumPickerModal.kt` | `input.md` (Enums), `containers-settings.md` (Tiers) | rebuild | |
| Direction ring | `ui/components/DirectionRingModal.kt` | none | not reviewed | |
| Text entry | `ui/components/TextEntryModal.kt` | `containers-settings.md` (text entry is a takeover), `input.md` (On-screen keyboard) | rebuild | |
| Quick options list | `ui/components/QuickOptionsModal.kt` | none | not reviewed | |
| Add to collection | `ui/components/AddToCollectionModal.kt` | none | not reviewed | |
| Changelog on Home | `ui/components/ChangelogModal.kt` | none | not reviewed | |
| Core crash | `ui/components/CoreCrashModal.kt` | none | not reviewed | |
| Disc picker | `ui/components/DiscPickerModal.kt` | none | not reviewed | |
| Memory card picker | `ui/components/MemcardPickerModal.kt` | none | not reviewed | |
| Netplay invite | `ui/components/NetplayInviteModal.kt` | none | not reviewed | |
| Netplay join | `ui/components/NetplayJoinModal.kt` | none | not reviewed | |
| Steam launcher link | `ui/components/SteamLauncherLinkModal.kt` | none | not reviewed | |
| Wi-Fi join | `ui/components/connections/WifiJoinModal.kt` | none | not reviewed | |
| Add friend | `ui/components/friends/AddFriendModal.kt` | none | not reviewed | |
| Friend code | `ui/components/friends/FriendCodeModal.kt` | none | not reviewed | |
| Friend options | `ui/components/friends/FriendOptionsModal.kt` | none | not reviewed | |
| Quick panel friends modals | `ui/components/friends/QuickFriendsModals.kt` | none | not reviewed | |
| Quick panel power modals | `ui/components/power/QuickPowerModals.kt` | none | not reviewed | |
| Quick panel tuning modals | `ui/components/tuning/QuickTuningModals.kt` | none | not reviewed | |
| Playlist modals | `ui/components/music/PlaylistModals.kt` | none | not reviewed | |
| Playlist picker | `ui/components/music/PlaylistPicker.kt` | none | not reviewed | |
| Collection options | `ui/screens/collections/dialogs/CollectionOptionsModal.kt` | none | not reviewed | |
| Collection name entry | `ui/screens/collections/dialogs/CollectionNameDialog.kt` | none | not reviewed | |
| Create collection | `ui/screens/collections/dialogs/CreateCollectionDialog.kt` | none | not reviewed | |
| Edit collection | `ui/screens/collections/dialogs/EditCollectionDialog.kt` | none | not reviewed | |
| Delete collection | `ui/screens/collections/dialogs/DeleteCollectionDialog.kt` | `content-general.md` (Confirming a destructive action) | rebuild | |
| Remove game from collection | `ui/screens/collections/dialogs/RemoveGameDialog.kt` | `content-general.md` (Confirming a destructive action) | rebuild | |
| Sibling choice | `ui/screens/common/SiblingChoiceModal.kt` | none | not reviewed | |
| Client certificate password | `ui/screens/common/ClientCertPasswordModal.kt` | none | not reviewed | |
| Doodle modals | `ui/screens/doodle/DoodleScreen.kt` (game picker in `ui/screens/social/GamePickerModal.kt`) | `content-social.md` (Doodle editor) | rebuild | restyled, Social cycle: one shared game picker; discard opens on Keep Editing |
| Feed options | `ui/screens/social/FeedOptionsModal.kt` | `content-social.md` (Feed) | rebuild | as shipped on `Modal` and `OptionItem`, Social cycle |
| Post editor modals | `ui/screens/social/PostEditorScreen.kt` | `content-social.md` (Create Post) | rebuild | restyled, Social cycle: shared game picker; discard opens on Keep Editing |
| Social avatar options | `ui/screens/social/FeedOptionsModal.kt` (was `SocialScreen.kt`) | `content-social.md` (Profile) | rebuild | as shipped on `Modal` and `OptionItem`, Social cycle |
| QuayPass greeting edit | `ui/screens/quaypass/GreetingEditModal.kt` | `screens-standalone.md` (QuayPass Check-In) | rebuild | |
| Game: artwork picker | `ui/screens/gamedetail/modals/ArtPickerModal.kt` | `containers-settings.md` (Tiers: a drawer) | rebuild | |
| Game: core picker | `ui/screens/gamedetail/modals/CorePickerModal.kt` | none | not reviewed | |
| Game: emulator picker | `ui/screens/gamedetail/modals/EmulatorPickerModal.kt` | none | not reviewed | |
| Game: extraction failed | `ui/screens/gamedetail/modals/ExtractionFailedModal.kt` | none | not reviewed | |
| Game: file picker | `ui/screens/gamedetail/modals/FilePickerModal.kt` | none | not reviewed | |
| Game: metadata match | `ui/screens/gamedetail/modals/MetadataMatchModal.kt` | none | not reviewed | |
| Game: missing disc | `ui/screens/gamedetail/modals/MissingDiscModal.kt` | none | not reviewed | |
| Game: per-game settings | `ui/screens/gamedetail/modals/PerGameSettingsModal.kt` | none | not reviewed | |
| Game: permission required | `ui/screens/gamedetail/modals/PermissionRequiredModal.kt` | none | not reviewed | |
| Game: play options | `ui/screens/gamedetail/modals/PlayOptionsModal.kt` | none | not reviewed | |
| Game: rating picker | `ui/screens/gamedetail/modals/RatingPickerModal.kt` | none | not reviewed | |
| Game: ratings and status | `ui/screens/gamedetail/modals/RatingsStatusModal.kt` | none | not reviewed | |
| Game: rename save channel | `ui/screens/gamedetail/modals/RenameChannelModal.kt` | none | not reviewed | |
| Game: speedrun splits | `ui/screens/gamedetail/modals/SpeedrunSplitsModal.kt` | none | not reviewed | |
| Game: status picker | `ui/screens/gamedetail/modals/StatusPickerModal.kt` | none | not reviewed | |
| Game: Steam backups | `ui/screens/gamedetail/modals/SteamBackupsModal.kt` | none | not reviewed | |
| Game: Steam launcher picker | `ui/screens/gamedetail/modals/SteamLauncherPickerModal.kt` | none | not reviewed | |
| Game: variant picker | `ui/screens/gamedetail/modals/VariantPickerModal.kt` | none | not reviewed | |
| Settings: app picker | `ui/screens/settings/components/AppPickerModal.kt` | none | not reviewed | |
| Settings: client certificate | `ui/screens/settings/components/ClientCertificateUi.kt` | none | not reviewed | |
| Settings: controller order | `ui/screens/settings/components/ControllerOrderModal.kt` | none | not reviewed | |
| Settings: driver version picker | `ui/screens/settings/components/DriverVersionPickerModal.kt` | none | not reviewed | |
| Settings: emulator picker | `ui/screens/settings/components/EmulatorPickerPopup.kt` | none | not reviewed | |
| Settings: GameNative folders | `ui/screens/settings/components/GameNativeFoldersModal.kt` | none | not reviewed | |
| Settings: grip controller | `ui/screens/settings/components/GripControllerModal.kt` | none | not reviewed | |
| Settings: grip settings | `ui/screens/settings/components/GripSettingsModal.kt` | none | not reviewed | |
| Settings: hard reset | `ui/screens/settings/components/HardResetModal.kt` | `content-general.md` (Confirming a destructive action) | rebuild | |
| Settings: hotkeys | `ui/screens/settings/components/HotkeysModal.kt` | none | not reviewed | |
| Settings: input mapping | `ui/screens/settings/components/InputMappingModal.kt` | none | not reviewed | |
| Settings: launch arguments | `ui/screens/settings/components/LaunchArgsModal.kt` | none | not reviewed | |
| Settings: nav ring | `ui/screens/settings/components/NavRingPopup.kt` | none | not reviewed | |
| Settings: platform filters | `ui/screens/settings/components/PlatformFiltersModal.kt` | none | not reviewed | |
| Settings: platform settings | `ui/screens/settings/components/PlatformSettingsModal.kt` | none | not reviewed | |
| Settings: region picker | `ui/screens/settings/components/RegionPickerPopup.kt` | none | not reviewed | |
| Settings: save path | `ui/screens/settings/components/SavePathModal.kt` | none | not reviewed | |
| Settings: shader catalogue | `ui/screens/settings/components/ShaderCatalogue.kt` | `content-custom-shaders.md` (Adding, moving and removing) | rebuild | rebuilt, Custom Shaders cycle: the modal is gone and the catalogue draws in the values column; `ShaderPickerModal.kt` is empty and to be deleted |
| Settings: shortcut capture | `ui/screens/settings/components/ShortcutCaptureModal.kt` | none | not reviewed | |
| Settings: sound picker | `ui/screens/settings/components/SoundPickerPopup.kt` | none | not reviewed | |
| Settings: sync filters | `ui/screens/settings/components/SyncFiltersModal.kt` | none | not reviewed | |
| Settings: system combo capture | `ui/screens/settings/components/SystemComboCaptureModal.kt` | none | not reviewed | |
| Settings: variant picker | `ui/screens/settings/components/VariantPickerModal.kt` | none | not reviewed | |
| Settings: IGDB credentials | `ui/screens/settings/sections/IgdbCredentialModal.kt` | none | not reviewed | |
| Settings: RA web API key | `ui/screens/settings/sections/RAWebApiKeyModal.kt` | none | not reviewed | |
| Settings: scan for games | `ui/screens/settings/sections/ScanForGamesModal.kt` | none | not reviewed | |
| Settings: storage confirm prompts | `ui/screens/settings/SettingsScreen.kt`, `ui/primitives/HoldConfirmModal.kt` | `content-storage.md` (Confirm prompts) | rebuild | part rebuilt, Storage and stats cycle: Reset Library and platform purge hold to confirm, housekeeping clears lose the red; prompt copy as shipped |

## In game

Hosted by `libretro/LibretroActivity.kt` (`InGameOverlay`) unless a host is named.

| View | Entry point | Rules in | Plan | State |
|---|---|---|---|---|
| In-game menu | `libretro/ui/InGameMenu.kt` | `content-in-game-and-l3-menus.md` (In-game menu) | rebuild | rebuilt to `boards/InGameMenuWide.dc.html`, in-game cycle: 372 panel, 196 labelled rail, chevrons, Speedrun toggle, Reset and Quit under a rule, live scrim; most row facts owed for want of data; not yet on a device |
| In-game settings (Video, Controls, Core options) | `libretro/ui/InGameSettingsScreen.kt` | `content-in-game-and-l3-menus.md`, `content-settings.md` (Row set) | rebuild | rebuilt to `boards/InGameSettingsWide.dc.html`, in-game cycle: focusable hug-width tab strip with a back arrow, pill or list enums on all three tabs through the in-game list, stepper, ruled headers; not yet on a device |
| In-game shader chain | `libretro/ui/InGameShaderChainScreen.kt` | `content-custom-shaders.md` | rebuild | rebuilt, Custom Shaders cycle: hosts the shared manager on the overlay panel with the shared chain input handler; not compiled, not yet in a running game |
| In-game frame picker | `libretro/ui/InGameFrameScreen.kt` | none | not reviewed | restyled, in-game cycle: overlay panels and type steps |
| In-game state manager | `libretro/ui/InGameStateManager.kt` | none | not reviewed | restyled, in-game cycle: Load, Save and Delete as a focusable button row; cards, preview and carousel on type steps and colour roles |
| In-game achievements | `libretro/ui/InGameAchievements.kt` | none | not reviewed | header restyled, in-game cycle; the list is the shared `AchievementList` |
| In-game documents (manual and guide reader) | `libretro/ui/InGameDocuments.kt` (state holder; the composable that draws it is not traced) | none | not reviewed | |
| In-game netplay section | `libretro/ui/InGameNetplaySection.kt` | none | not reviewed | restyled, in-game cycle: action rows on `OptionItem`, header and peer card on type steps |
| Disc menu | `libretro/ui/InGameMenu.kt` (`DiscMenu`) | none | not reviewed | restyled, in-game cycle: list modal on `Modal` and `OptionItem` |
| Cheats (Cheats and Discover tabs, dialogs) | `libretro/ui/cheats/CheatsScreen.kt` | none | not reviewed | part restyled, in-game cycle: version picker on `Modal`, type steps and colour roles, Reset as a header button; layout as shipped |
| Quick load history strip | `libretro/ui/QuickLoadHistoryStrip.kt` | `content-in-game-and-l3-menus.md` (Quick load keeps its history button) | rebuild | restyled, in-game cycle: captions on the type steps |
| Netplay overlays, prompts and pickers | `libretro/ui/NetplayOverlays.kt` | none | not reviewed | restyled, in-game cycle: prompts and pickers on `Modal`, HUD text at the Caption step |
| Speedrun panel | `libretro/ui/SpeedrunPanel.kt` | none | not reviewed | restyled, in-game cycle: overlay panel, type steps, timer in the fact face with tabular figures |
| Auto restore prompt | `libretro/ui/AutoRestorePrompt.kt` | none | not reviewed | restyled, in-game cycle: same choices, order, default and timeout on `Modal` |
| Game arrival | `libretro/ui/GameArrival.kt` | `motion.md` (Launch) | rebuild | |
| RetroAchievements connection status | `libretro/ui/RAConnectionStatus.kt` | none | not reviewed | |
| Save written indicator | `libretro/ui/SaveWrittenIndicator.kt` | `notices-icons-packs.md` (Save status) | rebuild | |
| In-game status HUD | `ui/components/InGameStatusHud.kt` | none | not reviewed | restyled, in-game cycle: Caption step and text roles |
| In-game notices, achievement notices | `ui/notification/InGameNoticeHost.kt` for the band; `libretro/ui/RAConnectionStatus.kt` (`RANoticeStack`) for the connection banner and the unlock at top centre | `notices-icons-packs.md` (RetroAchievements notices) | rebuild | rebuilt, Downloads and notices cycle: the unlock left the band for the banner's form; not yet on a device |
| On-screen touch controls | `libretro/touch/OnScreenControls.kt` | none | not reviewed | |
| Touch layout editor, in game | `libretro/touch/TouchLayoutEditor.kt` | `screens-standalone.md` (Touch layout editor) | restyle | toolbar on the overlay panel and labels at the Caption step, in-game cycle; the four fixes owed |
| Launch cover over an external emulator | `ui/notification/LaunchCoverWindow.kt` | none | not reviewed | |
| Stream controls card | `ui/screens/stream/StreamPlayerOverlay.kt` (host `ui/screens/stream/StreamPlayerActivity.kt`) | `screens-standalone.md` (Streaming) | restyle | Save and Exit lost its red, smaller screens cycle; the card as shipped |

## Dual-screen

The presentation surface is `ui/dualscreen/PresentationSlotContent.kt`, hosted by `ArgosyActivity.kt`, `hardware/SecondaryHomeActivity.kt` and `hardware/AppScreenActivity.kt`. Each row below is one `PresentationSlot` case or a dual-screen-only view.

| View | Entry point | Rules in | Plan | State |
|---|---|---|---|---|
| Presentation frame, hints edge and fallback | `ui/dualscreen/PresentationSlotContent.kt` | `dual-screen.md` (Showcase: hints on the presentation edge) | rebuild | type on the named steps, dual-screen cycle; frame, hints edge and fallback as shipped |
| Game showcase (Cinematic, Logo Only) | `ui/dualscreen/GameShowcase.kt` (host `ui/dualscreen/CompanionDetailScreen.kt`) | `dual-screen.md` (Showcase) | rebuild | restyled, dual-screen cycle: structure kept, type on the named steps, small cover beside the title on a narrow screen; not on a device |
| Game showcase, Journal layout | `ui/dualscreen/GameShowcase.kt` | `dual-screen.md` (Showcase: DROPPED) | delete | deleted, dual-screen cycle; a stored Journal choice reads as Cinematic |
| Platform showcase and cover collage | `ui/dualscreen/PlatformShowcase.kt` | `dual-screen.md` (What ships today; no ruling of its own) | restyle | type on the named steps, dual-screen cycle; layout as shipped |
| Home layout preview slot | `ui/components/HomeLayoutPreview.kt` | none | not reviewed | |
| Setup slot | `ui/screens/setup/components/SetupCompanion.kt` | `dual-screen.md` (listed as shipped) | restyle | type on the named steps, dual-screen cycle; layout as shipped |
| Play Time slots (PlayTime, PlayTimeline, PlayShare, Breakdown) | `ui/dualscreen/PresentationSlotContent.kt` | `dual-screen.md` (listed as shipped) | restyle | type on the named steps, dual-screen cycle; layout as shipped |
| Storage slot (Breakdown) | `ui/dualscreen/PresentationSlotContent.kt` (`BreakdownSlot`) | `dual-screen.md` (listed as shipped) | restyle | type on the named steps, dual-screen cycle; layout as shipped |
| Saves slot | `ui/dualscreen/SaveGameSlot.kt` | `dual-screen.md` (listed as shipped) | restyle | type on the named steps, panels on the glass fill, accent from the theme, dual-screen cycle |
| Media playback slot | `ui/dualscreen/media/CompanionMediaPanel.kt` | none | not reviewed | type on the named steps, dual-screen cycle; layout as shipped |
| Search slot | `ui/screens/search/SearchPresentation.kt` | `dual-screen.md` (listed as shipped) | restyle | type on the named steps, smaller screens cycle; layout as shipped |
| Library cover wall slot | `ui/screens/buildinglibrary/BuildingLibraryScreen.kt` (`LibraryCoverWall`) | none | not reviewed | |
| Quick menu slot | `ui/quickmenu/QuickMenuPresentation.kt` | `dual-screen.md` (listed as shipped) | restyle | |
| Now Playing stage slot | `ui/screens/nowplaying/NowPlayingStage.kt` | `dual-screen.md` (listed as shipped) | restyle | |
| Music showcase slot | `ui/screens/music/MusicShowcase.kt` | `dual-screen.md` (listed as shipped) | restyle | |
| Navigation menu on the presentation screen | `ui/components/MainDrawerPresentation.kt` | `dual-screen.md` (Views that stay as shipped) | restyle | restyled, nav drawer cycle |
| App dock | `ui/components/LauncherDock.kt` | `dual-screen.md` (Views that stay as shipped) | restyle | colours and the display picker's type off Material in `HomeAppBar.kt`, dual-screen cycle; frosted bar and ring focus as shipped |
| Grid editor chrome on the other screen | `ui/dualscreen/GridEditorPresentation.kt` | `dual-screen.md` (Grid editor on two screens) | rebuild | restyled, custom grid cycle: arrangement unchanged, picker is an `Overlay` takeover |
| In-game dashboard | `ui/dualscreen/dashboard/InGameDashboard.kt` | `dual-screen.md` (In-game dashboard) | rebuild | restyled, dual-screen cycle: structure kept, touch only, rail and cards on the glass fill, tinted selected section, type on the named steps, Device section added (`DashboardDevice.kt`); not on a device |
| Two-screen game's second screen | `libretro/SecondScreenPresentation.kt` | `dual-screen.md` (Views that stay as shipped) | restyle | |
| Display badge overlay | `hardware/DisplayBadgeOverlay.kt` | none | not reviewed | |

## Setup and system

| View | Entry point | Rules in | Plan | State |
|---|---|---|---|---|
| Setup and first run (route `first_run`) | `ui/screens/setup/SetupScreen.kt` | `screens-standalone.md` (Setup) | restyle | restyled, smaller screens cycle: type on the named steps, choice rows and step cards on the row frame, layout and steps as shipped; the device check of fill focus owed; not compiled |
| File browser | `ui/filebrowser/FileBrowserScreen.kt` | `screens-standalone.md` (File browser) | not reviewed | System picker row and the File picker setting built, Nova-verified |
| Status bar items | `ui/components/SystemStatusBar.kt` | none | not reviewed | |
| Lock screen art | `data/wallpaper/LockScreenWallpaperService.kt` | `screens-standalone.md` (Lock screen) | rebuild | in-game state built, Nova-verified at 4:3; Still Mosaic, Moving Mosaic, Game Hall and the setting built; badges Nova-verified at 4:3; a 16:9 check owed |

## Other

| View | Entry point | Rules in | Plan | State |
|---|---|---|---|---|
| Manage Pins (route `manage_pins`, no caller) | `ui/screens/settings/ManagePinsScreen.kt` | `screens-standalone.md` (Manage Pins: DROPPED) | delete | deleted, smaller screens cycle: route and screen removed, the two files are empty |

## Not found in code

- The Storage presentation view as its own composable. The only candidate is the generic `Breakdown` slot in `ui/dualscreen/PresentationSlotContent.kt`.
- The composer scraper. `coverage.md` says it is a background service, not a screen, and it has no view.
- A "Steam & PC" storage screen. `content-storage.md` has that section and `SettingsSection` has no storage value for it. `STEAM_SETTINGS` is the nearest.
- A Library sync or Save sync entry in the quick panel. `structure.md` proposes moving that state there. Today both are routes.
