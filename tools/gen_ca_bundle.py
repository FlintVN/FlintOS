import argparse
import base64
import re
import struct
from pathlib import Path


def element(data, pos, tag):
    if pos + 2 > len(data) or data[pos] != tag:
        raise ValueError("Invalid DER tag")
    size = data[pos + 1]
    pos += 2
    if size >= 128:
        n = size & 127
        if n == 0 or n > 3 or pos + n > len(data) or not data[pos]:
            raise ValueError("Invalid DER length")
        size = int.from_bytes(data[pos:pos + n], "big")
        if size < 128:
            raise ValueError("Non-minimal DER length")
        pos += n
    if pos + size > len(data):
        raise ValueError("Truncated DER")
    return pos, pos + size


def subject(der):
    begin, end = element(der, 0, 0x30)
    if end != len(der):
        raise ValueError("Trailing certificate data")
    pos, tbs_end = element(der, begin, 0x30)
    _, signature = element(der, tbs_end, 0x30)
    _, stop = element(der, signature, 0x03)
    if stop != end:
        raise ValueError("Invalid certificate signature field")
    if pos < tbs_end and der[pos] == 0xa0:
        _, pos = element(der, pos, 0xa0)
    for tag in (0x02, 0x30, 0x30, 0x30):
        _, pos = element(der, pos, tag)
    _, stop = element(der, pos, 0x30)
    _, key_end = element(der, stop, 0x30)
    if key_end > tbs_end or pos > 65535 or stop - pos > 65535:
        raise ValueError("Invalid certificate subject")
    return der[pos:stop], pos, der


def generate(pem):
    certs = []
    pattern = rb"-----BEGIN CERTIFICATE-----\s*(.*?)\s*-----END CERTIFICATE-----"
    for block in re.findall(pattern, pem, re.DOTALL):
        certs.append(subject(base64.b64decode(b"".join(block.split()), validate=True)))
    if not certs or not (pem.count(b"-----BEGIN CERTIFICATE-----") == len(certs)
                         == pem.count(b"-----END CERTIFICATE-----")):
        raise ValueError("Invalid PEM bundle")
    certs.sort()
    index = bytearray(struct.pack("<4sI", b"FCA1", len(certs)))
    payload = bytearray()
    start = 8 + 8 * len(certs)
    for name, offset, der in certs:
        index.extend(struct.pack("<IHH", start + len(payload), offset, len(name)))
        payload.extend(der)
    return index + payload


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description="Build an indexed DER trust store for Flint TLS")
    parser.add_argument("pem", type=Path)
    parser.add_argument("output", type=Path)
    args = parser.parse_args()
    if args.pem.resolve() == args.output.resolve():
        parser.error("Input and output must be different files")
    args.output.write_bytes(generate(args.pem.read_bytes()))
