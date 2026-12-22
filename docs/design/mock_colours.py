"""Draws the colours the user chose, on the graphs and the heatmap (docs/design/colours-mockup.png).
All numbers are made up. Icons as in mock_records.py:

    python3 docs/design/mock_colours.py <icons> && node docs/design/mock.js build/mock8.html docs/design/colours-mockup.png
"""
import re

import mock
import mock_records as m
from mock import group, heat, sheet, tiles, today

# The height map, few to many: purple and blue over green and yellow to deep red.
HEAT = ["#4A1486", "#23329A", "#26699A", "#558B73", "#99BA48", "#E1C11F", "#FC9710", "#F2460E", "#D9160F", "#8E0A2E"]
# The same for the keyboard and the hourly report, its dark ends lighter: they'd be lost on a dark card.
GRID = ["#7440B8", "#4458C8", "#3A8EC2", "#5FA583", "#99BA48", "#E1C11F", "#FC9710", "#F2460E", "#DE2A22"]
BAR, HIGHEST = "#1565C0", "#C62828"
SCREEN, CHARGER = BAR, "#38B000"
BATTERY = [("#C40000", 0), ("#FF9900", 15), ("#DBD800", 30), ("#14CC00", 100)]
UP = lambda colours: ",".join(colours)
LEVEL = "".join(f'<stop offset="{at}%" stop-color="{c}"/>' for c, at in BATTERY)
DEFS = f'<defs><linearGradient id="le" gradientUnits="userSpaceOnUse" x1="0" x2="0" y1="78" y2="6">{LEVEL}</linearGradient></defs>'


def bars(svg):
    """One graph's bars: plain, the highest in its own colour, those not under the finger faded."""
    of = re.compile(r'<path[^>]*fill="(?:%s|#24535A)"[^>]*>' % m.TEAL)
    high = lambda e: float(re.search(r'v([\d.]+)z"', e)[1])
    top = max(map(high, of.findall(svg)), default=0)
    return of.sub(lambda x: x[0].replace("#24535A", m.TEAL + '" opacity=".35').replace(m.TEAL, HIGHEST if high(x[0]) == top else BAR), svg)


def paint(html):
    """The new colours in a page made with the old ones."""
    html = re.sub(r"<svg.*?</svg>", lambda x: bars(x[0]), html, flags=re.S)
    html = html.replace(m.CYAN, SCREEN).replace(m.GREEN, CHARGER)
    html = html.replace(f'stroke="{m.YELLOW}"', 'stroke="url(#le)"').replace(f'fill="{m.YELLOW}" opacity=".12"', 'fill="url(#le)" opacity=".18"').replace(f'fill="{m.YELLOW}"', f'fill="{CHARGER}"')
    return re.sub(r'(<svg width="340"[^>]*>)', lambda x: x[1] + DEFS, html)


def level_bars():
    return '<div class="lv">' + "".join(
        f'<i style="height:{(v or 3) * .72:.0f}px;background:{"#2A2A2A" if v is None else "linear-gradient(0deg," + UP([f"{c} {at * .72:.0f}px" for c, at in BATTERY]) + ")"}"></i>'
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
    mock.SCRIPT = f'<div style="grid-column:1/4;display:flex;gap:48px">{swatch(GRID, "Keyboard and hourly report", "Few to many")}{swatch(HEAT, "Heatmaps", "Few to many touches")}{swatch([f"{c} {at}%" for c, at in BATTERY], "Battery", "Empty to full")}</div>' + re.sub(
        r"const R=.*?;\n", f"const R={ramp};\n", mock.SCRIPT).replace("Math.min(1,v)*5", f"Math.min(1,v)*{len(HEAT)}").replace("Math.min(4,", f"Math.min({len(HEAT) - 1},")
    old = re.compile(r'<div class="dock">.*', re.S)
    page = lambda p, on: old.sub("", p) + m.old_dock(["home", "touch_app", "grid_view", "insights", "settings"], on)
    sheet("Pulse in the colours you chose", "All numbers are made up.", [
        ("1  Totals", "Plain bars, the highest in red", paint(m.first)), ("2  Detailed", "The battery goes red as it empties", paint(m.back)),
        ("3  Overview", "The same colours instead of white", overview), ("4  Heatmap", "In the colours of the height map", page(heat, 1)),
        ("5  Today", "Hour by hour, the same way", page(today, 0)), ("6  Hold and slide", "The bar under your finger stays bright", paint(m.held))],
        "build/mock8.html", m.EXTRA + f".bars{{position:relative}}.bars div{{background:{BAR}}}.bars .hot{{background:{HIGHEST}}}.ramp i{{background:linear-gradient(90deg,{UP(HEAT)})}}.kb{{display:none}}")
