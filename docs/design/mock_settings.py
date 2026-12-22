"""Draws Settings with the account first (docs/design/settings-mockup.png). All numbers are made up.

    python3 docs/design/mock_settings.py && node docs/design/mock.js build/mock5.html docs/design/settings-mockup.png
"""
from mock import CHEVRON, group, ic, row, sheet, switch, tiles
from mock_devices import EXTRA as DEVICE_CSS, LATER, dock, glyph
from mock_dock import state

FACE = '<div class="face">S</div>'
NOBODY = f'<div class="face">{ic("person", 26, "#E3E3E3")}</div>'


def head(t):
    return f'<div class="head">{t}</div>'


LOOK = head("Look and feel") + tiles([
    '<div style="padding:16px"><div class="b" style="margin-bottom:12px">Theme</div>' + group(["Light", "Dark", "System"], 2) + "</div>",
    row(ic("palette"), "Colours from wallpaper", "", switch()), row(ic("auto_awesome"), "Material expressive", "Rounder shapes and livelier motion", switch()),
    row(ic("touch_app"), "Vibration", "", switch())])
COUNTING = head("Counting") + tiles([
    row(ic("touch_app"), "Count touches", "On, also while Pulse is closed", switch()), row(ic("schedule"), "Screen time and unlocks", "From Android's usage history"),
    row(ic("text_fields"), "Count letters", "How often, never in which order", switch())])
PRIVACY = head("Privacy") + tiles([
    row(ic("help_outline"), "How Pulse counts", "What is kept and what never is", CHEVRON), row(ic("visibility_off"), "Apps not counted", "2 apps", CHEVRON),
    row(ic("delete"), "Delete counts", "A day, an app or everything", CHEVRON)])
APP = head("Updates and about") + tiles([
    row(ic("system_update"), "Updates", "Version 0.3.0 · up to date", CHEVRON), row(ic("info"), "About Pulse", "Features, changelog, more apps", CHEVRON)])
top = state(True) + "<h1>Settings</h1>"
signed_in = tiles([
    row(FACE, "Your name", "you@gmail.com", CHEVRON), row(ic("backup"), "Backup", "Last backup today, 18:02 · 0.6 MB", CHEVRON),
    row(glyph("all"), "Devices", "This phone and 2 others", CHEVRON)])
signed_out = tiles([row(NOBODY, "Sign in with Google", "To back up, and see your other devices", CHEVRON)])

account = f'''<div class="bar">{ic("arrow_back")}</div><div class="who"><div class="face big2">S</div><div class="t">Your name</div><div class="s">you@gmail.com</div></div>
<div class="card"><div class="b">Backed up today, 18:02</div><div class="s" style="margin:2px 0 14px">48,210 touches since 22 December</div><div class="two" style="margin:0"><div class="btn">Back up now</div><div class="btn soft">Restore…</div></div></div>''' + head("Automatic") + tiles([
    row(ic("backup"), "Back up by itself", "Every day, and when you open Pulse", switch()), row(ic("wifi"), "Only on Wi-Fi", "", switch()),
    row(ic("text_fields"), "Include letter counts", "Off: they stay on this phone", switch(False))]) + head("What's in it") + tiles([
    row(ic("storage"), "On this phone", "Touches, heatmaps, app use", "<b>1.4 MB</b>"), row(ic("cloud"), "In your backup", "3 devices, estimated", "<b>0.6 MB</b>"),
    row(ic("arrow_back"), "Sign out", "Counts stay on this phone"), row(ic("delete"), "Delete the backup…", "Nothing on this phone changes")])

EXTRA = DEVICE_CSS + '''.face{width:44px;height:44px;margin:-2px -10px -2px -10px;border-radius:22px;background:#474747;display:grid;place-items:center;font-size:19px;font-weight:600;flex:none}.face+.grow{margin-left:10px}
.big2{width:72px;height:72px;border-radius:36px;font-size:30px;margin:0 0 10px}.who{display:flex;flex-direction:column;align-items:center;margin-bottom:18px}.two .btn{flex:1}.soft{background:#474747;color:#E3E3E3}.long{height:auto!important;padding-bottom:110px!important}'''

if __name__ == "__main__":
    sheet("Settings: account first", "Account, look and feel, the rest, then updates and about. All numbers are made up.", [
        ("1  Top of the page", "The account and all that belongs to it", top + signed_in + LOOK + COUNTING + dock(LATER, 4)),
        ("2  Scrolled to the end", "Updates and about come last", '<div style="height:12px"></div>' + COUNTING + PRIVACY + APP + dock(LATER, 4)),
        ("3  Not signed in", "One tile, nothing else changes", top + signed_out + LOOK + COUNTING + dock(LATER, 4)),
        ("4  Tap Backup or your name", "Everything about the backup in one place", account)], "build/mock5.html", EXTRA)
