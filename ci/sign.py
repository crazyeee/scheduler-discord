import datetime as dt
import hashlib
import os
from pathlib import Path
from cryptography import x509
from cryptography.hazmat.primitives import hashes, serialization as ser
from cryptography.hazmat.primitives.asymmetric import ec

# Android compares the entire signer certificate, including its signature.
seed = os.environ.get("SEED", "").strip()
if len(seed) < 64:
    raise SystemExit("Set the mehr Actions secret to a random password of 64+ characters.")
scalar = int.from_bytes(hashlib.sha256(b"dev.crazyeee.scheduler/v1:" + seed.encode()).digest(), "big")
key = ec.derive_private_key(scalar, ec.SECP256R1())
name = x509.Name([x509.NameAttribute(x509.NameOID.COMMON_NAME, "Discord Scheduler")])
cert = (x509.CertificateBuilder().subject_name(name).issuer_name(name)
        .public_key(key.public_key()).serial_number(1)
        .not_valid_before(dt.datetime(2025,1,1)).not_valid_after(dt.datetime(2075,1,1))
        .sign(key, hashes.SHA256(), ecdsa_deterministic=True))
folder = Path(os.environ["RUNNER_TEMP"])
(folder / "sign.pk8").write_bytes(key.private_bytes(ser.Encoding.DER, ser.PrivateFormat.PKCS8, ser.NoEncryption()))
(folder / "sign.pem").write_bytes(cert.public_bytes(ser.Encoding.PEM))
