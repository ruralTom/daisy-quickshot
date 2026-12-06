# Changelog

Everything user-visible. The long-form build notes (pixel measurements, rejected
iterations, which line of which file started it) live in the project note in the vault;
this file is the short version.

## 0.4.4 — 2026-12-05

**The app now notices when a newer one exists.** There is no store to nag you, so it
asks GitHub's release feed once a day — on launch, in the background, six-second
timeout, silent on every failure — and puts a single line above the footer when the
latest release is newer than the build you are running: `↑ <version> — TAP TO UPDATE`. Tap
opens the APK; long-press hides that version until the next release ships. Settings →
UPDATES shows when it last checked and has a "check for updates now" row.

This is the only thing the app uses the network for, and it is why 0.4.4 asks for the
INTERNET permission. Nothing is sent — it is a plain GET to `releases/latest`, no
account, no identifier.

A check that comes back empty (offline, rate limited, no releases published) is retried
on the next launch after ten minutes rather than being written off for a day.

**Updating from 0.4.3 or earlier on a phone with a per-app firewall.** 0.4.3 and every
build before it had no INTERNET permission, so firewalls recorded the app as "does not
use the network" and some of them do not recompute that when a later build adds the
permission. The app then stays blocked even though it now asks for internet. Symptom:
`Couldn't reach GitHub` with a perfectly good network, and `UnknownHostException: Unable
to resolve host "api.github.com"` in logcat. Fix: make the firewall rebuild the app's
rules — toggle its row in Datura / NetGuard / AFWall+ / the ROM's per-app network switch,
or reboot. Nothing needs to change in Quick Shot. Seen on CalyxOS with Datura; the app
was innocent, and so was DNS.

## 0.4.3 — 2026-12-05

**The factory unit list is a normal person's list, not a metrology catalogue.** New
installs (and Settings → *Restore default unit list*) now tick the units people actually
use and leave the specialist ones off: `mm`-to-`km` and `inches`-to-`miles` for length,
`mg`/`g`/`kg` and `oz`/`lb` for mass, the everyday volume set, and so on. Cubic units,
`knot`, `stone`, `gradian`, `turn`, `BTU` and friends are all still there, one tap away
in Settings → Units — they just aren't pre-ticked.

**Units are grouped by measurement system and sorted smallest to largest inside it.**
A mixed list shows `METRIC`, `US / IMPERIAL` or `OTHER` headers; a category that lives
in one system (temperature, fuel economy) shows none. `mm cm m km` reads like the
ruler it is, instead of the order someone happened to type the table in.

**Cooking fractions.** teaspoons, tablespoons and cups now print the way recipes do —
`1/2 cup`, `3/4 cup`, `1 1/2 tbsp` — snapping to 1/8, 1/4, 1/3, 3/8, 1/2, 5/8, 2/3, 3/4,
7/8 of a unit. Anything that isn't close to a kitchen fraction falls back to a decimal,
so you don't get `0.8333 cup` dressed up as `5/6`. Metric units keep plain decimals.

The picker also got taller and its rows shorter, because a nine-unit length list with
two group headers used to need a scroll.

## 0.4.2 — 2026-12-05

**The converter's unit list honours the settings ticks.** It used to draw every unit in
the category and dim the ones you had switched off, so a long category meant scrolling
past rows you would never pick. Now an unticked unit is simply not in the list. Flip one
back on in Settings → Units and it reappears.

If a change in Settings removes the unit either side was using, the panel moves that side
to the first one still available — and if that would leave FROM and TO on the same unit,
TO takes the next one instead of showing a pointless identity conversion.

## 0.4.1 — 2026-12-05

**Inches and feet come in two flavours: fractional and decimal.** The length list now
carries four entries where it had two — `inches (fractional)`, `inches (decimal)`,
`feet (fractional)`, `feet (decimal)`. Same conversion, different reading: the
fractional entries round to the tape-measure increment and print `10'-5 1/2"`, the
decimal entries print `10.46`. It is a per-unit choice on the conversion screen, so
switching between the two is one tap on the TO chip rather than a trip through Settings.

The increment itself stays in Settings, relabelled *Fraction denominator* (`OFF`, `1/8`,
`1/16`, `1/32`, `1/64`), and now only affects the fractional entries.

Unit choices are stored by id rather than symbol, since two entries share the symbol
`in`. Lists saved by an older build are migrated once on first launch: a stored `in`
keeps resolving to the fractional entry and gains its decimal twin.

## 0.4.0 — 2026-12-05

**The Quick Settings tile can open the floating panel instead of the app window.**
Settings → *Tile opens* → `FLOATING` or `FULL SCREEN`. The launcher icon is untouched and
always opens the normal window, so the tile can be the one-tap path and the icon stays
the place you go to change things. With overlay permission missing the tile falls back
to the app window, which asks for it. Default: floating.

