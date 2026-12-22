"""Draws Records with totals per day to year, graphs that scroll and can be read with a finger, the battery level, and
icons for the dock (docs/design/records-totals-mockup.png). All numbers are made up. Give the folder of the npm package
@material-design-icons/svg's round icons:

    python3 docs/design/mock_records.py <icons> && node docs/design/mock.js build/mock7.html docs/design/records-totals-mockup.png
"""
import random
import re
import sys

from mock import app, group, ic, sheet, tiles
from mock_dock import dock as old_dock, state
from mock_timeline import BESTS, EXTRA as TIMELINE, NOW, charger, clock, pieces, screen

CYAN, GREEN, YELLOW, TEAL = "#21B6C9", "#63C96F", "#F7D038", "#2E93A0"
GREY, LINE, SURFACE, OFF = "#C4C7C5", "#38393B", "#1E1F20", "#474747"
W = 340  # inside a card
DAY = 1440


def icon(name, size=24, color=GREY):
    svg = open(f"{sys.argv[1]}/{name}.svg").read()
    return f'<svg width="{size}" height="{size}" viewBox="0 0 24 24" fill="{color}" style="flex:none">' + "".join(re.findall(r"<(?:path|circle|rect)[^>]*>", svg)) + "</svg>"


def dock(name="insights"):
    names = ["home", "touch_app", "grid_view", None, "settings"]
    return '<div class="dock five">' + "".join(f'<div class="{"" if n else "on"}">{ic(n) if n else icon(name, 24, "#E3E3E3")}</div>' for n in names) + "</div>"


def text(x, y, t, anchor="middle", color="#A9ACAA", size=12, weight=400):
    return f'<text x="{x:.1f}" y="{y:.1f}" text-anchor="{anchor}" fill="{color}" font-size="{size}" font-weight="{weight}">{t}</text>'


def svg(h, body):
    return f'<svg width="{W}" height="{h}" viewBox="0 0 {W} {h}" style="display:block;font-family:Inter">{body}</svg>'


# --- Totals: a bar for each day, week, month or year ---

r = random.Random(4)
DAYS = [("9", 71, 4.1, 58), ("10", 84, 4.6, 66), ("11", 62, 3.7, 49), ("12", 118, 6.2, 81), ("13", 131, 6.9, 77), ("14", 79, 4.4, 61), ("15", 88, 4.9, 70), ("16", 75, 4.0, 55), ("17", 92, 5.1, 68),
        ("18", 83, 4.7, 63), ("19", 126, 6.4, 84), ("20", 140, 7.1, 79), ("21", 97, 5.2, 72), ("22", 80, 4.5, 63)]
MONTHS = [(m, d * 30 / 1000, t * 30, u * 30) for m, d, t, u in [("Jan", 74, 4.2, 58), ("Feb", 80, 4.5, 61), ("Mar", 77, 4.1, 60), ("Apr", 69, 3.8, 55), ("May", 72, 3.9, 57), ("Jun", 85, 4.6, 64), ("Jul", 103, 5.6, 71),
          ("Aug", 98, 5.3, 70), ("Sep", 81, 4.4, 62), ("Oct", 86, 4.7, 66), ("Nov", 91, 4.9, 68), ("Dec", 67, 3.6, 49)]]


def columns(rows, at, ticks, picked, axis=False, unit=""):
    top, h = ticks[-1], 74
    left, step = 0, (W - 34) / len(rows)
    out = "".join(f'<line x1="0" x2="{W - 34}" y1="{8 + h - t / top * h:.1f}" y2="{8 + h - t / top * h:.1f}" stroke="{LINE}"/>' + text(W, 12 + h - t / top * h, f"{t:,}{unit if t else ''}", "end") for t in ticks)
    for i, row in enumerate(rows):
        x, v = left + i * step + step / 2, row[at] / top * h
        b = min(16, step - 6)
        fill = TEAL if picked is None or picked == i else "#24535A"
        out += f'<path d="M{x - b / 2:.1f} {8 + h}v{-v + 4:.1f}q0 -4 4 -4h{b - 8:.1f}q4 0 4 4v{v - 4:.1f}z" fill="{fill}"/>'
        if axis:
            out += text(x, 8 + h + 18, row[0], color="#E3E3E3" if picked == i else "#A9ACAA", size=11 if len(rows) > 12 else 12)
    if picked is not None:
        x = left + picked * step + step / 2
        out += f'<line x1="{x:.1f}" x2="{x:.1f}" y1="0" y2="{8 + h}" stroke="#E3E3E3" stroke-width="1.5" stroke-dasharray="3 3"/>'
    return svg(8 + h + (24 if axis else 4), out)


