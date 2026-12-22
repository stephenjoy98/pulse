"""Draws Settings as a tree, the account first (docs/design/settings-mockup.png). All numbers are made up.

    python3 docs/design/mock_settings.py && node docs/design/mock.js build/mock5.html docs/design/settings-mockup.png
"""
from mock import CHEVRON, group, ic, row, sheet, switch, tiles
from mock_devices import EXTRA as DEVICE_CSS, LATER, dock, glyph
from mock_dock import state

FACE = '<div class="face">S</div>'
NOBODY = f'<div class="face">{ic("person", 26, "#E3E3E3")}</div>'


def head(t):
    return f'<div class="head">{t}</div>'


def nested(title, html):
    return f'<div class="bar">{ic("arrow_back")}</div><h1 class="sub1">{title}</h1>' + html


def go(icon, title, sub=""):
    return row(ic(icon), title, sub, CHEVRON)


GAP = '<div style="height:14px"></div>'
top = state(True) + "<h1>Settings</h1>"
REST = GAP + tiles([go("palette", "Look and feel", "Theme, colours, vibration")]) + GAP + tiles([
    go("touch_app", "Counting", "On · touches, letters, screen time"), go("lock", "Privacy", "How Pulse counts, apps left out, delete")]) + GAP + tiles([
    go("system_update", "Updates", "Version 0.3.0 · up to date"), go("info", "About Pulse", "Features, changelog, more apps")])
signed_in = tiles([row(FACE, "Your name", "Backup, devices", CHEVRON)])
signed_out = tiles([row(NOBODY, "Sign in with Google", "To back up, and see your other devices", CHEVRON)])

account = f'''<div class="bar">{ic("arrow_back")}</div><div class="who"><div class="face big2">S</div><div class="t">Your name</div><div class="s">you@gmail.com</div></div>''' + tiles([
    go("backup", "Backup", "Last backup today, 18:02"), row(glyph("all"), "Devices", "This phone and 2 others", CHEVRON)]) + GAP + tiles([
    row(ic("person"), "Sign out", "Counts stay on this phone")])

backup = nested("Backup", f'''<div class="card"><div class="b">Backed up today, 18:02</div><div class="s" style="margin:2px 0 14px">48,210 touches since 22 December</div><div class="two" style="margin:0"><div class="btn">Back up now</div><div class="btn soft">Restore…</div></div></div>''' + head("Automatic") + tiles([
    row(ic("backup"), "Back up by itself", "Every day, and when you open Pulse", switch()), row(ic("wifi"), "Only on Wi-Fi", "", switch()),
    row(ic("text_fields"), "Include letter counts", "Off: they stay on this phone", switch(False))]) + head("What's in it") + tiles([
    row(ic("storage"), "On this phone", "Touches, heatmaps, app use", "<b>1.4 MB</b>"), row(ic("cloud"), "In your backup", "3 devices, estimated", "<b>0.6 MB</b>"),
    row(ic("delete"), "Delete the backup…", "Nothing on this phone changes")]))

look = nested("Look and feel", tiles([
    '<div style="padding:16px"><div class="b" style="margin-bottom:12px">Theme</div>' + group(["Light", "Dark", "System"], 2) + "</div>",
    row(ic("palette"), "Colours from wallpaper", "", switch()), row(ic("auto_awesome"), "Material expressive", "Rounder shapes and livelier motion", switch()),
    row(ic("touch_app"), "Vibration", "A different buzz for each kind of action", switch())]))

EXTRA = DEVICE_CSS + '''h1.sub1{margin-top:8px}.tiles .tile:only-child{border-radius:24px}.face{width:44px;height:44px;margin:-2px -10px -2px -10px;border-radius:22px;background:#474747;display:grid;place-items:center;font-size:19px;font-weight:600;flex:none}.face+.grow{margin-left:10px}
.big2{width:72px;height:72px;border-radius:36px;font-size:30px;margin:0 0 10px}.who{display:flex;flex-direction:column;align-items:center;margin-bottom:18px}.two .btn{flex:1}.soft{background:#474747;color:#E3E3E3}.long{height:auto!important;padding-bottom:110px!important}'''

if __name__ == "__main__":
    sheet("Settings: a short list, each section its own page", "Account, look and feel, the rest, then updates and about. The whole list fits on one screen. All numbers are made up.", [
        ("1  Settings", "Six tiles, no scrolling", top + signed_in + REST + dock(LATER, 4)),
        ("2  Not signed in", "Only the first tile differs", top + signed_out + REST + dock(LATER, 4)),
        ("3  Your account", "From the first tile: Backup and Devices", account),
        ("4  Account › Backup", "All about the backup in one place", backup),
        ("5  Look and feel", "Every section opens like this", look)], "build/mock5.html", EXTRA)
