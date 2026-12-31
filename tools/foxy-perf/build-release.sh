#!/usr/bin/env bash
set -euo pipefail
output_dir=${1:?output directory}
mkdir -p "$output_dir"
# A fresh runner must never silently rotate the installed application's key.
# Private material lives outside the upload directory and is removed on every exit.
signing_dir=$(mktemp -d "${RUNNER_TEMP:-${TMPDIR:-/tmp}}/fx-signing.XXXXXX")
trap 'rm -rf -- "$signing_dir"' EXIT
python3 tools/signing/release_signing.py prepare-key \
    --output "$signing_dir/release.p12" > "$output_dir/signing-key.json"
export SIGN_KEY_FILE="$signing_dir/release.p12"
unset SIGN_KEY_BASE64
printf '%s\n' 'Pinned Zhongzhou Goose FX release key; temporary signing is prohibited.' > "$output_dir/signing.txt"
git submodule update --init --depth 1 native/rime-prelude
./gradlew '-Dorg.gradle.jvmargs=-Xmx4096m -Dfile.encoding=UTF-8 -XX:+UseParallelGC' \
    -PbuildABI="${BUILD_ABI:-arm64-v8a}" -PbuildCommitHash="$(git rev-parse HEAD)" \
    :app:assembleFxRelease
python3 tools/signing/release_signing.py verify-apk app/build/outputs/apk/fx/release/*.apk \
    > "$output_dir/signing-verification.json"
python3 tools/verify-direct-rime-apk.py app/build/outputs/apk/fx/release/*.apk
python3 tools/audit-direct-rime-link.py app/build/outputs/apk/fx/release/*.apk > "$output_dir/native-link-audit.json"
python3 tools/foxy-perf/apk_profiles.py app/build/outputs/apk/fx/release/*.apk > "$output_dir/packaged-profile-audit.json"
python3 - "$output_dir/packaged-profile-audit.json" <<'PY'
import json, sys
profile = json.load(open(sys.argv[1]))[0]
methods = [m for dex in profile['dex_entries'] for m in dex['app_methods']]
assert any(m.startswith('Lorg/fcitx/fcitx5/android/core/DirectRimeBackend;->sendKey-') for m in methods), 'Mangled key entry missing from packed ART profile'
assert any('DirectRimeBackend$' in m and m.endswith('->invokeSuspend') for m in methods), 'Backend coroutine entries missing from packed ART profile'
PY
cp app/build/outputs/apk/fx/release/*.apk "$output_dir/direct.apk"
cp app/build/outputs/apk/fx/release/build-metadata.json "$output_dir/"
cp native/rime-sdk.lock.json "$output_dir/"
cp native/rime-sdk/sdk-manifest.json "$output_dir/rime-sdk-manifest.json"
cp app/build/intermediates/combined_art_profile/fxRelease/compileFxReleaseArtProfile/baseline-prof.txt "$output_dir/resolved-baseline-prof.txt"
git rev-parse HEAD > "$output_dir/source.txt"
sha256sum "$output_dir/direct.apk" > "$output_dir/sha256.txt"
./gradlew --stop
