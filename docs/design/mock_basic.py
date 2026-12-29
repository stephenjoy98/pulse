"""Draws Basic mode, which counts after a restart until Shevery is back (docs/design/basic-mode-mockup.png). All numbers are made up.

    python3 docs/design/mock_basic.py && node docs/design/mock.js build/mock13.html docs/design/basic-mode-mockup.png
"""
import re

import mock
from mock import heat, ic, row, sheet, switch, tiles, today

GREEN, BLUE = "#38B000", "#4C9BFF"
mock.STATUS = mock.STATUS.replace("21:34", "08:34")
mock.SCRIPT = re.sub(r"const R=\[.*?\]\];", "const R=[[16,24,32,0],[70,20,120,255],[33,130,190,255],[80,190,90,255],[250,210,50,255],[215,30,30,255]];", mock.SCRIPT)


def dock(on):
    names = ["home", "touch_app", "grid_view", "insights", "settings"]
    return '<div class="dock five">' + "".join(f'<div class="{"on" if i == on else ""}">{ic(n, 24, "#E3E3E3" if i == on else "#C4C7C5")}</div>' for i, n in enumerate(names)) + "</div>"


def state(icon, dot):
    return f'<div class="actions state">{ic(icon)}<i style="background:{dot}"></i></div>'


EXACT, BASIC = state("link", GREEN), state("link_off", BLUE)
gear = f'<div class="actions">{ic("settings")}</div>'
cut = lambda page: page[:page.index('<div class="dock">')]
TODAY = cut(today)
small = TODAY.replace(gear, BASIC).replace("4,812", "214").replace("12% more than usual", "all in Basic mode").replace("3,214", "151").replace("1,486", "58").replace("112</b> long", "5</b> long")
small = small.replace("124 m", "–").replace("4 h 37 m", "19 min").replace("63</b>", "4</b>").replace("Busiest: 21:00", "Busiest: 08:00").replace('data-heat="all"', 'data-heat="basic"')
b, e = small.index('<div class="bars"'), small.index('<div class="head">Most touched')
small = small[:b] + mock.bars([0] * 7 + [61, 153] + [0] * 15, mock.HOURS_AXIS, 84, 8) + "</div>" + small[e:]
for old, new in [("1,106", "82"), ("962", "57"), ("744", "40"), ("52 min", "8 min"), ("1 h 8 min", "6 min"), ("41 min", "3 min")]:
    small = small.replace(old, new)


def up(title, text, *buttons):
    out = "".join(f'<div class="{c}">{t}</div>' for c, t in buttons)
    return f'<div class="dim"></div><div class="up"><span class="grip"></span><div class="t">{title}</div><div class="s" style="margin:6px 0 18px;font-size:15px">{text}</div>{out}</div>'


offer = TODAY.replace(gear, EXACT) + dock(0) + up(
    "Keep counting after a restart?", "When your phone restarts, nothing is counted until Shevery is connected again. Basic mode fills that gap by itself."
    + '<div class="pts">' + "".join(f'<div>{ic(i, 20)}<span>{t}</span></div>' for i, t in [
        ("touch_app", "Counts touches, with approximate places"), ("link", "Stops as soon as Shevery is connected"),
        ("accessibility_new", "Uses Android's accessibility access, which could read the screen. Pulse only looks at where the button you press is.")]) + "</div>",
    ("btn", "Turn on Basic mode"), ("txt", "Not now"))

after = small + dock(0)
sheet_basic = small + dock(0) + up(
    "Counting in Basic mode", "Shevery isn't connected since the restart. Touches are counted, but their places are approximate, and keys and finger travel aren't counted.<br><br>Connect to Wi-Fi so Shevery can use wireless debugging. Pulse then switches to exact counting by itself.",
    ("btn", "Open Shevery"))

HEAT = cut(heat).replace('data-heat="all"', 'data-heat="basic"').replace("This week", "Today")
a = HEAT.index('<div class="kb">')
HEAT = HEAT[:a] + HEAT[HEAT.index("</div>", a) + 6:]
HEAT = HEAT.replace('<div class="phoneheat">', '<div class="phoneheat" style="width:222px;height:480px">')
approx = row(ic("touch_app"), "Include approximate places", "214 touches from Basic mode", switch())
heatmap = BASIC + HEAT + f'<div style="height:10px"></div><div class="tiles one"><div class="tile">{approx}</div></div>' + dock(1)

counting = f'<div class="bar">{ic("arrow_back")}</div><h1 style="margin-top:14px">Counting</h1>' + tiles([
    row(ic("touch_app"), "Count touches", "On, in Basic mode until Shevery is back", switch()),
    row(ic("autorenew"), 'Basic mode <span class="new">NEW</span>', "Counts after a restart, until Shevery is connected. Places are approximate.", switch()),
    row(ic("schedule"), "Screen time and unlocks", "From Android's usage history"), row(ic("text_fields"), "Count keys", "How often, never in which order. Not in Basic mode.", switch())
]) + '<div class="head">If something is wrong</div>' + tiles([row(ic("content_copy"), "Copy report", "How the touch reader is doing, to paste in a message")]).replace('"tiles"', '"tiles one"')

