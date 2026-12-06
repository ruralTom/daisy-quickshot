# Changelog

Everything user-visible. The long-form build notes (pixel measurements, rejected
iterations, which line of which file started it) live in the project note in the vault;
this file is the short version.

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
