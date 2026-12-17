#!/usr/bin/env bash
set -euo pipefail

script_dir="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
project="$script_dir/SundayRoomTV.xcodeproj"

if [[ ! -d "$project" ]]; then
  echo "Missing $project"
  echo "Run xcodegen generate from the apple-tv directory first."
  exit 1
fi

xcode-select -p
xcodebuild -version
sdk_version="$(xcrun --sdk appletvos --show-sdk-version)"
echo "tvOS SDK: $sdk_version"

settings_file="$(mktemp)"
trap 'rm -f "$settings_file"' EXIT
xcodebuild \
  -project "$project" \
  -scheme SundayRoomTV \
  -destination 'generic/platform=tvOS Simulator' \
  -showBuildSettings > "$settings_file"

read_setting() {
  sed -n "s/^ *$1 = //p" "$settings_file" | head -n 1
}

bundle_id="$(read_setting PRODUCT_BUNDLE_IDENTIFIER)"
version="$(read_setting MARKETING_VERSION)"
build="$(read_setting CURRENT_PROJECT_VERSION)"
team="$(read_setting DEVELOPMENT_TEAM)"
signing="$(read_setting CODE_SIGN_STYLE)"

[[ "$bundle_id" == "com.sundayroom.tv" ]] || { echo "Unexpected bundle ID: $bundle_id"; exit 1; }
[[ -n "$version" && -n "$build" ]] || { echo "Version or build number is missing"; exit 1; }

echo "Bundle ID: $bundle_id"
echo "Marketing version: $version"
echo "Build number: $build"
echo "Signing style: ${signing:-unset}"
if [[ -z "$team" ]]; then
  echo "Warning: no DEVELOPMENT_TEAM is configured. Select your Apple Developer team in Xcode before archiving."
else
  echo "Development team: $team"
fi

echo "Preflight passed. A signed archive still requires an Apple Developer team and provisioning access."
