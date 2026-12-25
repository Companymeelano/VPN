import plistlib
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

SCRIPT = Path(__file__).resolve().parents[1] / "make-ios-ota-manifest.py"


class OtaManifestTests(unittest.TestCase):
    def test_writes_install_manifest_for_ipa_url(self):
        with tempfile.TemporaryDirectory() as temp:
            target = Path(temp) / "manifest.plist"
            subprocess.run([
                sys.executable, str(SCRIPT),
                "--ipa-url", "https://downloads.example/app.ipa",
                "--bundle-id", "ir.meelano.vpn",
                "--version", "2.9.16",
                "--output", str(target),
            ], check=True, capture_output=True, text=True)
            manifest = plistlib.loads(target.read_bytes())
            item = manifest["items"][0]
            self.assertEqual("https://downloads.example/app.ipa", item["assets"][0]["url"])
            self.assertEqual("ir.meelano.vpn", item["metadata"]["bundle-identifier"])
            self.assertEqual("2.9.16", item["metadata"]["bundle-version"])

    def test_rejects_http_and_malformed_bundle_id(self):
        for args in (
            ["--ipa-url", "http://downloads.example/app.ipa", "--bundle-id", "ir.meelano.vpn"],
            ["--ipa-url", "https://downloads.example/app.ipa", "--bundle-id", "not a bundle"],
        ):
            with tempfile.TemporaryDirectory() as temp:
                result = subprocess.run([
                    sys.executable, str(SCRIPT), *args, "--version", "1",
                    "--output", str(Path(temp) / "invalid.plist"),
                ], capture_output=True, text=True)
                self.assertNotEqual(0, result.returncode)
                self.assertFalse((Path(temp) / "invalid.plist").exists())


if __name__ == "__main__":
    unittest.main()
