"""Draws the owner's additions to the 1.0 mockup (docs/design/pulse-1.0-additions-mockup.png). All numbers are made up.

    python3 docs/design/mock_additions.py && node docs/design/mock.js build/mock2.html docs/design/pulse-1.0-additions-mockup.png
"""
from mock import CHEVRON, HOURS, app, dock, group, heat, ic, row, sheet, switch, tiles

heatmap = heat.replace('data-heat="all"', 'data-heat="keys"')
a = heatmap.index('<div class="kb">')
heatmap = heatmap[:a] + heatmap[heatmap.index("</div>", a) + 6:]
heatmap = heatmap.replace('Upright' + ic("expand_more", 18) + '</div></div>', 'Upright' + ic("expand_more", 18) + f'</div></div>')

# Letter counts in roughly English proportions, 9,340 in all with the other keys.
FREQ = dict(zip("etaoinshrdlcumwfgypbvkjxqz", [12.7, 9.1, 8.2, 7.5, 7, 6.7, 6.3, 6.1, 6, 4.3, 4, 2.8, 2.8, 2.4, 2.4, 2.2, 2, 2, 1.9, 1.5, 1, .8, .2, .2, .1, .1]))
COUNT = {k: round(v * 71) for k, v in FREQ.items()}


def key(c):
    level = (COUNT[c] / COUNT["e"]) ** 0.6
    # one hue, dark to light: how much, not which
    rgb = [round(a + (b - a) * level) for a, b in zip((0x24, 0x33, 0x38), (0x5C, 0xD3, 0xE0))]
    ink = "#0E0E0E" if level > .55 else "#E3E3E3"
    return f'<div style="background:rgb({rgb[0]},{rgb[1]},{rgb[2]});color:{ink}"><b>{c.upper()}</b><i>{COUNT[c]}</i></div>'


board = '<div class="board">' + "".join('<div>' + "".join(key(c) for c in r) + "</div>" for r in ("qwertyuiop", "asdfghjkl", "zxcvbnm")) + "</div>"
letters = sum(COUNT.values())
top5 = sorted(COUNT, key=COUNT.get, reverse=True)[:4]
keyboard = f'''<div class="bar">{ic("arrow_back")}</div><h1 style="margin-top:4px">Keyboard</h1>{group(["Day", "Week", "Month", "All"], 1)}
<div class="card hero" style="margin-top:12px"><div class="grow"><div class="big">{letters:,}</div><div class="s">letters pressed this week</div></div></div>
<div class="card">{board}</div><div class="head">Most pressed</div>''' + tiles([
    row(f'<div class="letter">{c.upper()}</div>', f'<div class="meter" style="margin:0"><i style="width:{COUNT[c] / COUNT["e"] * 100:.0f}%"></i></div>', "", f"<b>{COUNT[c]:,}</b>") for c in top5]) + f'''
<div class="info">{ic("info", 20)}<span>Only how often each letter was pressed, for a whole day. Never the order, the words or the app, and nothing in password boxes.</span></div>'''

explain = f'''<div class="bar">{ic("arrow_back")}</div><h1 style="margin-top:4px;margin-bottom:10px">How Pulse counts</h1>
<div class="lead">Pulse adds up touches. It can tell you pressed E 902 times this week, but not what you wrote.</div>
<div class="head">What it counts</div>''' + tiles([
    row(ic("touch_app"), "Taps, swipes and where they land", "Added up per small square of the screen, app and hour"),
    row(ic("text_fields"), "Keyboard taps and letters", "How often each letter was pressed, added up per day"),
    row(ic("schedule"), "Time in each app", "And how often you open it and unlock the phone")]) + '<div class="head">What it never keeps</div>' + tiles([
    row(ic("block"), "The order or time of a tap", "The smallest step is one hour"),
    row(ic("block"), "Words, messages or pictures", "The screen itself is never recorded"),
    row(ic("block"), "The lock screen and password boxes", "Not even counted")]) + '<div class="head">Where it stays</div>' + tiles([
    row(ic("shield"), "On this phone", "Unless you turn on backup: then also in your own Google sign-in’s private space")]) + '<div class="cta">Got it</div>'


def hour_row(h, touches, share, minutes, name):
    return f'<div class="hr"><span>{h}</span><b>{touches}</b><span>{share}</span><span>{minutes} min</span>{app(name, 24)}</div>'


rows = [("21:00", 561, "374 / 187", 42, "Instagram"), ("20:00", 498, "331 / 167", 38, "YouTube"), ("19:00", 402, "268 / 134", 24, "Chrome"), ("18:00", 356, "237 / 119", 19, "WhatsApp"),
        ("17:00", 301, "200 / 101", 16, "Reddit"), ("16:00", 224, "149 / 75", 11, "Chrome"), ("15:00", 166, "110 / 56", 9, "WhatsApp"), ("14:00", 180, "120 / 60", 12, "Maps")]
days = ["Wed", "Thu", "Fri", "Sat", "Sun", "Mon", "Tue"]
scale = [1, .9, 1.1, 1.3, 1.25, .95, 1]
grid = '<div class="hours">'
for d, (name, k) in enumerate(zip(days, scale)):
    grid += f"<span>{name}</span>"
    for h, v in enumerate(HOURS):
        level = min(1, v * k * (1 + .35 * ((h * 7 + d * 5) % 5 - 2) / 2) / 640) ** .7
        rgb = [round(a + (b - a) * level) for a, b in zip((0x2A, 0x2C, 0x2E), (0x5C, 0xD3, 0xE0))]
        grid += f'<i style="background:rgb({rgb[0]},{rgb[1]},{rgb[2]})"></i>'
