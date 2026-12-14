#!/usr/bin/env python3
"""
Cuts the launcher, laid out as a set by `:apps:legacy-app:releaseSet`, into the layers
a release publishes, writes the release index naming them, and signs the index.

  make-release-set.py layers --set apps/legacy-app/build/releaseSet --version 2.5.0 \
      --platform linux-x64 --out release-set/

    Reads <set>/files/ and <set>/layers.json. Writes to <out>:
      release-index-<platform>.json      the index, unsigned
      nexira-<platform>-<layer>.layer    one archive per layer, or
      nexira-<platform>-<layer>.layer.gz the same packed with gzip, where
                                         that makes it a tenth smaller or more

  make-release-set.py sign --key-id release-1 release-set/release-index-*.json

    Signs each index with the private key in the environment variable
    NEXIRA_RELEASE_KEY (base64 of a PKCS#8 DER EC key on P-256) through
    openssl, and writes <index>.sig beside it. The key is written to a
    private temporary file for openssl and removed again.

The formats are the launcher's own, read by dev.hivens.core.update.release:

  - A layer's archive is the contents of its files one after another in the
    order of their paths (sorted by UTF-16 code units, as Kotlin sorts
    strings), and nothing else. LayerBlob.
  - The index lists each layer's archive size and SHA-256, its asset and how
    that is packed, and each file's size, SHA-256 and whether it is run.
    ReleaseIndex.
  - The signature is {"keyId": ..., "signature": base64 of the DER ECDSA
    signature over the index's exact bytes}, SHA256withECDSA. SignedIndex.

Python 3.8 or newer, standard library and the openssl binary only, so it runs
on every release runner as it is.
"""

import argparse
import base64
import gzip
import hashlib
import json
import os
import re
import stat
import subprocess
import sys
import tempfile
from pathlib import Path

SCHEMA = 1
LAYER_ORDER = ("runtime", "libraries", "app")

# The rules ReleaseIndex.fault applies, so a release the launcher would refuse
# fails here instead of after it is published.
VERSION = re.compile(r"\d+\.\d+\.\d+(-[0-9A-Za-z.-]+)?")
NAME = re.compile(r"[a-z0-9][a-z0-9-]*")
ASSET = re.compile(r"[A-Za-z0-9][A-Za-z0-9._-]*")
PART = re.compile(r"[A-Za-z0-9._+@-]+")

CHUNK = 1 << 20

# A layer is published packed only where that saves at least this share of it.
# Jars are compressed already and gain a percent or two, which is not worth a
# second pass over them on every update. The runtime's class image is stored as
# it is and packs to about a third.
PACK_RATIO = 0.9


def fail(message):
    print(f"make-release-set: {message}", file=sys.stderr)
    sys.exit(1)


def kotlin_order(path):
    """The key Kotlin's String.compareTo sorts by: UTF-16 code units."""
    return path.encode("utf-16-be")


def check_path(path):
    if not path or path.startswith("/") or "\\" in path:
        fail(f"'{path}' is no path within the set")
    for part in path.split("/"):
        if part in ("", ".", "..") or not PART.fullmatch(part):
            fail(f"'{path}' is no path within the set: '{part}' is not a plain name")


def sha256_of(path):
    digest = hashlib.sha256()
    with open(path, "rb") as f:
        while True:
            chunk = f.read(CHUNK)
            if not chunk:
                break
            digest.update(chunk)
    return digest.hexdigest()


def is_executable(path):
    # Windows has no executable bit to read, and nothing there needs one set.
    if os.name == "nt":
        return False
    return bool(os.stat(path).st_mode & (stat.S_IXUSR | stat.S_IXGRP | stat.S_IXOTH))


def files_under(files_dir, entry):
    """Every file an entry of layers.json names: the file itself, or every file under a directory. Links are followed."""
    target = files_dir / entry
    if target.is_file():
        return [entry]
    if not target.is_dir():
        fail(f"layers.json names '{entry}', which is not in {files_dir}")
    found = []
    for root, dirs, names in os.walk(target, followlinks=True):
        dirs.sort()
        for name in names:
            full = Path(root) / name
            if full.is_file():
                found.append(full.relative_to(files_dir).as_posix())
    return found


