#!/system/bin/sh
# Runtime contract for Schedule I Launcher. The launcher sets:
#   S1_RUNTIME S1_GAME_DIR S1_EXE S1_SAVES S1_LOGS S1_CACHE S1_RESOLUTION
#   S1_BOX64_PRESET (stability|balanced|performance) S1_STEAM_MODE (client|direct)
#   S1_DISPLAY_APP S1_TMP WINEPREFIX DXVK_LOG_PATH DXVK_STATE_CACHE_PATH DXVK_HUD
# This template assumes an arm64 glibc rootfs in $S1_RUNTIME/rootfs with box64 and x86_64 Wine
# (layout like Winlator's imagefs) and an X server app (Termux:X11) listening on :0.
# UNTESTED TEMPLATE: adjust paths to the runtime you assemble.
set -u
R="$S1_RUNTIME/rootfs"
LD="$R/lib/ld-linux-aarch64.so.1"
export LD_LIBRARY_PATH="$R/lib:$R/usr/lib"
export PATH="$R/usr/bin:$R/opt/wine/bin:$PATH"
export TMPDIR="$S1_TMP" DISPLAY=:0
export BOX64_LD_LIBRARY_PATH="$R/usr/lib/x86_64-linux-gnu:$R/opt/wine/lib/wine/x86_64-unix"
export BOX64_LOG=1 BOX64_NOBANNER=1
case "$S1_BOX64_PRESET" in
  stability)   export BOX64_DYNAREC_SAFEFLAGS=2 BOX64_DYNAREC_STRONGMEM=2 BOX64_DYNAREC_BIGBLOCK=0 ;;
  balanced)    export BOX64_DYNAREC_SAFEFLAGS=1 BOX64_DYNAREC_STRONGMEM=1 BOX64_DYNAREC_BIGBLOCK=1 ;;
  performance) export BOX64_DYNAREC_SAFEFLAGS=0 BOX64_DYNAREC_STRONGMEM=0 BOX64_DYNAREC_BIGBLOCK=2 BOX64_DYNAREC_CALLRET=1 ;;
esac
export WINEDLLOVERRIDES="d3d11,dxgi=n,b;winemenubuilder.exe=d${WINEDLLOVERRIDES_EXTRA:+;$WINEDLLOVERRIDES_EXTRA}"
W=$(echo "$S1_RESOLUTION" | cut -dx -f1); H=$(echo "$S1_RESOLUTION" | cut -dx -f2)
BOX64="$LD $R/usr/bin/box64"
WINE="$BOX64 $R/opt/wine/bin/wine64"

echo "[s1] runtime start $(date)"
if [ ! -f "$WINEPREFIX/system.reg" ]; then
  echo "[s1] first run: wineboot + DXVK"
  $WINE wineboot -i
  cp "$R/opt/dxvk/x64/"*.dll "$WINEPREFIX/drive_c/windows/system32/"
fi
GAMEDIR_WIN="Z:$(echo "$S1_GAME_DIR" | sed 's#/#\\\\#g')"
if [ "$S1_STEAM_MODE" = "client" ]; then
  STEAM="$WINEPREFIX/drive_c/Program Files (x86)/Steam/steam.exe"
  [ -f "$STEAM" ] || { echo "[s1] Steam client not installed in prefix. Install SteamSetup.exe first."; exit 20; }
  $WINE "$STEAM" -silent -no-browser -nofriendsui &
  sleep 25
fi
cd "$S1_GAME_DIR"
exec $WINE explorer /desktop=S1,"${W}x${H}" "$GAMEDIR_WIN\\$S1_EXE" -screen-fullscreen 1 -screen-width "$W" -screen-height "$H" -force-d3d11
