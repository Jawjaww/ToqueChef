# ToqueChef

🇫🇷 **[Version française](README.fr.md)**

**ToqueChef** is a fast, modern replacement interface for the Lidl **Monsieur Cuisine Connect**
kitchen robot (SKMC 1200). It runs on the robot's own tablet instead of the stock app and still
uses **the official Lidl recipes**.

> Independent project, not affiliated with Lidl, SilverCrest or Hoyer. Motor control is based on
> a public analysis of the serial protocol; it has been running daily on one robot (SKMC 1200,
> Android 6) since October 2026, but has only been tried on that one. Use at your own risk and
> follow the first-run procedure.
>
> The interface is available in **English** and **French** (*Settings › Langue · Language*), and
> other languages can be added with a single file (see below).

## Screenshots

<table>
<tr>
<td><img src="docs/shots/accueil.jpg" width="480" alt="Home: three carousels, recipe-in-progress banner"></td>
<td><img src="docs/shots/cuisson-manuelle.jpg" width="480" alt="Manual cooking: three dials"></td>
</tr>
<tr><td align="center">The home screen: the photo is the menu. Resume a recipe in one tap.</td>
<td align="center">Manual cooking: three dials, set by the knob or by finger.</td></tr>
<tr>
<td><img src="docs/shots/cuisson-guidee.jpg" width="480" alt="Guided step with built-in weighing"></td>
<td><img src="docs/shots/cuisson-programme.jpg" width="480" alt="Guided step with machine settings"></td>
</tr>
<tr><td align="center">One step: the instruction, built-in weighing, and a single action.</td>
<td align="center">The step's settings, then one button that says what it does.</td></tr>
<tr>
<td><img src="docs/shots/fiche-recette.jpg" width="480" alt="Recipe page, with the appliance to prepare"></td>
<td><img src="docs/shots/sommaire.jpg" width="480" alt="Step summary"></td>
</tr>
<tr><td align="center">The recipe page warns what will be done off the machine, before you start.</td>
<td align="center">The summary: look ahead without losing the current step.</td></tr>
<tr>
<td><img src="docs/shots/programmes.jpg" width="480" alt="Programs"></td>
<td><img src="docs/shots/barre-machine.jpg" width="480" alt="Control bar during a program"></td>
</tr>
<tr><td align="center">Knead, steam, sauté: the robot's standing programs.</td>
<td align="center">The bar follows the program everywhere: Pause, Stop, end time.</td></tr>
</table>

## Why another interface?

ToqueChef runs on the robot's tablet: **MT6580, 1 GB RAM, Android 6**. Everything is drawn for
that — no Compose, no blur, no computed shadows, icons drawn on Canvas, images downsampled to the
screen. The APK is **1.5 MB** and **3,400 recipes** appear in **under a second** (a dedicated
summary table; search indexes are built after the list is shown).

The constraint did not dictate poverty, it dictated the decisions: three graphic dials instead of
lists of numbers, full-bleed photos instead of thumbnails, a control bar that follows the program
from screen to screen.

Guidance is the heart of the work: **one step, one action, one readable state**. The button always
says what it will do ("I checked this setting", "Start cooking", "Step done"), the summary lets you
look ahead without leaving the step, progress survives a power cut, and what the bowl cannot do is
announced **before** you start.

A few decisions that change how it feels, all of them in the code:

- **three knob-driven carousels**: the photo is the menu, two clicks change universe;
- **one navigation system** for every screen, a single ring drawn above everything: one gesture to
  learn, and focus stays logical — never a cursor you lose;
- **the control bar across screens**, with kitchen timers: open the next recipe or the settings
  while it cooks, the Stop stays within reach;
- **chained steps**: two settings with nothing to do between them start on one tap, the blade moves
  from one speed to the next without stopping;
- **steps the machine cannot do are sent outside**: the step becomes a gesture to do next to the
  robot, announced on the recipe page before the first tap;
- **forgiving search** (accents, plurals, typos), sorting, reviews cached on disk;
- **standby that shows the clock**, never while a program runs.

## Install with an AI agent

The easiest way: let an AI agent that can operate your Windows PC or your Mac (Claude, ChatGPT,
Copilot…) do the install. Give it this message:

> Install ToqueChef on my Monsieur Cuisine Connect by following AGENTS.md in this repository.

[AGENTS.md](AGENTS.md) describes the whole procedure, with one path per computer:

- **Windows**: [`tools/setup/toquechef-setup.ps1`](tools/setup/toquechef-setup.ps1) (SP Flash Tool, MediaTek driver, PowerShell);
- **macOS**: [`tools/setup/mc-connect-macos-install.sh`](tools/setup/mc-connect-macos-install.sh) (mtkclient, no driver, Homebrew).

Both install **this repository's APK** (package `app.toquechef`), built locally or supplied by you;
no APK is downloaded. The agent only asks you for what it cannot do itself:

