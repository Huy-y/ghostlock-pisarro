#!/usr/bin/env python3
"""Raw PyUSB fastboot client for Xiaomi MT6877 (18d1:d00d).

Standard fastboot clients hang on the reference firmware. Keep each image in a
single complete download and read the acknowledgement before sending flash.
"""

import argparse
import sys
import time
from pathlib import Path

import usb.core
import usb.util

VID = 0x18D1
PID = 0xD00D


class Fastboot:
    def __init__(self, timeout=5000):
        self.timeout = timeout
        self.device = usb.core.find(idVendor=VID, idProduct=PID)
        if self.device is None:
            raise RuntimeError("fastboot device 18d1:d00d not found")
        try:
            self.device.set_configuration()
            usb.util.claim_interface(self.device, 0)
            self.device.ctrl_transfer(0x21, 3, 0, 0, None, self.timeout)
        except Exception:
            usb.util.dispose_resources(self.device)
            raise

    def close(self):
        usb.util.release_interface(self.device, 0)
        usb.util.dispose_resources(self.device)

    def drain(self):
        data = b""
        while True:
            try:
                chunk = bytes(self.device.read(0x81, 4096, 50))
                if not chunk:
                    return data
                data += chunk
            except usb.core.USBError:
                return data

    def response(self):
        data = bytearray()
        while len(data) < 4:
            chunk = bytes(self.device.read(0x81, 4096, 120000))
            if not chunk:
                raise TimeoutError("empty fastboot response")
            data.extend(chunk)
        status = bytes(data[:4])
        payload = bytearray(data[4:])
        if status == b"INFO":
            # Consume the remaining INFO payload before the final response.
            while len(payload) < 8:
                payload.extend(self.device.read(0x81, 4096, 120000))
            size = int(payload[:8], 16)
            del payload[:8]
            while len(payload) < size:
                payload.extend(self.device.read(0x81, 4096, 120000))
            print(payload[:size].decode("utf-8", "replace").strip())
            return self.response()
        if status == b"OKAY":
            return status, bytes(payload)
        if status == b"FAIL":
            print(payload.decode("utf-8", "replace"), file=sys.stderr)
            raise RuntimeError("fastboot command failed")
        raise RuntimeError(f"unexpected fastboot response: {status!r} {bytes(payload)!r}")

    def command(self, command):
        self.drain()
        self.device.write(0x01, command.encode("ascii"), self.timeout)
        status, payload = self.response()
        print(f"{command}: {status.decode('ascii')} {payload.decode('utf-8', 'replace')}".rstrip())
        return payload

    def download_and_flash(self, partition, path):
        image = Path(path).read_bytes()
        self.command("getvar:max-download-size")
        self.drain()
        self.device.write(0x01, f"download:{len(image):08x}".encode("ascii"), 30000)
        written = 0
        started = time.monotonic()
        while written < len(image):
            written += self.device.write(0x01, image[written:], 180000)
            if time.monotonic() - started > 240:
                raise TimeoutError("image transfer exceeded four minutes")
        status, payload = self.response()
        print(f"download: {status.decode('ascii')} {payload.decode('ascii', 'replace')}")
        if status != b"DATA" or payload != b"08000000":
            raise RuntimeError(f"unexpected download acknowledgement: {status!r} {payload!r}")
        status, payload = self.command(f"flash:{partition}")
        if status != b"OKAY":
            raise RuntimeError(f"flash not acknowledged: {status!r} {payload!r}")
        print(f"flash:{partition}=OKAY")


def main():
    parser = argparse.ArgumentParser()
    sub = parser.add_subparsers(dest="action", required=True)
    for name in ("getvar", "oem"):
        child = sub.add_parser(name)
        child.add_argument("value")
    child = sub.add_parser("flash")
    child.add_argument("partition")
    child.add_argument("image")
    sub.add_parser("reboot")
    args = parser.parse_args()

    client = Fastboot()
    try:
        if args.action == "getvar":
            client.command(f"getvar:{args.value}")
        elif args.action == "oem":
            client.command(f"oem:{args.value}")
        elif args.action == "flash":
            client.download_and_flash(args.partition, args.image)
        elif args.action == "reboot":
            client.command("reboot")
    finally:
        client.close()


if __name__ == "__main__":
    try:
        main()
    except Exception as exc:
        print(f"ERROR: {exc}", file=sys.stderr)
        sys.exit(1)
