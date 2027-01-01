"""Prepare temporary apksigner inputs. Do not change the certificate fields on updates."""
import base64
import datetime as dt
import os
from pathlib import Path
from cryptography import x509
from cryptography.hazmat.primitives import hashes, serialization as ser
from cryptography.hazmat.primitives.asymmetric import rsa

def main():
    os.umask(0o077)
    root = Path(os.environ["SIGN_DIR"])
    raw = base64.b64decode(os.environ.pop("KAITO_ANDROID_KEY").strip(), validate=True)
    key = ser.load_der_private_key(raw, password=None)
    if not isinstance(key, rsa.RSAPrivateKey) or key.key_size != 3072:
        raise SystemExit("Expected the mobile signing helper's RSA 3072 private key")
    subject = x509.Name([x509.NameAttribute(x509.NameOID.COMMON_NAME, "Kaito Media")])
    cert = (x509.CertificateBuilder().subject_name(subject).issuer_name(subject)
            .public_key(key.public_key()).serial_number(1)
            .not_valid_before(dt.datetime(2026, 1, 1, tzinfo=dt.timezone.utc))
            .not_valid_after(dt.datetime(2076, 1, 1, tzinfo=dt.timezone.utc))
            .sign(key, hashes.SHA256()))
    (root / "key.der").write_bytes(raw)
    (root / "cert.der").write_bytes(cert.public_bytes(ser.Encoding.DER))
    print(cert.fingerprint(hashes.SHA256()).hex())

if __name__ == "__main__":
    main()
