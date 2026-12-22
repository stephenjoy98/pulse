"""Draws Settings in the dock and the connection icon (docs/design/dock-and-connection-mockup.png). All numbers are made up.

    python3 docs/design/mock_dock.py && node docs/design/mock.js build/mock3.html docs/design/dock-and-connection-mockup.png
"""
from mock import group, heat, ic, row, sheet, switch, tiles, today

BASE = today[:today.index('<div class="dock">')]
HEAT = heat[:heat.index('<div class="dock">')].replace('data-heat="all"', 'data-heat="keys"')
a = HEAT.index('<div class="kb">')
HEAT = HEAT[:a] + HEAT[HEAT.index("</div>", a) + 6:]  # keyboard taps are part of the heatmap
GREEN, AMBER = "#63C96F", "#F5A623"


def dock(names, on):
    small = " five" if len(names) > 3 else ""
    return f'<div class="dock{small}">' + "".join(f'<div class="{"on" if i == on else ""}">{ic(n, 24, "#E3E3E3" if i == on else "#C4C7C5")}</div>' for i, n in enumerate(names)) + "</div>"


def state(active):
    return f'<div class="actions state">{ic("link" if active else "link_off")}<i style="background:{GREEN if active else AMBER}"></i></div>'


NOW = ["home", "touch_app", "settings"]
LATER = ["home", "touch_app", "grid_view", "emoji_events", "settings"]
gear = f'<div class="actions">{ic("settings")}</div>'

before = BASE.replace('<h1>Today</h1>', '<h1>Today</h1>' + tiles([row(ic("link_off"), "Shevery isn't connected", "Tap to open it and check that it's running")]).replace('class="tiles"', 'class="tiles one"')) + dock(NOW[:2], 0)
active = BASE.replace(gear, state(True)) + dock(NOW, 0)
off = BASE.replace(gear, state(False)) + dock(NOW, 0)
tapped = off + f'''<div class="dim"></div><div class="up"><span class="grip"></span><div class="t">Shevery isn't active</div>
<div class="s" style="margin:4px 0 16px">Touches aren't being counted. Open Shevery and check that it's running; counting then goes on by itself.</div>
<div class="btn">Open Shevery</div></div>'''
settings = state(True) + '<h1>Settings</h1><div class="head">Counting</div>' + tiles([
    row(ic("touch_app"), "Count touches", "On, also while Pulse is closed", switch()), row(ic("schedule"), "Screen time and unlocks", "From Android's usage history")]) + '<div class="head">Privacy</div>' + tiles([
    row(ic("shield"), "Totals only", "Added up per hour, app and small square of the screen"), row(ic("lock"), "Always left out", "The lock screen, and typing in password and PIN boxes"),
    row(ic("storage"), "Only on this phone", "This version can't use the internet")]) + '<div class="head">Look</div>' + tiles([
    '<div style="padding:16px"><div class="b" style="margin-bottom:12px">Theme</div>' + group(["Light", "Dark", "System"], 2) + "</div>"]) + dock(NOW, 2)
later = state(True) + HEAT + dock(LATER, 1)

EXTRA = '''.state svg{display:block}.state i{position:absolute;right:-3px;bottom:-3px;width:11px;height:11px;border-radius:6px;border:2px solid #121212}
.one{margin-bottom:8px}.one .tile{border-radius:24px!important}.five div{width:58px!important}
.dim{position:absolute;inset:0;background:#0009}.up{position:absolute;left:0;right:0;bottom:0;background:#1E1F20;border-radius:28px 28px 0 0;padding:12px 24px 40px}.grip{display:block;width:32px;height:4px;border-radius:2px;background:#8E918F;margin:0 auto 20px}
.btn{background:#E3E3E3;color:#1B1B1B;border-radius:26px;height:48px;display:flex;align-items:center;justify-content:center;font-weight:600}'''

if __name__ == "__main__":
    sheet("Settings in the dock, and a connection icon", "All numbers are made up.", [
        ("Before", "The tile comes first, Settings in the corner", before), ("After: active", "Linked chain, green dot. No tile", active),
        ("After: not active", "Broken chain, amber dot. Still no tile", off), ("Tap the icon", "Says what's wrong, with the button to fix it", tapped),
        ("Settings", "A dock page, so no back arrow. No Shevery tile", settings), ("Later", "The dock once Apps and Records are built", later)], "build/mock3.html", EXTRA)