- have a **USB-A male ↔ USB-A male** cable and a small Torx screwdriver;
- unscrew the cover under the robot, plug the cable into the **"Android USB"** port, switch the
  robot off and on when told;
- answer Windows security prompts (and, if needed, turn memory integrity off during the install)
  or macOS prompts (Homebrew password, "Allow accessory");
- tap **Grant** once on the robot's screen.

Allow 1 to 2 hours. Without an agent: [docs/INSTALLATION.md](docs/INSTALLATION.md) for Windows,
[docs/INSTALLATION-MACOS.md](docs/INSTALLATION-MACOS.md) for macOS (French).

## Features

- **3,400 recipes instead of about 150.** The stock app was no longer updated; ToqueChef
  downloads the site's official **and community** recipes (author, rating, reviews).
- **Automatic programs with the right settings.** Pizza, Neapolitan, bread and batter doughs:
  hydration, salt and yeast worked out from the flour (W 180 to 320) and the fermentation
  (2 h to 48 h cold). Rice cooked by absorption, by variety. Eggs soft-boiled, medium or hard by
  size. Sauté and steam by food and by how full the bowl is.
- **Every program is a guide**: the gestures and the marks (load, weigh, cook, cool) before you
  start, not just a button; and a program that ends too soon is extended in steps (+30 s, +1 min,
  +2 min) without starting over.
- **Recipes from other robots, adapted.** Monsieur Cuisine **Smart (MC3)** recipes are converted
  for the Connect: a 40 °C step becomes 37 °C (45 °C for a thermophilic yoghurt), a fermentation
  is clamped to 6–12 h, an off-table temperature to the nearest setting — and what the machine
  cannot do becomes a gesture next to it, **announced on the recipe page before you start**.
- **Light and green interface** designed for the robot's 7" screen and rotary knob, and smooth on
  its original tablet (MT6580, 1 GB RAM, Android 6): no Compose, no blur, icons drawn on Canvas,
  downsampled images, recycled views. The APK is 1.5 MB and the 3,400 recipes appear in under a second.
- **No account, no server to run**: the site's public API is queried nightly or on demand, with
  each step's machine settings; only new or changed recipes are downloaded again, and the stock
  app's recipes can be imported instead.
- **Author, ratings and reviews**: each recipe shows who published it and its rating on the site,
  and the recipe page loads the users' comments (with Monsieur Cuisine's replies).
- **Search that works**: ignores accents, plurals and typos ("bechamle", "risoto").
  Search by ingredients (e.g. "chicken, curry"), filters, favorites.
- **Guided cooking**: each step starts with one tap, the next step shows up by itself, built-in
  weighing, resume after a power cut. Settings that follow each other with nothing to do in
  between (rinsing, blending at several speeds…) start together with a single tap: the blade goes
  straight from one speed and temperature to the next without stopping.
- **Manual cooking**, **Knead / Steam / Sauté / Rice / Eggs** programs, **Turbo**, **scale**.
- **Offline**: everything works without a network (no more "server unreachable" at startup).
- **Always the right time**: the time zone comes from the Internet connection and the time from
  the network (the robot has no clock battery); can be set by hand in *Settings › Date and time*.
- **Made for a robot without Android buttons**: ToqueChef opens at startup, and a **Back to ToqueChef**
  button stays on top of the stock app when you open it.
