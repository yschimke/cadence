# Bluetooth surface — Jieli-based BR/EDR audio device

Notes from a paired BR/EDR audio device using a Jieli BT SoC. Generic
host setup (Linux + BlueZ); host- and device-specific identifiers are
omitted intentionally.

## Identity (generic)

| Field            | Value                                                  |
| ---------------- | ------------------------------------------------------ |
| Bearers          | **BR/EDR only** (no LE bearer, no LE advertising)      |
| Pairing          | Secure Simple Pairing (Just Works)                     |
| Class of Device  | Audio/Video › Wearable headset, services Audio + Rendering |
| PnP (UUID 0x1200)| Vendor `0x05D6` (Jieli pattern), Source = Bluetooth SIG |

## SoC identification

SDP service records advertise `JL_A2DP`, `JL_HFP`, `JL_SPP` — the
default Jieli SDK naming. Combined with the Jieli-pattern PnP vendor
ID `0x05D6`, this identifies the device's BT SoC as Jieli (typically
AC69xN or AC63xN family, both covered by `fw-AC63_BT_SDK`).

## Profiles exposed (typical SDP browse)

| Service UUID(s)                                       | Name       | Transport    | RFCOMM ch |
| ----------------------------------------------------- | ---------- | ------------ | --------- |
| `0x110B` Audio Sink                                   | `JL_A2DP`  | L2CAP+AVDTP  | —         |
| `0x110E` / `0x110F` AVRCP Controller                  | —          | L2CAP+AVCTP  | —         |
| `0x110C` AVRCP Target                                 | —          | L2CAP+AVCTP  | —         |
| `0x111E` Handsfree + `0x1203` Generic Audio           | `JL_HFP`   | L2CAP+RFCOMM | discovered |
| `0x1101` Serial Port                                  | `JL_SPP`   | L2CAP+RFCOMM | discovered |
| `0000fef0-…` (vendor)                                 | `JL_SPP`   | L2CAP+RFCOMM | discovered |

### The `0xFEF0` UUID caveat

`0x0000FEF0` is allocated by the Bluetooth SIG to a different vendor
entirely; some BlueZ tooling will surface that vendor's name. Treat
the UUID as a magic number to match against, not as an identifier of
the SIG-registered owner.

### Two SPP channels

- `JL_SPP` at UUID `0x1101` — the plain SPP entry, typically used by
  older Jieli SDK test apps.
- `JL_SPP` at UUID `0xFEF0` — vendor-flavoured UUID; the channel
  companion apps tend to target so they can discriminate from
  bystander SPP services.

Both run RCSP framing (see [rcsp.md](rcsp.md)). The exact RFCOMM
channel numbers are advertised per device — discover via SDP at
connect time, do not hardcode.

## HFP Service Level Connection

Standard SLC at pair time. The notable detail for a battery-aware
client:

- `battchg` CIND indicator (range 0–5) was the only HFP battery signal
  recorded from a Linux (BlueZ) host.
- To an Android 17 phone it also sends the Apple-style commands, right
  after HFP connects: `AT+XAPL=ABCD-1234-0100,10`, then
  `AT+IPHONEACCEV=1,1,9`. Key 1 is the battery on a 0–9 scale, so Android
  reports ten-point steps (9 is 100%). Seen on both connections recorded;
  how often it updates later is not.
- BlueZ's `org.bluez.Battery1.Percentage` may default to `100` with an
  empty `Source` when no `+CIEV: 7,N` arrives; **prefer reading
  battery via RCSP over the vendor SPP channel**, where live percent
  is available.

## Connecting and disconnecting

Recorded on a Pixel 10a (Android 17) on 2026-12-14, from the phone's
Bluetooth log ([#824](https://github.com/yschimke/cadence/issues/824)).
Times are from the first event of each row's sequence.

| What happened | What the phone saw |
| --- | --- |
| Power on (two runs) | The headset requests the link and opens A2DP itself (connected after 0.4 s and 1.3 s). It does not open HFP: Android's own retry does, 6 s after A2DP (connected after 6.9 s and 8.7 s). The battery level arrives after that. |
| Link opened by the headset, cause not noted (one run) | A2DP connected after 0.7 s and HFP after 5.0 s; which side opened HFP was not checked. |
| Power off (one run) | HFP disconnects, then A2DP, then the headset ends the link (reason `0x13`, remote user terminated), all within 0.4 s. |
| Signal lost (one run) | The link times out (reason `0x08`) at about −95 dBm, then HFP and A2DP drop about 0.2 s later. Coming back into range is not recorded. |
| Plugged into a computer by USB | No link at all; see [usb.md](usb.md). |

A client that reads the battery when the link or A2DP comes up is too
early: the level is unknown until HFP connects, and again once it drops.

### Bluetooth and MP3 modes

The link stays up in MP3 mode. Cadence switched the headset MP3 →
Bluetooth → MP3 over the RFCOMM control channel
([#441](https://github.com/yschimke/cadence/pull/441)), which needs it.
Switching both ways with the headset's own buttons on 2026-12-14 logged no
A2DP, HFP or link change either, though the moment of each press was not
noted. Whether a button press sends a control-channel message is not
recorded. The captured commands are in
[rcsp/README.md](../rcsp/README.md#operation-inventory).

The headset does send control-channel messages unprompted: a `0x11`
notification each time the local track changes
([openswim-local-audio-list.md](openswim-local-audio-list.md)). A client
must match a reply to its request, not take the next frame.

## Anti-findings (useful negatives)

- **No BLE bearer, no LE advertising, no GATT services.** A library
  for this device family should ignore GATT entirely.
- **No OBEX / PBAP / MAP / HID.** Purely a Classic audio device plus
  the SPP channels.
- USB `iSerial` and BT-PnP rev are typically firmware build tags, not
  per-unit serials. Use the BD_ADDR as the stable per-unit
  identifier at connect time.

## Stable identifiers a library should use

1. SDP service name match `^JL_` plus the PnP vendor ID `0x05D6` — to
   recognise "this is a Jieli-based device" generically.
2. SDP service `JL_SPP` at UUID `0xFEF0` — confirms the device speaks
   RCSP before the client opens the socket. Discover the channel
   number via SDP, do not hardcode.
3. The connecting device's BD_ADDR — for stable per-unit identity
   inside the user's own paired-devices list.
