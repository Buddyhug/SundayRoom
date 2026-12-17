#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
ROOT=$(CDPATH= cd -- "$SCRIPT_DIR/.." && pwd)
APPLE_DIR="$ROOT/apple-tv"
PROJECT="$APPLE_DIR/SundayRoomTV.xcodeproj"
SPEC="$APPLE_DIR/project.yml"
SCHEME="${SUNDAYROOM_SCHEME:-SundayRoomTV}"
CONFIGURATION="${SUNDAYROOM_CONFIGURATION:-Release}"
BUILD_DIR="${SUNDAYROOM_TESTFLIGHT_BUILD_DIR:-$ROOT/build/TestFlight}"
DERIVED_DATA="$BUILD_DIR/DerivedData"
ARCHIVE_PATH="${SUNDAYROOM_ARCHIVE_PATH:-$BUILD_DIR/SundayRoomTV.xcarchive}"
EXPORT_PATH="${SUNDAYROOM_EXPORT_PATH:-$BUILD_DIR/export}"
EXPORT_OPTIONS="${SUNDAYROOM_EXPORT_OPTIONS_PLIST:-}"
RUN_ARCHIVE=0
RUN_EXPORT=0
SKIP_GENERATE=0
ALLOW_NO_SIMULATOR=0

say() {
    printf '%s\n' "[SundayRoom] $*"
}

warn() {
    printf '%s\n' "[SundayRoom] warning: $*" >&2
}

die() {
    printf '%s\n' "[SundayRoom] error: $*" >&2
    exit 1
}

usage() {
    cat <<'EOF'
Usage: ./apple-tv/testflight-preflight.sh [options]

Checks the tvOS project, builds the simulator test bundle, and runs available
Apple TV simulator tests. It never prints credentials, provider URLs, or API
key values.

Options:
  --archive              Create a signed Release archive after tests.
  --export               Export an existing/new archive using
                         SUNDAYROOM_EXPORT_OPTIONS_PLIST.
  --no-generate          Reuse the existing SundayRoomTV.xcodeproj.
  --allow-no-simulator   Pass when no Apple TV simulator runtime is installed.
  -h, --help             Show this help.

Environment:
  SUNDAYROOM_TEAM_ID                 Optional signing team override.
  SUNDAYROOM_EXPORT_OPTIONS_PLIST   ExportOptions.plist for --export.
  SUNDAYROOM_ARCHIVE_PATH            Archive output path.
  SUNDAYROOM_EXPORT_PATH             Export output directory.
  SUNDAYROOM_TESTFLIGHT_BUILD_DIR   Derived data and default output root.
EOF
}

while [ "$#" -gt 0 ]; do
    case "$1" in
        --archive)
            RUN_ARCHIVE=1
            ;;
        --export)
            RUN_EXPORT=1
            ;;
        --no-generate)
            SKIP_GENERATE=1
            ;;
        --allow-no-simulator)
            ALLOW_NO_SIMULATOR=1
            ;;
        -h|--help)
            usage
            exit 0
            ;;
        *)
            die "unknown option: $1"
            ;;
    esac
    shift
done

[ "$(uname -s)" = "Darwin" ] || die "run this script on the Mac that has Xcode"
[ -f "$SPEC" ] || die "missing $SPEC"

for command_name in xcode-select xcodebuild xcrun; do
    command -v "$command_name" >/dev/null 2>&1 || die "missing command: $command_name"
done

if [ "$SKIP_GENERATE" -eq 0 ]; then
    command -v xcodegen >/dev/null 2>&1 || die "xcodegen is required; install it or use --no-generate"
fi

mkdir -p "$BUILD_DIR"
cd "$APPLE_DIR"

say "Checking Xcode and tvOS SDK"
xcode-select -p >/dev/null
xcodebuild -version
xcrun --sdk appletvos --show-sdk-version

if [ "$SKIP_GENERATE" -eq 0 ]; then
    say "Generating tvOS project"
    xcodegen generate --spec "$SPEC"
fi
[ -d "$PROJECT" ] || die "missing generated project: $PROJECT"

grep -Fq 'PRODUCT_BUNDLE_IDENTIFIER: com.sundayroom.tv' "$SPEC" || die "unexpected tvOS bundle identifier"

say "Building tvOS simulator tests"
xcodebuild \
    -project "$PROJECT" \
    -scheme "$SCHEME" \
    -destination 'generic/platform=tvOS Simulator' \
    -configuration Debug \
    -derivedDataPath "$DERIVED_DATA" \
    CODE_SIGNING_ALLOWED=NO \
    build-for-testing

SIMULATOR_ID=$(xcrun simctl list devices available -j | python3 -c 'import json,sys; groups=json.load(sys.stdin)["devices"]; print(next((device["udid"] for group in groups.values() for device in group if "Apple TV" in device["name"]), ""))')
if [ -z "$SIMULATOR_ID" ]; then
    if [ "$ALLOW_NO_SIMULATOR" -eq 1 ]; then
        warn "no available Apple TV simulator runtime; simulator tests were skipped"
    else
        die "no available Apple TV simulator runtime; install one or use --allow-no-simulator"
    fi
else
    say "Running Apple TV simulator tests"
    xcodebuild \
        -project "$PROJECT" \
        -scheme "$SCHEME" \
        -configuration Debug \
        -derivedDataPath "$DERIVED_DATA" \
        -destination "platform=tvOS Simulator,id=$SIMULATOR_ID" \
        CODE_SIGNING_ALLOWED=NO \
        test-without-building
fi

if [ "$RUN_ARCHIVE" -eq 1 ]; then
    say "Creating Release archive"
    rm -rf "$ARCHIVE_PATH"
    archive_team_args=()
    if [ -n "${SUNDAYROOM_TEAM_ID:-}" ]; then
        archive_team_args+=(DEVELOPMENT_TEAM="$SUNDAYROOM_TEAM_ID")
    fi
    xcodebuild \
        -project "$PROJECT" \
        -scheme "$SCHEME" \
        -configuration "$CONFIGURATION" \
        -destination 'generic/platform=tvOS' \
        -archivePath "$ARCHIVE_PATH" \
        "${archive_team_args[@]}" \
        archive
    [ -f "$ARCHIVE_PATH/Info.plist" ] || die "archive did not produce Info.plist"
    BUNDLE_ID=$(plutil -extract ApplicationProperties.CFBundleIdentifier raw -o - "$ARCHIVE_PATH/Info.plist")
    [ "$BUNDLE_ID" = "com.sundayroom.tv" ] || die "archive bundle identifier did not match"
    say "Archive ready at $ARCHIVE_PATH"
fi

if [ "$RUN_EXPORT" -eq 1 ]; then
    [ -n "$EXPORT_OPTIONS" ] || die "set SUNDAYROOM_EXPORT_OPTIONS_PLIST before using --export"
    [ -f "$EXPORT_OPTIONS" ] || die "export options file does not exist"
    [ -f "$ARCHIVE_PATH/Info.plist" ] || die "archive is required before export"
    rm -rf "$EXPORT_PATH"
    say "Exporting archive"
    xcodebuild \
        -exportArchive \
        -archivePath "$ARCHIVE_PATH" \
        -exportOptionsPlist "$EXPORT_OPTIONS" \
        -exportPath "$EXPORT_PATH"
    say "Export ready at $EXPORT_PATH"
fi

say "TestFlight preflight passed"
if [ "$RUN_ARCHIVE" -eq 0 ] && [ "$RUN_EXPORT" -eq 0 ]; then
    say "Use Xcode Organizer to archive and upload after signing is configured"
fi
