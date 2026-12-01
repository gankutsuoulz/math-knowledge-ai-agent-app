#!/usr/bin/env bash
# mathApp 安卓仿真封装（2026-12-01 复验）
# 宿主机 /dev/kvm 节点可能缺失，但 android-emulator:test-avd 容器内 /dev/kvm 可用；
# 因此不挂宿主 /dev/kvm，而是在特权容器内确保节点存在。
set -euo pipefail
ROOT="$(cd "$(dirname "$0")" && pwd)"
AVD_HOME="$ROOT/.avd-run"       # 宿主 .avd 是只读镜像目录，这里用可写副本
SHOTS="$ROOT/shots-run"         # 截图输出（可写）
NAME=android-emu
IMAGE=android-emulator:test-avd
ADB_IN=/opt/android-sdk/platform-tools/adb
EMULATOR=/opt/android-sdk/emulator-2/emulator
APK="${APK:-$(ls -t "$ROOT"/releases/*.apk 2>/dev/null | head -1)}"

prepare_avd() {
  mkdir -p "$AVD_HOME" "$SHOTS"
  cat > "$AVD_HOME/test-avd.ini" <<'INI'
path=/opt/android-sdk/.android/avd/test-avd.avd
pathRel=avd/test-avd.avd
INI
}

wait_boot() {
  for i in $(seq 1 90); do
    b=$(docker exec "$NAME" "$ADB_IN" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r' || true)
    [ "$b" = "1" ] && { echo "booted in ${i}x2s"; return 0; }
    sleep 2
  done
  echo "boot timeout (180s)"; return 1
}

start() {
  prepare_avd
  docker rm -f "$NAME" >/dev/null 2>&1 || true
  docker run -d --name "$NAME" --network=host --privileged \
    -v "$AVD_HOME:/root/.android/avd" \
    -v "$SHOTS:/projects/screenshots" \
    --entrypoint /bin/bash "$IMAGE" -lc '
      [ -c /dev/kvm ] || mknod /dev/kvm c 10 232
      chmod 666 /dev/kvm
      if ! '"$EMULATOR"' -accel-check | grep -q "is installed and usable"; then
        echo "KVM 不可用" >&2; exit 1
      fi
      mkdir -p "/root/avd SD Card"
      /opt/android-sdk/emulator-2/qemu-img create -f qcow2 "/root/avd SD Card/test-avd.avd.sdcard" 512M >/dev/null 2>&1 || true
      exec '"$EMULATOR"' -avd test-avd -no-window -gpu swiftshader_indirect \
        -no-snapshot -no-audio -wipe-data -read-only -port 5554' >/dev/null
  wait_boot
  docker exec "$NAME" "$ADB_IN" shell pm disable-user --user 0 com.android.bluetooth >/dev/null 2>&1 || true
}

stop() { docker rm -f "$NAME" >/dev/null 2>&1 || true; }

adb() { docker exec "$NAME" "$ADB_IN" "$@"; }

install_app() {
  [ -f "$APK" ] || { echo "APK 不存在: $APK" >&2; exit 1; }
  echo "install $APK"
  docker cp "$APK" "$NAME:/tmp/app.apk"
  adb install -r /tmp/app.apk
  adb shell am force-stop com.mathkatex.verify
  adb shell am start -n com.mathkatex.verify/.MainActivity
}

shot() {
  local out="$SHOTS/${1:-screen}.png"
  adb exec-out screencap -p > "$out"
  echo "$out"
}

case "${1:-}" in
  start) start ;;
  stop) stop ;;
  install) install_app ;;
  shot) shot "${2:-screen}" ;;
  adb) shift; adb "$@" ;;
  *) echo "usage: $0 start|stop|install|shot <name>|adb <cmd...>"; exit 2 ;;
esac
