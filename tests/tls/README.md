# TLS trust store

Run these commands from the FlintOS root after changing the trusted roots.

```sh
python tools/gen_ca_bundle.py files/sys/certs/ca.pem files/sys/certs/ca.bundle
python tests/tls/test_ca_bundle.py
```

Deploy `files/sys/certs/ca.bundle` to `/sys/certs/ca.bundle` with the matching firmware and `java.base.jar`. Restart applications after replacing the bundle. Each application caches its first successful read. The PEM file is the build input. Changes to the PEM alone do not affect running clients.

The binary layout uses little-endian integers. The four bytes `FCA1` and a 32-bit entry count precede the index. Each index record stores a 32-bit absolute certificate offset, a 16-bit Subject offset relative to the certificate, and a 16-bit Subject length. The next certificate offset or end of file determines the DER length. Records and complete DER certificates are sorted by the encoded Subject. Duplicate Subjects are allowed.

The TLS callback looks up the exact DER bytes of the Issuer and returns all matching candidates for Mbed TLS to verify. Equivalent names encoded differently may fail to match. Only install bundles generated from trusted input.
