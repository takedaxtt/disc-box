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

Disc Box communicates with the Xbox 360 over the local network using the NOVA service included with Aurora.

The detected game is identified through its Title ID and matched against the local game database. The app then updates Discord activity through the Discord Social SDK.

## Xbox 360 NOVA Setup

**Important:** DISC BOX currently requires an Xbox 360 running the Aurora dashboard with the NOVA module available and loaded.

NOVA is integrated into Aurora 0.7b and newer versions. It is not the same as the FTP server.

### 1. Check Aurora and NOVA

1. Start the Xbox 360 using the Aurora dashboard.
2. Press `Start` to open Settings.
3. Navigate to `Modules` and select `NOVA`.
4. Press `Load` to load the module.
5. When successfully loaded, the option should change to `Unload`.
6. Enable `Always Load On Boot` if available, so NOVA loads automatically when Aurora starts.

If the option remains `Load`, NOVA may not have loaded correctly. Check the Aurora version and NOVA module installation.

### 2. NOVA Web Server Settings

Make sure the NOVA Web Server is enabled.

Check the actual port, username and password configured on the console.

Common default values are:

| Setting | Default |
|---|---|
| NOVA HTTP port | `9999` |
| Username | `xboxhttp` |
| Password | `xboxhttp` |

These are defaults, not guaranteed values. Your console may use different settings.

**Do not confuse NOVA with FTP.** FTP is a separate service used for file transfers and is not a replacement for the NOVA API.

### 3. Find Your Xbox IP Address

1. Open Aurora.
2. Press the `Back` button.
3. Find the console's local network IP address.
4. Make sure the Android device and Xbox 360 are connected to the same local network.

Example: `192.168.1.50`

Your actual IP address will be different.

### 4. Connect DISC BOX

Open DISC BOX and enter the connection information:

- **IP Address:** Your Xbox 360 local IP.
- **Port:** The configured NOVA HTTP port.
- **Username:** Your NOVA username.
- **Password:** Your NOVA password.

Save the settings and test the connection.

### 5. Troubleshooting

**NOVA shows `N/A` or remains on `Load`:**
- Check whether the console is actually running Aurora.
- Verify that Aurora is version 0.7b or newer.
- Check whether the NOVA module is available and loads successfully.
- Do not assume that an `N/A` field is editable.
- Do not manually enter a port into a field that does not allow editing.

**DISC BOX cannot connect:**
- Verify the Xbox IP address.
- Confirm the NOVA Web Server is enabled.
- Check the configured port, username and password.
- Make sure both devices are on the same local network.
- Confirm that the NOVA service is responding before troubleshooting the app.

**Other dashboards:**

Dashboards without the Aurora NOVA service are not currently supported by the standard DISC BOX connection method.

## Requirements

- Android 8.0 (API 26) or newer.
- Xbox 360 running Aurora with NOVA.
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