- **Updates from GitHub**: *Settings › Updates* checks this repository's
  [Releases](https://github.com/Jawjaww/ToqueChef/releases) and installs the new version
  (silently on a rooted robot, then ToqueChef restarts). Refused while a program is running.

## Safety: what changes compared to the stock app

All original limits are kept (speed 3 max when heating and in reverse, maximum durations,
Turbo conditions…). Several flaws found while analysing the protocol are fixed:

| Stock app flaw | ToqueChef |
|---|---|
| Start was requested before checking the lid | Lid, errors and data freshness are checked **before** any start |
| No detection of a silent motor board | No reply for 1.5 s: everything stops and an alert is shown |
| Serial write errors ignored | Stop and alert |
| A STOP followed by a START could never send the stop | Any restart or direction change waits for a sample confirming **motor stopped** |
| Serial reading without resynchronisation | Fragmented, merged or corrupted frames are handled |
| The blade sometimes turned in steam mode | Steam at speed 0 |

Also added: confirmation (and a gradual ramp-up) before blending contents at 60 °C or more, a
speed limit with the whisk, alerts that stay latched until acknowledged, nothing restarts on its
own after a pause or an alert. When cold, the blade goes straight to the requested speed. Motor control runs in **its own process**: if the interface crashes, a cooking run is not
cut off and finishes normally.

## Project layout

```
core/   Pure Kotlin logic, tested without Android
        protocol/  serial frames (15 bytes sent, 27 received, 4800 baud)
        machine/   safety rules, controller, 100 ms loop, links (root serial, TCP, demo)
        recipes/   model, stock database import, search
app/    Android app (minSdk 23), no AndroidX
        machine/   motor control service (":machine" process) and IPC
        recipes/   local catalogue, Lidl sync
        ui/        screens
tools/  setup/toquechef-setup.ps1 (full install, can be driven by an AI agent), root (TWRP), install,
        restore and release scripts, twin.py (digital twin for testing on a PC)
docs/   INSTALLATION.md, INSTALLATION.fr.md
AGENTS.md  install procedure for an AI agent
```

## Build

Open the folder in **Android Studio**, wait for the Gradle sync, then
**Build › Build App Bundle(s) / APK(s) › Build APK(s)**. The APK is in
`app/build/outputs/apk/debug/`.

From the command line: `gradlew assembleDebug` (and `gradlew :core:test` for the tests).

## Try it without the robot

1. **Demo mode** (default): install the APK on any Android device (or the Android Studio
   emulator, in landscape). The motor board is simulated; *Settings › Tools › Motor base
   diagnostics* lets you open the lid or trigger an error to see the safety
   features. *Settings › Lidl recipes › Sync* downloads the recipes on any device too.
2. **Digital twin**: the twin from the [Monsieur Cuisine Developer SDK](https://github.com/antrea/monsieur-cuisine-developer-sdk)
   reproduces the real protocol independently of ToqueChef.
   Run `python tools/twin.py --sdk <SDK folder>`, then in ToqueChef choose *Settings › Machine ›
   Twin (PC)* (emulator: host `10.0.2.2`; real device: `adb reverse tcp:8765 tcp:8765` and host
   `127.0.0.1`). `python tools/twin.py --send "lid 1"` opens the lid, etc.

## Add a language

The app is written in French; each other language is one file in
[`app/src/main/assets/lang/`](app/src/main/assets/lang) (`en.json` for English).

1. Copy `en.json` to `<code>.json` (for example `de.json`), set `"_name"` (for example `"Deutsch"`)
   and translate the values. Keys are the French texts; keep the `%s` / `%d` placeholders.
   Missing texts stay in French.
2. Rebuild the app, or, without rebuilding, copy the file to `Android/data/app.toquechef/files/lang/`
   on the device and restart ToqueChef.

The language then appears in *Settings › Langue · Language*. `gradlew :core:test` checks
every language file.

## Publish a new version

1. Increase `versionCode` and `versionName` in `app/build.gradle.kts`, commit and push to `main`.
2. On GitHub: *Actions › Publish a release › Run workflow*. The workflow runs the tests, builds the
   APK and publishes the `vX.Y.Z` release with it — as a prerelease by default, so robots are not
   offered it yet. Promote the release on GitHub when it is ready: robots then find it in
   *Settings › Updates*.

Release notes and the "already published" check only look at this repository's own releases; the
tags inherited from the original app are never used.

The official signing key never lives in this repository: it is stored in the repository's GitHub
secrets (`TOCHEF_KEYSTORE_B64`, `TOCHEF_STORE_PASSWORD`, `TOCHEF_KEY_PASSWORD`) and the "Publish a
release" workflow restores it before building. A local build without the key produces an unsigned
release; debug builds use Android's standard test key. Only install APKs from this repository's
releases.

> **December 2026 note:** the official key was renewed (the old one had been public). Robots running
> an older version must uninstall once and reinstall from the releases; later updates install
> normally over it.

Without GitHub Actions: `gradlew assembleRelease`, then
`powershell -ExecutionPolicy Bypass -File tools\publish-release.ps1 -Apk app\build\outputs\apk\release\app-release.apk`
creates the `vX.Y.Z` release and attaches the APK (GitHub token: `GH_TOKEN`, `gh`, or the credentials
already stored for git).

## Install on the robot

With an AI agent: **[AGENTS.md](AGENTS.md)** (see above). By hand:
**[docs/INSTALLATION.md](docs/INSTALLATION.md)**: root, install, first run with an empty
bowl, recipe sync, going back to the stock app.

## Credits

- Base: [Wuki60/MrCuisineVibeConnect](https://github.com/Wuki60/MrCuisineVibeConnect) (MIT), whose
  history up to 0.5.1 this project carries; the rest is ToqueChef's own.
- Protocol: [Monsieur Cuisine Developer SDK](https://github.com/antrea/monsieur-cuisine-developer-sdk) (MIT).
- Robot access: [Monsieur-Cuisine-Connect-Hack](https://github.com/EliasKotlyar/Monsieur-Cuisine-Connect-Hack).

MIT License. The app ships no Lidl recipes, images or code: each robot downloads the recipes
itself from monsieur-cuisine.com, for its owner's personal use. The screenshots above show the
interface with photos served by that site, for demonstration only.