grid += '<span></span>' + "".join(f'<em style="grid-column:span 6">{t}</em>' for t in ("00", "06", "12", "18")) + "</div>"
report = f'''<div class="bar">{ic("arrow_back")}<div class="grow"></div>{ic("share")}</div><h1 style="margin-top:4px">Report</h1>
{group(["Hour", "Day", "Week", "Month"], 0)}
<div class="card" style="margin-top:12px"><div class="line"><span class="b">This week, hour by hour</span></div>{grid}</div>
<div class="head">Tuesday, 22 December</div><div class="tiles"><div class="tile"><div class="hr th"><span>Hour</span><span>Touches</span><span>Taps / swipes</span><span>Screen</span><span>Top</span></div></div>''' + "".join(f'<div class="tile">{hour_row(*r)}</div>' for r in rows) + f'''</div>
<div class="two" style="margin-top:12px"><div class="btn">{ic("description", 20, "#1B1B1B")}Save as CSV</div><div class="btn soft">{ic("picture_as_pdf", 20, "#E3E3E3")}Save as PDF</div></div>'''

backup = f'''<div class="bar">{ic("arrow_back")}</div><h1 style="margin-top:4px">Backup</h1>
<div class="card hero"><div class="face">S</div><div class="grow"><div class="b">Signed in with Google</div><div class="s">Only you can read your backup</div></div><span class="link">Sign out</span></div>
<div class="card"><div class="b" style="font-size:19px;font-weight:600">Backup</div><div class="s" style="margin:4px 0 14px">Last backup: today, 18:02 · up to date</div>
<div class="two" style="margin:0"><div class="btn">Back up now</div><div class="btn soft">Restore…</div></div></div>
<div class="head">Automatic</div>''' + tiles([
    row(ic("backup"), "Back up by itself", "Every day, and when you open Pulse", switch()), row(ic("wifi"), "Only on Wi-Fi", "", switch()),
    row(ic("text_fields"), "Include letter counts", "Off: they stay on this phone", switch(False))]) + '<div class="head">Storage</div>' + tiles([
    row(ic("storage"), "On this phone", "Counts since 22 December", "<b>1.4 MB</b>"), row(ic("cloud"), "In your backup", "Estimated", "<b>0.6 MB</b>")])

settings = f'''<div class="bar">{ic("arrow_back")}</div><h1 style="margin-top:4px;margin-bottom:0">Settings</h1><div class="head">Counting</div>''' + tiles([
    row(ic("touch_app"), "Count touches", "On since 09:12 today", switch()), row(ic("link"), "Precise, through Shevery", "Connected · exact places in every app", CHEVRON),
    row(ic("text_fields"), "Count letters", "How often, never in which order", switch())]) + '<div class="head">Privacy</div>' + tiles([
    row(ic("help_outline"), "How Pulse counts", "What is kept and what never is", CHEVRON), row(ic("visibility_off"), "Apps not counted", "2 apps", CHEVRON),
    row(ic("delete"), "Delete counts", "A day, an app or everything", CHEVRON)]) + '<div class="head">App</div>' + tiles([
    row(ic("backup"), "Backup", "Last backup today, 18:02", CHEVRON), row(ic("system_update"), "Updates", "Version 1.0.0 · up to date", CHEVRON),
    row(ic("palette"), "Theme", "Dark", CHEVRON), row(ic("info"), "About Pulse", "", CHEVRON)])

EXTRA = '''.board{display:flex;flex-direction:column;gap:5px}.board>div{display:flex;gap:4px;justify-content:center}.board>div>div{width:31px;height:46px;border-radius:7px;display:flex;flex-direction:column;align-items:center;justify-content:center;gap:2px}.board b{font-size:14px}.board i{font-style:normal;font-size:10px}
.letter{width:28px;font-weight:600;font-size:18px;text-align:center}.info{display:flex;gap:12px;color:#C4C7C5;font-size:14px;line-height:1.45;padding:14px 16px}
.lead{font-size:17px;line-height:1.45;margin:0 12px 4px}.cta,.btn{background:#E3E3E3;color:#1B1B1B;border-radius:26px;height:48px;display:flex;align-items:center;justify-content:center;gap:8px;font-weight:600;font-size:15px}.cta{margin-top:14px}.btn{flex:1}.btn.soft{background:#474747;color:#E3E3E3}
.hours{display:grid;grid-template-columns:36px repeat(24,1fr);gap:2px;align-items:center;font-size:12px;color:#C4C7C5}.hours i{height:18px;border-radius:3px}.hours em{font-style:normal;color:#8E918F}
.hr{display:grid;grid-template-columns:62px 66px 1fr 62px 28px;align-items:center;padding:8px 16px;font-size:14px;color:#C4C7C5}.hr b{color:#E3E3E3;font-size:15px}.th{font-size:12px;color:#8E918F}
.face{width:48px;height:48px;border-radius:24px;background:#474747;display:grid;place-items:center;font-size:20px;font-weight:600}.link{font-size:14px;font-weight:600}'''

sheet("Pulse 1.0: your additions", "All numbers are made up. Updates looks and works as in your other apps, so it isn't drawn.", [
    ("2  Heatmap, changed", "Keyboard taps are now part of it", heatmap), ("7  Keyboard, new", "Which letters, never in which order", keyboard),
    ("8  How Pulse counts, new", "Shown once at the start, then in Settings", explain), ("9  Report, new", "By the hour, to keep or share", report),
    ("10  Backup, new", "Google sign-in, as in your other apps", backup), ("6  Settings, changed", "Letters, explainer, backup and updates", settings)], "build/mock2.html", EXTRA)
