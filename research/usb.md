# USB surface — observed device profile

Profile of the USB face of a Jieli-based BR/EDR audio device, as
relevant to a host-side library. Host-specific paths and per-unit
identifiers are omitted.

## Identity

| Field            | Value                                           |
| ---------------- | ----------------------------------------------- |
| VID:PID          | `05e3:0761` — Genesys Logic, Inc. USB-to-storage bridge |
| `bcdUSB`         | 2.01                                            |
| `iManufacturer`  | none (index 0)                                  |
| `iProduct`       | `USB Storage`                                   |
| `iSerial`        | Mirrors `bcdDevice` — firmware build tag, not a per-unit serial |
| Negotiated speed | High-Speed (480 Mbps)                           |
| Power            | Bus-powered, 500 mA max, Remote Wakeup set      |

The VID/PID belongs to the Genesys Logic bridge chip and is **not** a
device-vendor identifier. The serial mirrors `bcdDevice` so it is a
firmware build tag and cannot be relied on to distinguish two units of
the same model.

## Descriptor layout

One configuration, one interface, two bulk endpoints — nothing else.

```
Configuration 1  (bmAttributes 0xa0, 500 mA, Remote Wakeup)
└── Interface 0, alt 0
    ├── bInterfaceClass    = 0x08  Mass Storage
    ├── bInterfaceSubClass = 0x06  SCSI transparent
    ├── bInterfaceProtocol = 0x50  Bulk-Only Transport (BBB)
    ├── EP IN   bulk, 512 B
    └── EP OUT  bulk, 512 B
```

No HID, no Audio Class, no CDC/ACM, no vendor-specific interface, no
alternate settings. Plain UMS.

## Block-device view

| Field      | Value                                  |
| ---------- | -------------------------------------- |
| Capacity   | ~29 GiB usable (advertised 32 GB)      |
| Partition  | single, MBR type `0x0c`, FAT32         |
| Label      | `SWIM PRO`                             |
| SCSI INQ   | Vendor `Generic`, Model `MassStorageClass` |

The exposed FAT32 volume is content-only — there is no firmware
image, no config file, no log surfaced via the mass-storage path on
the firmware revision observed. There is therefore no control /
tuning / firmware-update channel reachable from the USB side.

At the root the firmware keeps an empty `SYSTEM/` directory (dated
2048) and `LOST.DIR/`; everything else is what the host wrote.

## Bluetooth while plugged in

With the drive mounted on a Linux host, the headset did not appear in
a BR/EDR scan and a connect from the paired host failed with *Host is
down* (page timeout). Its Bluetooth appears to be off while it is a
USB drive, so the phone should not expect A2DP, HFP or the `0xFEF0`
control channel until it is unplugged.

A paired phone agrees: with the headset plugged into a Mac, it had no link
to it. Unplugging did not turn the headset on. It stayed off until its
power button was pressed, then reconnected as it does from any power-on
([bluetooth.md](bluetooth.md#connecting-and-disconnecting)).

Not yet recorded: the drive plugged into the phone itself, and whether
charging without a data connection differs
([#824](https://github.com/yschimke/cadence/issues/824)).

## Implications for a library

- USB is a content channel only. The library does not need a USB
  *control* transport.
- "Manage on-device audio from the host" is a filesystem feature
  (copy files into the mounted volume), not a protocol-level one.
- All interactive control work — battery, EQ, mode switching,
  firmware info, OTA, voice prompts, multipoint — happens over
  Bluetooth (see [protocols.md](protocols.md), [rcsp.md](rcsp.md)).
