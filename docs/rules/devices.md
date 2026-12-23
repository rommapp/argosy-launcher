# Devices

Before building anything that touches Android itself, answer two questions. How much access does the
device give us? Is Argosy the home app?

## How much access

| Level | Devices | What Argosy can do |
|---|---|---|
| Standard | Phones, tablets, most TV boxes | Storage permission and whatever Android lets the player grant. Android/data may be blocked. |
| App data | Some devices without root | Reach other apps' folders in Android/data, through the Unicode path or Shizuku. Good for saves, but no control over the system. |
| Root | Rooted devices, and handhelds that can run commands as root, such as AYN, Retroid and Ayaneo | The full console experience. |

1. Read the access Argosy has already found. `DeviceAccess.state` has the level and whether Argosy is
   the home app, and tells a screen when either changes. Code that only runs a command asks
   `RootShell`. A feature never looks for root itself.
2. Never guess from the brand or model. A device without `su` can still have root.
3. With root, use root first. Don't show a permission prompt or ask for accessibility access for
   something root can already do.
4. Console features can need root. Don't weaken them so they fit a standard device.
5. Launching games, browsing the library and syncing any saves we can reach have to work everywhere.
6. Hide what the device can't give us permission for. The exception is when the player needs to know
   why something doesn't work, such as an emulator whose saves can't sync without Android/data. Use
   the access messages the app already has.
7. Access can be lost while Argosy is running. Handle that without losing data.
8. Say which level a feature was tested on.

## Home app or not

9. Check with `SecondaryHomeComponent.isDefaultHome` when it matters. The player can change it at any
   time.
10. Anything that takes over part of the device needs Argosy to be the home app: lock screen art, the
    system keyboard, and holding Home for the game switcher.
11. When Argosy isn't the home app, it behaves like any other app. It lets go of the second screen
    when it's closed, and leaves the buttons and lock screen alone.
12. When Argosy stops being the home app, it undoes what it took over.
13. Access and home app are separate checks. Holding Home inside another emulator needs both.

## Vendor tools

14. Leave the AYN and Retroid assistant alone. Argosy doesn't blank screens, lock input to one screen
    or block the buttons the assistant uses.
15. Compare Home buttons through `HomeKeys`. Handhelds send different key codes for Home.
