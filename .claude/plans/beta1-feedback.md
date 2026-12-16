# v3.6.0-beta.1 feedback fix list

Pooled from the Discord channel on 2026-12-12. Most testers like the redesign. The complaints group into four fixes, one save-zone investigation, and a few replies.

## 1. Scale: larger text without breaking the layout

Reports: Fishy ("even Large is too small, feels like desktop scaling"), Xefir (Thor), soul_dialect, kergoth. Against them, Corrrvo likes Thor as is and little buster runs Compact on Nova. So the defaults stay where they are, and Large has to reach much further.

What the code does today:
- `canvasPxPerUnit` (`ui/theme/CanvasScale.kt:25`) scales the whole canvas. The steps come from tokens.json:471 as 0.9, 1.0 and 1.15. Large is only 15% bigger, and because it enlarges layout as well as type, each screen fits less content.
- `ProvideCanvasScale` (`ui/theme/CanvasScaleLocals.kt:68`) pins `fontScale = 1f`. Android's system font size setting does nothing in Argosy.

Theme > Fonts already scales text alone, 50 to 150 percent per slot (`DisplaySettingsDelegate.setFontScale`). Text alone reads only a little bigger, because fixed-width slots truncate the extra size.

Decided 2026-12-12: raise the canvas step for Large (about 1.4) and fix the layouts that break at that width. Device audit at canvas 1.4, run through a temporary `debug.argosy.canvas` probe in `CanvasScaleLocals.kt` (remove before commit), on Nova 4:3 and Thor's bottom screen:

Rulings:
- Game Details Overview (owner, 2026-12-12): the cover shrinks to a minimum first so the info column keeps a minimum width. Below a width, Favorite and Options go icon-only. The title wraps to three lines and never cuts off mid-line. The platform line drops year and genre before it cuts off the platform name.
- Library games list (owner, 2026-12-12): the date column drops first. The preview pane hides next, once the list drops below a minimum width. Cover and percent stay, and the title keeps a minimum width and wraps to two lines before it cuts off.
- Home Columns (owner, 2026-12-12): the focused column fits its content into its real height, filling from the bottom. The play graph drops first, then the "last played" line, before the title is squeezed. The title gets at most two lines. The status pill drops the track name before anything else.
- Carousel platform tabs (owner, 2026-12-12): the tab row ends where the status pill begins. The row scrolls to keep the current platform in view, and the current platform takes the selected-tab style (filled pill, primary text) over secondary-text neighbours.
- Quick menu tabs (owner, 2026-12-12): when the labels don't fit, the tabs go icon-only and the selected tab keeps its label.
- Nav drawer (owner, 2026-12-12): its width is capped as a share of the screen.
- Achievements rows (owner, 2026-12-12): the date moves under the description when the row is narrow.
- Music side cards (owner, 2026-12-12): one line with an ellipsis, never a mid-word break.
- Check-In friend card (owner, 2026-12-12): the met-count line takes the card's full width.
- Presentation screen (owner, 2026-12-12): follows UI Scale like the control screen. The showcase grows with the scale instead of fitting to its frame.
- Large step (owner, 2026-12-12): 1.4. Compact stays 0.9 and Default 1.0.

Breaks, needs work:
- Game Details Overview header (Nova): the title cuts off mid-line ("Super Ma… / Bros. 3"), the platform line cuts off, Favorite and Options shrink to "F…" and "O…", and the cover keeps its full width.
- Library games list (Nova): the title column collapses to ".." between the cover, the date and percent columns, and the preview pane.
- Home Columns (Nova): the title runs off the bottom edge, the "last 14 weeks" label overlaps its bars, and the status pill clips the track name.
- Carousel (Nova): the platform tabs run under the status pill, hiding the current platform. This is likely Diego's report and probably shows at the default scale too.
- Quick menu (L3): the six tab labels cut off ("Sear…", "Rand…").
- Nav drawer: it grows to nearly the full screen width.
- Game Details Achievements: the fixed date column squeezes titles ("Little Dude, Big …").
- Music side cards (Thor bottom): names break mid-word ("Unkn / own …").
- Check-In friend card: "Met 78 times…" cuts off inside a mostly empty card.

Holds at 1.4: Library platform grid (drops to two columns), Collections, Social feed, Downloads, Library Sync, Save Sync, Apps, Resume, every Settings page tried (enum rows stack under their label), Options, quick panel, Game Details Screenshots, Reviews and Related, and the Custom Grid (cards drop their last info lines).

