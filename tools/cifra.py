#!/usr/bin/env python3
"""CLI compatible con el formato CIFRA1 de la app Cifra.

Instalación:  pip install cryptography
Uso:          python cifra.py encrypt -p 'clave' 'Hola mundo'
              python cifra.py decrypt -p 'clave' 'CIFRA1:...'
"""

import argparse
import base64
import getpass
import os
import sys

from cryptography.hazmat.primitives import hashes
from cryptography.hazmat.primitives.ciphers.aead import AESGCM
from cryptography.hazmat.primitives.kdf.pbkdf2 import PBKDF2HMAC

PREFIX = "CIFRA1:"
ITERATIONS = 150_000
SALT_LENGTH = 16
IV_LENGTH = 12


def _b64url(data: bytes) -> str:
    return base64.urlsafe_b64encode(data).rstrip(b"=").decode("ascii")


def _unb64url(text: str) -> bytes:
    padded = text + "=" * (-len(text) % 4)
    return base64.urlsafe_b64decode(padded.encode("ascii"))


def _derive(password: str, salt: bytes) -> bytes:
    kdf = PBKDF2HMAC(
        algorithm=hashes.SHA256(),
        length=32,
        salt=salt,
        iterations=ITERATIONS,
    )
    return kdf.derive(password.encode("utf-8"))


def encrypt(password: str, plain_text: str) -> str:
    salt = os.urandom(SALT_LENGTH)
    iv = os.urandom(IV_LENGTH)
    cipher_text = AESGCM(_derive(password, salt)).encrypt(
        iv, plain_text.encode("utf-8"), None
    )
    return PREFIX + _b64url(salt + iv + cipher_text)


def decrypt(password: str, token: str) -> str:
    clean = token.strip()
    if not clean.upper().startswith(PREFIX):
        raise ValueError("El texto no es un token CIFRA1.")
    payload = _unb64url(clean[len(PREFIX) :])
    if len(payload) < SALT_LENGTH + IV_LENGTH + 16:
        raise ValueError("El token está incompleto.")
    salt = payload[:SALT_LENGTH]
    iv = payload[SALT_LENGTH : SALT_LENGTH + IV_LENGTH]
    cipher_text = payload[SALT_LENGTH + IV_LENGTH :]
    try:
        plain = AESGCM(_derive(password, salt)).decrypt(iv, cipher_text, None)
    except Exception as error:
        raise ValueError("Contraseña incorrecta o mensaje modificado.") from error
    return plain.decode("utf-8")


def main() -> int:
    parser = argparse.ArgumentParser(description="Cifrado CIFRA1 compatible con Cifra.")
    subparsers = parser.add_subparsers(dest="command", required=True)
    for command in ("encrypt", "decrypt"):
        child = subparsers.add_parser(command)
        child.add_argument("text", nargs="?", help="Texto plano o token CIFRA1")
        child.add_argument("-p", "--password", help="Contraseña compartida")

    args = parser.parse_args()
    password = args.password or getpass.getpass("Contraseña: ")
    text = args.text if args.text is not None else sys.stdin.read().rstrip("\r\n")

    try:
        print(encrypt(password, text) if args.command == "encrypt" else decrypt(password, text))
    except (ValueError, UnicodeDecodeError) as error:
        print(f"Error: {error}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
