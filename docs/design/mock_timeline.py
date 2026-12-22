"""Draws Records with only the bests, and the screen and charger timelines (docs/design/screen-and-charger-mockup.png).
All numbers are made up.

    python3 docs/design/mock_timeline.py && node docs/design/mock.js build/mock6.html docs/design/screen-and-charger-mockup.png
"""
import random

from mock import group, ic, row, sheet, tiles
from mock_dock import EXTRA as DOCK, LATER, dock, state

ON, CHARGE = "#21B6C9", "#63C96F"
NOW = 21 * 60 + 34
DAYS = ["Wed", "Thu", "Fri", "Sat", "Sun", "Mon", "Tue"]


def screen(seed, until=1440):
    """Made-up times the screen was on, as (from, to) in minutes of the day."""
    r, t, out = random.Random(seed), 6 * 60 + r_start(seed), []
    while t < 23 * 60 + 20:
        busy = 1.9 if t > 18 * 60 else 1
        length = r.choice([2, 4, 7, 12, 20, 35]) * busy
        out.append((t, min(t + length, 1430)))
        t += length + r.choice([6, 12, 25, 40, 70]) / busy
    return [(a, min(b, until)) for a, b in out if a < until]


def r_start(seed):
    return random.Random(seed * 7).randint(20, 80)


def charger(seed, until=1440):
    r = random.Random(seed + 100)
    out = [(0, 6 * 60 + r.randint(0, 60))]
    if r.random() < .6:
        a = r.randint(13, 18) * 60
        out.append((a, a + r.randint(25, 80)))
    out.append((22 * 60 + r.randint(20, 80), 1440))
    return [(a, min(b, until)) for a, b in out if a < until]


def time(m):
    return f"{int(m) // 60} h {int(m) % 60:02d} min"


def clock(m):
    return f"{int(m) // 60:02d}:{int(m) % 60:02d}"


def band(spans, colour, until=1440, thick=44):
    bits = "".join(f'<i style="left:{a / 14.4:.2f}%;width:{max(.35, (b - a) / 14.4):.2f}%;background:{colour}"></i>' for a, b in spans)
    later = f'<i class="later" style="left:{until / 14.4:.2f}%;right:0"></i>' if until < 1440 else ""
    return f'<div class="band" style="height:{thick}px;border-radius:{thick / 2}px">{bits}{later}</div>'


AXIS = '<div class="hours">' + "".join(f"<span>{h}</span>" for h in ["00", "06", "12", "18", "24"]) + "</div>"


def key(colour, name, value):
    return f'<div class="key"><i style="background:{colour}"></i><div><div class="s">{name}</div><b>{value}</b></div></div>'


def card(icon, title, note, on, off, colour, spans):
    total = sum(b - a for a, b in spans)
    return f'''<div class="card"><div class="line top0">{ic(icon, 20)}<span class="b grow">{title}</span><span class="s">{note}</span></div>
{band(spans, colour, NOW)}{AXIS}<div class="keys">{key(colour, on, time(total))}{key("#474A4D", off, time(NOW - total))}</div></div>'''


def week(icon, title, on, colour, make):
    rows, sums = "", []
    for i, d in enumerate(DAYS):
        until = NOW if i == 6 else 1440
        spans = make(i + 3, until)
        sums.append(sum(b - a for a, b in spans))
        rows += f'<div class="day"><span class="d">{d}</span>{band(spans, colour, until, 18)}<span class="v">{sums[-1] / 60:.1f} h</span></div>'
    return f'''<div class="card"><div class="line top0">{ic(icon, 20)}<span class="b grow">{title}</span><span class="s">{on} {time(sum(sums) / 7)} a day</span></div>
{rows}<div class="day"><span class="d"></span><div style="flex:1">{AXIS}</div><span class="v"></span></div></div>'''


top = state(True) + "<h1>Records</h1>"
BESTS = [row(ic("bar_chart"), "Busiest day", "Tuesday, 22 December", "<b>5,019</b>"), row(ic("timer"), "Busiest hour", "Tuesday, 22 December, 07:00", "<b>2,155</b>"),
         row(ic("route"), "Longest day of scrolling", "Tuesday, 22 December", "<b>49 m</b>")]
bests = '<div class="head">Bests</div>' + tiles(BESTS)
grey = ic("emoji_events", 24, "#8E918F")
before = top + '''<div class="card hero"><div class="ring" style="background:conic-gradient(#2E93A0 50%,#333537 0)"><span>50%</span></div><div class="grow"><div class="b" style="font-size:19px">5,019 of 10,000</div><div class="s">Next milestone: 10,000 touches</div></div></div>''' + bests + '<div class="head">Milestones</div>' + tiles([
    row(ic("emoji_events", 24, "#F7D038"), "1,000 touches", "Reached 22 December", ic("check_circle", 22, "#63C96F")), row(grey, "A 100-metre dash", "49 m of 100 m"), row(grey, "50,000 touches", "5,019 of 50,000")]) + dock(LATER, 3)

s, c = screen(9, NOW), charger(9, NOW)
longest = max((b[0] - a[1], a[1], b[0]) for a, b in zip([(0, 0)] + s, s))
switcher = '<div class="head">Through the day</div>' + '%s<div style="height:8px"></div>'
day = top + bests + switcher % group(["Day", "Week"], 0) + card("smartphone", "Screen", "Today", "On", "Off", ON, s) + card("battery_charging_full", "Charger", "Today", "On charger", "Off charger", CHARGE, c) + dock(LATER, 3)
# The page scrolled down, so both graphs are in the picture.
scrolled = state(True) + '<h1 class="small">Records</h1>' + switcher % group(["Day", "Week"], 1) + week("smartphone", "Screen", "On", ON, screen) + week("battery_charging_full", "Charger", "On", CHARGE, charger) + dock(LATER, 3)
low = state(True) + '<h1 class="small">Records</h1>' + switcher % group(["Day", "Week"], 0) + card("smartphone", "Screen", "Today", "On", "Off", ON, s) + card("battery_charging_full", "Charger", "Today", "On charger", "Off charger", CHARGE, c) + dock(LATER, 3)

EXTRA = DOCK + '''.top0{align-items:center;gap:10px}.band{position:relative;overflow:hidden;background:#474A4D;flex:1}.band::after{content:'';position:absolute;inset:0;border:1.5px solid #8E918F;border-radius:inherit}.band i{position:absolute;top:0;bottom:0}.band .later{background:#1E1F20;border-left:1.5px dashed #8E918F}
.hours{display:flex;justify-content:space-between;color:#A9ACAA;font-size:12px;margin-top:6px}.keys{display:grid;grid-template-columns:1fr 1fr;gap:12px;margin-top:14px}.key{display:flex;gap:10px}.key i{width:12px;height:12px;border-radius:4px;margin-top:4px}.key b{font-size:18px;font-weight:600}
.day{display:flex;align-items:center;gap:10px;margin-top:9px}.day .hours{margin-top:0}.d{width:32px;font-size:13px;color:#C4C7C5}.v{width:44px;text-align:right;font-size:13px;color:#E3E3E3}'''

if __name__ == "__main__":
    sheet("Records: only the bests, plus screen and charger", "All numbers are made up. Empty after the dashed line: still to come today.", [
        ("Before", "Next milestone, bests, milestones", before), ("After", "Bests, then the two graphs below", day),
        ("After, scrolled down: Day", "Midnight to midnight, one stripe per stretch", low), ("After, scrolled down: Week", "The last seven days under each other", scrolled)], "build/mock6.html", EXTRA)
