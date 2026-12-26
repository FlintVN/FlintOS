import base64
import re
import struct
import sys
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / "tools"))
from gen_ca_bundle import generate


class CaBundleTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.pem = (ROOT / "files/sys/certs/ca.pem").read_bytes()
        cls.bundle = (ROOT / "files/sys/certs/ca.bundle").read_bytes()
        cls.blocks = re.findall(rb"-----BEGIN CERTIFICATE-----(.*?)-----END CERTIFICATE-----", cls.pem, re.S)

    def test_installed_bundle(self):
        self.assertEqual(generate(self.pem), self.bundle)
        magic, count = struct.unpack_from("<4sI", self.bundle)
        self.assertEqual(magic, b"FCA1")
        self.assertEqual(count, len(self.blocks))
        index = [struct.unpack_from("<IHH", self.bundle, 8 + i * 8) for i in range(count)]
        self.assertEqual(index[0][0], 8 + count * 8)
        names, certs = [], []
        for i, (start, offset, length) in enumerate(index):
            end = index[i + 1][0] if i + 1 < count else len(self.bundle)
            self.assertLessEqual(offset + length, end - start)
            self.assertGreater(length, 0)
            certs.append(self.bundle[start:end])
            names.append(certs[-1][offset:offset + length])
        self.assertEqual(names, sorted(names))
        self.assertCountEqual(certs, [base64.b64decode(block) for block in self.blocks])

    def test_reordering_and_duplicate_subjects(self):
        def wrap(block):
            return b"-----BEGIN CERTIFICATE-----\n" + block + b"\n-----END CERTIFICATE-----\n"
        self.assertEqual(generate(b"".join(map(wrap, reversed(self.blocks)))), self.bundle)
        self.assertEqual(struct.unpack_from("<I", generate(wrap(self.blocks[0]) * 2), 4)[0], 2)

    def test_bad_input(self):
        for pem in (b"", self.pem + b"-----BEGIN CERTIFICATE-----",
                    b"-----BEGIN CERTIFICATE-----MAA=-----END CERTIFICATE-----",
                    b"-----BEGIN CERTIFICATE-----!!-----END CERTIFICATE-----"):
            with self.assertRaises(ValueError):
                generate(pem)


if __name__ == "__main__":
    unittest.main()
