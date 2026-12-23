"""Draws scrolling in Overview, the calendar, the month view and the keyboard in Heatmap
(docs/design/calendar-and-keyboard-mockup.png). All numbers are made up. Icons as in mock_records.py:

    python3 docs/design/mock_calendar.py <icons> && node docs/design/mock.js build/mock9.html docs/design/calendar-and-keyboard-mockup.png
"""
import random

import mock
import mock_colours as c
import mock_records as m
from mock import group, ic, sheet
from mock_timeline import charger, screen

r = random.Random(11)
MODES = ["Day", "Week", "Month"]
DOCK = lambda on: m.old_dock(["home", "touch_app", "grid_view", "insights", "settings"], on)
DARK = "#0E0E0E"


def when(text, arrow=True):
    """What's shown; opens the calendar."""
    return f'<div class="wh"><span>{ic("calendar_month", 18, "#E3E3E3") if arrow else ""}{text}{ic("expand_more", 18, "#E3E3E3")}</span></div>'


def switches(style, mode):
    return group(["Overview", "Detailed"], style) + '<div style="height:8px"></div>' + group(MODES, mode)


# --- 1: Overview, dragged to yesterday; today comes in from the right ---

def band(spans, color, until=1440):
    out = "".join(f'<i style="left:{x:.1f}px;width:{w:.1f}px;background:{color if o else m.OFF};border-radius:4px"></i>' for x, w, o in m.pieces(spans, until, 372, 2))
    return f'<div class="band" style="height:40px;border-radius:18px;overflow:hidden;background:#2A2A2A">{out}</div>'


def levels(day):
    bars = "".join(f'<i style="height:{m.LEVEL[day * 1440 + h * 60 + 30] * .72:.0f}px;background:linear-gradient(0deg,{c.UP([f"{k} {at * .72:.0f}px" for k, at in c.BATTERY])})"></i>' for h in range(24))
    return f'<div class="lv">{bars}</div>'


yesterday = lambda spans: [(a + 1440, b + 1440) for a, b in spans if a < 0]
total = lambda spans: sum(b - a for a, b in spans)
s, p = yesterday(m.SCREEN), yesterday(m.CHARGER)
used = round(m.LEVEL[-1440] + 58 - m.LEVEL[-1])
overview = m.TOP + switches(0, 0) + when("Mon 21 Dec") + "".join(f'<div class="sec">{t}</div><div class="pad">{n}{g}{m.AXIS}</div>' for t, n, g in [
    ("Screen", m.num(total(s)), band(s, c.SCREEN)), ("Charger", m.num(total(p)), band(p, c.CHARGER)), ("Battery", f'<div class="num">{used}<small>% used</small></div>', levels(-1))]) + DOCK(3)


# --- 2: the calendar ---

def calendar(mode):
    """December 2026: a day, a week or a month to pick. Days from before Pulse and still to come are faint."""
    head = lambda t: f'<div class="ch">{ic("chevron_left", 24)}<b>{t}</b>{ic("chevron_right", 24, "#6B6E70")}</div>'
    if mode == 2:
        names = ["Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"]
        body = head("2026") + '<div class="mo">' + "".join(f'<span class="{"on" if n == "Dec" else ""}">{n}</span>' for n in names) + "</div>"
    else:
        cells = "".join(f"<em>{d}</em>" for d in "MTWTFSS") + "<span></span>"
        for d in range(1, 32):
            week = mode == 1 and 14 <= d <= 20
            cls = "on" if mode == 0 and d == 21 else "wk" + (" a" if d == 14 else " z" if d == 20 else "") if week else "no" if d > 22 else "now" if d == 22 else ""
            cells += f'<span class="{cls}">{d}</span>'
        body = head("December 2026") + f'<div class="cal">{cells}</div>'
    return f'<div class="group3">{group(MODES, mode)}</div>{body}<div class="cb"><b>{["Today", "This week", "This month"][mode]}</b></div>'


picker = overview.replace(DOCK(3), "") + f'<div class="dim"></div><div class="up"><div class="hd"></div>{calendar(0)}</div>'


# --- 3 and 4: a month ---

DAYS = [(screen(d + 20, m.DAY if d < 22 else m.NOW), charger(d + 20, m.DAY if d < 22 else m.NOW)) for d in range(1, 23)]
LEVELS = [max(18, min(92, 54 + r.gauss(0, 16))) for _ in range(22)]
DAYS_AXIS = '<div class="hours">' + "".join(f"<span>{d}</span>" for d in (1, 8, 15, 22, 31)) + "</div>"


def month_bars(values, color, high=c.HIGHEST):
    top = max(values)
    return '<div class="mb">' + "".join(f'<i style="height:{(values[d] / top * 72 if d < len(values) else 3):.0f}px;background:{(high if values[d] == top else color) if d < len(values) else "#2A2A2A"}"></i>' for d in range(31)) + "</div>"


