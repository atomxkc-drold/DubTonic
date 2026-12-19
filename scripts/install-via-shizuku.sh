#!/data/data/com.termux/files/usr/bin/bash
# Install the DubTonic debug build through Shizuku (no USB cable needed).
#
# `pm install` cannot open an APK that sits on user storage: the package manager
# runs as system_server (u:r:system_server:s0) and /storage is labelled
# u:object_r:fuse:s0, which it is not allowed to read. /data/local/tmp is
# u:object_r:shell_data_file:s0 and both shell (Shizuku) and system_server can read
# it, so the APK is staged there first. `adb install` works without this step only
# because adbd stages the stream itself.
set -euo pipefail

REPO="$(cd "$(dirname "$0")/.." && pwd)"
APK="${1:-$REPO/app/build/outputs/apk/debug/app-debug.apk}"
STAGE="/data/local/tmp/dubtonic-debug.apk"
PACKAGE="com.dubtonic.app.debug"

[ -f "$APK" ] || { echo "No APK at $APK — run bash gradlew :app:assembleDebug first." >&2; exit 1; }

echo "Staging $(basename "$APK") → $STAGE"
rish -c "cp '$APK' '$STAGE'"

echo "Installing…"
rish -c "pm install -r '$STAGE'"

echo "Launching $PACKAGE"
rish -c "am start -n $PACKAGE/com.dubtonic.app.MainActivity" >/dev/null
echo "Done."
