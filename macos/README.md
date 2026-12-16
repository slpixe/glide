# Glide Receiver for macOS

Glide Receiver is a menu-bar app for **Apple silicon Macs running macOS 15 or newer**. Run it on each Mac you want to control over Wi-Fi or Tailscale. Bluetooth slots work without it.

[Download Glide Receiver 1.11.0 for Mac](https://github.com/slpixe/glide/releases/download/v1.11.0/Glide-Receiver-1.11.0-arm64.zip) · [Download the Android APK](https://github.com/slpixe/glide/releases/download/v1.11.0/Glide-1.11.0.apk)

## Before opening the receiver

The ZIP contains an ad-hoc signed app. It has no Apple Developer ID signature or Apple notarisation, so macOS may prevent it from opening. Compare the ZIP’s SHA-256 with the [release notes](https://github.com/slpixe/glide/releases/tag/v1.11.0). If the values differ, stop and discard the download.

```sh
shasum -a 256 ~/Downloads/Glide-Receiver-1.11.0-arm64.zip
```

Review [Apple’s guidance on opening downloaded apps](https://support.apple.com/en-gb/102445) if you see a warning. You can also [build the receiver from source](#build-and-check).

## Start using it

1. Extract the ZIP and put **Glide Receiver.app** in your user Applications folder (`~/Applications`). Open it from that location. When updating, quit the existing receiver first, then replace the app in the same folder.
2. In the receiver, use **Open settings**. Allow the receiver under **System Settings → Privacy & Security → Accessibility** so it can post mouse events. Allow **Local Network** and, if asked, incoming connections for this app on your trusted LAN. Leave the firewall enabled.
3. Choose **Pair phone** on the Mac. If the devices are on different networks, first enable **Allow Tailscale connections** and connect both devices to the same tailnet. On Android open **Glide → Settings → Add slot → Assign → Wi-Fi Mac**. The receiver ID on the Mac identifies the matching row. If discovery is unavailable, enter its displayed private IPv4 address. For Tailscale enter the **Tailscale** address shown in the receiver. Discovery is local only.
4. Check both screens show the same eight digits. Choose **Codes match** on the phone and **Allow phone** on the Mac. A new pairing replaces any old phone authorised on that Mac.
5. Close the receiver window after pairing. Click the **G** menu-bar icon to show it again, pause or quit. Nothing is installed as a daemon or a login item.

**Pause** stops listening and releases held buttons. **Resume** makes the receiver available again. Use **Forget phone** to revoke the saved credential. If you change your mind during pairing, cancel on the Mac. Closing the pairing window also cancels.

## Build and check

Install Apple Command Line Tools. From the repository root, run the following commands.

```sh
./macos/build.sh
./macos/test.sh
```

The build uses Swift, AppKit, SwiftUI, Network.framework, CryptoKit, Security, Quartz and the system OpenSSL executable to create a local certificate on first use. It has no package dependencies. Outputs are `macos/dist/Glide Receiver.app` and `macos/dist/Glide-Receiver-arm64.zip`. Replacing an ad-hoc build may require reapproving Accessibility.

Tests use Node.js, fresh temporary identities and a loopback-only test listener. Mouse events are inspected in memory without posting them. See [the wire protocol and integration test](../protocol/README.md).

## Troubleshooting

- **No receiver listed** — Confirm both devices are on the same private IPv4 subnet. A Mac connected over Ethernet can work if it shares the phone's subnet. Use the IP address shown on the Mac. Guest network isolation or a VPN can block device-to-device traffic.
- **Tailscale** — Check that the OS VPN is connected on the phone and Mac, the app switch is on, and your own tailnet allows TCP 41256 from the phone to this Mac. There is no public port or router configuration. Disconnect an active slot before changing the receiver’s switch.
- **Open settings still visible after granting Accessibility** — This can happen after replacing an ad-hoc build. In **System Settings → Privacy & Security → Accessibility**, select only the old Glide Receiver entry and use the minus button. Use the plus button, press ⌘⇧G, enter `~/Applications/Glide Receiver.app`, add the current app and enable its switch. Reopen the receiver if needed. Your pairing is saved separately.
- **Connected but no movement** — Check Accessibility for the installed app, then quit and reopen it. On the phone choose **Connect** on its Wi-Fi slot.
- **Receiver identity changed** — Check the Mac before pairing again. A changed address alone should not require a new pairing.
- **No menu-bar icon** — Open the app again. It does not run after you quit or log out.
- **Private files** — The per-user identity, private key and phone verifier are in `~/Library/Application Support/Glide Receiver/`. Keep that folder private. Never include it in an issue or a build.