steps = f'<div class="bar">{ic("arrow_back")}</div><h1 style="margin-top:14px">Set up Basic mode</h1><div class="s" style="margin:-6px 12px 14px;font-size:15px">For a phone without Shevery, or when it isn\'t connected yet. You do this once.</div>' + tiles([
    row('<b class="no">1</b>', "Open Android's accessibility settings", "Choose Pulse under Downloaded apps, then turn it on"),
    row('<b class="no">2</b>', "Does Android say it's restricted?", "Open Pulse's app info, tap the three dots, then Allow restricted settings. Come back to step 1."),
]) + f'<div class="btn" style="margin:12px 0 0">Open accessibility settings</div><div class="head">What Pulse does with it</div>' + tiles([
    row(ic("check_circle"), "Looks at which button you press", "Only its place and which app it's in"), row(ic("block"), "Never keeps text or pictures", "Nothing you read, write or see on the screen"),
    row(ic("block"), "Leaves out passwords", "And the lock screen, as always")])

EXTRA = '''.state svg{display:block}.state i{position:absolute;right:-3px;bottom:-3px;width:11px;height:11px;border-radius:6px;border:2px solid #121212}
.one .tile{border-radius:24px!important}.five div{width:62px!important}.bars div{background:#1565C0!important}.bars .hot{background:#C62828!important}
.ramp i{background:linear-gradient(90deg,#461478,#2182BE,#50BE5A,#FAD232,#D71E1E)!important}
.dim{position:absolute;inset:0;background:#0009}.up{position:absolute;left:0;right:0;bottom:0;background:#1E1F20;border-radius:28px 28px 0 0;padding:12px 24px 36px}.grip{display:block;width:32px;height:4px;border-radius:2px;background:#8E918F;margin:0 auto 20px}
.btn{background:#E3E3E3;color:#1B1B1B;border-radius:26px;height:52px;display:flex;align-items:center;justify-content:center;font-weight:600}.txt{height:48px;margin-top:6px;display:flex;align-items:center;justify-content:center;font-weight:600}
.pts{margin-top:16px;display:flex;flex-direction:column;gap:12px}.pts div{display:flex;gap:14px;color:#E3E3E3}.new{background:#E3E3E3;color:#1B1B1B;font-size:11px;font-weight:700;border-radius:8px;padding:2px 7px;margin-left:6px;vertical-align:2px}
.no{width:28px;height:28px;border-radius:14px;background:#474747;display:grid;place-items:center;font-size:14px;flex:none}
.flow{display:flex;gap:10px;margin:-10px 0 34px;align-items:stretch}.flow div{flex:1;border-radius:18px;padding:14px 18px;background:#fff;border:1px solid #E3E3E6;font-size:14px;color:#6B6B70;line-height:1.4}.flow b{display:block;color:#1C1C1E;font-size:16px;margin-bottom:2px}.flow i{display:inline-block;width:11px;height:11px;border-radius:6px;margin-right:8px}'''

FLOW = "".join(f'<div><b><i style="background:{c}"></i>{t}</b>{s}</div>' for c, t, s in [
    ("#8E918F", "Phone restarts", "You unlock it. Android starts Basic mode by itself."), (BLUE, "Basic", "Touches are counted. Places are approximate."),
    (GREEN, "Exact", "Shevery is connected. Basic stops, so nothing is counted twice."), (BLUE, "Basic again", "If Shevery ever drops out, not only after a restart.")])

if __name__ == "__main__":
    spots = "{basic:[[.5,.96,.07,.9],[.2,.96,.07,.6],[.8,.96,.07,.75],[.5,.52,.19,.45],[.5,.36,.17,.3],[.88,.07,.07,.5],[.82,.83,.08,.8]],"
    mock.SCRIPT = mock.SCRIPT.replace("const S={", "const S=" + spots, 1)
    mock.SCRIPT = f'</div><script>document.querySelector(".top").insertAdjacentHTML("afterend",{("<div class=flow>" + FLOW + "</div>")!r})</script><div>' + mock.SCRIPT
    sheet("Basic mode", "Keeps counting after a restart, until Shevery is connected. All numbers are made up.", [
        ("1  Offered once", "While Shevery is connected: one tap, no Android settings", offer), ("2  After a restart", "Broken chain with a blue dot: counting, in Basic mode", after),
        ("3  Tap the icon", "Says what's going on and how to get exact counting back", sheet_basic), ("4  Heatmap", "Approximate places can be left out", heatmap),
        ("5  Settings, Counting", "One new switch", counting), ("6  Without Shevery", "Only if Pulse can't turn it on by itself", steps)], "build/mock13.html", EXTRA)
