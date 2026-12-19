# DISC BOX

**Xbox 360 Discord Rich Presence for Android.**

Disc Box connects to an Xbox 360 over a local network, detects the currently running game and automatically displays it as Discord Rich Presence, including game artwork.
## Screenshots

### Main Interface

![DISC BOX Home](disc-box-home.webp)

### Discord Rich Presence

![Discord Rich Presence](discord-presence.webp)

---

## Features

- Automatic Xbox 360 game detection over the local network.
- Automatic Discord Rich Presence updates.
- Game identification using Title IDs.
- Game artwork matching.
- Local database containing thousands of game titles.
- Modern Android interface with connection and activity monitoring.
- No Xbox session token or Xbox account authentication required.

## How It Works

Disc Box communicates with the Xbox 360 over the local network using NOVA.

The detected game is identified through its Title ID and matched against the local game database. The app then updates Discord activity through the Discord Social SDK.

## Requirements

- Android 8.0 (API 26) or newer.
- Xbox 360 and Android device connected to the same local network.
- Discord account and Discord application.
- Authorized Discord Social SDK for Android (private dependency).

## Technology

- Java and C++
- Android SDK and Android NDK
- CMake
- Discord Social SDK
- NOVA
- JSON game database

## Building

The Discord Social SDK for Android is a private dependency and is not included in this repository.

To configure the project:

1. Obtain the Discord Social SDK through an authorized distribution channel.
2. Place `discord_partner_sdk.aar` inside `app/libs/`.
3. Configure the SDK's native Prefab/CMake package as required by its distribution.
4. Build the debug APK using a compatible Android build environment:

```bash
gradle --no-daemon :app:assembleDebug
```

The SDK must be obtained separately. This repository does not redistribute it.

## Project Status

Disc Box is under active development. Xbox connectivity, automatic game detection and Discord Rich Presence are implemented. The Android interface and game artwork system are being refined and tested.

## License

No license has been specified. All rights reserved by the project author unless otherwise stated.
