#!/usr/bin/env python3
"""Create an iOS OTA manifest for an already-signed Ad Hoc IPA.

This does not sign an app or make an unsigned IPA installable. The IPA and manifest must
both be reachable over HTTPS without authentication, and the app must be signed for the
registered devices with valid App ID/provisioning profiles.
"""
from __future__ import annotations

import argparse
import plistlib
import re
from pathlib import Path
from urllib.parse import urlparse


def https_url(value: str, label: str) -> str:
    parsed = urlparse(value)
    if parsed.scheme != "https" or not parsed.netloc:
        raise argparse.ArgumentTypeError(f"{label} must be an absolute HTTPS URL")
    return value


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--ipa-url", required=True, help="public HTTPS URL of the signed IPA")
    parser.add_argument("--bundle-id", required=True, help="App bundle identifier")
    parser.add_argument("--version", required=True, help="CFBundleShortVersionString")
    parser.add_argument("--title", default="M•A VPN", help="label shown by iOS during install")
    parser.add_argument("--output", type=Path, default=Path("manifest.plist"))
    args = parser.parse_args()

    ipa_url = https_url(args.ipa_url, "--ipa-url")
    if not re.fullmatch(r"[A-Za-z0-9-]+(?:\.[A-Za-z0-9-]+)+", args.bundle_id):
        parser.error("--bundle-id must be a valid reverse-DNS identifier")
    if not args.version.strip() or not args.title.strip():
        parser.error("--version and --title cannot be empty")

    manifest = {
        "items": [{
            "assets": [{"kind": "software-package", "url": ipa_url}],
            "metadata": {
                "bundle-identifier": args.bundle_id,
                "bundle-version": args.version,
                "kind": "software",
                "title": args.title,
            },
        }],
    }
    args.output.parent.mkdir(parents=True, exist_ok=True)
    with args.output.open("wb") as stream:
        plistlib.dump(manifest, stream, fmt=plistlib.FMT_XML, sort_keys=False)
    print(f"Wrote {args.output}")


if __name__ == "__main__":
    main()
