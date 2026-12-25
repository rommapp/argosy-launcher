# Argosy Launcher

[![Build](https://github.com/rommapp/argosy-launcher/actions/workflows/build.yml/badge.svg)](https://github.com/rommapp/argosy-launcher/actions/workflows/build.yml)
[![Latest Release](https://img.shields.io/github/v/release/rommapp/argosy-launcher)](https://github.com/rommapp/argosy-launcher/releases/latest)
[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](https://www.gnu.org/licenses/gpl-3.0)
[![Android](https://img.shields.io/badge/Android-8.0+-green.svg)](https://developer.android.com/about/versions/oreo)

**A game launcher for Android handhelds and TVs, made for controllers and built around [RomM](https://github.com/rommapp/romm).**

Browse your RomM library, download what you want to play, and pick up where you left off on another device. Play in the built-in emulator or in the emulator apps you already have.

**[Read the Wiki](https://github.com/rommapp/argosy-launcher/wiki)** for setup guides, emulator help and troubleshooting.

![Home screen with Super Mario World selected](https://raw.githubusercontent.com/wiki/rommapp/argosy-launcher/images/home.jpg)

## What it does

### Your RomM library

Argosy syncs your games from your own RomM server, with covers, descriptions and collections. Games and BIOS files download when you need them. No server? [RomM-less mode](https://github.com/rommapp/argosy-launcher/wiki/RomM-less-Mode) (experimental) uses the games already on your device.

![Nintendo 64 library with Super Mario 64 selected](https://raw.githubusercontent.com/wiki/rommapp/argosy-launcher/images/library.jpg)

### Game pages

Everything about a game is on one page: play time, achievements, screenshots, manuals and reviews. You can see which days you played, and how your time compares with your friends'.

| Overview | Play Time |
|---|---|
| ![Game page for Tony Hawk's Pro Skater 2](https://raw.githubusercontent.com/wiki/rommapp/argosy-launcher/images/game.jpg) | ![Play time calendar for Tony Hawk's Pro Skater 2](https://raw.githubusercontent.com/wiki/rommapp/argosy-launcher/images/playtime.jpg) |

### Save sync

When you stop playing, your save goes to your RomM server. Start the game on another device and it's already there. The Save Manager lists your saves for each game, so you can go back to an older one. How well this works depends on the emulator. See [Save Sync](https://github.com/rommapp/argosy-launcher/wiki/Save-Sync).

![Save Manager for Super Mario World](https://raw.githubusercontent.com/wiki/rommapp/argosy-launcher/images/saves.jpg)

### Built-in emulator

You can play most retro systems without installing another emulator. The first time you start a game, Argosy downloads what it needs. It has save states, rewind, cheats, shaders, a speedrun timer and RetroAchievements.

Prefer your own emulators? Argosy works with more than 70, including RetroArch, Dolphin, DuckStation and Eden.

![In-game menu over Super Mario World](https://raw.githubusercontent.com/wiki/rommapp/argosy-launcher/images/ingame.jpg)

### Netplay (experimental)

Open a room from a game in the built-in emulator and let friends join. Up to 4 people can play on arcade and TurboGrafx-16 games, 2 on the other supported systems, and up to 8 can watch. See [Netplay](https://github.com/rommapp/argosy-launcher/wiki/Netplay).

![Choosing who can join a netplay room](https://raw.githubusercontent.com/wiki/rommapp/argosy-launcher/images/netplay.jpg)

### Make it yours

Pick a home screen layout or build your own. You can change the colors, fonts, icons and box art, and decide what each button does.

![Theme settings](https://raw.githubusercontent.com/wiki/rommapp/argosy-launcher/images/settings.jpg)

### And more

- Two-screen handhelds show game details on the second screen, and a dashboard while you play
- Films and shows from [Jellyfin](https://github.com/rommapp/argosy-launcher/wiki/Media), next to your games
- [Music](https://github.com/rommapp/argosy-launcher/wiki/Music) from Navidrome, Jellyfin and RomM soundtracks
- [Steam games](https://github.com/rommapp/argosy-launcher/wiki/Steam-Integration) and Android games in the same library

## Getting started

1. Download the latest APK from [Releases](https://github.com/rommapp/argosy-launcher/releases/latest). If you're not sure which one, take `argosy-vX.Y.Z.apk`.
2. Install it, open Argosy and follow the setup.
3. Connect your RomM server, or skip it and use the games on your device.

Argosy can update itself after that. The [installation guide](https://github.com/rommapp/argosy-launcher/wiki/Installation) has the details.

## Requirements

- Android 8.0 or newer. 11.0 or newer is recommended.
- A gamepad or a device with buttons. Touch works too.
- A [RomM](https://github.com/rommapp/romm) server for library sync, downloads and save sync.

## Help and contributing

- [Report a bug or request a feature](https://github.com/rommapp/argosy-launcher/issues)
- [Ask on Discord](https://discord.gg/P5HtHnhUDH)
- [Contributing guide](CONTRIBUTING.md)

Beta versions are on the [Releases](https://github.com/rommapp/argosy-launcher/releases) page. They can be unstable.

## License

GNU General Public License v3.0. See [LICENSE](LICENSE).
