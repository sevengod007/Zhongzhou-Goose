#!/usr/bin/env python3
"""Fail closed on missing/rotated FX release keys; verify APK identity before upload."""
import argparse
import base64
import hashlib
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import sys

ROOT = Path(__file__).resolve().parents[2]
DEFAULT_POLICY = Path(__file__).with_name("release-signing.json")
sys.path.insert(0, str(ROOT / "tools/input-perf"))
from apk_signers import signer_sha256


class SigningError(ValueError):
    pass


def load_policy(path=DEFAULT_POLICY):
    policy = json.loads(Path(path).read_text(encoding="utf-8"))
    if (policy.get("schema_version") != 1
            or not re.fullmatch(r"[a-zA-Z]\w*(?:\.[a-zA-Z]\w*)+", policy.get("application_id", ""))
            or not re.fullmatch(r"[0-9a-f]{64}", policy.get("certificate_sha256", ""))
            or not policy.get("key_alias")
            or type(policy.get("minimum_version_code")) is not int
            or policy["minimum_version_code"] < 1):
        raise SigningError("Invalid public release-signing policy")
    floors = policy.get("minimum_version_code_by_abi")
    if floors is not None and (not isinstance(floors, dict)
            or set(floors) != {"armeabi-v7a", "arm64-v8a", "x86", "x86_64"}
            or any(type(value) is not int or value < 1 for value in floors.values())
            or floors["arm64-v8a"] < policy["minimum_version_code"]):
        raise SigningError("Invalid per-ABI FX release version floors")
    return policy


def require_certificate(digest, policy):
    if digest != policy["certificate_sha256"]:
        raise SigningError("Signing certificate differs from the pinned FX certificate; refusing key rotation")


def prepare_key(output, policy, environ=None):
    """Decode/copy only into a private temporary directory outside release artifacts."""
    env = dict(os.environ if environ is None else environ)
    encoded, source = env.get("SIGN_KEY_BASE64", ""), env.get("SIGN_KEY_FILE", "")
    if bool(encoded) == bool(source):
        raise SigningError("Set exactly one of SIGN_KEY_BASE64 or SIGN_KEY_FILE; no temporary key fallback")
    if not env.get("SIGN_KEY_PWD") or env.get("SIGN_KEY_ALIAS") != policy["key_alias"]:
        raise SigningError("Missing signing password or wrong FX signing alias")
    output = Path(output)
    if output.exists():
        raise SigningError("Refusing to replace an existing prepared keystore")
    try:
        raw = base64.b64decode(encoded, validate=True) if encoded else Path(source).read_bytes()
    except (OSError, ValueError):
        raise SigningError("Cannot read the configured keystore; details withheld") from None
    if not raw:
        raise SigningError("Configured keystore is empty")
    created = False
    try:
        fd = os.open(output, os.O_WRONLY | os.O_CREAT | os.O_EXCL, 0o600)
        created = True
        with os.fdopen(fd, "wb") as stream:
            stream.write(raw)
        base = ["keytool", "-keystore", str(output), "-storepass:env", "SIGN_KEY_PWD",
                "-alias", env["SIGN_KEY_ALIAS"]]
        certificate = subprocess.run([*base, "-exportcert"], env=env, capture_output=True)
        if certificate.returncode or not certificate.stdout:
            raise SigningError("Keystore cannot export the FX certificate; details withheld")
        digest = hashlib.sha256(certificate.stdout).hexdigest()
        require_certificate(digest, policy)
        # A public-only entry is insufficient: prove the private key is usable too.
        proof = subprocess.run([*base, "-certreq", "-keypass:env", "SIGN_KEY_PWD"],
                               env=env, capture_output=True)
        if proof.returncode or not proof.stdout:
            raise SigningError("FX private key cannot sign; details withheld")
        return {"schema_version": 1, "certificate_sha256": digest,
                "key_alias": policy["key_alias"], "temporary_key_generated": False}
    except BaseException:
        if created:
            output.unlink(missing_ok=True)
        raise


def sdk_tool(name, explicit=None):
    if explicit:
        return str(explicit)
    executable = shutil.which(name)
    if executable:
        return executable
    for variable in ("ANDROID_SDK_ROOT", "ANDROID_HOME"):
        if root := os.environ.get(variable):
            candidate = Path(root) / "build-tools" / "36.1.0" / name
            if candidate.is_file():
                return str(candidate)
    raise SigningError(f"Missing {name}; install Android build-tools 36.1.0")


