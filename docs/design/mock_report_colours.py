"""Draws the report's hour squares in one colour, with a Few to Many bar (docs/design/report-colours-mockup.png). Numbers are made up.

    python3 docs/design/mock_report_colours.py && node docs/design/mock.js build/mock_rc.html docs/design/report-colours-mockup.png
"""
import math
import random

import mock

# The keyboard's teal, few to many, for dark and light.
TEAL, TEAL_LIGHT = ["#15302F", "#175A5C", "#1B8792", "#2DB8C6", "#92E6EE"], ["#C9F1F5", "#92DCE5", "#3FB0BD", "#1B8792", "#175A5C"]
HEIGHT = ["#7440B8", "#4458C8", "#3A8EC2", "#5FA583", "#99BA48", "#E1C11F", "#FC9710", "#F2460E", "#DE2A22"]


def oklch(h):
    r, g, b = [((v / 12.92) if v <= .04045 else ((v + .055) / 1.055) ** 2.4) for v in (int(h[i:i + 2], 16) / 255 for i in (1, 3, 5))]
    l, m, s = [x ** (1 / 3) for x in (.4122214708 * r + .5363325363 * g + .0514459929 * b, .2119034982 * r + .6806995451 * g + .1073969566 * b, .0883024619 * r + .2817188376 * g + .6299787005 * b)]
    a, bb = 1.9779984951 * l - 2.428592205 * m + .4505937099 * s, .0259040371 * l + .7827717662 * m - .808675766 * s
    return .2104542553 * l + .793617785 * m - .0040720468 * s, math.hypot(a, bb), math.degrees(math.atan2(bb, a))


def to_hex(L, C, H):
    while True:
        a, b = C * math.cos(math.radians(H)), C * math.sin(math.radians(H))
        l, m, s = (L + .3963377774 * a + .2158037573 * b) ** 3, (L - .1055613458 * a - .0638541728 * b) ** 3, (L - .0894841775 * a - 1.291485548 * b) ** 3
        rgb = 4.0767416621 * l - 3.3077115913 * m + .2309699292 * s, -1.2684380046 * l + 2.6097574011 * m - .3413193965 * s, -.0041960863 * l - .7034186147 * m + 1.707614701 * s
        if all(-.0005 <= v <= 1.0005 for v in rgb) or C < .002:
            return "#" + "".join(f"{round(255 * max(0, min(1, 12.92 * v if v <= .0031308 else 1.055 * v ** (1 / 2.4) - .055))):02X}" for v in rgb)
        C -= .002


def ramp(base, hue, vivid):
    """[base]'s steps in brightness, in another hue."""
    return [to_hex(L, C * vivid, hue) for L, C, _ in map(oklch, base)]


OPTIONS = [("A  Teal", "The same as the keyboard", TEAL, TEAL_LIGHT)] + [
    (n, s, ramp(TEAL, h, v), ramp(TEAL_LIGHT, h, v)) for n, s, h, v in [
        ("B  Blue", "Close to the blue of the bars", 255, 1.6), ("C  Green", "Close to the charger's green", 142, 1.7),
        ("D  Orange", "Warm, like heat", 58, 1.5), ("E  Red", "Close to the highest bar", 25, 1.8), ("F  Purple", "Used nowhere else in Pulse", 300, 1.6)]]


def at(colours, x):
    p = x * (len(colours) - 1)
    i = min(int(p), len(colours) - 2)
    a, b = colours[i], colours[i + 1]
    return "#" + "".join(f"{round(int(a[k:k + 2], 16) + (int(b[k:k + 2], 16) - int(a[k:k + 2], 16)) * (p - i)):02X}" for k in (1, 3, 5))


rnd = random.Random(4)
DAY = [14, 2, 0, 0, 0, 6, 62, 188, 246, 171, 150, 205, 338, 262, 180, 166, 224, 301, 356, 402, 498, 561, 340, 140]
GRID = [[0 if d == 6 and h > 17 else round(n * rnd.uniform(.25, 1.9)) for h, n in enumerate(DAY)] for d in range(7)]
MOST = max(map(max, GRID))


def card(colours, light, bar=True):
    rows = "".join(f'<div class="gr"><span>{name}</span>' + "".join(
        f'<i style="background:{at(colours, math.sqrt(n / MOST))}"></i>' if n else "<i></i>" for n in GRID[d]) + "</div>" for d, name in enumerate(["Thu", "Fri", "Sat", "Sun", "Mon", "Tue", "Wed"]))
    scale = f'<div class="fm"><span>Few</span><b style="background:linear-gradient(90deg,{",".join(colours)})"></b><span>Many</span></div>' if bar else ""
    return f'<div class="wrap {"lt" if light else ""}"><div class="rc"><div class="ti">This week, hour by hour</div>{rows}<div class="gr ax"><span></span><em>00</em><em>06</em><em>12</em><em>18</em></div>{scale}</div></div>'


CSS = '''
.none{}.wrap{background:#121212;padding:14px;border-radius:28px;margin-bottom:10px;color:#E3E3E3}.lt{background:#E9E9EC;color:#1B1B1B}.rc{background:#1E1F20;border-radius:24px;padding:18px}.lt .rc{background:#fff}.ti{font-size:17px;margin-bottom:14px}
.gr{display:flex;gap:2px;align-items:center;margin-bottom:2px;font-size:13px;color:#C4C7C5}.lt .gr,.lt .fm{color:#5F6368}.gr span{width:38px;flex:none}.gr i{flex:1;height:19px;border-radius:4px;background:#333434}.lt .gr i{background:#E4E4E6}.ax em{flex:1;font-style:normal;margin-top:4px}
.fm{display:flex;gap:10px;align-items:center;justify-content:center;font-size:13px;color:#C4C7C5;margin-top:14px}.fm b{width:150px;height:6px;border-radius:3px}.ph.no{display:none}.sheet{align-items:start}'''

if __name__ == "__main__":
    head = mock.CSS.split("</style>")[0] + "}" * (mock.CSS.count("{") - mock.CSS.count("}")) + CSS + "</style>"
    cells = [("Now", "Nine colours, nothing says what they mean", card(HEIGHT, False, False))] + [(n, s, card(d, False) + card(l, True)) for n, s, d, l in OPTIONS]
    body = f'<div class="top"><img src="data:image/png;base64,{mock.logo}"><div><h2>The report in one colour, with a Few to Many bar</h2><p>Dark and light. Brighter (darker in the light theme) means more touches in that hour; grey means none. All numbers are made up.</p></div></div>'
    body += f'<div style="width:412px;margin-bottom:34px"><div class="cap">{cells[0][0]}</div><div class="sub">{cells[0][1]}</div>{cells[0][2]}</div><div class="sheet">' + "".join(
        f'<div><div class="cap">{a}</div><div class="sub">{b}</div>{c}</div>' for a, b, c in cells[1:]) + "</div>"
    open("build/mock_rc.html", "w").write(head + body)
    for n, _, d, l in OPTIONS:
        print(n, d, l)
