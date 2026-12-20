#!/usr/bin/env bash
set -euo pipefail

APK_PATH="${1:-app/build/outputs/apk/release/app-release.apk}"
OUT_DIR="${2:-screenshots}"
PKG="com.swadaya.player"
MAIN_ACTIVITY="${PKG}/.ui.MainActivity"

if [[ ! -f "${APK_PATH}" ]]; then
  echo "ERROR: APK tidak ditemukan di ${APK_PATH}" >&2
  exit 1
fi

mkdir -p "${OUT_DIR}"

echo "==> Menunggu emulator Android TV selesai boot..."
adb wait-for-device
BOOT_DONE=""
for _ in $(seq 1 90); do
  BOOT_DONE="$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r' || true)"
  if [[ "${BOOT_DONE}" == "1" ]]; then
    break
  fi
  sleep 2
done

adb shell input keyevent KEYCODE_WAKEUP || true
adb shell wm dismiss-keyguard || true
adb shell settings put global window_animation_scale 0 || true
adb shell settings put global transition_animation_scale 0 || true
adb shell settings put global animator_duration_scale 0 || true
sleep 2

echo "==> Memasang APK Swadaya Player: ${APK_PATH}"
adb install -r "${APK_PATH}"

# 1. Welcome / Empty First-Run State
echo "==> Mengambil tangkapan layar 01-welcome-or-home.png..."
adb shell pm clear "${PKG}" > /dev/null
adb shell am start -W -n "${MAIN_ACTIVITY}"
sleep 3
adb exec-out screencap -p > "${OUT_DIR}/01-welcome-or-home.png"

# 2. Browse Grid with Demo Public Test Streams & Sample EPG
echo "==> Mengambil tangkapan layar 02-browse-grid.png..."
adb shell am start -W -S -n "${MAIN_ACTIVITY}" --ez demo true
sleep 4
adb exec-out screencap -p > "${OUT_DIR}/02-browse-grid.png"

# 3. Fullscreen Media3 Player + Warm Twilight Indonesian OSD
echo "==> Mengambil tangkapan layar 03-player.png..."
adb shell am start -W -S -n "${MAIN_ACTIVITY}" --ez demo true --es demo_screen player
sleep 3
adb shell input keyevent KEYCODE_INFO || true
sleep 1
adb exec-out screencap -p > "${OUT_DIR}/03-player.png"

# 4. QR-from-Phone LAN Server Modal over Browse UI
echo "==> Mengambil tangkapan layar 04-settings-or-qr.png..."
adb shell am force-stop "${PKG}"
adb shell am start -W -n "${MAIN_ACTIVITY}" --ez demo true --es demo_screen qr
sleep 3
adb exec-out screencap -p > "${OUT_DIR}/04-settings-or-qr.png"

echo "==> Memeriksa hasil tangkapan layar:"
for file in \
  "${OUT_DIR}/01-welcome-or-home.png" \
  "${OUT_DIR}/02-browse-grid.png" \
  "${OUT_DIR}/03-player.png" \
  "${OUT_DIR}/04-settings-or-qr.png"; do
  if [[ ! -s "${file}" ]]; then
    echo "ERROR: Berkas tangkapan layar kosong atau gagal dibuat: ${file}" >&2
    exit 1
  fi
  ls -lh "${file}"
done

echo "==> Seluruh 4 tangkapan layar Android TV 1080p berhasil disimpan di ${OUT_DIR}/"
