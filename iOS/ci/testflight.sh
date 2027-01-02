#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "$0")/.."
mode="${1:?Specify archive or upload}"
bundle_id=com.lunesu.PengChauFerry
team_id=FE3JVHBHV2
archive_path="$RUNNER_TEMP/PengChauFerry.xcarchive"
app_path="$archive_path/Products/Applications/PengChauFerry.app"
archive_options=(
  -project PengChauFerry.xcodeproj -scheme PengChauFerry
  -configuration Release -destination 'generic/platform=iOS'
  -archivePath "$archive_path"
)

fail() {
  echo "$*" >&2
  exit 1
}

xcode_version="$(xcodebuild -version)"
printf '%s\n' "$xcode_version"
xcode_major="$(awk '/^Xcode / { split($2, version, "."); print version[1] }' <<< "$xcode_version")"
[[ $xcode_major =~ ^[0-9]+$ && $xcode_major -ge 26 ]] || fail "Xcode 26 or later is required."

verify_archive() {
  local archived_id
  archived_id="$(/usr/libexec/PlistBuddy -c 'Print :CFBundleIdentifier' "$app_path/Info.plist")"
  [[ $archived_id == "$bundle_id" ]] || fail "Unexpected archive bundle identifier."
  plutil -lint "$app_path/PrivacyInfo.xcprivacy"
}

if [[ $mode == archive ]]; then
  xcodebuild "${archive_options[@]}" CODE_SIGNING_ALLOWED=NO archive
  verify_archive
  ditto -c -k --keepParent "$archive_path" "$RUNNER_TEMP/PengChauFerry-unsigned.zip"
  exit
fi

[[ $mode == upload ]] || fail "Unknown build mode."
[[ ${GITHUB_REF:-} == refs/heads/master ]] || fail "TestFlight uploads use the master branch."
[[ ${IOS_VERSION:-} =~ ^[0-9]+(\.[0-9]+){1,2}$ ]] || fail "Set the App Store version, for example 1.11."
[[ ${IOS_BUILD_NUMBER:-} =~ ^[1-9][0-9]*$ ]] || fail "Set a positive App Store build number."

required_secrets=(
  IOS_CERTIFICATE_BASE64 IOS_CERTIFICATE_PASSWORD IOS_PROVISIONING_PROFILE_BASE64
  ASC_PRIVATE_KEY ASC_KEY_ID ASC_ISSUER_ID
)
for secret in "${required_secrets[@]}"; do
  [[ -n ${!secret:-} ]] || fail "Configure $secret in the testflight GitHub environment."
done
[[ $ASC_KEY_ID =~ ^[A-Z0-9]+$ ]] || fail "Invalid App Store Connect key ID."

umask 077
signing_dir="$(mktemp -d "$RUNNER_TEMP/ios-signing.XXXXXX")"
signing_keychain="$signing_dir/signing.keychain-db"
api_key_file="$HOME/.appstoreconnect/private_keys/AuthKey_$ASC_KEY_ID.p8"
installed_profile=""
cleanup() {
  security delete-keychain "$signing_keychain" >/dev/null 2>&1 || true
  if [[ -n $installed_profile ]]; then rm -f "$installed_profile"; fi
  rm -f "$api_key_file"
  rm -rf "$signing_dir"
}
trap cleanup EXIT

printf '%s' "$IOS_CERTIFICATE_BASE64" | base64 -D > "$signing_dir/distribution.p12"
printf '%s' "$IOS_PROVISIONING_PROFILE_BASE64" | base64 -D > "$signing_dir/app.mobileprovision"
security cms -D -i "$signing_dir/app.mobileprovision" > "$signing_dir/profile.plist"

profile_uuid="$(python3 - "$signing_dir/profile.plist" "$team_id" "$bundle_id" <<'PY'
import datetime
import plistlib
import sys
import uuid

with open(sys.argv[1], "rb") as file:
    profile = plistlib.load(file)
team, bundle_id = sys.argv[2:]
entitlements = profile["Entitlements"]
if team not in profile["TeamIdentifier"] or entitlements["application-identifier"] != f"{team}.{bundle_id}":
    sys.exit("The provisioning profile does not match the app and Apple team.")
if "ProvisionedDevices" in profile or profile.get("ProvisionsAllDevices") or entitlements.get("get-task-allow"):
    sys.exit("Use an App Store Connect distribution provisioning profile.")
if profile["ExpirationDate"] <= datetime.datetime.now(datetime.timezone.utc).replace(tzinfo=None):
    sys.exit("The provisioning profile has expired.")
print(uuid.UUID(profile["UUID"]))
PY
)"

profile_dir="$HOME/Library/Developer/Xcode/UserData/Provisioning Profiles"
mkdir -p "$profile_dir"
installed_profile="$profile_dir/$profile_uuid.mobileprovision"
cp "$signing_dir/app.mobileprovision" "$installed_profile"

keychain_password="$(openssl rand -hex 24)"
security create-keychain -p "$keychain_password" "$signing_keychain"
security set-keychain-settings -lut 21600 "$signing_keychain"
security unlock-keychain -p "$keychain_password" "$signing_keychain"
security import "$signing_dir/distribution.p12" -P "$IOS_CERTIFICATE_PASSWORD" -A -t cert -f pkcs12 -k "$signing_keychain"
security set-key-partition-list -S apple-tool:,apple: -s -k "$keychain_password" "$signing_keychain" >/dev/null
security list-keychains -d user -s "$signing_keychain" "$HOME/Library/Keychains/login.keychain-db"

xcodebuild "${archive_options[@]}" \
  CODE_SIGN_STYLE=Manual CODE_SIGN_IDENTITY="Apple Distribution" \
  "DEVELOPMENT_TEAM=$team_id" "PROVISIONING_PROFILE_SPECIFIER=$profile_uuid" \
  "MARKETING_VERSION=$IOS_VERSION" "CURRENT_PROJECT_VERSION=$IOS_BUILD_NUMBER" archive
verify_archive
codesign --verify --strict "$app_path"

python3 - "$signing_dir/export.plist" "$team_id" "$bundle_id" "$profile_uuid" <<'PY'
import plistlib
import sys

output, team, bundle_id, profile = sys.argv[1:]
with open(output, "wb") as file:
    plistlib.dump({
        "method": "app-store-connect",
        "destination": "export",
        "teamID": team,
        "signingStyle": "manual",
        "signingCertificate": "Apple Distribution",
        "provisioningProfiles": {bundle_id: profile},
        "manageAppVersionAndBuildNumber": False,
    }, file)
PY

xcodebuild -exportArchive -archivePath "$archive_path" \
  -exportOptionsPlist "$signing_dir/export.plist" -exportPath "$signing_dir/export"

shopt -s nullglob
ipas=("$signing_dir"/export/*.ipa)
[[ ${#ipas[@]} -eq 1 ]] || fail "Expected one exported IPA."
mkdir -p "$(dirname "$api_key_file")"
printf '%s\n' "$ASC_PRIVATE_KEY" > "$api_key_file"
xcrun altool --upload-app --type ios --file "${ipas[0]}" --apiKey "$ASC_KEY_ID" --apiIssuer "$ASC_ISSUER_ID"