The tile can only collapse the shade by launching an activity, and starting the overlay
service directly leaves the shade sitting on top of the panel, so the floating path goes
through a transparent no-display activity that does nothing but start the service and
finish.

**Fractional inches.** Settings → *Fractional inches* → `OFF`, `1/8`, `1/16`, `1/32`,
`1/64`. On by default at 1/16. When the result unit is inches or feet, the number is
rounded to that increment and shown the way a tape measure reads it: `10 3/8"`, and in
feet `3'-2 3/16"` — architectural separator, so the feet and the inches are one reading
rather than two numbers. Under a foot the feet mark is dropped (`10 3/8"`, not `0'-10 3/8"`).
The fraction is reduced (12/16 → 3/4), a whole increment carries (`11 63/64"` → `12"`,
`11 63/64'` rolls the foot up), and the quote marks carry the unit so the label beside
the readout is dropped. Length only — every other category keeps decimals.

New glyphs: `'` and `"` are drawn as thin ticks in the same segment grid as the digits.

**The readout is now readable by TalkBack.** Everything in the well is drawn by hand, so
accessibility services got an empty view. It now publishes the reading itself
(`3'-2 3/16"`), which also makes the value scriptable over adb.

**Blank glyphs fixed.** The hyphen, colon, equals sign and plus sign were drawing
nothing: the code handed `addSegment()` a segment *mask* (`1 << 6`) where it wanted a
segment *index* (`6`), so every one of them fell through the switch. The dash between
feet and inches is what made it visible. The typographic minus on a negative result had
the mirror-image bug — it fell through to the "unknown glyph" default of every segment,
so `-10` rendered as a solid block; it is now a single middle bar.

**FLOAT OVER APPS was half-unclickable.** Gesture navigation reports a zero-pixel
navigation-bar inset, so the button sat inside the home/back swipe strip and taps on it
were read as gestures. It now clears the strip.

## 0.3.0 — 2026-12-05

**Conversion decimals are now their own setting.**
`Conversion decimal places` in Settings offers 2–6, default 4, applied to converter
output only. The calculator is left alone — it keeps the significant-digit budget a
normal calculator has. Trailing zeros are dropped, so `1 in → cm` reads `2.54` rather
than `2.540000000`. Values too small for the chosen scale fall back to significant
digits instead of rounding to `0` (`0.0000001 m` still shows as a tiny number), and very
large or very long results still fall back to an exponent. `Calculator significant
digits` is the relabelled old control, unchanged in behaviour.

**The plain-text readout no longer repeats the unit.** The plain style drew the value
*and* the unit inside the display well while `unitLabel` already showed the unit
beside it, so it read `12.7 in` twice. Plain style now draws the number only; copy and
talkback still carry the unit.

**A custom colour is used exactly as picked.** Previously the segment highlight and the
plain-text colour were both lightened by the palette builder (`val * 0.55 + 0.45`), so a
dark pick came back noticeably brighter than what was chosen. Segments, highlight, glow
and plain text all use the exact pick now.

**Readability comes from an outline instead.** Because a lifted fill is the same
dishonesty in reverse, the plain style draws a contrast rim behind the glyphs — light
rim for a dark fill, dark rim for a light one — and keeps the fill colour untouched. The
right inset grew to make room for the rim so the last glyph doesn't clip.

**Chrome stays visible on dark picks.** Sliders, thumbs, switches, chips, the header and
`DONE` all tint off `accent`, which was the raw pick — on the near-black card a dark
choice vanished completely. `accent` is now a value-floored variant (same hue and
saturation, value at least 0.72). Content still gets the exact colour; only chrome is
lifted, because chrome has neither glow nor outline.

**Selected text now carries its unit.** `PROCESS_TEXT` used to keep only the number and
ignore the unit, so selecting `188.5cm` converted 188.5 *millimetres* — whatever the
converter was last set to. It now reads the unit after the number (`cm`, `inches`,
`lbs`, `°F`, `kg`, `gal`, and the full unit names), switches to the matching category and
picks that unit. A bare number still lands in the current category, unchanged.

**Settings labels disambiguate the two precision controls.**

## 0.2.0 — 2026-12-02

First public build. Floating panel with its own keypad, QS tile, draggable dot,
PROCESS_TEXT entry, five readout styles plus a custom colour picker, unit converter with
per-category unit lists, numeric tape, engineering notation.

Segment geometry settled here: mitred joints trimmed evenly so corners read as two
pieces with a hairline of air, verticals centred between the horizontals, decimal point
sized and gapped by hand, ghost grid limited to the seven digit segments.
`SettingsActivity` given the same window-inset handling as the main panel, so `DONE`
stopped hiding under the status bar on targetSdk 36.
