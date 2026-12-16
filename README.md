![Glide](docs/glide.svg)

# Glide

[Website](https://glide.slpixe.com/) · [Downloads](https://github.com/slpixe/glide/releases) · [Gesture guide](https://glide.slpixe.com/#gestures)

**Use your Android phone as a Bluetooth trackpad.** Pair it with your computer, put the phone beside your keyboard and swipe with three fingers to switch computers.

Native Kotlin · Android 15+ · Bluetooth HID Device · No desktop software · No internet permission

<img src="docs/gestures.png" alt="Glide gesture guide" width="232" align="right">

**Upgrading from 1.10.1 or earlier?** Starting with 1.10.2, Glide uses `com.slpixe.glide`. Android installs it alongside the previous app. Disconnect the old app, then assign your paired computers and set your preferences in the new one. You can remove the old app after checking the new setup.

## First connection

1. [Download the APK](https://github.com/slpixe/glide/releases/latest) or [build Glide](#build) and install it on your phone. For Android 9–14, use [Glide 1.9.1](https://github.com/slpixe/glide/releases/tag/v1.9.1).
2. Turn on Bluetooth, open Glide and allow Nearby devices if prompted.
3. Tap an empty slot and choose **Assign**. Select your computer if it appears in the paired list.
4. For a new computer, tap **Pair a new device**. On the computer, open Bluetooth settings and select the phone. Check the pairing codes on both screens, then refresh the paired list in Glide and select the computer.
5. Tap **Done**. Slide one finger across the black screen to move the pointer.

Glide needs a phone that supports the Bluetooth HID Device profile. Android version alone cannot guarantee support. Tested with Android 16 and two Apple silicon Macs.

## Everyday gestures

| Gesture | Action |
| --- | --- |
| Slide one finger | Move the pointer |
| Tap or double tap | Click or double-click |
| Tap, then press and slide | Drag until the last finger lifts |
| During a drag, put another finger down before lifting the first | Continue dragging from the new position without moving the cursor during the handoff |
| Tap with two fingers | Right-click |
| Slide two fingers up or down | Scroll vertically |
| Swipe two fingers left or right, then lift | Back or Forward in apps that support mouse side buttons |
| Tap with three fingers | Middle-click |
| Swipe three fingers right or left | Next or previous assigned device |
| Hold three fingers, or tap the corner dots | Open Settings |

<br clear="right">

## Browser navigation

Two-finger navigation is on by default. Swipe decisively sideways and lift both fingers. Each gesture sends a single mouse button press and release. Turn the setting off to restore horizontal scrolling. Some computers cache the old three-button mouse layout. If navigation fails after upgrading, remove the Bluetooth pairing at both ends and pair again. Browser support varies.

## Switching computers

Assign each computer to a slot. The slot letter and device name appear above the corner dots once Bluetooth confirms the connection. **A** buzzes once, **B** twice, and so on. A saved slot means the device is assigned. Bluetooth cannot tell Glide whether every saved computer is online.

- **Order & colour** changes the swipe order and each device’s accent. The colour and speeds follow the device. The letter and buzz count follow its position.
- **Sync speeds across devices** starts with the selected device’s pointer and scroll speeds. Switch it off to restore the individual settings.
- **Reconnect after a drop** retries a lost Bluetooth connection while Glide is open, after about 1, 5 and 15 seconds. Switching slots, starting pairing, leaving Glide or turning the option off stops retries. Manual disconnects stay disconnected.
- **Disconnect** keeps the pairing and slot. **Remove** deletes the slot from Glide and leaves the Bluetooth pairing in Android.

## Privacy and power

Glide stores assigned Bluetooth addresses and preferences in app-private storage. Device names come from Android’s paired list. The app sends mouse movement, clicks and scrolling to the connected computer. It has no analytics, accounts or internet permission.

Pairing can make the phone discoverable for up to two minutes. Only confirm a pairing you recognise. Keep Glide in the foreground while using it. The idle fade hides the border, device label and corner dots but leaves the touchscreen awake. Leave the app to let the phone sleep.

## Build

Use a trusted Docker engine, OpenSSL and tar on macOS or Linux. The first build downloads the toolchain. Android resource packaging uses Google’s Linux x86-64 AAPT2 and requires amd64 emulation on ARM hosts. Compilation, gesture checks and signing run in network-disabled containers. The Kotlin compiler, JDK and Android SDK stay inside Docker.

```sh
./build.sh
```

The signed app is written to **`build/Glide.apk`**. Copy it to the phone or install it with Android Platform Tools and an authorised USB connection.

```sh
adb -d install -r build/Glide.apk
```

The first build creates a local signing pair in `$XDG_DATA_HOME/glide/signing` (default `~/.local/share/glide/signing`). Set `GLIDE_KEY_DIR` to an absolute path outside the checkout to choose another location. Keep both files backed up privately. The private key is unencrypted. Use the same pair for updates to an existing installation.

## Trackpad test

Choose **Settings → Diagnostics → Start trackpad test**. Move continuously for several seconds, then reopen Settings and scroll to Diagnostics. Leaving the app cancels the test. Results stay in memory only.

- The report count includes movement and scroll packets accepted by Android Bluetooth. Peak rate is the busiest complete one-second interval. A fast move can generate several packets.
- Timing runs from the Android move timestamp to the first successful Bluetooth submission for that move. The median and 95th percentile exclude the radio, computer and display delay.
- For battery comparisons, unplug first and stay unplugged. Compare runs of at least 10 minutes at the same brightness and usage. The charge counter covers the whole phone, including other apps. Some phones do not expose it.

## Troubleshooting

If the pointer does not move, check that the phone is unlocked, Glide is visible and the slot says **Connected**. Close other Bluetooth mouse apps. Tap the slot and choose **Connect**. If the computer previously paired with the phone for another purpose, try pairing again from Glide.

For a bug report, include the Android version, computer OS and steps to reproduce. Redact device names, Bluetooth addresses and pairing codes from screenshots or logs.

## Website

The [static site](website) builds independently with Node.js. See the [preview and release instructions](website/README.md).

## Maintainer

Slpixe · [GitHub](https://github.com/slpixe)

## Licence

[MIT](LICENSE) · Copyright 2026 slpixe