def metric(ico, title, value, chart):
    return f'<div class="mh">{icon(ico, 20) if ico == "battery_std" else ic(ico, 20)}<span class="grow">{title}</span><b>{value}</b></div>{chart}'


PERIODS = ["Day", "Week", "Month", "Year", "All"]


def totals(on, when, rows, values, ticks, picked=None):
    parts = [("route", "Finger travel", 1), ("schedule", "Screen time", 2), ("lock", "Unlocks", 3)]
    body = "".join(metric(i, t, v, columns(rows, at, tk, picked, at == 3, ("", "&thinsp;km" if ticks[0][-1] < 10 else "&thinsp;m", "&thinsp;h", "")[at])) for (i, t, at), v, tk in zip(parts, values, ticks))
    return f'<div class="head">Totals</div><div class="five-group">{group(PERIODS, on)}</div><div class="card" style="margin-top:12px"><div class="when">{when}</div>{body}</div>'


# --- Through the day: minutes from today's midnight; yesterday is below zero ---

def two_days(make):
    return [(a - DAY, b - DAY) for a, b in make(8, DAY)] + make(9, NOW)


SCREEN, CHARGER = two_days(screen), two_days(charger)
within = lambda spans, m: any(a <= m < b for a, b in spans)
LEVEL, level = {}, 58.0
for m in range(-DAY, NOW + 1):
    level = min(100, level + .75) if within(CHARGER, m) else max(4, level - (.135 if within(SCREEN, m) else .02))
    LEVEL[m] = level


