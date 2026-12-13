#!/usr/bin/env python3
"""Writes the hosted simulator's OpenSwim Pro: the device sim.coo.ee puts beside Cadence.

sim.coo.ee runs no peer process, so `peers/openswim.py` can't answer there. Instead its answers are
written out as the service's declarative responders: one rule per request command, matched on the
command word (`valueOffset` skips the frame's length and checksum, which change with every write),
each sending the acknowledgement `openswim.py` would. The fixture is `fixtures/pool.yaml` as the
service can play it: the headset connected and offering its control service, the phone on 40%
battery, and the permissions granted so the headset shows at once. The SWIM PRO drive is left out:
the service's fixtures don't attach USB devices.

    python3 simulator/hosted/generate.py      # rewrites openswim.fixture.json, openswim.responders.json

The operator stores them on the `cadence` app and the `yschimke/cadence` project (their `fixture`
and `responders`), so release sessions and PR builds start with the headset there.
"""
from __future__ import annotations

import json
import struct
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parent / "peers"))
from openswim import (  # noqa: E402
    EQUALIZER,
    MEDIA_ACTIONS,
    PLAYBACK_ORDER,
    QUERY_STATE,
    SERVICE_UUID,
    VOLUME,
    WORKING_MODE,
    Request,
    acknowledgement,
)

ADDRESS = "A4:C1:38:00:5A:02"
# The command word: payload word 7, after the 12-byte frame header (A5 5A, length, type, payload
# length, CRC).
COMMAND_OFFSET = 12 + 7 * 4

COMMANDS = {
    QUERY_STATE: "state query (the probe)",
    WORKING_MODE: "working mode",
    VOLUME: "volume",
    PLAYBACK_ORDER: "playback order",
    EQUALIZER: "equalizer",
    **{command: f"media: {name}" for command, name in MEDIA_ACTIONS.items()},
}


def fixture() -> dict:
    return {
        "devices": {
            "phone": {
                "battery": {"level": 40, "plugged": "none"},
                "permissions": {
                    "grant": [
                        "android.permission.BLUETOOTH_CONNECT",
                        "android.permission.POST_NOTIFICATIONS",
                    ]
                },
                "bluetooth": [
                    {
                        "op": "connect",
                        "address": ADDRESS,
                        "name": "OpenSwim Pro",
                        "battery": 70,
                        "uuids": [SERVICE_UUID],
                    }
                ],
            }
        }
    }


def responders() -> list[dict]:
    rules = []
    for command in COMMANDS:
        # An acknowledgement depends only on the command it answers.
        ack = acknowledgement(Request(b"", 1, (0,) * 7 + (command,), None)).hex()
        rules.append(
            {
                "device": "phone",
                "on": {
                    "event": "rfcomm",
                    "op": "write",
                    "address": ADDRESS,
                    "valuePrefix": struct.pack("<I", command).hex(),
                    "valueOffset": COMMAND_OFFSET,
                },
                "send": [{"cmd": "bluetooth", "op": "rfcomm", "address": ADDRESS, "value": ack}],
            }
        )
    return rules


def main() -> None:
    for name, doc in (
        ("openswim.fixture.json", fixture()),
        ("openswim.responders.json", responders()),
    ):
        (HERE / name).write_text(json.dumps(doc, indent=2) + "\n")
        print(f"wrote {name}")


if __name__ == "__main__":
    main()
