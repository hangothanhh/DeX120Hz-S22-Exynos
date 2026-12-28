#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Prepare the pinned runtime classes for the standalone javac and D8 build."""

from hashlib import sha256
from io import BytesIO
from pathlib import Path
from tempfile import NamedTemporaryFile
from urllib.request import urlopen
from zipfile import ZipFile

ROOT = Path(__file__).resolve().parents[1]
CACHE = ROOT / ".sdk-cache"
DEST = ROOT / "build" / "android-runtime"
SHIZUKU_VERSION = "13.1.5"
SHIZUKU_REPO = "https://repo.maven.apache.org/maven2/dev/rikka/shizuku"
SHIZUKU_HASHES = {
    "api": "4def9bde498ef8626614c2fc5db9af4749c86f16f6c33e3f5658d35e70bab59b",
    "aidl": "33fe7191cdd69fcb66d649264f3b0c47acb2f3d6343afc05b98dbbff6f221963",
    "shared": "4659642c9339be0a26e9c65bb8648f7ad6d8f4a465f557993ccbc78802381635",
    "provider": "b0f18cd9812464ec171c53cac93a819fe411718a3965c311f01eb4de265381b3",
}
ANNOTATION_URL = "https://dl.google.com/dl/android/maven2/androidx/annotation/annotation/1.3.0/annotation-1.3.0.jar"
ANNOTATION_HASH = "97dc45afefe3a1e421da42b8b6e9f90491477c45fc6178203e3a5e8a05ee8553"


def verified_download(url, digest):
    path = CACHE / url.rsplit("/", 1)[1]
    if path.exists():
        data = path.read_bytes()
        if sha256(data).hexdigest() == digest:
            return data
    with urlopen(url, timeout=45) as response:
        data = response.read()
    if sha256(data).hexdigest() != digest:
        raise ValueError(f"SHA-256 mismatch for {path.name}")
    with NamedTemporaryFile(dir=CACHE, delete=False) as temp:
        temp.write(data)
    temp_path = Path(temp.name)
    try:
        temp_path.replace(path)
    finally:
        temp_path.unlink(missing_ok=True)
    return data


def main():
    CACHE.mkdir(exist_ok=True)
    DEST.mkdir(parents=True, exist_ok=True)
    for name, digest in SHIZUKU_HASHES.items():
        url = f"{SHIZUKU_REPO}/{name}/{SHIZUKU_VERSION}/{name}-{SHIZUKU_VERSION}.aar"
        with ZipFile(BytesIO(verified_download(url, digest))) as archive:
            extract_classes(archive.read("classes.jar"))
    extract_classes(verified_download(ANNOTATION_URL, ANNOTATION_HASH))


def extract_classes(jar_data):
    with ZipFile(BytesIO(jar_data)) as archive:
        for member in archive.namelist():
            if not member.endswith(".class") or member.startswith("META-INF/"):
                continue
            target = DEST / member
            if not target.resolve().is_relative_to(DEST):
                raise ValueError(f"Invalid class name in runtime dependency: {member}")
            target.parent.mkdir(parents=True, exist_ok=True)
            target.write_bytes(archive.read(member))


if __name__ == "__main__":
    main()
