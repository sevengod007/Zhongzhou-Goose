"""Release assembly tests use ZIP fixtures and mocked signature inspection only."""
import contextlib
import hashlib
import importlib.util
import io
import json
from pathlib import Path
import sys
import tempfile
import unittest
from unittest.mock import patch
import zipfile

import release_signing

spec = importlib.util.spec_from_file_location("release_assets", release_signing.ROOT / "tools/foxy-perf/prepare-release-assets.py")
assets = importlib.util.module_from_spec(spec)
spec.loader.exec_module(assets)


class ReleaseAssetsSigningTest(unittest.TestCase):
    def setUp(self):
        self.temporary = tempfile.TemporaryDirectory()
        self.addCleanup(self.temporary.cleanup)
        self.root = Path(self.temporary.name)
        self.artifacts = self.root / "artifacts"
        self.output = self.root / "published"
        self.commit = "a" * 40

    def fixture(self, abi="arm64-v8a", folder=None, version="fx-fixture", commit=None):
        directory = self.artifacts / (folder or abi)
        directory.mkdir(parents=True)
        apk = directory / "direct.apk"
        with zipfile.ZipFile(apk, "w") as archive:
            archive.writestr(f"lib/{abi}/libdirect-rime.so", b"synthetic-not-an-ELF")
        (directory / "build-metadata.json").write_text(json.dumps({"versionName": version,
                                                                   "commitHash": commit or self.commit}))
        return apk

    def verified(self, apk, policy):
        abi = assets.detect_abi(apk)
        return {"application_id": policy["application_id"], "certificate_sha256": policy["certificate_sha256"],
                "abi": abi, "version_name": "fx-fixture", "version_code": policy["minimum_version_code_by_abi"][abi],
                "signature_verified": True, "apk_sha256": hashlib.sha256(apk.read_bytes()).hexdigest()}

    def assemble(self, expected="arm64-v8a", verify=None):
        argv = ["prepare-release-assets.py", "--artifacts", str(self.artifacts), "--output", str(self.output),
                "--expected-abis", expected, "--expected-commit", self.commit]
        with patch.object(sys, "argv", argv), patch.object(assets, "verify_apk", side_effect=verify or self.verified) as check:
            with contextlib.redirect_stdout(io.StringIO()), contextlib.redirect_stderr(io.StringIO()):
                assets.main()
        return check

    def preserve_output(self):
        self.output.mkdir()
        marker = self.output / "existing-release.txt"
        marker.write_text("preserve on failed validation")
        return marker

    def test_real_apk_is_rechecked_and_public_report_is_written(self):
        apk = self.fixture()
        check = self.assemble()
        self.assertEqual(apk, check.call_args.args[0])
        self.assertEqual("fx-fixture\n", (self.output / "version.txt").read_text())
        report = json.loads((self.output / "signing-verification.json").read_text())
        self.assertEqual(hashlib.sha256(apk.read_bytes()).hexdigest(), report["arm64-v8a"]["apk_sha256"])
        self.assertEqual(1, len(list(self.output.glob("*.apk"))))

    def test_different_abi_version_codes_do_not_require_false_equality(self):
        self.fixture()
        self.fixture("x86_64")
        self.assemble("arm64-v8a,x86_64")
        report = json.loads((self.output / "signing-verification.json").read_text())
        self.assertEqual({112, 114}, {x["version_code"] for x in report.values()})

    def test_four_abi_release_keeps_all_current_mainline_targets(self):
        abis = ["arm64-v8a", "armeabi-v7a", "x86", "x86_64"]
        for abi in abis:
            self.fixture(abi)
        check = self.assemble(",".join(abis))
        self.assertEqual(4, check.call_count)
        report = json.loads((self.output / "signing-verification.json").read_text())
        self.assertEqual(set(abis), set(report))
        self.assertEqual({111, 112, 113, 114}, {item["version_code"] for item in report.values()})

    def test_manifest_abi_must_match_actual_native_libraries(self):
        self.fixture()
        marker = self.preserve_output()
        def wrong_abi(apk, policy):
            return self.verified(apk, policy) | {"abi": "armeabi-v7a"}
        with self.assertRaises(SystemExit):
            self.assemble(verify=wrong_abi)
        self.assertTrue(marker.is_file())

    def test_invalid_actual_certificate_preserves_existing_release(self):
        self.fixture()
        marker = self.preserve_output()
        def invalid(apk, policy):
            raise release_signing.SigningError("unexpected signer")
        with self.assertRaises(release_signing.SigningError):
            self.assemble(verify=invalid)
        self.assertTrue(marker.is_file())

    def test_manifest_sidecar_version_mismatch_preserves_existing_release(self):
        self.fixture(version="false-sidecar")
        marker = self.preserve_output()
        with self.assertRaises(SystemExit):
            self.assemble()
        self.assertTrue(marker.is_file())

    def test_duplicate_abi_preserves_existing_release(self):
        self.fixture()
        self.fixture(folder="duplicate")
        marker = self.preserve_output()
        with self.assertRaises(SystemExit):
            self.assemble()
        self.assertTrue(marker.is_file())

    def test_missing_abi_preserves_existing_release(self):
        self.fixture()
        marker = self.preserve_output()
        with self.assertRaises(SystemExit):
            self.assemble("arm64-v8a,x86_64")
        self.assertTrue(marker.is_file())

    def test_unexpected_abi_preserves_existing_release(self):
        self.fixture()
        self.fixture("x86_64")
        marker = self.preserve_output()
        with self.assertRaises(SystemExit):
            self.assemble()
        self.assertTrue(marker.is_file())

    def test_wrong_commit_preserves_existing_release(self):
        self.fixture(commit="b" * 40)
        marker = self.preserve_output()
        with self.assertRaises(SystemExit):
            self.assemble()
        self.assertTrue(marker.is_file())

    def test_disagreeing_versions_preserve_existing_release(self):
        self.fixture()
        self.fixture("x86_64", version="another")
        marker = self.preserve_output()
        def inspect(apk, policy):
            report = self.verified(apk, policy)
            report["version_name"] = json.loads((apk.parent / "build-metadata.json").read_text())["versionName"]
            return report
        with self.assertRaises(SystemExit):
            self.assemble("arm64-v8a,x86_64", inspect)
        self.assertTrue(marker.is_file())

    def test_signature_json_sidecar_cannot_bypass_actual_verification(self):
        apk = self.fixture()
        (apk.parent / "signing-verification.json").write_text('{"signature_verified":true}')
        def invalid(apk, policy):
            raise release_signing.SigningError("actual APK invalid")
        with self.assertRaises(release_signing.SigningError):
            self.assemble(verify=invalid)
        self.assertFalse(self.output.exists())


if __name__ == "__main__":
    unittest.main()