mean = lambda i: sum(total(d[i]) for d in DAYS[:-1]) / 21
month = m.TOP + switches(0, 2) + when("December 2026") + "".join(f'<div class="sec">{t}</div><div class="pad">{n}<div class="per">{w}</div>{g}{DAYS_AXIS}</div>' for t, n, w, g in [
    ("Screen", m.num(mean(0)), "On per day, on average", month_bars([total(d[0]) for d in DAYS], c.SCREEN)), ("Charger", m.num(mean(1)), "On charger per day, on average", month_bars([total(d[1]) for d in DAYS], c.CHARGER)),
    ("Battery", f'<div class="num">{sum(LEVELS) / 22:.0f}<small>%</small></div>', "Used per day, on average", month_bars(LEVELS, c.CHARGER))]) + DOCK(3)


def columns(i, color):
    """A capsule for each day, midnight at the top."""
    wide, h = m.W - 34, 118
    step = wide / 31
    out = ""
    for n, t in enumerate(("00", "12", "24")):
        out += m.text(m.W, 11 + n * (h - 13) / 2, t, "end")
    for d in range(31):
        x = d * step + 1
        box = f'x="{x:.1f}" y="1" width="{step - 2:.1f}" height="{h - 2}" rx="{(step - 2) / 2:.1f}"'
        if d < len(DAYS):
            until = m.DAY if d < 21 else m.NOW
            out += f'<clipPath id="m{i}{d}"><rect {box}/></clipPath><g clip-path="url(#m{i}{d})"><rect x="{x}" y="0" width="{step}" height="{until / 1440 * h:.1f}" fill="{m.OFF}"/>' + "".join(
                f'<rect x="{x:.1f}" y="{a / 1440 * h:.1f}" width="{step}" height="{max(1, (b - a) / 1440 * h):.1f}" fill="{color}"/>' for a, b in DAYS[d][i]) + "</g>"
        out += f'<rect {box} fill="none" stroke="{"#5A5D5B" if d < len(DAYS) else "#38393B"}"/>'
    return m.svg(h, out)


axis31 = m.svg(20, "".join(m.text((d - .5) * (m.W - 34) / 31, 15, str(d)) for d in (1, 8, 15, 22, 31)))
low = [(max(6, r.gauss(30, 12)), min(100, r.gauss(94, 6))) for _ in range(22)]
ranges = m.svg(84, "".join(f'<line x1="0" x2="{m.W - 34}" y1="{6 + (1 - t / 100) * 72}" y2="{6 + (1 - t / 100) * 72}" stroke="{m.LINE}"/>' + m.text(m.W, 10 + (1 - t / 100) * 72, f"{t}%", "end") for t in (0, 50, 100)) + c.DEFS + "".join(
    f'<rect x="{d * (m.W - 34) / 31 + 1.5:.1f}" y="{6 + (1 - b / 100) * 72:.1f}" width="{(m.W - 34) / 31 - 3:.1f}" height="{(b - a) / 100 * 72:.1f}" rx="3" fill="url(#le)"/>' for d, (a, b) in enumerate(low)))
hm = lambda v: f"On {int(v) // 60} h {int(v) % 60:02d} min a day"
month_detailed = m.TOP + switches(1, 2) + '<div class="card" style="margin-top:12px">' + when("December 2026") + m.metric("smartphone", "Screen", hm(mean(0)), columns(0, c.SCREEN)) + m.metric(
    "battery_charging_full", "Charger", hm(mean(1)), columns(1, c.CHARGER)) + m.metric("battery_std", "Battery", "Lowest to highest", ranges) + axis31 + "</div>" + DOCK(3)


# --- 5 and 6: the keyboard in Heatmap, in two colourings ---

LETTERS = dict(q=1, w=52, e=292, r=174, t=214, y=45, u=74, i=150, o=205, p=73, a=236, s=166, d=110, f=48, g=66, h=153, j=9, k=32, l=107, z=9, x=13, c=100, v=15, b=58, n=135, m=57)
BLUE_RED = [c.BAR, c.HIGHEST]


def at(colours, v):
    x = v * (len(colours) - 1)
    i = min(int(x), len(colours) - 2)
    a, b = c.rgb(colours[i]), c.rgb(colours[i + 1])
    return [round(p + (q - p) * (x - i)) for p, q in zip(a[:3], b[:3])]


