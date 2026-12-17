![Glide](docs/glide.svg)

# Glide

[Website](https://glide.slpixe.com/) · [Downloads](https://github.com/slpixe/glide/releases) · [Gesture guide](https://glide.slpixe.com/#gestures)

**Turn your Android phone into a trackpad over Bluetooth or Wi-Fi.** Point, click and scroll on the black screen. Swipe with three fingers to switch computers.

## Download Glide 1.11.1

| Download | Requirements | When to install |
| --- | --- | --- |
| [Glide for Android · APK](https://github.com/slpixe/glide/releases/download/v1.11.1/Glide-1.11.1.apk) | Android 15 or newer | Install on your phone for either connection type. |
| [Glide Receiver 1.11.0 · Mac ZIP](https://github.com/slpixe/glide/releases/download/v1.11.0/Glide-Receiver-1.11.0-arm64.zip) | Apple silicon, macOS 15 or newer | Install once on each Mac you control over Wi-Fi or Tailscale. |

Bluetooth works directly with computers that accept a Bluetooth mouse. You can keep a Bluetooth slot and a Wi-Fi slot for the same Mac. Only the selected slot receives input.

See the [release notes and SHA-256 checksums](https://github.com/slpixe/glide/releases/tag/v1.11.1). The Mac receiver is ad-hoc signed and has no Apple notarisation. See the [Mac installation guide](macos/README.md) before opening it.

**Upgrading from 1.10.2 or later?** Install the APK over Glide to keep your slots and preferences. Versions up to 1.10.1 use a different application ID. If you have one of those versions, disconnect it, then set up your devices in the new app before removing the old one.

## In this repository

| Component | Location | What it does |
| --- | --- | --- |
| Glide for Android | [android/](android) | Native Kotlin app for Android 15+. Choose Bluetooth HID, Wi-Fi or Tailscale for each slot. |
| Glide Receiver | [macos/](macos) | Optional Apple silicon menu-bar app for Wi-Fi slots |
| Wire format and tests | [protocol/](protocol) | Pairing, authentication and mouse reports shared between platforms |
| Website | [website/](website) | Static site, independent of the phone and receiver builds |

## Wi-Fi setup

1. Install Glide on your phone. Unzip the receiver on your Mac and move **Glide Receiver.app** into your Applications folder.
2. Open [Glide Receiver](macos/README.md) on each Mac. Allow Accessibility for pointer control and Local Network access. For direct Wi-Fi, use the same private IPv4 subnet. For different networks, connect both devices to your tailnet and enable **Allow Tailscale connections** in Glide Receiver.
3. Choose **Pair phone** on one Mac, then **Settings → Add slot → Assign → Wi-Fi Mac** on your phone. Select the receiver ID for direct Wi-Fi, or enter the Wi-Fi or Tailscale IP shown on the Mac. Tailscale uses manual addresses. No SSH or changes to your router are needed.
4. Compare all eight digits on both screens. Only if they match, tap **Codes match** on Android and **Allow phone** on the Mac. Repeat for each Mac.
5. Use **Order & colour** to put Wi-Fi slots together for a single-swipe switch. Your existing Bluetooth slots stay available. To put a different connection in an existing slot, choose **Reassign** instead.

Wi-Fi uses the same gestures, speeds, colours and connection buzzes. It makes a fresh authenticated connection when you switch. No network request is needed for a Bluetooth slot. A Mac keeps one paired phone at a time. A slot remembers its route, and Glide does not automatically fall back from one route to another.

## Bluetooth setup

1. [Download the APK](https://github.com/slpixe/glide/releases/latest) or [build Glide](#build) and install it on your phone. For Android 9–14, use [Glide 1.9.1](https://github.com/slpixe/glide/releases/tag/v1.9.1).
2. Turn on Bluetooth, open Glide and allow Nearby devices if prompted.
3. Tap an empty slot and choose **Assign**. Select your computer if it appears in the paired list.
4. For a new computer, tap **Pair a new device**. On the computer, open Bluetooth settings and select the phone. Check the pairing codes on both screens, then refresh the paired list in Glide and select the computer.
5. Tap **Done**. Slide one finger across the black screen to move the pointer.

Bluetooth slots need a phone that supports the Bluetooth HID Device profile. Android version alone cannot guarantee support. Tested with Android 16 and two Apple silicon Macs.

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
| Hold three fingers, or tap the top-right dots | Open Settings |

## Browser navigation

Two-finger navigation is on by default. Swipe decisively sideways and lift both fingers. Each gesture sends a single mouse button press and release. Turn the setting off to restore horizontal scrolling. Some computers cache the old three-button mouse layout. If navigation fails after upgrading, remove the Bluetooth pairing at both ends and pair again. Browser support varies.

## App orientation

Open **Settings → App orientation**. **System** follows Android’s rotation setting. For landscape with rotation lock on, choose **90°** with the top of the phone on your left or **270°** with it on your right. **0°** is upright and **180°** is upside down. The angle applies immediately to Settings and the trackpad, across all slots.

## Switching computers

Assign each computer to a slot. Settings shows an icon and the connection type under each device name. Only the active slot says **Connected**. Its icon, slot letter and name appear above the top-right dots. **A** buzzes once, **B** twice, and so on.

- **Order & colour** changes the swipe order and each device’s accent. The colour and speeds follow the device. The letter and buzz count follow its position.
- **Sync speeds across devices** starts with the selected device’s pointer and scroll speeds. Switch it off to restore the individual settings.
- **Reconnect after a drop** retries a lost connection while Glide is open. Retry delays are 1, 4 and 10 seconds. A Wi-Fi retry may take additional time to discover a changed address. Switching slots, starting pairing, leaving Glide or turning the option off stops retries. Manual disconnects stay disconnected.
- For a Tailscale slot, check that both devices are connected to Tailscale and Glide Receiver is running after a Mac restart. Choose **Connect** on the existing slot to resume.
- **Disconnect** keeps the pairing and slot. **Remove** deletes the slot from Glide and leaves any Bluetooth pairing in Android. Removing a Wi-Fi slot erases the local credential. Choose **Forget phone** on the Mac to revoke it there too.

## Privacy and power

Glide stores slots, device names or Bluetooth addresses, last working Wi-Fi addresses and preferences in app-private storage. Pairing secrets are encrypted with an Android Keystore key. The app sends mouse reports only to the selected computer. No account or analytics service is used.

Glide uses network permissions for local discovery and TLS connections over your network or an existing Tailscale tunnel. Android may ask for local network access when you choose Wi-Fi. Bluetooth slots work offline. See [the protocol](protocol/README.md) for how pairing works and its limitations.

Bluetooth pairing can make the phone discoverable for up to two minutes. Only confirm a pairing you recognise. Keep Glide in the foreground while using it. The idle fade hides the border, device label and corner dots but leaves the touchscreen awake. Leave the app to let the phone sleep.

## Build

The repository-level command builds Android only. The [Mac receiver](macos/README.md) and [website](website/README.md) have independent build instructions.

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

- The report count includes movement and scroll packets accepted by Android Bluetooth or queued to the active Wi-Fi session. Peak rate is the busiest complete one-second interval. A fast move can generate several packets.
- Timing runs from the Android move timestamp to the first successful Bluetooth submission or Wi-Fi enqueue for that move. The median and 95th percentile exclude network or radio delivery, computer and display delay.
- For battery comparisons, unplug first and stay unplugged. Compare runs of at least 10 minutes at the same brightness and usage. The charge counter covers the whole phone, including other apps. Some phones do not expose it.

## Troubleshooting

For Wi-Fi issues, see [receiver troubleshooting](macos/README.md#troubleshooting). For Bluetooth, if the pointer does not move, check that the phone is unlocked, Glide is visible and the slot says **Connected**. Close other Bluetooth mouse apps. Tap the slot and choose **Connect**. If the computer previously paired with the phone for another purpose, try pairing again from Glide.

For a bug report, include the Android version, computer OS and steps to reproduce. Redact device names, IP and Bluetooth addresses, receiver IDs and pairing codes from screenshots or logs.

## Website

The [static site](website) builds independently with Node.js. See the [site build and release instructions](website/README.md).

## Maintainer

Slpixe · [GitHub](https://github.com/slpixe)

## Licence

[MIT](LICENSE) · Copyright 2026 slpixe
