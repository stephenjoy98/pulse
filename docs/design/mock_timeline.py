"""Draws Records with only the bests, and the screen and charger timelines (docs/design/screen-and-charger-mockup.png).
All numbers are made up.

    python3 docs/design/mock_timeline.py && node docs/design/mock.js build/mock6.html docs/design/screen-and-charger-mockup.png
"""
import random

from mock import group, ic, row, sheet, tiles
from mock_dock import EXTRA as DOCK, LATER, dock, state

ON, OFF = "#FFFFFF", "#474747"  # the theme's primary colour, and a grey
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


def pieces(spans, until, width, gap):
    """The day as (x, width, on) in dp with gaps, as in the Pixel's battery settings. Stretches too short to be seen join their neighbours."""
    xs = []
    for a, b in spans:
        a, b = a * width / 1440, b * width / 1440
        b = max(b, a + 1.5 + gap)
        if xs and a - xs[-1][1] < 1.5 + gap:
            xs[-1][1] = b
        else:
            xs.append([0 if a < 6 else a, b])
    end, at, out = until * width / 1440, 0, []
    for a, b in xs:
        if a > at:
            out.append([at, a, False])
        out.append([a, min(b, end), True])
        at = min(b, end)
    if end - at > 3:
        out.append([at, end, False])
    return [(a + (gap / 2 if a > 0 else 0), b - a - (gap / 2 if a > 0 else 0) - (gap / 2 if b < width else 0), on) for a, b, on in out]


def band(spans, until=1440, thick=40, width=372, end=18):
    out, gap = "", 2 if thick > 20 else 1
    parts = [(x, w, ON if on else OFF) for x, w, on in pieces(spans, until, width, gap)]
    if until < 1440:
        x = until * width / 1440 + 1
        parts.append((x, width - x, "#2A2A2A"))
    for i, (x, w, c) in enumerate(parts):
        inner = min(4 if thick > 20 else 2, w / 2)
        l, r = end if i == 0 else inner, end if i == len(parts) - 1 else inner
        out += f'<i style="left:{x:.1f}px;width:{w:.1f}px;background:{c};border-radius:{l}px {r}px {r}px {l}px"></i>'
    dot = '<u></u>' if until < 1440 and thick > 20 else ""
    return f'<div class="band" style="height:{thick}px;width:{width}px">{out}{dot}</div>'


AXIS = '<div class="hours">' + "".join(f"<span>{h}</span>" for h in ["00", "06", "12", "18", "24"]) + "</div>"


def big(m):
    return f'<div class="num">{int(m) // 60}<small>h</small> {int(m) % 60:02d}<small>min</small></div>'


def graph(title, what, spans, off):
    total = sum(b - a for a, b in spans)
    return f'''<div class="sec">{title}</div><div class="pad">{big(total)}{band(spans, NOW)}{AXIS}<div class="say">{what} today • {off} {time(NOW - total)}</div></div>'''


def week(title, what, make):
    rows, sums = "", []
    for i, d in enumerate(DAYS):
        until = NOW if i == 6 else 1440
        spans = make(i + 3, until)
        sums.append(sum(b - a for a, b in spans))
        rows += f'<div class="day"><span class="d">{d}</span>{band(spans, until, 20, 284, 9)}<span class="v">{sums[-1] / 60:.1f} h</span></div>'
    return f'''<div class="sec">{title}</div><div class="pad">{big(sum(sums) / 7)}<div class="say" style="margin:0 4px 12px">{what} per day, on average</div>
{rows}<div class="day" style="margin-top:4px"><span class="d"></span><div style="width:284px">{AXIS}</div></div></div>'''


top = state(True) + "<h1>Records</h1>"
BESTS = [row(ic("bar_chart"), "Busiest day", "Tuesday, 22 December", "<b>5,019</b>"), row(ic("timer"), "Busiest hour", "Tuesday, 22 December, 07:00", "<b>2,155</b>"),
         row(ic("route"), "Longest day of scrolling", "Tuesday, 22 December", "<b>49 m</b>")]
bests = '<div class="head">Bests</div>' + tiles(BESTS)
grey = ic("emoji_events", 24, "#8E918F")
before = top + '''<div class="card hero"><div class="ring" style="background:conic-gradient(#2E93A0 50%,#333537 0)"><span>50%</span></div><div class="grow"><div class="b" style="font-size:19px">5,019 of 10,000</div><div class="s">Next milestone: 10,000 touches</div></div></div>''' + bests + '<div class="head">Milestones</div>' + tiles([
    row(ic("emoji_events", 24, "#F7D038"), "1,000 touches", "Reached 22 December", ic("check_circle", 22, "#63C96F")), row(grey, "A 100-metre dash", "49 m of 100 m"), row(grey, "50,000 touches", "5,019 of 50,000")]) + dock(LATER, 3)

s, c = screen(9, NOW), charger(9, NOW)
longest = max((b[0] - a[1], a[1], b[0]) for a, b in zip([(0, 0)] + s, s))
through = '<div style="height:20px"></div>%s'
both = graph("Screen", "On", s, "off") + graph("Charger", "On charger", c, "off charger")
day = top + bests + through % group(["Day", "Week"], 0) + both + dock(LATER, 3)
# The page scrolled down, so both graphs are in the picture.
small = state(True) + '<h1 class="small">Records</h1>'
low = small + group(["Day", "Week"], 0) + both + dock(LATER, 3)
scrolled = small + group(["Day", "Week"], 1) + week("Screen", "On", screen) + week("Charger", "On charger", charger) + dock(LATER, 3)

EXTRA = DOCK + '''.band{position:relative}.band i{position:absolute;top:0;bottom:0}.band u{position:absolute;right:8px;top:50%;width:4px;height:4px;margin-top:-2px;border-radius:2px;background:#fff}
.sec{font-size:15px;font-weight:600;margin:24px 12px 2px}.pad{padding:0 8px}.num{font-size:52px;font-weight:500;line-height:1.15;margin:0 4px 8px;letter-spacing:-1px}.num small{font-size:16px;letter-spacing:0;margin:0 6px 0 3px}
.hours{display:flex;justify-content:space-between;color:#A9ACAA;font-size:12px;margin:6px 4px 0}.say{font-size:15px;color:#E3E3E3;margin:8px 4px 0}
.day{display:flex;align-items:center;gap:8px;margin-top:6px}.day .hours{margin:0}.d{width:32px;font-size:13px;color:#C4C7C5}.v{width:40px;text-align:right;font-size:13px;color:#E3E3E3}'''

if __name__ == "__main__":
    sheet("Records: only the bests, plus screen and charger", "In the style of the Pixel's battery settings. All numbers are made up. White: on. The darkest part, with the dot: still to come today.", [
        ("Before", "Next milestone, bests, milestones", before), ("After", "Bests, then the two graphs below", day),
        ("After, scrolled down: Day", "Midnight to midnight, one piece per stretch", low), ("After, scrolled down: Week", "The last seven days under each other", scrolled)], "build/mock6.html", EXTRA)