def inspect_reports(apk, signature_report, badging_report, policy, xml_report):
    digest = signer_sha256(signature_report)
    require_certificate(digest, policy)
    identity = re.search(r"^package: name='([^']+)' versionCode='([0-9]+)' versionName='([^']*)'", badging_report, re.MULTILINE)
    if not identity or identity[1] != policy["application_id"]:
        raise SigningError("APK package is not the pinned FX release application")
    if "application-debuggable" in badging_report:
        raise SigningError("Debuggable APK cannot be distributed as an FX release")
    if not re.search(r"^\s*E: manifest(?:\s|$)", xml_report, re.MULTILINE):
        raise SigningError("Cannot inspect the actual binary Android manifest")
    if re.search(r"^\s*E: instrumentation(?:\s|$)", xml_report, re.MULTILINE):
        raise SigningError("Instrumentation APK is not an FX release")
    attribute = r"^\s*A: (?:android:|http://schemas\.android\.com/apk/res/android:)(testOnly|debuggable)\b[^\n]*=([^\n]+)$"
    for match in re.finditer(attribute, xml_report, re.MULTILINE):
        # aapt2 prints compiled booleans as 0x0/0xffffffff; fail closed on unfamiliar values.
        value = match[2].strip()
        if not re.fullmatch(r'(?:\(type 0x12\))?(?:0x0+|0|false|"false")', value):
            raise SigningError(f"APK android:{match[1]} must be false")
    version = int(identity[2])
    minimum_version = policy["minimum_version_code"]
    abi = None
    if floors := policy.get("minimum_version_code_by_abi"):
        native = re.search(r"^native-code:\s*(.+)$", badging_report, re.MULTILINE)
        abis = re.findall(r"'([^']+)'", native[1]) if native else []
        if len(abis) != 1 or abis[0] not in floors:
            raise SigningError("FX release must contain exactly one supported ABI")
        abi = abis[0]
        minimum_version = floors[abi]
    if version < minimum_version:
        raise SigningError("APK versionCode is below the FX release floor")
    return {"schema_version": 1, "application_id": identity[1], "version_code": version,
            "abi": abi,
            "version_name": identity[3], "test_only": False, "instrumentation": False,
            "certificate_sha256": digest, "apk_sha256": hashlib.sha256(Path(apk).read_bytes()).hexdigest(),
            "apk_size_bytes": Path(apk).stat().st_size, "signature_verified": True}


def verify_apk(apk, policy, apksigner=None, aapt2=None):
    signed = subprocess.run([sdk_tool("apksigner", apksigner), "verify", "--verbose", "--print-certs", str(apk)],
                            capture_output=True, text=True)
    if signed.returncode:
        raise SigningError("APK cryptographic signature verification failed")
    manifest = subprocess.run([sdk_tool("aapt2", aapt2), "dump", "badging", str(apk)],
                              capture_output=True, text=True)
    if manifest.returncode:
        raise SigningError("Cannot inspect the signed APK manifest")
    xml = subprocess.run([sdk_tool("aapt2", aapt2), "dump", "xmltree", str(apk), "--file", "AndroidManifest.xml"],
                         capture_output=True, text=True)
    if xml.returncode:
        raise SigningError("Cannot inspect the signed APK binary manifest")
    return inspect_reports(apk, signed.stdout, manifest.stdout, policy, xml.stdout)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--policy", type=Path, default=DEFAULT_POLICY)
    commands = parser.add_subparsers(dest="command", required=True)
    key = commands.add_parser("prepare-key")
    key.add_argument("--output", type=Path, required=True)
    apk = commands.add_parser("verify-apk")
    apk.add_argument("apk", type=Path)
    apk.add_argument("--apksigner")
    apk.add_argument("--aapt2")
    args = parser.parse_args()
    try:
        policy = load_policy(args.policy)
        report = (prepare_key(args.output, policy) if args.command == "prepare-key" else
                  verify_apk(args.apk, policy, args.apksigner, args.aapt2))
    except (OSError, ValueError) as error:
        print(f"Release signing rejected: {error}", file=sys.stderr)
        return 1
    print(json.dumps(report, indent=2))
    return 0


if __name__ == "__main__":
    sys.exit(main())
