#!/usr/bin/env python3
"""
Design-token guard. Fails when UI code bypasses the design system in app/src/main/java/com/novavpn/app/ui.

  python3 tools/check_design_tokens.py

Rules (see DESIGN_SYSTEM.md):
  - colours come from Nova.*            -> no Color(0x...) outside theme/ and the orb artwork
  - sizes and spacing from NovaSpace / NovaSize / NovaIconSize / NovaStroke ... -> no bare "N.dp"
  - corners from NovaShapes             -> no RoundedCornerShape(...)
  - text from NovaType                  -> no "N.sp", fontSize or FontWeight in screens
  - motion from Motion / stateSpec()    -> no tween(Motion.Short|Medium) for state changes
  - taps through pressable()            -> no clickable / combinedClickable
  - opacity from NovaAlpha              -> no "alpha = 0.7f"
  - durations from Motion               -> no "tween(300)"
  - messages through NovaToaster        -> no android.widget.Toast
  - colours stay inside the palette     -> no Color.White / Color.Black / Color.Gray / Color.Red
"""
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent / "app/src/main/java/com/novavpn/app/ui"

# Files that legitimately hold raw values: the token definitions themselves, icon glyph geometry, artwork.
EXEMPT = {
    "theme/Theme.kt", "theme/Dimens.kt", "theme/Shape.kt", "theme/Type.kt", "theme/Fonts.kt",
    "Motion.kt",
    "components/Icons.kt",        # glyph geometry
    "components/OrbView.kt",      # artwork colours
    "components/ShootingStars.kt",
    "map/WorldGeo.kt",
}

RULES = [
    (re.compile(r"Color\(0x"), "raw colour: use a Nova.* colour"),
    (re.compile(r"RoundedCornerShape\("), "raw corner: use NovaShapes.*"),
    (re.compile(r"\b\d+(\.\d+)?\.sp\b|\bfontSize\s*=|\bFontWeight\."), "raw text style: use NovaType.*"),
    (re.compile(r"(?<![\w.])\(?-?\d+(\.\d+)?\)?\.dp\b"), "bare dp: add a token to theme/Dimens.kt"),
    (re.compile(r"tween\(Motion\.(Short|Medium)\b"), "state animation: use stateSpec()"),
    (re.compile(r"\.(clickable|combinedClickable)\s*[({]"), "tap handling: use Modifier.pressable()"),
    (re.compile(r"\balpha\s*=\s*-?\d"), "raw opacity: add a value to NovaAlpha"),
    (re.compile(r"tween\(\s*\d|durationMillis\s*=\s*\d"), "raw duration: use Motion.*"),
    (re.compile(r"\bToast\b"), "system toast: use LocalNovaToaster.current.show(...)"),
    (re.compile(r"\bColor\.(White|Black|Gray|Red|Green|Blue)\b"), "raw colour: use a Nova.* colour"),
]
ALLOW_LINE = re.compile(r"tonalElevation\s*=\s*0\.dp|barFill|BlendMode\.Clear|^\s*(//|\*|/\*)")

problems = []
for path in sorted(ROOT.rglob("*.kt")):
    rel = path.relative_to(ROOT).as_posix()
    if rel in EXEMPT:
        continue
    for n, line in enumerate(path.read_text().splitlines(), 1):
        if line.lstrip().startswith("import ") or ALLOW_LINE.search(line):
            continue
        for rx, why in RULES:
            if rx.search(line):
                problems.append(f"{rel}:{n}: {why}\n    {line.strip()}")

if problems:
    print("\n".join(problems))
    print(f"\n{len(problems)} design-token violation(s).")
    sys.exit(1)
print("Design tokens OK.")
