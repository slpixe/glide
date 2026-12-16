# Glide Wi-Fi protocol

Glide 1.11.0 includes this protocol in the Android app and the macOS receiver. It is used only for Wi-Fi and Tailscale slots. The Android client and macOS receiver live in the same repository and should be tested together.

## Transport and discovery

A foreground phone opens a TLS 1.3 TCP connection to port 41256 on the Mac. Both sides disable Nagle’s algorithm. The phone binds the socket to a physical Wi-Fi network with a private IPv4 prefix. The Mac checks the remote address against a directly connected private subnet on an active `en*` interface, including the local endpoint once Network.framework establishes the connection. For an explicit Tailscale address, the phone requires an active VPN with a compatible address and route. It rechecks the socket’s local address before TLS. The Mac requires the **Allow Tailscale connections** switch and a matching local endpoint on an active utun interface. Both peers must use the CGNAT range 100.64.0.0/10, excluding Tailscale’s reserved blocks. This checks the network path, not the VPN vendor or a user identity. Certificate pinning, pairing and token verification still apply. Glide never starts, configures or authenticates Tailscale. Public IPv4 and IPv6-only endpoints are unsupported.

Bonjour uses `_glidepad._tcp`. The advertised name is `Glide ` followed by the first ten lowercase hexadecimal characters of the certificate fingerprint. This identifier is only a discovery hint. A saved slot connects directly to its last working IP first. If that fails on local Wi-Fi, Glide briefly looks for the same receiver and authenticates its full fingerprint before updating the address. The Mac’s display name is sent over TLS after pairing.

The Mac keeps a self-signed P-256 certificate and key per local user. Below, **P** means the 32-byte SHA-256 digest of its DER leaf certificate. All message type numbers are hexadecimal octets. Concatenation has no separators. Domain strings use UTF-8. Both sides close a session on malformed records or a timeout.

## Interactive pairing

The Mac must explicitly open pairing for up to 120 seconds. Only one pending comparison is accepted, and attempts are rate limited. A fresh phone connection checks the self-signature, validity and single leaf. It cannot send mouse input during pairing.

1. Phone chooses a fresh random 32-byte **C** and sends `01 || SHA256("Glide/1/commit" || C || P)`.
2. Mac chooses a fresh random 32-byte **S** and sends `02 || S`.
3. Phone sends **C**. Mac verifies the commitment against its own **P**.
4. Both devices show the first four bytes of `SHA256("Glide/1/check" || C || S || P)` as an unsigned big-endian number modulo 100,000,000, zero-padded to eight decimal digits. Compare **all eight digits** on the actual Mac and phone. Cancel if they differ or you did not initiate pairing.
5. Phone sends `04` when the user confirms. The Mac also requires explicit approval on its own screen. The comparison expires in at most 60 seconds.
6. Only after both confirmations, Mac replaces its previous phone verifier and sends `03 || token[32] || nameLength[1] || name[UTF-8]`. The token is independently random. The Mac keeps SHA-256 of that token. The phone encrypts the pin and token with an Android Keystore AES-GCM key and authenticates the slot identity as associated data.
7. Pairing ends. The phone starts a separate pinned input session.

New pairings require a person to compare the two displays. No central certificate authority establishes identity. The pairing protocol has not been independently audited.

## Authenticated input

Glide requires the stored 32-byte pin on the new TLS connection **before** sending `10 || token[32]`. Mac checks the token verifier and pointer permission, closes any old authenticated connection, releases its held buttons and sends `11`. Rejections use `20`. Missing Mac pointer permission uses `21`. No reports are processed before acceptance.

Each input frame is exactly five bytes, matching the Bluetooth reports.

| Byte | Meaning |
| --- | --- |
| 0 | Bit mask for left, right, middle, Back and Forward in bits 0–4 |
| 1, 2 | Relative X and Y |
| 3, 4 | Vertical wheel and horizontal pan |

Movement and wheel values are signed bytes from −127 to +127. The only other frame is `80 00 00 00 00`, a heartbeat sent roughly every second. The receiver responds with `81`. The Mac expires a silent peer after four seconds at its next timer check. On a disconnect it releases all held buttons. The phone uses a fixed 128-report buffer for a single connection. Overflow closes the session. No old queue is reused after a switch.

Glide has no keyboard, file-transfer, clipboard, remote command or internet relay messages. Keep the receiver on a trusted private network and never forward its port.

## Tests

On an Apple silicon Mac, run `./macos/test.sh` and `./build.sh` first, then `node protocol/check.mjs`. The cross-platform test uses Docker Desktop’s `host.docker.internal` to reach two temporary loopback receivers with independent identities. It sends only the Kotlin client, gesture engine and test fixture to the container. It does not read real credentials or inject real pointer events.

The test compares pairing codes, rejects an incorrect certificate pin and checks a drag through an idle period. It then simulates 20 alternating three-finger swipes. Each swipe starts a fresh connection and sends a distinct movement to the selected receiver. Both receivers must release every session and receive exactly the movements intended for them. This exercises gesture recognition and the wire protocol. Testing Android touch delivery and real network latency still requires a phone.
