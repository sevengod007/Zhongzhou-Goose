"""Pure Python signing contract tests; no Gradle, product build or device required."""
import base64
import hashlib
import json
import os
from pathlib import Path
import stat
import subprocess
import tempfile
import unittest
from unittest.mock import patch

import release_signing as signing


class FixedSigningTest(unittest.TestCase):
    def setUp(self):
        self.temporary = tempfile.TemporaryDirectory()
        self.addCleanup(self.temporary.cleanup)
        self.root = Path(self.temporary.name)
        self.output = self.root / "private.p12"
        self.certificate = b"public synthetic certificate"
        self.policy = {"schema_version": 1, "application_id": "io.github.sandyyur.zhongzhougoose.fx",
                       "key_alias": "zhongzhou-goose-fx", "minimum_version_code": 112,
                       "certificate_sha256": hashlib.sha256(self.certificate).hexdigest()}
        self.env = {"SIGN_KEY_BASE64": base64.b64encode(b"synthetic private key").decode(),
                    "SIGN_KEY_ALIAS": self.policy["key_alias"], "SIGN_KEY_PWD": "not-a-real-password"}

    def run_ok(self, command, **kwargs):
        payload = self.certificate if "-exportcert" in command else b"synthetic CSR proof"
        return subprocess.CompletedProcess(command, 0, payload, b"")

    def signature(self, digest=None):
        return "Signer #1 certificate SHA-256 digest: " + (digest or self.policy["certificate_sha256"]) + "\n"

    def badging(self, package=None, version=112):
        return f"package: name='{package or self.policy['application_id']}' versionCode='{version}' versionName='fixture'\n"

    def xml(self):
        return 'N: android=http://schemas.android.com/apk/res/android\n  E: manifest (line=1)\n    E: application (line=2)\n'

    def inspect(self, apk, signature, badging, policy, xml=None):
        return signing.inspect_reports(apk, signature, badging, policy, self.xml() if xml is None else xml)

    def test_checked_in_policy_pins_the_approved_public_certificate(self):
        policy = signing.load_policy()
        self.assertEqual(self.policy["application_id"], policy["application_id"])
        self.assertEqual("7b961ee3d4961d59eca6a6e4b8f26169d61a5eaa2530df71bf1d9b277da9ff88", policy["certificate_sha256"])

    def test_invalid_policy_is_rejected(self):
        path = self.root / "invalid.json"
        path.write_text(json.dumps(self.policy | {"certificate_sha256": "not-a-fingerprint"}))
        with self.assertRaises(signing.SigningError):
            signing.load_policy(path)

    def test_missing_key_cannot_fall_back_to_generated_key(self):
        with patch.object(signing.subprocess, "run") as run:
            with self.assertRaisesRegex(signing.SigningError, "no temporary key fallback"):
                signing.prepare_key(self.output, self.policy, {})
            run.assert_not_called()
        self.assertFalse(self.output.exists())

    def test_ambiguous_file_and_base64_sources_are_rejected(self):
        with self.assertRaises(signing.SigningError):
            signing.prepare_key(self.output, self.policy, self.env | {"SIGN_KEY_FILE": "another-key"})

    def test_password_is_required_without_printing_it(self):
        with self.assertRaises(signing.SigningError) as raised:
            signing.prepare_key(self.output, self.policy, self.env | {"SIGN_KEY_PWD": ""})
        self.assertNotIn(self.env["SIGN_KEY_PWD"], str(raised.exception))

    def test_alias_is_pinned(self):
        with self.assertRaises(signing.SigningError):
            signing.prepare_key(self.output, self.policy, self.env | {"SIGN_KEY_ALIAS": "perf"})

    def test_malformed_base64_is_rejected(self):
        with self.assertRaises(signing.SigningError):
            signing.prepare_key(self.output, self.policy, self.env | {"SIGN_KEY_BASE64": "@@@"})
        self.assertFalse(self.output.exists())

    def test_missing_file_is_rejected(self):
        env = self.env | {"SIGN_KEY_BASE64": "", "SIGN_KEY_FILE": str(self.root / "missing")}
        with self.assertRaises(signing.SigningError):
            signing.prepare_key(self.output, self.policy, env)

    def test_existing_output_is_never_overwritten(self):
        self.output.write_bytes(b"do not rotate")
        with self.assertRaises(signing.SigningError):
            signing.prepare_key(self.output, self.policy, self.env)
        self.assertEqual(b"do not rotate", self.output.read_bytes())

    def test_empty_key_file_is_rejected(self):
        source = self.root / "empty.p12"
        source.touch()
        env = self.env | {"SIGN_KEY_BASE64": "", "SIGN_KEY_FILE": str(source)}
        with self.assertRaises(signing.SigningError):
            signing.prepare_key(self.output, self.policy, env)

    def test_base64_key_is_private_and_public_report_has_no_credentials(self):
        with patch.object(signing.subprocess, "run", side_effect=self.run_ok) as run:
            report = signing.prepare_key(self.output, self.policy, self.env)
        self.assertEqual(0o600, stat.S_IMODE(self.output.stat().st_mode))
        self.assertEqual(b"synthetic private key", self.output.read_bytes())
        self.assertFalse(report["temporary_key_generated"])
        self.assertNotIn(self.env["SIGN_KEY_PWD"], json.dumps(report))
        self.assertNotIn(self.env["SIGN_KEY_BASE64"], json.dumps(report))
        self.assertEqual(2, run.call_count)
        for call in run.call_args_list:
            self.assertNotIn(self.env["SIGN_KEY_PWD"], call.args[0])
            self.assertIn("-storepass:env", call.args[0])
        self.assertIn("-certreq", run.call_args_list[1].args[0])

    def test_local_key_uses_the_same_certificate_checks(self):
        source = self.root / "source.p12"
        source.write_bytes(b"stable local key")
        env = self.env | {"SIGN_KEY_BASE64": "", "SIGN_KEY_FILE": str(source)}
        with patch.object(signing.subprocess, "run", side_effect=self.run_ok):
            signing.prepare_key(self.output, self.policy, env)
        self.assertEqual(source.read_bytes(), self.output.read_bytes())
        self.assertTrue(source.exists())

    def test_wrong_password_removes_prepared_key_and_withholds_tool_output(self):
        failed = subprocess.CompletedProcess([], 1, b"private contents", b"secret password")
        with patch.object(signing.subprocess, "run", return_value=failed):
            with self.assertRaises(signing.SigningError) as raised:
                signing.prepare_key(self.output, self.policy, self.env)
        self.assertFalse(self.output.exists())
        self.assertNotIn("secret password", str(raised.exception))

    def test_wrong_certificate_is_rejected_and_prepared_key_removed(self):
        wrong = subprocess.CompletedProcess([], 0, b"a different public certificate", b"")
        with patch.object(signing.subprocess, "run", return_value=wrong):
            with self.assertRaisesRegex(signing.SigningError, "refusing key rotation"):
                signing.prepare_key(self.output, self.policy, self.env)
        self.assertFalse(self.output.exists())

    def test_certificate_only_entry_cannot_pass_private_key_proof(self):
        results = [subprocess.CompletedProcess([], 0, self.certificate, b""),
                   subprocess.CompletedProcess([], 1, b"", b"no private key")]
        with patch.object(signing.subprocess, "run", side_effect=results):
            with self.assertRaisesRegex(signing.SigningError, "cannot sign"):
                signing.prepare_key(self.output, self.policy, self.env)
        self.assertFalse(self.output.exists())

    def apk(self):
        path = self.root / "fixture.apk"
        path.write_bytes(b"synthetic APK bytes; not an installable product")
        return path

    def test_verified_apk_report_binds_bytes_package_certificate_and_version(self):
        apk = self.apk()
        report = self.inspect(apk, self.signature(), self.badging(), self.policy)
        self.assertEqual(hashlib.sha256(apk.read_bytes()).hexdigest(), report["apk_sha256"])
        self.assertEqual(112, report["version_code"])
        self.assertTrue(report["signature_verified"])

    def test_rotated_apk_certificate_is_rejected(self):
        with self.assertRaises(signing.SigningError):
            self.inspect(self.apk(), self.signature("a" * 64), self.badging(), self.policy)

    def test_wrong_package_debug_and_lab_are_not_release_updates(self):
        for package in ["io.github.sandyyur.zhongzhougoose", self.policy["application_id"] + ".debug",
                        self.policy["application_id"] + ".lab", "io.github.sevengod007.zhongzhougoose.stroketest"]:
            with self.subTest(package=package), self.assertRaises(signing.SigningError):
                self.inspect(self.apk(), self.signature(), self.badging(package), self.policy)

    def test_debuggable_release_package_is_also_rejected(self):
        with self.assertRaises(signing.SigningError):
            self.inspect(self.apk(), self.signature(), self.badging() + "application-debuggable\n", self.policy)

    def test_each_current_abi_keeps_its_existing_version_floor(self):
        policy = signing.load_policy()
        for abi, floor in {"armeabi-v7a": 111, "arm64-v8a": 112, "x86": 113, "x86_64": 114}.items():
            with self.subTest(abi=abi):
                report = self.inspect(self.apk(), self.signature(policy["certificate_sha256"]),
                                      self.badging(version=floor) + f"native-code: '{abi}'\n", policy)
                self.assertEqual(abi, report["abi"])
                self.assertEqual(floor, report["version_code"])
                with self.assertRaises(signing.SigningError):
                    self.inspect(self.apk(), self.signature(policy["certificate_sha256"]),
                                 self.badging(version=floor - 1) + f"native-code: '{abi}'\n", policy)

    def test_missing_unknown_and_multiple_abis_fail_closed(self):
        policy = signing.load_policy()
        for native in ["", "native-code: 'mips'\n", "native-code: 'arm64-v8a' 'armeabi-v7a'\n"]:
            with self.subTest(native=native), self.assertRaises(signing.SigningError):
                self.inspect(self.apk(), self.signature(policy["certificate_sha256"]), self.badging() + native, policy)

    def test_abi_policy_cannot_lower_the_existing_arm64_floor(self):
        policy = signing.load_policy()
        policy["minimum_version_code_by_abi"]["arm64-v8a"] = 111
        path = self.root / "weakened.json"
        path.write_text(json.dumps(policy))
        with self.assertRaises(signing.SigningError):
            signing.load_policy(path)

    def test_version_downgrade_below_known_floor_is_rejected(self):
        with self.assertRaises(signing.SigningError):
            self.inspect(self.apk(), self.signature(), self.badging(version=111), self.policy)

    def test_future_version_code_is_accepted(self):
        report = self.inspect(self.apk(), self.signature(), self.badging(version=122), self.policy)
        self.assertEqual(122, report["version_code"])

    def test_unsigned_apk_is_rejected_before_manifest_inspection(self):
        invalid = subprocess.CompletedProcess([], 1, self.signature(), "signature invalid")
        with patch.object(signing.subprocess, "run", return_value=invalid) as run:
            with self.assertRaisesRegex(signing.SigningError, "cryptographic"):
                signing.verify_apk(self.apk(), self.policy, "apksigner", "aapt2")
        self.assertEqual(1, run.call_count)

    def test_verify_apk_checks_process_results_before_parsing_public_reports(self):
        results = [subprocess.CompletedProcess([], 0, self.signature(), ""),
                   subprocess.CompletedProcess([], 0, self.badging(), ""),
                   subprocess.CompletedProcess([], 0, self.xml(), "")]
        with patch.object(signing.subprocess, "run", side_effect=results) as run:
            report = signing.verify_apk(self.apk(), self.policy, "apksigner", "aapt2")
        self.assertTrue(report["signature_verified"])
        self.assertIn("verify", run.call_args_list[0].args[0])

    def test_actual_version_name_is_part_of_the_verified_report(self):
        report = self.inspect(self.apk(), self.signature(), self.badging(), self.policy)
        self.assertEqual("fixture", report["version_name"])

    def test_test_only_and_instrumentation_are_not_release_updates(self):
        for namespace in ['android:', 'http://schemas.android.com/apk/res/android:']:
            for addition in [f'      A: {namespace}testOnly(0x01010272)=(type 0x12)0xffffffff\n',
                             '    E: instrumentation (line=3)\n',
                             f'      A: {namespace}debuggable(0x0101000f)=true\n']:
                with self.subTest(addition=addition), self.assertRaises(signing.SigningError):
                    self.inspect(self.apk(), self.signature(), self.badging(), self.policy, self.xml() + addition)

    def test_explicit_false_test_only_and_debuggable_are_accepted(self):
        for namespace in ['android:', 'http://schemas.android.com/apk/res/android:']:
            xml = self.xml() + f'      A: {namespace}testOnly(0x01010272)=(type 0x12)0x0\n'
            xml += f'      A: {namespace}debuggable(0x0101000f)=false\n'
            with self.subTest(namespace=namespace):
                self.assertTrue(self.inspect(self.apk(), self.signature(), self.badging(), self.policy, xml)["signature_verified"])

    def test_uninspectable_binary_manifest_fails_closed(self):
        with self.assertRaises(signing.SigningError):
            self.inspect(self.apk(), self.signature(), self.badging(), self.policy, "")

    def test_aapt2_failures_are_rejected(self):
        for xml_failure in [False, True]:
            results = [subprocess.CompletedProcess([], 0, self.signature(), "")]
            if xml_failure:
                results.append(subprocess.CompletedProcess([], 0, self.badging(), ""))
            results.append(subprocess.CompletedProcess([], 1, "", "unreadable manifest"))
            with self.subTest(xml_failure=xml_failure), patch.object(signing.subprocess, "run", side_effect=results):
                with self.assertRaisesRegex(signing.SigningError, "manifest"):
                    signing.verify_apk(self.apk(), self.policy, "apksigner", "aapt2")

    def test_release_script_fails_before_git_or_gradle_without_a_key(self):
        env = {k: v for k, v in os.environ.items() if not k.startswith("SIGN_KEY_")}
        env["RUNNER_TEMP"] = str(self.root)
        result = subprocess.run(["bash", str(signing.ROOT / "tools/foxy-perf/build-release.sh"),
                                 str(self.root / "artifacts")], cwd=signing.ROOT, env=env,
                                capture_output=True, text=True)
        self.assertNotEqual(0, result.returncode)
        self.assertIn("no temporary key fallback", result.stderr)
        self.assertFalse(list(self.root.glob("fx-signing.*")))
        self.assertFalse(list((self.root / "artifacts").glob("*.p12")))

    def test_both_release_workflows_use_only_fx_secret_names(self):
        for name in ["ci.yml", "foxy-release-perf.yml"]:
            text = (signing.ROOT / ".github/workflows" / name).read_text()
            self.assertIn("secrets.FX_SIGNING_KEY", text)
            self.assertIn("secrets.FX_KEY_ALIAS", text)
            self.assertIn("secrets.FX_KEY_PASSWORD", text)
            self.assertNotIn("secrets.SIGNING_KEY", text)
            self.assertNotIn("REQUIRE_RELEASE_SIGNING: 'false'", text)
        helper = (signing.ROOT / "tools/foxy-perf/build-release.sh").read_text()
        self.assertNotIn("-genkeypair", helper)
        self.assertIn("release_signing.py verify-apk", helper)
        publisher = (signing.ROOT / "tools/foxy-perf/prepare-release-assets.py").read_text()
        self.assertIn("verify_apk(apk, policy)", publisher)


if __name__ == "__main__":
    unittest.main()
