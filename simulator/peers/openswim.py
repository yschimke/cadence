#!/usr/bin/env python3
"""The OpenSwim Pro's RFCOMM control channel (service 0xFEF0), played for the simulator.

Frames are `A5 5A | len:u16 | type:u32 | payloadLen:u16 | crc16-modbus:u16 | payload`, little
endian, with `len = payloadLen + 4`. Requests are type 1, responses type 0x101. The CRC's seed
depends on the frame's class (see rcsp's ShokzOpenSwimCodec): media requests 0x86F7, EQ requests
0x742D, state queries and value setters 0x7649; the headset's responses 0x7649 (or 0xA492).

A payload is little-endian u32 words: `1, size, 2, 4, op, 3, 4, command, 4, valueSize, value...`.
The headset acknowledges each request with `1, 32, 2, 4, 1, 3, 4, 0x8000 | command, 4, 0`.

In a test:   headset = OpenSwimHeadset(ADDRESS).attach(sim); ...; headset.requests
As a peer:   python3 openswim.py A4:C1:38:00:5A:02   (fixtures/pool-headset.yaml starts it)
"""
from __future__ import annotations

import struct
import sys
import threading
from dataclasses import dataclass

REQUEST = 1
RESPONSE = 0x101
REQUEST_SEEDS = (0x86F7, 0x742D, 0x7649)
RESPONSE_SEED = 0x7649
SERVICE_UUID = "0000fef0-0000-1000-8000-00805f9b34fb"

# Request command words (word 7 of the payload).
QUERY_STATE = 0x40
WORKING_MODE = 0x25
VOLUME = 0x0A
PLAYBACK_ORDER = 0x26
EQUALIZER = 0x0E
# Media actions share word 7 with the commands above; their payloads have no value words.
MEDIA_ACTIONS = {3: "play", 4: "pause", 7: "previous", 8: "next"}


def crc16_modbus(data: bytes, seed: int) -> int:
    crc = seed
    for b in data:
        crc ^= b
        for _ in range(8):
            crc = (crc >> 1) ^ 0xA001 if crc & 1 else crc >> 1
    return crc & 0xFFFF


def encode(payload: bytes, type_: int = RESPONSE, seed: int = RESPONSE_SEED) -> bytes:
    header = struct.pack("<HIHH", len(payload) + 4, type_, len(payload), crc16_modbus(payload, seed))
    return b"\xa5\x5a" + header + payload


@dataclass
class Request:
    """One frame the app wrote, decoded."""

    frame: bytes
    type: int
    words: tuple[int, ...]
    seed: int | None  # the request seed its CRC matches, None if none does

    @property
    def command(self) -> int | None:
        return self.words[7] if len(self.words) > 7 else None

    @property
    def value(self) -> int | None:
        """The setter's value: word 10 (an EQ request's first value word too)."""
        return self.words[10] if len(self.words) > 10 else None

    def __repr__(self) -> str:
        return f"Request(command={self.command!r}, value={self.value!r}, {self.frame.hex()})"


def decode(frame: bytes) -> Request:
    if len(frame) < 12 or frame[:2] != b"\xa5\x5a":
        raise ValueError(f"not an OpenSwim frame: {frame.hex()}")
    length, type_, payload_len, crc = struct.unpack("<HIHH", frame[2:12])
    payload = frame[12:]
    if length != payload_len + 4 or len(payload) != payload_len:
        raise ValueError(f"OpenSwim frame length mismatch: {frame.hex()}")
    seed = next((s for s in REQUEST_SEEDS if crc16_modbus(payload, s) == crc), None)
    words = struct.unpack(f"<{payload_len // 4}I", payload[: payload_len // 4 * 4])
    return Request(frame, type_, words, seed)


def acknowledgement(request: Request) -> bytes:
    command = request.command or 0
    return encode(struct.pack("<10I", 1, 32, 2, 4, 1, 3, 4, 0x8000 | command, 4, 0))


class OpenSwimHeadset:
    """Answers the app's RFCOMM writes to [address] and records them in `requests`."""

    def __init__(self, address: str) -> None:
        self.address = address
        self.requests: list[Request] = []
        self.errors: list[str] = []
        self.sockets: dict[int, str] = {}
        self._lock = threading.Lock()
        self.sim = None

    def attach(self, sim) -> "OpenSwimHeadset":
        self.sim = sim
        sim.on("rfcomm", self._on_rfcomm)
        return self

    # The real headset's power button (research/bluetooth.md). Switching between Bluetooth and MP3
    # mode has no method here: it leaves the phone's connection as it is. On hardware Android
    # connects HFP, and so learns the battery level, about 6 s after A2DP; the simulator connects
    # both profiles at once.

    def power_off(self) -> None:
        self.sim.cmd("bluetooth", op="disconnect", address=self.address)

    def power_on(self, name: str = "OpenSwim Pro", battery: int = 70) -> None:
        """The headset reconnects to the phone by itself. Unplugging its USB cable does not do this."""
        self.sim.cmd("bluetooth", op="connect", address=self.address, name=name, battery=battery,
                     uuids=[SERVICE_UUID])

    def _on_rfcomm(self, event: dict) -> None:
        socket = event.get("socket")
        op = event.get("op")
        if op == "open":
            if event.get("address") == self.address:
                self.sockets[socket] = "open"
            return
        if op == "close":
            if socket in self.sockets:
                self.sockets[socket] = "closed"
            return
        if op != "write" or socket not in self.sockets:
            return
        try:
            request = decode(bytes.fromhex(event["value"]))
        except ValueError as e:
            self.errors.append(str(e))
            return
        with self._lock:
            self.requests.append(request)
        if request.seed is None:
            self.errors.append(f"bad request checksum: {request.frame.hex()}")
            return
        self.sim.cmd("bluetooth", op="rfcomm", address=self.address, socket=socket,
                     value=acknowledgement(request).hex())

    def commands(self) -> list[int | None]:
        with self._lock:
            return [r.command for r in self.requests]


if __name__ == "__main__":
    # As a peer: the simulator starts this from fixtures/pool-headset.yaml and sends it the
    # headset's rfcomm events on stdin; the acknowledgements go back on stdout.
    from android_simulator import Simulator

    sim = Simulator.peer()
    OpenSwimHeadset(sys.argv[1] if len(sys.argv) > 1 else "A4:C1:38:00:5A:02").attach(sim)
    print("OpenSwim Pro control channel is listening")
    sim.serve()
