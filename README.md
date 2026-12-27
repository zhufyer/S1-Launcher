# Schedule I Launcher (internal test build, BYOG)

Android launcher for running **your own Steam copy** of Schedule I on ARM64 phones through an
open-source compatibility runtime (Box64 + Wine + DXVK). No game files are included.
Confidential / internal evaluation only — do not publish or distribute.

## Game build analysed
- Unity 2022.3.62f2, IL2CPP (GameAssembly.dll 66 MB, global-metadata.dat), DirectX 11, x86_64 Windows
- Steamworks.NET (steam_api64.dll) – the game needs a running Steam client
- Company/Product (app.info): TVGS / Schedule I

## Storage layout (on the phone)
```
/storage/emulated/0/game/schedule_I/
├── Game/      ← your Steam folder "steamapps/common/Schedule I"
├── Saves/     ← save games (Wine LocalLow/TVGS/Schedule I is symlinked here)
├── logs/      ← launcher-YYYYMMDD.log, game-YYYYMMDD-HHMMSS.log, DXVK logs
└── runtime/   ← drop runtime.tar / runtime.tar.gz here
```
Executables are unpacked to the app's private storage (shared storage is noexec).

## Using it
1. Install `ScheduleI-Launcher-0.1.0-internal.apk`, allow "All files access".
2. Copy the Steam install folder to the phone, tap **Import game files**, pick the folder.
   Only Steam-depot files are imported; patches such as OnlineFix64.dll / winmm.dll / Custom.dll
   are skipped, and the launcher refuses to start if they are present.
3. Put a runtime package in `game/schedule_I/runtime/`, tap **Import runtime**.
4. Install the display app (default Termux:X11, changeable in Settings), tap **PLAY**.

## Runtime contract
The launcher runs `runtime/launch.sh` with `S1_*` variables (see `runtime-template/launch.sh`).
Swap runtimes (different Box64/Wine/DXVK/Turnip builds) without touching the launcher.

## Building
- `./build.sh` – builds and signs the APK without Gradle (used here, arm64 host).
- Open the folder in Android Studio – `settings.gradle` / `app/build.gradle` included.

## Status / known limits
- Launcher UI, import, verification, saves/logs paths: built and packaged.
- Runtime package: NOT included; template only, untested on device.
- Mali/Immortalis proprietary Vulkan drivers have limited DXVK support; Adreno + Turnip is
  currently the most reliable path. Performance of Schedule I on phones is unmeasured.
- Steam must run inside the prefix (S1_STEAM_MODE=client). No DRM bypass is used or supported.