def make_layers(args):
    set_dir = Path(args.set)
    files_dir = set_dir / "files"
    out = Path(args.out)
    if not VERSION.fullmatch(args.version):
        fail(f"'{args.version}' is no version")
    if not NAME.fullmatch(args.platform):
        fail(f"'{args.platform}' is no platform")
    with open(set_dir / "layers.json", encoding="utf-8") as f:
        mapping = json.load(f)
    unknown = set(mapping) - set(LAYER_ORDER)
    if unknown:
        fail(f"layers.json names layers this script does not order: {sorted(unknown)}")

    out.mkdir(parents=True, exist_ok=True)
    seen = {}
    layers = []
    for layer_id in LAYER_ORDER:
        entries = mapping.get(layer_id)
        if not entries:
            continue
        paths = []
        for entry in entries:
            paths.extend(files_under(files_dir, entry))
        paths = sorted(set(paths), key=kotlin_order)

        files = {}
        for path in paths:
            check_path(path)
            if path in seen:
                fail(f"'{path}' is in both '{seen[path]}' and '{layer_id}'")
            seen[path] = layer_id
            full = files_dir / path
            files[path] = {"size": full.stat().st_size, "sha256": sha256_of(full), "executable": is_executable(full)}

        raw = out / f"nexira-{args.platform}-{layer_id}.layer"
        digest = hashlib.sha256()
        size = 0
        with open(raw, "wb") as blob:
            for path in paths:
                with open(files_dir / path, "rb") as f:
                    while True:
                        chunk = f.read(CHUNK)
                        if not chunk:
                            break
                        digest.update(chunk)
                        blob.write(chunk)
                        size += len(chunk)
        expected = sum(files[p]["size"] for p in paths)
        if size != expected:
            fail(f"the archive of '{layer_id}' is {size} bytes, its files {expected}: a file changed while it was read")
        layer = {"id": layer_id, "asset": raw.name, "size": size, "sha256": digest.hexdigest(), "files": files}

        packed = raw.with_name(raw.name + ".gz")
        with open(raw, "rb") as source, open(packed, "wb") as target:
            # No name and no time in the header, so the same archive packs to the same bytes.
            with gzip.GzipFile(filename="", mode="wb", compresslevel=9, fileobj=target, mtime=0) as z:
                while True:
                    chunk = source.read(CHUNK)
                    if not chunk:
                        break
                    z.write(chunk)
        packed_size = packed.stat().st_size
        if packed_size <= size * PACK_RATIO:
            raw.unlink()
            layer["asset"] = packed.name
            layer["packed"] = {"encoding": "gzip", "size": packed_size, "sha256": sha256_of(packed)}
            shown = f"{size} bytes, packed {packed_size}"
        else:
            packed.unlink()
            shown = f"{size} bytes"
        if not ASSET.fullmatch(layer["asset"]):
            fail(f"'{layer['asset']}' is no asset name")
        layers.append(layer)
        print(f"{layer_id}: {len(paths)} files, {shown} -> {layer['asset']}")

    walked = set()
    for root, _, names in os.walk(files_dir, followlinks=True):
        for name in names:
            walked.add((Path(root) / name).relative_to(files_dir).as_posix())
    left = sorted(walked - set(seen))
    if left:
        fail(f"files no layer names: {left[:10]}{' ...' if len(left) > 10 else ''}")

    index = {"schema": SCHEMA, "version": args.version, "platform": args.platform, "layers": layers, "patches": []}
    index_path = out / f"release-index-{args.platform}.json"
    index_path.write_bytes(json.dumps(index, separators=(",", ":"), ensure_ascii=True).encode("ascii"))
    print(f"index: {index_path}")


def openssl():
    for name in ("openssl", "openssl.exe"):
        for folder in os.environ.get("PATH", "").split(os.pathsep):
            candidate = Path(folder) / name
            if candidate.is_file():
                return str(candidate)
    fail("openssl is not on PATH")


def sign(args):
    encoded = os.environ.get(args.key_env, "").strip()
    if not encoded:
        fail(f"the environment variable {args.key_env} is empty")
    try:
        der = base64.b64decode(encoded, validate=True)
    except ValueError:
        fail(f"{args.key_env} is not base64")
    tool = openssl()
    handle, key_path = tempfile.mkstemp(prefix="release-key-", suffix=".der")
    try:
        os.chmod(key_path, 0o600)
        with os.fdopen(handle, "wb") as f:
            f.write(der)
        for index in args.index:
            index_path = Path(index)
            result = subprocess.run(
                [tool, "dgst", "-sha256", "-keyform", "DER", "-sign", key_path, str(index_path)],
                stdout=subprocess.PIPE,
                stderr=subprocess.PIPE,
                check=False,
            )
            if result.returncode != 0 or not result.stdout:
                fail(f"openssl could not sign {index_path}: {result.stderr.decode(errors='replace').strip()}")
            signature = {"keyId": args.key_id, "signature": base64.b64encode(result.stdout).decode("ascii")}
            sig_path = index_path.with_name(index_path.name + ".sig")
            sig_path.write_bytes(json.dumps(signature, separators=(",", ":")).encode("ascii"))
            print(f"signed: {sig_path}")
    finally:
        os.remove(key_path)


def main():
    parser = argparse.ArgumentParser(description="Release sets: layers, index and signature.")
    commands = parser.add_subparsers(dest="command", required=True)

    layers = commands.add_parser("layers", help="cut a laid-out set into layers and write its index")
    layers.add_argument("--set", required=True, help="the releaseSet output directory")
    layers.add_argument("--version", required=True)
    layers.add_argument("--platform", required=True, help="linux-x64, windows-x64, macos-arm64, ...")
    layers.add_argument("--out", required=True)
    layers.set_defaults(run=make_layers)

    signer = commands.add_parser("sign", help="sign release indexes")
    signer.add_argument("--key-id", required=True)
    signer.add_argument("--key-env", default="NEXIRA_RELEASE_KEY")
    signer.add_argument("index", nargs="+")
    signer.set_defaults(run=sign)

    args = parser.parse_args()
    args.run(args)


if __name__ == "__main__":
    main()