def hours(a, b, x):
    step = 60 if b - a <= 480 else 240
    return "".join(text(min(max(x(m), 8), W - 40), 13, clock(m % DAY)[:2]) for m in range(-(-a // step) * step, b + 1, step))


def track(kind, a, b, at=None):
    """One graph of the time from a to b. The capsule of each day is round at midnight."""
    wide = W - 34
    x = lambda m: (m - a) / (b - a) * wide
    if kind == "battery":
        h = 84
        y = lambda v: 6 + (1 - v / 100) * (h - 12)
        out = "".join(f'<line x1="0" x2="{wide}" y1="{y(t):.1f}" y2="{y(t):.1f}" stroke="{LINE}"/>' + text(W, y(t) + 4, f"{t}%", "end") for t in (0, 50, 100))
        pts = " ".join(f"{x(m):.1f},{y(LEVEL[m]):.1f}" for m in range(max(a, -DAY), min(b, NOW) + 1, 4))
        end = x(min(b, NOW))
        out += f'<polygon points="0,{y(0)} {pts} {end:.1f},{y(0)}" fill="{YELLOW}" opacity=".12"/><polyline points="{pts}" fill="none" stroke="{YELLOW}" stroke-width="2" stroke-linejoin="round"/>'
        if at is not None:
            out += f'<circle cx="{x(at):.1f}" cy="{y(LEVEL[at]):.1f}" r="5" fill="{YELLOW}" stroke="{SURFACE}" stroke-width="2"/>'
    else:
        h, spans, color = 44, SCREEN if kind == "screen" else CHARGER, CYAN if kind == "screen" else GREEN
        out = f'<clipPath id="v{kind}{a}"><rect width="{wide}" height="{h}"/></clipPath><g clip-path="url(#v{kind}{a})">'
        for d in (-DAY, 0):
            l, r_ = x(d) + (2 if d == 0 else 0), x(d + DAY) - (2 if d < 0 else 0)
            box = f'x="{l:.1f}" y="1" width="{r_ - l:.1f}" height="{h - 2}" rx="21"'
            out += f'<clipPath id="c{kind}{a}{d}"><rect {box}/></clipPath><g clip-path="url(#c{kind}{a}{d})"><rect x="{l:.1f}" y="0" width="{x(min(d + DAY, NOW)) - l:.1f}" height="{h}" fill="{OFF}"/>'
            out += "".join(f'<rect x="{x(p):.1f}" y="0" width="{max(1, x(q) - x(p)):.1f}" height="{h}" fill="{color}"/>' for p, q in spans if d <= p < d + DAY)
            out += f'</g><rect {box} fill="none" stroke="#8E918F" stroke-width="1.5"/>'
        out += "</g>"
    if at is not None:
        out += f'<line x1="{x(at):.1f}" x2="{x(at):.1f}" y1="0" y2="{h}" stroke="#FFFFFF" stroke-width="1.5" stroke-dasharray="3 3"/>'
    return svg(h, out)


def through(a, b, when, at=None, pill="", values=("On 5 h 12 min", "On 7 h 48 min", "Now 71%")):
    x = lambda m: (m - a) / (b - a) * (W - 34)
    ax = svg(18, hours(a, b, x))
    names = [("smartphone", "Screen", "screen"), ("battery_charging_full", "Charger", "charger"), ("battery_std", "Battery", "battery")]
    body = "".join(metric(i, t, v, track(k, a, b, at)) + (ax if k == "battery" else "") for (i, t, k), v in zip(names, values))
    return f'<div class="card" style="margin-top:12px;position:relative">{pill or f"""<div class="when">{when}</div>"""}{body}</div>'


def on_time(spans, a, b):
    m = sum(max(0, min(q, b) - max(p, a)) for p, q in spans)
    return f"On {int(m) // 60} h {int(m) % 60:02d} min"


def sums(a, b, at=None):
    last = f"{LEVEL[min(b, NOW)]:.0f}%"
    return on_time(SCREEN, a, b), on_time(CHARGER, a, b), last


TOP = state(True) + '<h1 class="small">Records</h1>'
SWITCH = '<div class="head">Through the day</div>' + group(["Overview", "Detailed"], 1) + '<div style="height:8px"></div>' + group(["Day", "Week"], 0)
first = state(True) + "<h1>Records</h1>" + '<div class="head">Bests</div>' + tiles(BESTS) + totals(0, "9 to 22 December", DAYS, ("1.33 km", "71 h 48 min", "946"), ([0, 75, 150], [0, 4, 8], [0, 50, 100])) + dock()
AT = 5
held = TOP + totals(2, '<span class="pill"><b>June 2026</b></span>', MONTHS, ("2.55 km", "138 h", "1,920"), ([0, 2, 4], [0, 100, 200], [0, 1500, 3000]), AT) + dock()


def total(icon_, value, title, sub):
    return f'<div class="row">{ic(icon_)}<div class="grow"><div class="b">{title}</div><div class="s">{sub}</div></div><b style="font-size:22px">{value}</b></div>'


everything = TOP + '<div class="head">Totals</div><div class="five-group">' + group(PERIODS, 4) + '</div><div style="height:12px"></div>' + tiles([
    total("route", "29.5 km", "Finger travel", "Since 4 January 2026 · 83 m a day"), total("schedule", "1,612 h", "Screen time", "Since 1 January 2026 · 4 h 32 min a day"),
    total("lock", "22,230", "Unlocks", "Since 1 January 2026 · 62 a day")]) + SWITCH + through(0, DAY, "Today", values=sums(0, DAY)) + dock()
back = TOP + SWITCH + through(-720, 720, "Mon 21 Dec, 12:00 to Tue 22 Dec, 12:00", values=sums(-720, 720)) + dock()
A, B = 1020, 1380
at = next(int((p + q) / 2) for p, q in SCREEN if p > 1100 and q - p > 14)
pill = f'<div class="pill big">{app("Chrome", 28)}<div><b>{clock(at)} · Chrome</b><span>Tuesday, 22 December</span></div></div>'
finger = f'<div class="finger" style="left:{12 + 18 + (at - A) / (B - A) * (W - 34) - 22:.0f}px;top:610px"></div>'
scrub = TOP + SWITCH + through(A, B, "", at, pill, ("On", "On charger" if within(CHARGER, at) else "Off charger", f"{LEVEL[at]:.0f}%")) + finger + dock()


def band(spans, on="#FFFFFF"):
    out = "".join(f'<i style="left:{x:.1f}px;width:{w:.1f}px;background:{on if o else OFF};border-radius:4px"></i>' for x, w, o in pieces(spans, NOW, 372, 2))
    return f'<div class="band" style="height:40px;border-radius:18px;overflow:hidden;background:#2A2A2A">{out}</div>'


def level_bars():
    out = ""
    for h in range(24):
        m = h * 60 + 30
        v = LEVEL.get(m)
        out += f'<i style="height:{(v or 3) * .72:.0f}px;background:{"#2A2A2A" if v is None else "#FFFFFF"}"></i>'
    return f'<div class="lv">{out}</div>'


def num(m):
    return f'<div class="num">{int(m) // 60}<small>h</small> {int(m) % 60:02d}<small>min</small></div>'


AXIS = '<div class="hours">' + "".join(f"<span>{h}</span>" for h in ["00", "06", "12", "18", "24"]) + "</div>"
mins = lambda spans: sum(b - a for a, b in spans if a >= 0)
overview = TOP + group(["Overview", "Detailed"], 0) + '<div style="height:8px"></div>' + group(["Day", "Week"], 0) + "".join(
    f'<div class="sec">{t}</div><div class="pad">{n}{g}{AXIS}</div>' for t, n, g in [
        ("Screen", num(mins(SCREEN)), band([s for s in SCREEN if s[0] >= 0])), ("Charger", num(mins(CHARGER)), band([s for s in CHARGER if s[0] >= 0])),
        ("Battery", f'<div class="num">{LEVEL[NOW]:.0f}<small>% now</small></div>', level_bars())]) + dock()

EXTRA = TIMELINE + '''.five-group .group div{font-size:14px;gap:3px}.five-group .group svg{width:15px}
.when{font-size:14px;color:#C4C7C5;text-align:center;margin:-2px 0 6px}.mh{display:flex;align-items:center;gap:10px;font-size:15px;margin:12px 0 8px}.mh b{font-weight:600}
.pill{display:inline-flex;gap:10px;align-items:center;background:#474747;color:#FFF;border-radius:20px;padding:5px 14px}.pill.big{display:flex;width:max-content;margin:-4px auto 4px;padding:7px 18px 7px 9px;border-radius:26px;font-size:15px}.pill.big span{display:block;font-size:12px;color:#C4C7C5}
.finger{position:absolute;width:44px;height:44px;border-radius:22px;background:#FFFFFF55;border:2px solid #FFFFFF99}
.lv{display:flex;gap:2px;align-items:flex-end;height:74px;border-bottom:1px solid #38393B}.lv i{flex:1;border-radius:4px 4px 0 0}
.icons{grid-column:1/4;display:flex;gap:48px}.icons>div{width:412px}.icons .bg{position:relative;height:112px;background:#121212;border-radius:28px;margin-top:12px}.icons .dock{bottom:24px}'''

if __name__ == "__main__":
    import mock
    choices = [("Now", "The trophy", old_dock(["home", "touch_app", "grid_view", "emoji_events", "settings"], 3)), ("A  Insights", "Used in the pictures above", dock("insights")), ("B  Bar chart", "Plainer; Busiest day has it too", dock("bar_chart"))]
    mock.SCRIPT = '<div class="icons">' + "".join(f'<div><div class="cap">{t}</div><div class="sub" style="margin:4px 0 0">{s}</div><div class="bg">{d}</div></div>' for t, s, d in choices) + "</div>" + mock.SCRIPT
    sheet("Records: totals, graphs you can scroll and read, battery", "All numbers are made up.", [
        ("1  Totals", "A bar per day. Drag sideways for earlier days", first), ("2  Hold and slide", "Reads one month in all three graphs", held),
        ("3  All time", "Sums and averages. Below it: today's graphs", everything), ("4  Dragged back", "Through midnight into yesterday", back),
        ("5  Hold and slide", "Time, app and battery. Pinched to 6 hours", scrub), ("6  Overview", "The other style, with the battery too", overview)], "build/mock7.html", EXTRA)
