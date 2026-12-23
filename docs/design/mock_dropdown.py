"""Draws Overview / Detailed as a dropdown under Day, Week and Month, with the darkest greys
(docs/design/style-dropdown-mockup.png). All numbers are made up. Icons as in mock_records.py:

    python3 docs/design/mock_dropdown.py <icons> && node docs/design/mock.js build/mock11.html docs/design/style-dropdown-mockup.png
"""
import re

import mock_greys as g  # first: it sets the grey the pages are drawn with

import mock
import mock_calendar as cal
import mock_colours as c
import mock_records as m
from mock import group, ic

UNUSED = "#191A1C"  # between the page's background (#121212, too dark in a card) and the card
# Off, a capsule's outline, its outline for days to come, and time still to come.
GREYS = (g.DARKEST[0], g.DARKEST[1], g.DARKEST[2], UNUSED)
STYLES = [("Overview", "view_day"), ("Detailed", "view_timeline")]


def bar(style, date, mode):
    """The switch, and under it the style and the date."""
    chip = lambda icon, text, cls="": f'<div class="ck {cls}">{ic(icon, 18, "#E3E3E3") if icon else ""}<span>{text}</span>{ic("expand_more", 18, "#E3E3E3")}</div>'
    return group(cal.MODES, mode) + f'<div class="two2">{chip("", STYLES[style][0])}{chip("calendar_month", date, "grow2")}</div>'


def dark(html):
    """The darkest greys, instead of the one it was drawn with."""
    return g.tone(html, GREYS)


def capsule_ground(svg):
    """Puts the colour of time still to come into every capsule, under what's known."""
    return re.sub(r'(<clipPath id="[cm][^"]*"><rect ([^>]*)/></clipPath>)', rf'\1<rect \2 fill="{UNUSED}"/>', svg)


def month_ground(svg):
    return re.sub(r'fill="none" stroke="#2A2C2E"', f'fill="{UNUSED}" stroke="#2A2C2E"', re.sub(r'fill="none" stroke="#38393B"', f'fill="{UNUSED}" stroke="#2A2C2E"', svg))




def cards(parts, axis=m.AXIS):
    """Overview's graphs, each on its own card."""
    return "".join(f'<div class="card ov"><div class="st">{t}</div>{n}{g}{axis}</div>' for t, n, g in parts)


def today(unused=UNUSED):
    html = g.tone(cards([("Screen", m.num(m.mins(m.SCREEN)), cal.band(c.one(m.SCREEN), c.SCREEN, m.NOW)), ("Charger", m.num(m.mins(m.CHARGER)), cal.band(c.one(m.CHARGER), c.CHARGER, m.NOW)),
                         ("Battery", f'<div class="num">{m.LEVEL[m.NOW]:.0f}<small>% now</small></div>', c.level_bars())]), GREYS[:3] + (unused,))
    return html.replace("width:372px", "width:100%")


per = lambda n, w: n + f'<div class="per">{w}</div>'
overview = lambda menu="": m.TOP + bar(0, "Today", 0) + today() + menu + cal.DOCK(3)
months = m.TOP + bar(0, "December 2026", 2) + g.tone(cards([
    ("Screen", per(m.num(cal.mean(0)), "On per day, on average"), cal.month_bars([cal.total(d[0]) for d in cal.DAYS], c.SCREEN)), ("Charger", per(m.num(cal.mean(1)), "On charger per day, on average"), cal.month_bars([cal.total(d[1]) for d in cal.DAYS], c.CHARGER)),
    ("Battery", per(f'<div class="num">{sum(cal.LEVELS) / 22:.0f}<small>%</small></div>', "Used per day, on average"), cal.month_bars(cal.LEVELS, c.CHARGER))], cal.DAYS_AXIS), GREYS) + cal.DOCK(3)
detail = lambda a, b, date, values: m.TOP + bar(1, date, 0) + dark(capsule_ground(c.paint(m.through(a, b, "", pill="<!-- -->", values=values)))) + cal.DOCK(3)
menu = '<div class="menu">' + "".join(f'<div class="{"on" if i == 0 else ""}">{ic("check", 20, "#E3E3E3") if i == 0 else "<u></u>"}<div>{t}<span>{s}</span></div></div>' for i, (t, s) in enumerate([("Overview", "Large numbers"), ("Detailed", "Every minute, to zoom into")])) + "</div>"
A, B, at = m.A, m.B, m.at
held = m.TOP + group(cal.MODES, 0) + f'<div class="two2 rd">{m.pill}</div>' + dark(capsule_ground(c.paint(m.through(A, B, "", at, "<!-- -->", ("On", "Off charger", f"{m.LEVEL[at]:.0f}%"))))) + m.finger.replace("top:610px", "top:480px") + cal.DOCK(3)
month = m.TOP + bar(1, "December 2026", 2) + month_ground(dark(cal.month_detailed.split(cal.switches(1, 2))[1].replace(cal.when("December 2026"), "")))

EXTRA = cal.EXTRA + '''.ov{padding:14px 18px 12px}.two2+.ov{margin-top:12px}.st{font-size:16px;font-weight:600}.ov .num{margin:0!important}.ov .per{margin:0 0 10px}.two2{display:flex;gap:8px;margin:8px 0 0}.ck{display:flex;align-items:center;gap:8px;height:44px;border-radius:22px;background:#282A2C;padding:0 16px;font-size:15px;font-weight:500;white-space:nowrap}.ck span{flex:1}.grow2{flex:1;min-width:0}.grow2{padding:0 12px;font-size:14px}.two2+.card .mh:first-child{margin-top:0}.when:has(+.x){display:none}
.menu{position:absolute;left:12px;top:216px;width:262px;background:#282A2C;border-radius:20px;padding:8px;box-shadow:0 8px 24px #000c}.menu>div{display:flex;gap:12px;align-items:center;border-radius:14px;padding:10px 12px;font-size:16px}.menu .on{background:#474747}.menu u{width:20px}.menu span{display:block;font-size:13px;color:#C4C7C5;margin-top:2px}
.rd{height:44px;justify-content:center}.rd .pill.big{margin:-3px 0 0}'''

if __name__ == "__main__":
    strip = lambda t, s, u: f'<div><div class="cap">{t}</div><div class="sub">{s}</div><div style="background:#121212;border-radius:28px;padding:14px 12px 6px;color:#E3E3E3">{today(u).split("</div><div class=\'card ov\'>")[0].split("<div class=\"card ov\">")[1].join(["<div class=\"card ov\">", ""])}</div></div>'
    mock.SCRIPT = '<div class="cards">' + strip("Background colour", "As in the last mockup", "#121212") + strip("A bit brighter", "Used above", UNUSED) + strip("Brighter still", "Lighter than the card, closer to time off", "#222427") + "</div>" + mock.SCRIPT
    mock.sheet("Overview on cards, and a brighter unused part", "All numbers are made up.", [
        ("1  Overview", "A card each for screen, charger and battery", overview()), ("2  Overview, month", "The same cards", months), ("3  Tap Overview", "The dropdown", overview(menu)),
        ("4  Detailed", "The unused part is brighter here too", detail(0, 1440, "Today", g.TODAY)), ("5  Hold and slide", "The time and the app show in the date's row", held),
        ("6  Detailed, month", "Days to come", month)], "build/mock11.html", EXTRA)
