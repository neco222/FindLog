"""Apply a public APK signing block from the maintainer. No private key is needed."""
import base64
import hashlib
import json
from pathlib import Path
import struct
import sys


def attach(apk, info):
    if hashlib.sha256(apk).hexdigest() != info["unsigned"]:
        raise ValueError("This signature belongs to a different build")
    block = base64.b64decode(info["block"], validate=True)
    if not 32 < len(block) < 65536 or not block.endswith(b"APK Sig Block 42"):
        raise ValueError("Missing Android signature")
    eocd = apk.rfind(b"PK\x05\x06", max(0, len(apk) - 65557))
    if eocd < 0:
        raise ValueError("Missing ZIP directory record")
    size, offset, comment = struct.unpack_from("<IIH", apk, eocd + 12)
    if offset + size != eocd or eocd + 22 + comment != len(apk) or apk[offset:offset+4] != b"PK\x01\x02":
        raise ValueError("Unsupported APK layout")
    return (apk[:offset] + block + apk[offset:eocd+16] +
            struct.pack("<I", offset + len(block)) + apk[eocd+20:])


if __name__ == "__main__":
    unsigned, public, final = map(Path, sys.argv[1:])
    info = json.loads(public.read_text("ascii"))
    signed = attach(unsigned.read_bytes(), info)
    if hashlib.sha256(signed).hexdigest() != info["signed"]:
        raise ValueError("APK checksum mismatch")
    final.write_bytes(signed)
