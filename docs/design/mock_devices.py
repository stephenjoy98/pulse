"""Draws switching between devices (docs/design/devices-mockup.png). All numbers are made up.

    python3 docs/design/mock_devices.py && node docs/design/mock.js build/mock4.html docs/design/devices-mockup.png
"""
from mock import CHEVRON, HOURS, HOURS_AXIS, bars, group, heat, ic, row, sheet, switch, tiles, today
from mock_dock import EXTRA as DOCK_CSS, LATER, dock, gear, state

BASE = today[:today.index('<div class="dock">')]


def glyph(d, size=24, color="#C4C7C5"):
    """Material's "smartphone" and "devices" outlines, drawn here until the icons are in app-common."""
    shape = {"phone": '<path d="M17 1H7a2 2 0 0 0-2 2v18a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2V3a2 2 0 0 0-2-2zm0 18H7V5h10z"/>',
             "all": '<path d="M4 6h17a1 1 0 0 0 0-2H4a2 2 0 0 0-2 2v11h-.5a1.500 1.500 0 0 0 0 3H14v-3H4zm19 2h-6a1 1 0 0 0-1 1v10a1 1 0 0 0 1 1h6a1 1 0 0 0 1-1V9a1 1 0 0 0-1-1zm-1 9h-4v-7h4z"/>'}[d]
    return f'<svg width="{size}" height="{size}" viewBox="0 0 24 24" fill="{color}" style="flex:none">{shape}</svg>'


def top(name, kind="phone"):
    return f'<div class="pick">{glyph(kind, 18, "#E3E3E3")}{name}{ic("expand_more", 18, "#E3E3E3")}</div>' + state(True)


def page(html, name, kind="phone", on=0):
    return html.replace(gear, top(name, kind)) + dock(LATER, on)


this = page(BASE, "Pixel 9 Pro XL")
RADIO = ic("check", 24, "#E3E3E3")
choose = this + '<div class="dim"></div><div class="up"><span class="grip"></span><div class="t" style="margin-bottom:14px">Devices</div>' + tiles([
    row(glyph("all"), "All devices", "Added up"), row(glyph("phone"), "Pixel 9 Pro XL", "This phone", RADIO),
    row(glyph("phone"), "Galaxy S22 Ultra", "Up to date as of 18:02"), row(glyph("phone"), "Pixel 7", "Up to date as of Sunday")]).replace('class="tiles"', 'class="tiles light"') + "</div>"

other = page(BASE.replace("4,812", "1,937").replace("12% more", "8% less").replace("3,214", "1,306").replace("1,486", "588").replace("<b>112</b>", "<b>43</b>")
             .replace("124 m", "51 m").replace("4 h 37 m", "1 h 52 m").replace("<b>63</b>", "<b>24</b>")
             .replace("<h1>Today</h1>", '<h1 class="tight">Today</h1><div class="when">Galaxy S22 Ultra · up to date as of 18:02</div>')
             .replace("1,106", "611").replace("962", "402").replace("744", "318").replace("52 min", "31 min").replace("1 h 8 min", "44 min"), "Galaxy S22 Ultra")

a = BASE.index('<div class="head">Most touched')
every = page(BASE[:a].replace("4,812", "6,890").replace("3,214", "4,625").replace("1,486", "2,105").replace("<b>112</b>", "<b>160</b>").replace("124 m", "179 m").replace("4 h 37 m", "6 h 41 m").replace("<b>63</b>", "<b>90</b>")
             .replace('<canvas data-heat="all" style="width:74px;height:160px;border-radius:14px"></canvas>', "")
             + '<div class="head">By device</div>' + tiles([
                 row(glyph("phone"), "Pixel 9 Pro XL", '<div class="meter"><i style="width:100%"></i></div>4 h 37 min', "<b>4,812</b>"),
                 row(glyph("phone"), "Galaxy S22 Ultra", '<div class="meter"><i style="width:40%"></i></div>1 h 52 min', "<b>1,937</b>"),
                 row(glyph("phone"), "Pixel 7", '<div class="meter"><i style="width:3%"></i></div>12 min', "<b>141</b>")]), "All devices", "all")

h = heat[:heat.index('<div class="dock">')].replace('data-heat="all"', 'data-heat="feed"')
k = h.index('<div class="kb">')
h = h[:k] + h[h.index("</div>", k) + 6:]
heatmap = top("Galaxy S22 Ultra") + h + dock(LATER, 1)

settings = state(True) + '<h1>Settings</h1><div class="head">Devices</div>' + tiles([
    row(ic("edit"), "This phone's name", "Pixel 9 Pro XL", CHEVRON), row(ic("backup"), "Show on my other devices", "Uploads this phone's counts to your account", switch()),
    row(glyph("phone"), "Galaxy S22 Ultra", "Up to date as of 18:02", CHEVRON), row(glyph("phone"), "Pixel 7", "Up to date as of Sunday", CHEVRON)]) + '<div class="head">Counting</div>' + tiles([
    row(ic("touch_app"), "Count touches", "On, also while Pulse is closed", switch()), row(ic("schedule"), "Screen time and unlocks", "From Android's usage history")]) + dock(LATER, 4)

EXTRA = DOCK_CSS + '''.pick{position:absolute;right:64px;top:53px;display:flex;align-items:center;gap:6px;height:36px;padding:0 10px 0 12px;border-radius:18px;background:#282A2C;font-size:14px;font-weight:500}
h1,h1.small{margin-top:62px}h1.small~.phoneheat{width:222px;height:481px}.tight{margin-bottom:2px}.when{color:#C4C7C5;font-size:14px;margin:0 12px 16px}.light .tile{background:#2B2D2F}'''

if __name__ == "__main__":
    sheet("Switching between devices", "Only shown once Pulse is on two or more of your devices, signed in to the same account. All numbers are made up.", [
        ("1  This phone", "The device's name, on every page", this), ("2  Tap the name", "Pick one device, or all added up", choose),
        ("3  Another device", "Says how recent its counts are", other), ("4  All devices", "Added up, then each device's share", every),
        ("5  Heatmap", "One device at a time: screens differ", heatmap), ("6  Settings", "Name, share, or remove a device", settings)], "build/mock4.html", EXTRA)
