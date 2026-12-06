# AGENTS.md: install ToqueChef on a Monsieur Cuisine Connect

This file is for an AI agent (Claude, ChatGPT, Copilot…) that a person has pointed at this
repository with a request such as *"Install ToqueChef on my Monsieur Cuisine Connect"*. It is the
complete procedure, written so that the agent does everything it can by itself and asks the person
only for what needs hands, eyes or an operating-system prompt.

This repository installs **its own application**, package `app.toquechef`, not an upstream release. The
APK is built from this repository or supplied by the person; no step downloads an APK.

Two computers are supported. Read *Choose the computer* first and use only that path:

- **Windows 10/11**: `tools/setup/toquechef-setup.ps1`, with SP Flash Tool and the MediaTek driver.
- **macOS** (Apple silicon or Intel): `tools/setup/mc-connect-macos-install.sh`, with mtkclient and
  the macOS serial fixes.

Humans: the same procedure by hand is in [docs/INSTALLATION.md](docs/INSTALLATION.md) (Windows) and
[docs/INSTALLATION-MACOS.md](docs/INSTALLATION-MACOS.md) (macOS, French). The macOS chain is adapted
from the verified [flexbox/MrCuisineVibeConnect](https://github.com/flexbox/MrCuisineVibeConnect/blob/main/AGENTS.md)
chain.

**Before changing code in this repository** (not just installing it): read
[docs/CONVENTIONS.md](docs/CONVENTIONS.md) — it lists the deliberate delays (« on découpe quand on
touche »), the known debts, the lint exceptions and the signing-key rule.

## Choose the computer

| Computer | Script | Work folder | Download mode | Application |
|---|---|---|---|---|
| Windows 10/11 | `powershell -ExecutionPolicy Bypass -File tools\setup\toquechef-setup.ps1 -Step <step>` | `C:\ToqueChef` | SP Flash Tool + MediaTek driver | APK supplied with `-Apk`, or a local build |
| macOS | `bash tools/setup/mc-connect-macos-install.sh <step>` | `~/mc-connect` | mtkclient + macOS serial fixes | APK supplied with `APP_APK`/`--apk`, or a local build |

Never mix the two paths. Do not run the PowerShell script on macOS or the shell script on Windows.
Linux is not covered by these scripts.

## What you are doing

The Lidl **Monsieur Cuisine Connect** (model **SKMC 1200**) is a cooking robot whose screen is an
Android 6 tablet (MediaTek MT6580). ToqueChef replaces its stock app. To get there you will:

1. back up two partitions of the tablet (boot, recovery) — the only way back;
2. boot TWRP (a recovery system) and patch the original boot with **Magisk** (root);
3. write the patched boot, keep TWRP as recovery;
4. install this repository's APK, enable ADB over Wi-Fi.

The robot's MediaTek **download mode** (robot switched off, reached over USB) is needed to read the
backup and to write TWRP into `boot`: with SP Flash Tool on Windows, with **mtkclient** on macOS.
Everything else goes through **adb**. On macOS the patched boot is written from TWRP; on Windows
`flash-root` writes it with SP Flash Tool *Download Only*. Total time 1–2 hours, most of it waiting
for the person.

## What has been tried where

- **Windows**: the procedure was done end to end on a real robot in October 2026 with these files.
  The only change here is where the APK comes from: it is supplied locally (`-Apk`) or taken from a
  local build, not downloaded.
- **macOS**: the chain in this repository is adapted from flexbox's verified chain. The underlying
  mtkclient fixes and the download-mode path were validated by flexbox on **15 November 2026** on an
  Apple silicon Mac and a real robot (SKMC 1200 **C3**). The adapted chain of **this repository**
  has **not yet been run end to end on a robot**. Tell the person this before starting, and see
  [When mtkclient does not reach the robot](#when-mtkclient-does-not-reach-the-robot).
- Linux: not covered.

## Rules for the agent

- **Talk to the person in their language**, in short messages. Before starting, tell them what
  they will need (list below), that it voids the warranty, that a mistake can leave the robot's
  tablet unusable, and — on macOS — that this adapted chain has not yet been run end to end (the
  mtkclient fixes themselves were validated by flexbox on one robot and one Mac). Get a clear
  *yes*.
- **Never skip the backup step.** Never write anything other than `boot` and `recovery`, and never
  run other mtkclient commands than the ones the script runs (no erase, no full-flash write, no
  preloader or other partitions).
- **Windows**: use only *Download Only* in SP Flash Tool; never *Format* or *Firmware Upgrade*.
- **macOS**: the download-mode steps refuse to run unless mtkclient is the pinned commit with the
  macOS serial fixes applied. Do not try to repair mtkclient on the robot: fix it on the Mac with
  `prepare`.
- **Never permanently break USB ADB while changing Wi-Fi ADB.** USB ADB is the only way to
  modify, repair or reactivate the robot software. Before any Wi-Fi ADB change
  (toquechef-adb-persist module, adbd, service.adb.tcp.port), verify that `adb devices` lists the USB serial,
  keep the change reversible, and after it verify USB again. If USB ADB disappears, roll the
  change back immediately. Never disable USB debugging and never overwrite or remove the USB adbd
  path as a side effect of a Wi-Fi change.
- **Never type passwords, never change operating-system security settings yourself.** On Windows,
  the person turns memory integrity off/on and answers User Account Control prompts. On macOS, the
  person installs Homebrew if needed (it asks for their password); ask before any `brew install`,
  naming the packages.
- Download only from the URLs below, and let the script check the SHA-256 of every file (and the
  mtkclient commit). If a check does not match, stop.
- **Never download an APK.** Build this repository's APK or ask the person for its path; install
  only package `app.toquechef`.
- Ask before each step that writes to the robot. Windows: `flash-twrp`, `root`, `flash-root`.
  macOS: `flash-twrp`, `root`, `flash-root`, `unroot`. Say what it does in one sentence and wait for
  *yes*. On macOS the script itself asks for `YES`; do not pass `--yes` until the person has said
  yes to that exact write.
- If the person is using the computer (a game, a call…), ask before taking over the screen.
- When a step prints `STOP:`, do not improvise a workaround on the robot: read the cause, fix it on
  the computer side or ask the person, then run the step again.
- If the robot is not an SKMC 1200 Monsieur Cuisine **Connect** (for example a Monsieur Cuisine
  **Smart**, SKMS 1200), stop: this procedure does not apply.

## What the person needs

### Both

- The robot within reach, connected to the mains, and the home Wi-Fi password (for the end).
- A **USB-A male ↔ USB-A male data cable**. The robot's port is a device port: a USB-C ↔ USB-A
  cable does **not** work. On a computer with only USB-C ports, put a **USB-C to USB-A adapter**
  (female USB-A) or a USB hub between the computer and the A↔A cable.
- A small Torx screwdriver (maintenance cover under the robot).
- The APK of this repository: a path given by the person, or a local build. The package is
  `app.toquechef`.

### Windows

- A Windows 10/11 PC with a **USB-A** port, Internet, and the agent able to run PowerShell.
- The MediaTek PreLoader USB VCOM driver and SP Flash Tool, downloaded manually (see *Windows-only:
  manual downloads* below). May require turning memory integrity off and restarting.

### macOS

- A Mac (Apple silicon or Intel) with Internet, [Homebrew](https://brew.sh), and the agent able to
  run commands in Terminal. Python 3.10+ and libusb: `brew install python libusb`; git: Apple's
  command line tools (`xcode-select --install`). `prepare` says what is missing.
- If Homebrew is missing, the person installs it themselves (it asks for their Mac password):
  `/bin/bash -c "$(curl -fsSL https://raw.githubusercontent.com/Homebrew/install/HEAD/install.sh)"`.
- No driver to install, no SP Flash Tool, no change to macOS security.

### Build the APK

Use an APK the person already has, or build this repository:

- macOS: `./gradlew :app:assembleRelease` (JDK 17 or 21), output
  `app/build/outputs/apk/release/app-release.apk`;
- Windows: `gradlew.bat :app:assembleRelease` (JDK 17 or 21), same output.

On Windows pass the file with `-Apk`; on macOS set `APP_APK` (or `--apk`). If the build produces
another package, set `APP_PACKAGE` to that exact `applicationId`; for this repository it is
`app.toquechef`.

## The tool

Everything is driven by one script, from the repository folder. Every step can be re-run; `status`
says what is done and what comes next. Output lines:

- `OK:` done and verified;
- `HUMAN:` relay this to the person, word for word in their language, and wait until they say it
  is done;
- `STOP:` the step failed safely (exit code 2) — nothing irreversible was done after the failure,
  and the line says what to do;
- exit code 3: the step is waiting for a human action; run it again afterwards.

### Windows

```
powershell -ExecutionPolicy Bypass -File tools\setup\toquechef-setup.ps1 -Step <step>
```

Work folder: `C:\ToqueChef` (change with `-Work`). State in `C:\ToqueChef\state.json`, log in
`C:\ToqueChef\setup-log.txt`. Steps: `status prepare driver backup flash-twrp root flash-root android
install wifi cleanup`. Options: `-Apk <file>`, `-Ip <robot IP>`, `-Work <dir>`.

`prepare` downloads adb, Magisk, TWRP and the scatter file, checks their SHA-256, and says which
manual downloads are missing. It does **not** download an APK: it reports the APK given with `-Apk`
or found in the local build, or asks for one. `install` needs that APK and verifies `app.toquechef`.

### macOS

```
bash tools/setup/mc-connect-macos-install.sh <step>
```

Work folder: `~/mc-connect` (change with `--work`; `status` prints it). State in
`~/mc-connect/state.txt`, log in `~/mc-connect/setup-log.txt`, mtkclient's output in
`~/mc-connect/mtk-<step>-out.txt`. Steps: `status prepare backup flash-twrp root flash-root
android install wifi unroot`. Options: `--work DIR`, `--apk FILE`, `--package NAME`,
`--ip ROBOT_IP`, `--wait-seconds N` (adb, default 180), `--mtk-timeout N` (download mode, default
1800), `--yes` (skip the write confirmation; use it only after the person has agreed),
`--libusb` (mtkclient through libusb instead of the macOS serial driver), `--download-mode`
(`unroot` through download mode instead of TWRP).

`prepare` downloads adb, Magisk, TWRP and the scatter file, mtkclient v2.1.4.1 and its Python
packages, checks every SHA-256 and the mtkclient commit, and applies
`tools/setup/mtkclient-macos-serial.patch`. It does **not** download an APK. `install` needs
`APP_APK` and `APP_PACKAGE` (or `--apk`/`--package`).

**Download-mode steps** (`backup`, `flash-twrp`, `unroot --download-mode`) wait for the robot to be
switched on, for up to 30 minutes. Run them in the background or with a long timeout. Relay the
power instructions before starting: robot off, cable in. Then, once mtkclient is waiting for the
device, tell the person to switch the robot on, **once**. While it waits, mtkclient prints
*Handshake failed, retrying...* about every 10 seconds: that is normal with the serial driver. After
a session (failed or not), the robot stays in download mode with a black screen until it is switched
off: before running another download-mode step, have the person switch it off.
`ls /dev/cu.usbmodem*` lists nothing once it is really off.

Every macOS step that writes asks for an explicit confirmation first: from a terminal, type `YES`;
with `--yes`, the confirmation is considered given for that invocation only; without a terminal and
without `--yes`, the step exits 3 and writes nothing.

## Procedure

### Windows

| # | Step | Who | What happens |
|---|------|-----|--------------|
| 0 | clone | agent | Get this repository on the PC (git clone or the ZIP of `main`). |
| 1 | `prepare` | agent | Downloads adb, Magisk v31.0, TWRP and the scatter file; checks SHA-256. Reports the local/build APK to use. Says which manual downloads are missing. |
| 1b | (browser) | agent + person | Two files need a browser, see *Windows-only: manual downloads*. Then `prepare` again. |
| 2 | `driver` | agent + person | Installs the MediaTek PreLoader USB VCOM driver (UAC prompt). May ask to turn memory integrity off and restart. |
| 3 | `backup` | person, then agent | Cover off, cable in the **right-hand "Android USB" port**, robot off; the script reads `boot` and `recovery`; the person switches the robot on when told. Verifies two 16 MiB Android images. |
| 4 | `flash-twrp` | agent + person | Writes TWRP into `boot` (Download Only). The person power-cycles: off, **unplug**, on, plug back → TWRP. |
| 5 | `root` | agent | In TWRP: patches the *original* boot with Magisk, enables ADB in Android, authorizes the PC's ADB key, pulls `boot-magisk.img`. |
| 6 | `flash-root` | agent + person | Writes `boot-magisk.img` into `boot` and TWRP into `recovery`. Power cycle as above → stock app. |
| 7 | `android` | agent + person | Checks Magisk, installs its app; the person taps **Grant** on the robot once. Checks the boot partition. |
| 8 | `install` | agent | `-Step install -Apk <file>` installs this repository's APK (`app.toquechef`), allows it in Magisk, starts it. |
| 9 | first run | person | Empty bowl: Settings › Machine › Real machine › Apply, badge **Ready**, manual cooking 10 s speed 2. |
| 10 | `wifi` | agent | ADB over Wi-Fi (port 5555), so the cable can go and the cover go back on. |
| 11 | `cleanup` | agent + person | Removes the MediaTek driver; the person can turn memory integrity back on. |

### macOS

| # | Step | Who | What happens |
|---|------|-----|--------------|
| 0 | clone | agent | Get this repository on the Mac (git clone or a ZIP). |
| 1 | `prepare` | agent | Downloads adb, Magisk v31.0, TWRP and the scatter file, mtkclient v2.1.4.1 and its Python packages (into `~/mc-connect/mtkclient`); checks every SHA-256 and the mtkclient commit, applies the macOS serial fixes. Says which Homebrew packages are missing, if any. No APK. |
| 2 | `backup` | person, then agent | Cover off, cable in the **right-hand "Android USB" port**, robot off; mtkclient reads `boot` and `recovery` when the person switches the robot on. Verifies two 16 MiB Android images before keeping them. |
| 3 | `flash-twrp` | agent + person | Writes TWRP into `boot` in download mode and reads it back. The person power-cycles: off, **unplug**, on, plug back → TWRP. The first time, TWRP asks *Keep System Read only?*: the person taps **Keep Read Only**. |
| 4 | `root` | agent | In TWRP: patches the *original* boot with Magisk, enables ADB in Android, authorizes the Mac's ADB key, pulls `boot-magisk.img`. |
| 5 | `flash-root` | agent | Still in TWRP: writes TWRP into `recovery` and `boot-magisk.img` into `boot`. Checks first that both partitions hold what they should (else writes nothing), reads each one back. Power cycle as above → stock app. |
| 6 | `android` | agent + person | Checks Magisk, installs its app; the person taps **Grant** on the robot once. Checks the boot partition. |
| 7 | `install` | agent | `APP_APK` + `APP_PACKAGE=app.toquechef` (or `--apk`/`--package`); installs this repository's APK, allows it in Magisk, checks the package, starts it. |
| 8 | first run | person | Empty bowl: Settings › Machine › Real machine › Apply, badge **Ready**, manual cooking 10 s speed 2. |
| 9 | `wifi` | agent | ADB over Wi-Fi (port 5555), so the cable can go and the cover go back on. |

Then: ToqueChef › Settings › Lidl recipes › **Sync** (about 15 minutes the first time).

### Power-on rules (the source of most confusion)

**Windows**

- **SP Flash Tool steps** (`backup`, `flash-twrp`, `flash-root`): robot **off**, cable **plugged
  in**, start the step, then switch the robot **on**. The tool catches it before Android starts.
- **adb steps** (`root`, `android`, `install`, `wifi`): switch the robot on with the cable
  **unplugged**, plug it in once the screen is up. Switched on with the cable in, the robot stops on
  a **battery / charging screen**: switch off, unplug, switch on, plug.
- Only the right-hand port, labelled **"Android USB"**, ever. The other port can destroy the board.

**macOS**

- **Download-mode steps** (`backup`, `flash-twrp`, `unroot --download-mode`): robot **off**, cable
  **plugged in**, start the step, then switch the robot **on**. mtkclient catches it before Android
  starts.
- **adb steps** (`root`, `flash-root`, `android`, `install`, `wifi`; also the TWRP part of
  `unroot`): switch the robot on with the cable **unplugged**, plug it in once the screen is up.
  Switched on with the cable in, the robot stops on a **battery / charging screen**: switch off,
  unplug, switch on, plug.
- On an Apple silicon Mac, macOS may ask *"Allow accessory to connect?"* the first time it sees the
  robot (in download mode, in TWRP, in Android). The person clicks **Allow**. In download mode the
  robot does not wait for the answer: after allowing, switch the robot off and on again while the
  step is still waiting.
- Only the right-hand port, labelled **"Android USB"**, ever. The other port can destroy the board.

### When mtkclient does not reach the robot

In order:

1. Check the hardware: A↔A cable, right-hand port, a USB-A port or a USB-C → USB-A adapter on the
   Mac. In `~/mc-connect/mtk-<step>-out.txt`, *"Waiting for device"* that never changes means macOS
   never saw the robot. `system_profiler SPUSBDataType` run right after switching the robot on
   should list a **MT65xx Preloader** device (vendor ID `0x0e8d`).
2. If mtkclient sees the robot (*Detected 0xe8d:0x2000 device at /dev/cu.usbmodem…*) but stops with
   *Sync error* or *Failed to upload da*: check that `status` says *mtkclient: v2.1.4.1 + macOS
   serial fixes* (else run `prepare`), have the person switch the robot off, and run the step again.
   The step talks through the macOS serial driver (`/dev/cu.usbmodem…`), the way SP Flash Tool uses
   its serial driver on Windows; `--libusb` tries libusb instead.
3. If it still fails: do **only the two download-mode steps on a Windows PC** with
   `tools/setup/toquechef-setup.ps1` (`-Step prepare`, `driver`, `backup`, `flash-twrp`). Copy
   `C:\ToqueChef\backup\boot-original.img` and `recovery-original.img` into `~/mc-connect/backup/` on
   the Mac and run `backup` there (it only verifies existing files). With TWRP on the robot's
   screen, continue on the Mac with `root`: every later step uses adb, and `status` will still list
   `flash-twrp`, which is then already done.

Nothing is ever written when mtkclient cannot connect.

## Windows-only: manual downloads and SP Flash Tool

### Manual downloads (need a browser)

1. **MediaTek PreLoader USB VCOM driver** — Microsoft Update Catalog:
   `https://www.catalog.update.microsoft.com/Search.aspx?q=MediaTek%20PreLoader%20USB%20VCOM`.
   Pick the update whose download is named
   `20896845_fdc6bb5aa9a9bac99adf85d931d6c21d1130a96e.cab` (the hex part is its SHA-1; SHA-256
   `ce72e97c07582ad41debfaeee6f6284ecd28285df5f9caa05193653fb236561f`). Save it in
   `C:\ToqueChef\downloads\`.
2. **SP Flash Tool v5.1924 for Windows** — `https://spflashtool.com/download`, file
   `SP_Flash_Tool_v5.1924_Win.zip`. Extract it into `C:\ToqueChef\SP_Flash_Tool\`. The script checks
   `flash_tool.exe` (SHA-256 `67e9eb48161087d43eca845b2dc0e9beacac3c0381bd1ce7989d48b17e2084a7`) and
   `MTK_AllInOne_DA.bin` (`9cbf39f3925fe88d18bd4c4e45dd1c01741bf7a31a4f69252dfb318d229c0346`).

Ask the person before downloading (state the file names, sources and sizes: ~130 KB and ~40 MB).

### SP Flash Tool: console mode, and the GUI fallback

The script runs SP Flash Tool in console mode (`flash_tool.exe -i <config>.xml`, configs written to
`C:\ToqueChef\spft-*.xml`). The reference run in October 2026 used the **SP Flash Tool window** for
these three operations; the console configuration is generated from the settings saved by that run
but has not itself been used on a robot yet. If a console step fails (`STOP:`), do the same
operation in the window — with a computer-use tool, or by guiding the person:

**GUI fallback: readback** (step `backup`)
1. Start `C:\ToqueChef\SP_Flash_Tool\flash_tool.exe`. Tab **Download** › *Scatter-loading File* ›
   choose `C:\ToqueChef\hack\l706_dfbh_v_695scatter.txt`.
2. Tab **Readback** › **Add** twice. Double-click each row and set: *Region* `EMMC_USER`,
   *Start Address* `0x1d20000`, *Length* `0x1000000`, file `C:\ToqueChef\backup\boot-original.img`; then
   `0x2d20000`, `0x1000000`, `C:\ToqueChef\backup\recovery-original.img`.
3. Robot off, cable in. Click **Read Back**, then switch the robot on. Wait for the green tick.
4. Close SP Flash Tool and run `-Step backup` again: it verifies the two files.

**GUI fallback: Download Only** (steps `flash-twrp`, `flash-root`)
1. Tab **Download**, scatter file loaded as above, top drop-down **Download Only**.
2. Untick every row, then tick only:
   - `flash-twrp`: **boot** = `C:\ToqueChef\hack\recovery.img`;
   - `flash-root`: **boot** = `C:\ToqueChef\boot-magisk.img` and **recovery** = `C:\ToqueChef\hack\recovery.img`.
   Double-click the *Location* cell to choose the file. Check that no other row is ticked.
3. Robot off, cable in. Click **Download**, then switch the robot on. Wait for the green tick.
4. Continue with the next step (`root` after `flash-twrp`, `android` after `flash-root`). Those
   steps check the robot itself, so they work the same after a GUI flash.

## Files the scripts download by themselves

| File | Source | Check |
|---|---|---|
| Android platform tools (adb) on Windows | `https://dl.google.com/android/repository/platform-tools-latest-windows.zip` | (latest, from Google) |
| Android platform tools (adb) on macOS | `https://dl.google.com/android/repository/platform-tools-latest-darwin.zip` | (latest, from Google) |
| Magisk v31.0 | `https://github.com/topjohnwu/Magisk/releases/download/v31.0/Magisk-v31.0.apk` | SHA-256 `2c8a488b9a5293e578e95ae4f07e3c57aba4feec4a52ca4dd852a2692d6dd4e8` |
| TWRP `hacks/recovery.img` | [EliasKotlyar/Monsieur-Cuisine-Connect-Hack](https://github.com/EliasKotlyar/Monsieur-Cuisine-Connect-Hack) | SHA-256 `fc9ac999fc3b0a6c0cb563f39359084a6fcc211aeb42e7b754990afa4b543d3e` |
| Scatter `l706_dfbh_v_695scatter.txt` | same repository | SHA-256 `13b8260dba9e4efba874c09e35803af43cc69556ba0f1937226240b0ab318364`; `boot` at `0x1d20000` and `recovery` at `0x2d20000` (16 MiB each) are checked in it |
| mtkclient v2.1.4.1 (macOS only) | `git clone` of [bkerler/mtkclient](https://github.com/bkerler/mtkclient) | commit `5a863eece86fcaa97cb8325cf747e0aae3c307e4`, then [mtkclient-macos-serial.patch](tools/setup/mtkclient-macos-serial.patch) applied; download-mode steps refuse to run unless exactly that is in place |
| mtkclient's Python packages (macOS only) | PyPI, [tools/setup/mtkclient-requirements.txt](tools/setup/mtkclient-requirements.txt) | pinned versions and SHA-256 (`pip --require-hashes`) |

**No APK is downloaded.** The APK is this repository's application, built locally or supplied by
the person; the scripts display its SHA-256 and keep it in the state file, but there is no remote
APK to compare it with.

## Known problems and fixes

`Where`: `Windows`, `macOS`, or `Both`.

| Where | Symptom | Cause | Fix |
|---|---|---|---|
| Windows | SP Flash Tool waits forever, nothing in Device Manager | A↔C cable, wrong port, or USB-C port on the PC | A↔A cable, right-hand "Android USB" port, a USB-A port on the PC |
| Windows | *"A driver can't load on this device: usb2ser.sys"* | Memory integrity on | Person turns it off (Windows Security › Device security › Core isolation), restarts; `driver` again |
| Windows | `prepare` says the driver or SP Flash Tool is missing | Files need a browser | Download them as in *Manual downloads*, then `prepare` again |
| Both | Robot shows a battery picture instead of booting | Switched on with the cable plugged in | Off, unplug, on, plug in after start-up |
| Both | `adb` shows nothing in TWRP | Cable plugged before TWRP was up, or driver missing | Unplug/replug; `status` |
| Both | `root` fails during the Magisk patch | Not the original boot, or a corrupt backup | Nothing was flashed. Check the backup folder (`C:\ToqueChef\backup` or `~/mc-connect/backup`), redo `backup` |
| Both | `android`: `su` returns nothing | The Magisk prompt was missed (it closes after 10 s and then refuses) | Person taps **Grant** quickly; if refused for good: Magisk app › Superuser › Shell › allow |
| Both | ToqueChef shows "Base absente" / no motor link, toast « droits de super-utilisateur refusés » | Magisk policy refusée (souvent après un `adb install` direct) ou busybox manquante | `tools/install-robot.sh` (ou `tools/robot/repair-root.sh`) : policy Magisk + busybox |
| Both | Base absente au démarrage / popup Magisk | Le moteur passait par `su` au boot, avant la policy Magisk | `tools/install-robot.sh` installe le pont série root `97-toquechef-serial.sh` ; le moteur n'utilise plus `su`, la base est prête dès l'ouverture de l'app |
| Both | Stuck in the stock app (no Home/Back buttons on this robot) | Normal | Floating **Back to ToqueChef** button, or `adb shell am start -n app.toquechef/.ui.MainActivity` |
| Both | `ToqueChef s'est vu refuser les droits` toasts | Magisk policy | `install` again (it allows ToqueChef in Magisk's database) |
| Both | `install`: `INSTALL_FAILED_UPDATE_INCOMPATIBLE` | An older version is signed differently | With the person's agreement, uninstall the old version (its data is erased), then `install` again |
| Both | `install`: package absent from `pm list packages` | `APP_PACKAGE` does not match the APK | Correct `APP_PACKAGE` (`app.toquechef` for this repository), run `install` again |
| Both | No APK to install | Neither `-Apk` nor a local build | Build `:app:assembleRelease` or ask the person for the APK; nothing is downloaded |
| Both | After `wifi`, adb lists the robot twice | Cable still in and `IP:5555` also connected | `adb disconnect <ip>:5555`, or unplug the cable for commands without `--ip` |
| Both | ADB Wi-Fi cannot be reached after a reboot or an IP change | DHCP gave another address; a fixed IP in a script is stale | `tools/adb-wifi.sh` (macOS/Linux) or `tools\adb-wifi.ps1` (Windows) : lit l'IP par USB, sinon scanne le /24 et vérifie `spm188a`/`app.toquechef` |
| macOS | mtkclient waits forever (*Waiting for device*) | A↔C cable, wrong port, USB-C port without adapter, or the robot was already on | A↔A cable, right-hand "Android USB" port, USB-C → USB-A adapter; robot off, then on while the step waits |
| macOS | *Handshake failed, retrying...* every 10 s | Normal while mtkclient waits for the robot (serial driver) | Have the person switch the robot on, once |
| macOS | mtkclient sees the robot, then *Sync error* or *Failed to upload da* | mtkclient without its macOS serial fixes, or the robot was already in download mode | `prepare`; robot off; run the step again; else the Windows fallback above |
| macOS | Black screen, `/dev/cu.usbmodem…` still there after a download-mode step | The robot stays in download mode after an mtkclient session | Switch the robot off |
| macOS | *Allow accessory to connect?* on the Mac | Apple silicon accessory security | **Allow**, then switch the robot off and on again |
| macOS | `prepare`: *MISSING: libusb / Python / git* | Homebrew or Apple's command line tools | Ask the person, then `brew install python libusb` or `xcode-select --install`; run `prepare` again |
| macOS | Battery screen between `root` and `flash-root` (TWRP gone) | The robot restarted with the cable in | Off, unplug, on: `boot` still holds TWRP, which comes back; plug in, run the next step |
| macOS | `flash-root`: *holds something unexpected* | A partition holds neither what was backed up nor TWRP / the Magisk boot | Nothing was written. Do not continue; check `status` and the backups |
| macOS | `flash-root`: *write failed* or *read-back differs* | Write error in TWRP | Do **not** switch the robot off: TWRP is still running. Run `flash-root` again |
| macOS | `unroot` refuses: unknown application package | No `APP_PACKAGE` and no package recorded by `install` | Pass `--package app.toquechef` (or set `APP_PACKAGE`) so `unroot` can check the app was restored first |
| macOS | `install`: `APP_APK` / `APP_PACKAGE` missing | The APK is not downloaded; both must be supplied | Set `APP_APK=/path/to/app-release.apk` and `APP_PACKAGE=app.toquechef` |

## Undo

### Use the stock app again (without uninstalling ToqueChef)

- From ToqueChef: **Settings › Tools › Appli d'origine › Revenir**. ToqueChef sends the serial-bridge
  `stop`, releases the motor, opens the stock Monsieur Cuisine app and stops opening at boot (it
  switches to Demo mode). ToqueChef stays installed: launch it again to come back; the bridge `start`
  is requested automatically, then set *Settings › Machine › Real machine › Apply*.
- From the computer, keeping root: Windows
  `powershell -ExecutionPolicy Bypass -File tools\restore-robot.ps1`; macOS
  `bash tools/restore-robot.sh --package app.toquechef`. This calls the serial bridge `stop`, removes
  `97-toquechef-serial.sh`, gives the motor back to `de.silpion.mc2` and disables ToqueChef. To re-enable
  ToqueChef: `adb shell pm enable app.toquechef` then run `tools/install-robot.sh` (it reinstalls and
  starts the bridge). To remove ToqueChef as well, add `-Uninstall` (Windows) or `--uninstall` (macOS):
  its data is erased.
- Do this **before** `unroot`: the stock app needs root to take the motor back.

### Windows

- Remove root and TWRP: SP Flash Tool *Download Only* with **boot** =
  `C:\ToqueChef\backup\boot-original.img` and **recovery** = `C:\ToqueChef\backup\recovery-original.img`.

### macOS

- Remove root and TWRP (do the line above first): `bash tools/setup/mc-connect-macos-install.sh
  unroot`. It restarts the robot into TWRP and writes `boot-original.img` into `boot` and
  `recovery-original.img` into `recovery`, with the same checks as `flash-root`. If the robot no
  longer starts at all: `unroot --download-mode` (robot off, cable in, like `backup`).
  `unroot` leaves what `root` changed in `/system` (adb stays enabled, without root) and the Magisk
  app. Running `root` again afterwards overwrites the saved `system-originals/orig/build.prop` with
  the already modified one: copy that folder elsewhere first.
- `unroot` refuses to continue if it does not know the application package (neither `APP_PACKAGE`
  nor the package recorded by `install`); pass `--package app.toquechef` in that case.
- After `wifi`, with the cable still in, adb lists the robot twice and commands without `--ip`
  fail with *more than one device/emulator*: `adb disconnect <ip>:5555`, or have the cable
  unplugged.

## After the install

- Recipes: Settings › Lidl recipes › Sync (monsieur-cuisine.com, no account). Nightly re-sync.
- Clock: set automatically (time zone from the Internet connection); Settings › Date and time.

### Update over ADB

Once the `wifi` step has run, the robot listens on port 5555 after every restart
(`persist.adb.tcp.port 5555`). **The IP is assigned by DHCP and changes**: do not hard-code it.
On macOS, `tools/install-adb-watcher.sh` installs a user LaunchAgent that runs the watcher at
login, scans the DHCP address and resets a stale `adb` server after a robot reboot. It needs no
administrator rights and is the reliable way to have ADB Wi-Fi back after every start.

Use the discovery script, which reads the IP over USB when the cable is in, otherwise scans the
Mac/PC subnet for port 5555 and checks the robot model and package:

```bash
tools/adb-wifi.sh                 # macOS/Linux, after the cable is removed
tools/adb-wifi.sh --watch         # reconnect automatically
# Windows: powershell -ExecutionPolicy Bypass -File tools\adb-wifi.ps1
# macOS, install once: tools/install-adb-watcher.sh
```

The script prints the `adb` target. Then:

```bash
adb -s <ip>:5555 install -r app/build/outputs/apk/release/app-release.apk
adb -s <ip>:5555 shell am start -n app.toquechef/.ui.MainActivity
```

`tools/install-robot.sh` also installs two robot-side helpers: `97-toquechef-serial.sh` (root opens
`/dev/ttyMT0` and exposes two FIFO in ToqueChef's data; the motor no longer calls `su`, so no Magisk
prompt and no 60 s wait) and `toquechef-adb-persist` (Magisk module: ADB port 5555, foreground supervisor and local control port 5556). If you install the APK
with plain `adb install`, the Magisk policy is not refreshed: run `tools/robot/repair-root.sh`
afterwards (one Shell grant in Magisk, then ToqueChef is allowed for its remaining root features).

Use `-s <ip>:5555` whenever adb lists two devices (cable still in). The APK must be signed with the
official key (only the releases of this repository are); otherwise `INSTALL_FAILED_UPDATE_INCOMPATIBLE`:
download the release APK, or uninstall the old version with the person's agreement (its data is
erased). If ToqueChef was disabled by
`restore-robot.sh`, run `adb shell pm enable app.toquechef` before starting it. *Settings › Updates*
follows this repository's own releases (`Jawjaww/ToqueChef`), not the upstream app: it
proposes nothing until a release is published here. ADB on port 5555 gives access to every
authorized computer, with a root
shell while Magisk is installed: home network only, and remove the port/cover when the person is
done.

## Working on the code

If you were asked to change ToqueChef rather than install it: `core/` is pure Kotlin (no Android) and
holds the protocol, the safety rules, the controller and the recipe parsing; `app/` is the Android
app (minSdk 23, no AndroidX, views built in code). Run `./gradlew :core:test` on macOS (`gradlew
:core:test` on Windows); the unit tests include a check that every interface text has an English
translation in `app/src/main/assets/lang/en.json`. Build with `./gradlew :app:assembleRelease`
(`gradlew :app:assembleRelease` on Windows), with JDK 17 or 21; on macOS, Android Studio's JDK is
`export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"`. Interface texts
are written in French and wrapped in `tr(...)`. Every horizontal card strip (home, programs,
recipes) must expose real commands to the shared `KnobNav`; screens no longer implement their own
`onKnob` / `onKnobPress`. Without targets, knob navigation silently dies. See
`docs/KNOB-NAVIGATION.md`.
Motor safety rules live in `core/.../machine/Safety.kt` and are enforced by `MachineController`:
keep them strict, and add a test in `ControllerTest` for any behaviour change.

### Step card geometry (do not regress)

The step card (`CookScreen`) is the most regression-prone screen. Keep these invariants:

- Screen is 1024×600, top bar 70 px. The card is centred on the **screen**, not on the area
  below the top bar: `CENTER_VERTICAL` + `bottomMargin = 35 px`.
- The card body is **measured explicitly**: height = content + 20 px + action, with a minimum of
  226 px (numeral 150 + 12 + button 64). Never put content and action as siblings of a
  `FrameLayout` (it stacks them and clips the text); never give the body a fixed height (it
  clips the button). `Ui.StepCardBody` exists for this.
- The numeral is a 150 px watermark behind the text (`clipChildren = false`), 16 px from the top
  and 2 px inside the body's right edge. It must stay fully visible, above the action.
- The card, the weighing medallion (335 px, `rightMargin = 104`) and the Turbo pastille (230 px,
  `rightMargin = 32`, with the manual dials' soft cast shadow) share the same vertical centre (`translationY = -35`); they are aligned
  with each other and with the screen centre.
- A recognised tool at the end of the context (` · Panier de cuisson`, ` · Bol mixeur`,
  ` · Pétrin`, ` · Lame`) is shown **outside the card**, in a white pill at the bottom right
  (photo 48 px + name), above the `Étape suivante` footer; the ` · tool` tail is removed from the
  context so it is not repeated. It never adds height to the card. A Turbo step shows the blade. **On a done/passed step the tool line is
  hidden** (and the tail is still removed: never a name without its photo). Unknown tools and the
  whisk (no photo) stay plain text. The card has **no elevation/shadow**.
- One shared `TurboPress` pipeline drives both the manual Turbo button and the guided pastille: the
  3 s limit stays in `Safety`, the button animates back on `TURBO_END` (even with the finger down),
  and the `TURBO_END` toast is the same everywhere. On a Turbo step the blade lives **inside** the
  impulse pastille (no separate tool panel); the tool
  panel everywhere else composes the knead tool above the bowl with the arrow between them. The settings
  block in the card has **no background** (the numeral shows through). `Arrêter la recette`
  **clears** the guided progress (`GuidedProgress.reset`): no resume banner or "Reprendre".
- The machine bar ("Terminé") closes itself 10 s after the job ends, on **OK**, or on any page
  change; a stop ends the job and follows the same rule. The bar is only requested by machine
  screens, never by a recipe sheet or the grid. The footer sits at the bottom left on one line (`Étape précédente | Arrêter la recette`), with
  `Étape suivante` (skip) at the bottom right, over a full-width 80 px, 40 % veil. The card never
  starts above `Ui.u(82)`; its column is shifted down just enough when it is too tall, and the
  weighing medallion follows that shift. The Turbo step hides the machine bar and its 3 s warning: it is a
  pulse, not a programme.
- Before shipping, capture steps 6 (4-line context + weighing), 9 (Turbo), 5 (short) and one
  active/stopped state; check that no text or button is clipped and the three centres line up.

Colours live only in `app/src/main/kotlin/app/toquechef/ui/design/` — `DesignTest.noLiteralColorsOutsideDesignPackage`
fails the build on any `0xRRGGBB`/`#RRGGBB` literal anywhere else. When a change seems to need a
colour outside that package, do not add the literal: name it in the design package, and tell the
person first — they want to be warned and to decide, because the palette has to follow the project's
design. Same when an existing token no longer matches the design: propose the change, do not
silently retune a shared colour.
