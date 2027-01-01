#!/usr/bin/env python3
"""Draws the README's buttons (docs/readme/buttons/*.svg), light and dark. The letters are typ0 turned into
outlines, since GitHub shows no fonts of its own in a picture. Needs pycairo and typ0 installed."""
import os
import cairo

os.chdir(os.path.join(os.path.dirname(os.path.abspath(__file__)), ".."))
OUT = "docs/readme/buttons"
os.makedirs(OUT, exist_ok=True)
H, R, SIZE, ICON = 40, 11, 15.5, 18
CIRCLE = "M12 3a9 9 0 1 0 0 18a9 9 0 1 0 0-18z"
ICONS = {
    "download": ["M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4", "M7 10l5 5 5-5", "M12 15V3"],
    "computer": ["M5 5h14a1 1 0 0 1 1 1v10H4V6a1 1 0 0 1 1-1z", "M2 19h20"],
    "website": [CIRCLE, "M3 12h18", "M12 3a14 14 0 0 1 0 18a14 14 0 0 1 0-18z"],
    "bug": ["M10.3 3.9L1.8 18a2 2 0 0 0 1.7 3h17a2 2 0 0 0 1.7-3L13.7 3.9a2 2 0 0 0-3.4 0z", "M12 9v4", "M12 17h.01"],
    "support": ["M12 20.5l-7.6-7.4a5 5 0 0 1 7.1-7.1l.5.5l.5-.5a5 5 0 0 1 7.1 7.1z"],
}
BUTTONS = [("download", "Download", True), ("computer", "Computer version", False), ("website", "Website", False),
           ("bug", "Report a bug", False), ("support", "Support", False), ("almost", "almost", False)]
# the ink and paper of almost; "main" is the one filled button
THEMES = {
    "light": dict(ink="#141413", line="#d6d3c9", fill="#faf9f5", main="#141413", on="#f0eee6", pale="#b0ada3"),
    "dark": dict(ink="#f0eee6", line="#3d3c38", fill="#1d1c1a", main="#f0eee6", on="#141413", pale="#7a7871"),
}
ctx = cairo.Context(cairo.RecordingSurface(cairo.CONTENT_ALPHA, None))


def outline(text, x, y, family, bold, size, track=0.0):
    ctx.select_font_face(family, cairo.FONT_SLANT_NORMAL, cairo.FONT_WEIGHT_BOLD if bold else cairo.FONT_WEIGHT_NORMAL)
    ctx.set_font_size(size)
    out = []
    for ch in text:
        ctx.new_path(); ctx.move_to(x, y); ctx.text_path(ch)
        d = ""
        for kind, p in ctx.copy_path():
            d += "MLCZ"[kind] + " ".join(f"{v:.2f}" for v in p)
        out.append(d)
        x += ctx.text_extents(ch).x_advance + track * size
    return out, x


for name, label, main in BUTTONS:
    for theme, t in THEMES.items():
        ink = t["on"] if main else t["ink"]
        x, body = 14, ""
        if name in ICONS:
            s = ICON / 24
            body += f'<g transform="translate({x} {(H - ICON) / 2}) scale({s})" fill="none" stroke="{ink}" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">' + "".join(f'<path d="{d}"/>' for d in ICONS[name]) + "</g>"
            x += ICON + 8
            letters, end = outline(label, x, 25.4, "typ0 Medium", False, SIZE)
            body += f'<path fill="{ink}" d="{"".join(letters)}"/>'
        else:  # the workshop's sign: its last letter is still being written
            letters, end = outline(label, x, 25.8, "typ0 Display", True, 18, -0.018)
            body += f'<path fill="{ink}" d="{"".join(letters[:-1])}"/><path fill="{t["pale"]}" d="{letters[-1]}"/>'
        w = round(end + 14)
        box = f'<rect x=".75" y=".75" width="{w - 1.5}" height="{H - 1.5}" rx="{R}" fill="{t["main"] if main else t["fill"]}"' + ("" if main else f' stroke="{t["line"]}" stroke-width="1.5"') + "/>"
        open(f"{OUT}/{name}-{theme}.svg", "w").write(f'<svg xmlns="http://www.w3.org/2000/svg" width="{w}" height="{H}" viewBox="0 0 {w} {H}" role="img" aria-label="{label}">{box}{body}</svg>\n')
        if theme == "light": print(name, w)
