# Daisy's Quick Shot

A calculator and unit converter for Android that lives in a floating window — no Gradle,
no AndroidX, no dependencies at all. About 4,500 lines of plain Java drawing everything
by hand, including the display.

## Screenshots

<p>
  <img src="docs/floating-converter.jpg" width="30%" alt="Unit converter floating over a web page" />
  <img src="docs/floating-converter-dark.jpg" width="30%" alt="Unit converter floating over a dark app" />
  <img src="docs/settings.jpg" width="30%" alt="Settings screen showing readout styles and floating options" />
</p>

<p>
  <sub><b>Floating converter over a web page</b> &nbsp;·&nbsp; <b>Over a dark app</b> &nbsp;·&nbsp; <b>Settings, readout styles</b></sub>
</p>

The panel sits over whatever you're doing — the numeral keypad included, so nothing
pops the system keyboard. The display is seven-segment geometry, not a font.

## What it does

- **Calculator** with an engineering/standard notation toggle.
- **Unit converter** across the usual categories, with its own on-screen keypad — the
  system keyboard is never used, anywhere in the app. Inches and feet can read
  fractionally (`10 3/8"`, `3' 2 3/16"`) at 1/8 to 1/64, or as plain decimals.
- **Readout styles**: pink VFD (default), cyan VFD, red LCD, vintage green LCD, plain
  text, and a custom colour with hue/saturation/value pickers. The VFD styles are drawn
  as real 7/14-segment vector geometry with a cached glow pass and ghosted unlit
  segments, not a font.
- **Floating panel**: opens over other apps, resizable, draggable, pinnable so it does
  not bubble back up when you switch apps.
- **Quick Settings tile** that collapses the shade and opens the calculator, plus a
  draggable dot for bringing it back. The tile opens the floating panel or the full
  window, your choice; the launcher icon always opens the full window.
- **PROCESS_TEXT** target: select `188.5cm` in any app and convert it.

Pixel-verified on a Pixel at 1080x2340.

## Building

There is no Gradle wrapper to download and no dependency resolution step. `build.sh`
drives the SDK build tools directly:

```
aapt2 compile -> aapt2 link -> javac -> d8 -> zipalign -> apksigner
```

You need:

- JDK 17
- Android build-tools (`aapt2`, `d8`, `zipalign`, `apksigner`)
- An `android.jar` for the target platform
- A signing keystore

`build.sh` currently expects these under `$HOME/.local/opt` and reads the keystore from
`keystore/`. Edit the paths at the top for your own layout, then:

```
./build.sh
```

The signed APK lands in `dist/`.

## Troubleshooting

**"Couldn't reach GitHub" on a phone that clearly has internet.** If you updated from
0.4.3 or earlier, the app did not have the INTERNET permission until 0.4.4, and some
per-app firewalls (CalyxOS's Datura, NetGuard, AFWall+, the firewall built into some ROMs)
keep the old "no network" decision after a permission is added. The app is blocked, not
broken, and `ping` from a terminal will still work because the shell is exempt.

Two commands confirm it:

```
adb shell dumpsys netpolicy | grep -E "UID=<uid>|REJECT_ALL"
adb shell settings get global restricted_networking_mode
```

Fix it on the phone: toggle the app's row in the firewall app, or reboot — either one
makes the firewall rebuild its rules. Quick Shot does not need to be reinstalled.

## Source layout

```
app/AndroidManifest.xml
app/java/com/daisy/quickshot/
  PanelView.java      the panel: layout, keys, drag/resize, display wiring
  SegView.java        the readout view (segment geometry or plain text)
  SegFont.java        vector 7/14-segment glyph construction
  Themes.java         palettes, including the custom-colour derivation
  CalcEngine.java     expression evaluation, formatting, ENG mode
  Units.java          conversion tables
  SettingsActivity.java
  OverlayService.java floating panel + drag dot
  QuickShotTile.java  QS tile
  ProcessText.java    PROCESS_TEXT entry point
  Prefs.java / Ui.java
app/res/              icons (adaptive, per-density) and values
build.sh              the whole build
```

## Status

Personal project, built for daily use. Bugs get fixed when they annoy someone enough.
See [CHANGELOG.md](CHANGELOG.md) for what changed when.

## Licence

MIT — see [LICENSE](LICENSE).