def keyboard(colours):
    of = lambda n: at(colours, (n / 292) ** .7)
    css = lambda k: "rgb(%d,%d,%d)" % tuple(k)
    lum = lambda k: sum(w * ((v / 255) ** 2.2) for w, v in zip((.21, .72, .07), k))
    key = lambda l: f'<div style="background:{css(of(LETTERS[l]))};color:{DARK if lum(of(LETTERS[l])) > .18 else "#F2F2F2"}"><b>{l.upper()}</b>{LETTERS[l]}</div>'
    board = "".join(f'<div class="kr" style="padding:0 {(10 - len(w)) * 17.5:.0f}px">{"".join(map(key, w))}</div>' for w in ("qwertyuiop", "asdfghjkl", "zxcvbnm"))
    top = sorted(LETTERS, key=LETTERS.get, reverse=True)[:6]
    rows = m.tiles([f'<div class="row" style="padding:11px 18px"><b style="width:18px">{l.upper()}</b><div class="grow kbar"><i style="width:{LETTERS[l] / 292 * 100:.0f}%;background:{css(of(LETTERS[l]))}"></i></div><b>{LETTERS[l]}</b></div>' for l in top])
    return f'<h1 class="small">Heatmap</h1>{group(["Screen", "Keyboard"], 1)}<div class="chips" style="margin-top:12px"><div class="chip">This week{ic("expand_more", 18)}</div></div><div class="card"><div class="line" style="margin-bottom:12px"><span style="font-size:22px;font-weight:600">2,594</span><span class="s" style="align-self:center">letters pressed this week</span></div>{board}<div class="ramp" style="margin:14px 0 0"><span>Few</span><i style="background:linear-gradient(90deg,{c.UP(colours)})"></i><span>Many</span></div></div><div class="head">Most pressed</div>{rows}' + DOCK(1)


EXTRA = m.EXTRA + '''
.wh{text-align:center;margin:14px 0 0}.card .wh{margin:0 0 4px}.wh span{display:inline-flex;align-items:center;gap:8px;background:#333537;border-radius:18px;padding:7px 14px;font-size:15px;font-weight:500}
.sec{margin-top:12px!important}.per{font-size:15px;margin:2px 4px 10px}.mb{display:flex;gap:3px;align-items:flex-end;height:72px}.mb i{flex:1;border-radius:3px 3px 0 0}
.dim{position:absolute;inset:0;background:#0009}.up{position:absolute;left:0;right:0;bottom:0;background:#1E1F20;border-radius:28px 28px 0 0;padding:12px 16px 26px}.hd{width:32px;height:4px;border-radius:2px;background:#8E918F;margin:0 auto 18px}
.ch{display:flex;align-items:center;justify-content:space-between;padding:18px 8px 10px;font-size:18px}.ch b{font-weight:600}.cal{display:grid;grid-template-columns:repeat(7,1fr);row-gap:4px;text-align:center;font-size:16px}.cal em{font-style:normal;color:#A9ACAA;font-size:13px;padding:6px 0}.cal span{height:42px;display:grid;place-items:center}
.cal .on,.mo .on{background:#E3E3E3;color:#1B1B1B;font-weight:600}.cal .on{width:42px;border-radius:21px;margin:0 auto}.cal .now{width:42px;border-radius:21px;margin:0 auto;border:1.5px solid #C4C7C5}.cal .no{color:#5F6264}.cal .wk{background:#E3E3E3;color:#1B1B1B;font-weight:600}.cal .a{border-radius:21px 0 0 21px}.cal .z{border-radius:0 21px 21px 0}
.mo{display:grid;grid-template-columns:repeat(3,1fr);gap:8px;font-size:16px;text-align:center}.mo span{height:52px;border-radius:26px;display:grid;place-items:center}.cb{padding:16px 10px 0;font-size:15px}.cb b{font-weight:600}
.cards{grid-column:1/4;display:flex;gap:48px}.cards>div{width:412px}.cards .up{position:static;border-radius:28px;color:#E3E3E3;padding:18px 16px 22px}
.kr{display:flex;gap:4px;margin-bottom:5px}.kr div{flex:1;border-radius:8px;text-align:center;font-size:10px;padding:7px 0 6px}.kr b{display:block;font-size:15px;font-weight:600;margin-bottom:3px}.kbar{height:6px;background:#333537;border-radius:3px}.kbar i{display:block;height:6px;border-radius:3px}
'''

if __name__ == "__main__":
    names = [("The calendar for a day", "Today is outlined; days still to come are faint"), ("For a week", "Tap any day of it"), ("For a month", "Arrows go a year back or on")]
    mock.SCRIPT = '<div class="cards">' + "".join(f'<div><div class="cap">{t}</div><div class="sub">{s}</div><div class="up">{calendar(i)}</div></div>' for i, (t, s) in enumerate(names)) + "</div>" + mock.SCRIPT
    sheet("Pulse 0.10: scrolling, a calendar, months, and the keyboard in Heatmap", "All numbers are made up.", [
        ("1  Overview, dragged back", "All three graphs move a day at a time", overview), ("2  Tap the date", "A calendar opens, in both styles", picker),
        ("3  Overview, month", "A bar for each day, the highest in red", month), ("4  Detailed, month", "A capsule for each day, midnight at the top", month_detailed),
        ("5  Keyboard A: blue to red", "Your two graph colours, blended", keyboard(BLUE_RED)), ("6  Keyboard B: as it is now", "The heatmap's colours, in the bars too", keyboard(c.GRID))], "build/mock9.html", EXTRA)