Doesn't follow UI Scale: Thor's top presentation screen (Showcase) renders the same at every probe value.

Not yet checked at 1.4: the in-game menu, Friends peek, game search, Edit Home, Play Time, Storage.

## 2. Text over cover art (fixed in 040812e3c, beta 2)

Reports: Corrrvo (Columns titles), soul_dialect (Columns text), Diego (carousel platform name doesn't stand out), kergoth (Home info line: "PS3 / 2012"). Owner note: accent text on the grey blurred shadow is still hard to read over covers.

- The Columns kicker (`ui/screens/home/columns/ColumnsStrip.kt:478`) draws the accented name in `accentInk`. Its shadow is `surfaceBase` at 0.9 alpha with a 6dp blur (tokens.json:1082-1083). The blur is grey and soft, so a mid-tone cover shows through behind saturated text.
- The same recipe is in `MediaShowsColumns.kt:142`. Check the carousel platform label and the Home info line for their own copies before fixing just one.
- Fix direction: one shared "text on art" treatment used by every site. A tight dark halo plus a wider scrim, or a lightened accent variant just for over-art text. Check it against light, dark and saturated covers. Carousel: the focused platform name needs a weight or size step above its neighbours.

## 3. "New" badge too small (fixed in 040812e3c, beta 2)

Reports: Diego (too small even at Large), little buster (couldn't find how to turn it off; it's under Settings > Interface > Home Screen).
- `ui/components/NewBadge.kt`. It should size with the type scale from item 1 and get a minimum height.

## 4. Artwork picker opens behind the window (fixed)

Report: Diego. Changing a game's cover, background or logo through the file explorer opens the explorer behind the main window, where it can't be reached.
- Cause: modals draw in the overlay portal above screen content, and `FileBrowserScreen` drew inline, so any browser opened from a modal sat under it. The per-game save path browser had the same fault. `FileBrowserScreen` now draws through `InOverlayPortal` inside its own `OverlayGlassHost`. Nova-proven.
- Found alongside: the art browser opened on the cached cover inside Argosy's private storage, and going up from there reached "Cannot access directory". `browserStartCandidates` now skips a start path outside every storage volume.

## 5. Save sync stopped (save zone, investigate only)

Report: MOUL. Pokedaisy saves stopped syncing. RomM sees play activity but gets no save updates, even for new games. Later: "save sync not having access to some save locations in the beta".
- Needs MOUL's device, emulator, and a log or the Save Sync screen's status. Suspects: the empty-save change (#697), and FAL access to Android/data on their device. Don't change anything without live proof.

## 6. Social feed repeats the event kind (fixed)

A First Play card read "First Play" above the title and again below it. `postLines` in `SocialParts.kt` now leaves out the fact line when the description repeats the kicker (First Play, Completed, Mastered, Added, Favorite).

## 7. Apps list flickers on every d-pad move (fixed)

Report: kergoth ("every time I use the dpad to move, it flickers the android apps list"). `AppIconData` had a Coil fetcher but no Keyer, so Coil never memory-cached app icons. Each d-pad move scrolls the grid to centre focus, icons re-entering composition refetched from PackageManager, and `SubcomposeAsyncImage` drew nothing until they arrived. `AppIconKeyer` (`ui/coil/AppIconFetcher.kt`) keys icons by package, selected icon pack and a counter that increments on every package change (`IconPackRepository.iconCacheKey`).

## 8. Beta 2 feedback (2026-12-12)

- Built. Owner: a setting to choose between Argosy's file browser and the system picker.
- Fixed. Fishy: R2/L2 no longer jump sections in Settings (`input.md`, "Quick Navigation mode").
- Fixed. Fishy: game details crops every cover to a 2:3 poster, square GBA covers included.
- Fixed. TeoR (Thor): the Apps list still flickers after item 7's icon cache. The tiles used `animateItem()` with its default fades. Centring the focused app ends in a jump that resets Compose's item animator, so every tile faded in again on each d-pad move. A grid that fits its screen never scrolls, which hid it on the Nova. The fades are off in `AppsScreen.kt`. Thor-proven by recording the same moves before and after.
- Built. Fishy, GusLanzetta: want a button on the custom grid that opens game details instead of launching. Y does by default now (`input.md`, "Game buttons").

## Proven by testers

- Retroid Pocket Duo: double-press Home opens the Duo panel, inside Argosy and in launched emulators (soul_dialect).
