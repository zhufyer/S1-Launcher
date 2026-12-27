# Schedule I runtime app (Winlator 11.3 fork, LGPL-2.1)

Self-contained Android app: Schedule I home screen + built-in Box64 / Wine / DXVK runtime.
No separate runtime package is needed. Internal / confidential build — not for distribution.

## What was added (package `com.winlator.s1`)
- `S1HomeActivity` – launcher screen (game art, logo, one-tap PLAY, in-page settings panel, fa/en, RTL)
- `S1Dialogs` – game-styled dialogs replacing stock AlertDialogs
- `DeviceProfile` – detects MediaTek/Mali vs Snapdragon/Adreno, big cores, RAM; POCO X6 Pro
  (Dimensity 8300-Ultra MT6897, Mali-G615 MC6, 12 GB) profile: Vortek, 1280x720, Box64 Balanced, cpu4-7
- `S1Setup` – creates/configures the "Schedule I" container, drives D:=Game E:=schedule_I, Steam-first
  start script, shortcut, Saves symlink (LocalLow/TVGS/Schedule I -> game/schedule_I/Saves)
- `DriverManager` – custom Vulkan drivers (.zip with lib*.so + ICD json, e.g. PanVK/Turnip builds)
  installed into the rootfs and selected via `VK_ICD_FILENAMES` (new `custom` graphics driver)
- `GameVerifier` / `Importer` – imports only Steam depot files, refuses OnlineFix/emulator files
- `LangPack` – optional Persian game-text pack overlay from game/schedule_I/lang/fa
- `S1Log` – logs/launcher-*.log and logs/game-*.log (Wine/Box64 output), DXVK logs to logs/

Upstream files touched: AndroidManifest.xml (launcher activity, label, icon), GraphicsDrivers
(CUSTOM), XServerDisplayActivity (custom driver + S1 log sink), DefaultVersion (DXVK for custom),
RootFSInstaller (install from any activity), app/build.gradle (no NDK build; prebuilt .so).

## Phone layout
```
/storage/emulated/0/game/schedule_I/
  Game/  Saves/  logs/  drivers/  lang/fa/  s1_start.bat  SteamSetup.exe
```

## Build
1. `./fetch-upstream-binaries.sh` (assets + jniLibs from Winlator 11.3 release)
2. `./gradlew assembleDebug` (on arm64 hosts add `android.aapt2FromMavenOverride=<arm64 aapt2>`)

Package id is `ir.zhufan.s1` (same length as `com.winlator`): `tools-repackage.py` rewrites the
hard-coded `/data/data/com.winlator` paths inside the rootfs/driver archives and native libs, so it
installs side by side with Winlator. Release signing: env S1_KEYSTORE / S1_KEYSTORE_PASS (keystore kept out of the repo).
