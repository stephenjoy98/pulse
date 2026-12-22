"""Draws the colours taken from the user's two pictures, on the graphs and the heatmap (docs/design/colours-mockup.png).
All numbers are made up. Icons as in mock_records.py:

    python3 docs/design/mock_colours.py <icons> && node docs/design/mock.js build/mock8.html docs/design/colours-mockup.png
"""
import re

import mock
import mock_records as m
from mock import group, heat, sheet, tiles, today

# The rainbow, few to many. Its violet, blue and red are lighter than in the picture: those are too dark on a dark card.
RAINBOW = ["#7C5CE0", "#3F66F5", "#1FBAFD", "#19C318", "#FEE629", "#FE8400", "#F2301C"]
# The height map: dark purple and blue over green and yellow to deep red.
HEAT = ["#4A1486", "#23329A", "#26699A", "#558B73", "#99BA48", "#E1C11F", "#FC9710", "#F2460E", "#D9160F", "#8E0A2E"]
SCREEN, CHARGER = RAINBOW[2], RAINBOW[3]
UP = lambda colours: ",".join(colours)
STOPS = "".join(f'<stop offset="{i / 6:.3f}" stop-color="{c}"/>' for i, c in enumerate(RAINBOW))
# The battery reads the other way round: red is empty, green is full.
LEVEL = f'<stop offset="0" stop-color="{RAINBOW[6]}"/><stop offset=".25" stop-color="{RAINBOW[5]}"/><stop offset=".5" stop-color="{RAINBOW[4]}"/><stop offset=".85" stop-color="{RAINBOW[3]}"/>'
DEFS = f'<defs><linearGradient id="ra" gradientUnits="userSpaceOnUse" x1="0" x2="0" y1="82" y2="8">{STOPS}</linearGradient><linearGradient id="le" gradientUnits="userSpaceOnUse" x1="0" x2="0" y1="78" y2="6">{LEVEL}</linearGradient></defs>'


def paint(html):
    """The new colours in a page made with the old ones."""
    html = html.replace(f'fill="{m.TEAL}"', 'fill="url(#ra)"').replace('fill="#24535A"', 'fill="url(#ra)" opacity=".35"')
    html = html.replace(m.CYAN, SCREEN).replace(m.GREEN, CHARGER)
    html = html.replace(f'stroke="{m.YELLOW}"', 'stroke="url(#le)"').replace(f'fill="{m.YELLOW}" opacity=".12"', 'fill="url(#le)" opacity=".18"').replace(f'fill="{m.YELLOW}"', f'fill="{CHARGER}"')
    return re.sub(r'(<svg width="340"[^>]*>)', lambda x: x[1] + DEFS, html)


def level_bars():
    return '<div class="lv">' + "".join(
        f'<i style="height:{(v or 3) * .72:.0f}px;background:{"#2A2A2A" if v is None else "linear-gradient(0deg," + UP([RAINBOW[6] + " 0px", RAINBOW[5] + " 18px", RAINBOW[4] + " 36px", RAINBOW[3] + " 61px"]) + ")"}"></i>'
        for v in (m.LEVEL.get(h * 60 + 30) for h in range(24))) + "</div>"


one = lambda spans: [s for s in spans if s[0] >= 0]
overview = m.TOP + group(["Overview", "Detailed"], 0) + '<div style="height:8px"></div>' + group(["Day", "Week"], 0) + "".join(
    f'<div class="sec">{t}</div><div class="pad">{n}{g}{m.AXIS}</div>' for t, n, g in [
        ("Screen", m.num(m.mins(m.SCREEN)), m.band(one(m.SCREEN), SCREEN)), ("Charger", m.num(m.mins(m.CHARGER)), m.band(one(m.CHARGER), CHARGER)),
        ("Battery", f'<div class="num">{m.LEVEL[m.NOW]:.0f}<small>% now</small></div>', level_bars())]) + m.dock()

swatch = lambda colours, name, what: f'<div style="flex:1"><div class="cap">{name}</div><div class="sub" style="margin:4px 0 10px">{what}</div><div style="height:44px;border-radius:14px;background:linear-gradient(90deg,{UP(colours)})"></div></div>'
rgb = lambda c, a=255: [int(c[i:i + 2], 16) for i in (1, 3, 5)] + [a]

if __name__ == "__main__":
    ramp = [rgb(HEAT[0], 0)] + [rgb(c) for c in HEAT]
    mock.SCRIPT = f'<div style="grid-column:1/4;display:flex;gap:48px">{swatch(RAINBOW, "Rainbow, for graphs", "Few to many, bottom to top of a bar")}{swatch(HEAT, "Height map, for heatmaps", "Few to many touches")}</div>' + re.sub(
        r"const R=.*?;\n", f"const R={ramp};\n", mock.SCRIPT).replace("Math.min(1,v)*5", f"Math.min(1,v)*{len(HEAT)}").replace("Math.min(4,", f"Math.min({len(HEAT) - 1},")
    old = re.compile(r'<div class="dock">.*', re.S)
    page = lambda p, on: old.sub("", p) + m.old_dock(["home", "touch_app", "grid_view", "insights", "settings"], on)
    sheet("Pulse in your two gradients", "All numbers are made up.", [
        ("1  Totals", "The higher a bar, the further into the rainbow", paint(m.first)), ("2  Detailed", "Blue and green from the rainbow; the battery goes red as it empties", paint(m.back)),
        ("3  Overview", "The same colours instead of white", overview), ("4  Heatmap", "In the colours of the height map", page(heat, 1)),
        ("5  Today", "Hour by hour in the rainbow", page(today, 0)), ("6  Hold and slide", "The bar under your finger stays bright", paint(m.held))],
        "build/mock8.html", m.EXTRA + f".bars{{position:relative}}.bars div,.bars .hot{{background:linear-gradient(0deg,{UP(RAINBOW)}) bottom/100% 84px no-repeat}}.ramp i{{background:linear-gradient(90deg,{UP(HEAT)})}}.kb{{display:none}}")
