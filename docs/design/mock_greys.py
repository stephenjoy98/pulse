"""Draws darker greys in the graphs and the keyboard in shades of one colour (docs/design/greys-and-keyboard-mockup.png).
All numbers are made up. Icons as in mock_records.py:

    python3 docs/design/mock_greys.py <icons> && node docs/design/mock.js build/mock10.html docs/design/greys-and-keyboard-mockup.png
"""
import mock
import mock_records as m

# Off, a capsule's outline, its outline for days to come, and time still to come.
NOW = ("#474747", "#8E918F", "#38393B", "#2A2A2A")
DARKER = ("#313335", "#5A5D60", "#2E3032", "#1D1E1F")
DARKEST = ("#28292B", "#45484A", "#2A2C2E", "#19191A")
m.OFF = DARKER[0]

import mock_calendar as cal  # noqa: E402  (draws its pages with the grey above)
import mock_colours as c  # noqa: E402


def tone(html, to, off=DARKER[0]):
    """The page's greys changed to [to]'s; [off]: the one it was drawn with."""
    for old, new in [(f'"{off}"', f'"{to[0]}"'), (f"background:{off}", f"background:{to[0]}"), (f'stroke="{NOW[1]}"', f'stroke="{to[1]}"'), ('stroke="#5A5D5B"', f'stroke="{to[1]}"' if to != NOW else 'stroke="#5A5D5B"'),
                     ('stroke="#38393B"/></svg>', f'stroke="{to[2]}"/></svg>'), ("background:#2A2A2A", f"background:{to[3]}")]:
        html = html.replace(old, new)
    return html


TODAY = "On 5 h 35 min", "On 7 h 17 min", "76%"
day = m.TOP + cal.switches(1, 0) + c.paint(m.through(0, 1440, "", pill=cal.when("Today"), values=TODAY)) + cal.DOCK(3)
overview = m.TOP + cal.switches(0, 0) + cal.when("Today") + "".join(f'<div class="sec">{t}</div><div class="pad">{n}{g}{m.AXIS}</div>' for t, n, g in [
    ("Screen", m.num(m.mins(m.SCREEN)), cal.band(c.one(m.SCREEN), c.SCREEN, m.NOW)), ("Charger", m.num(m.mins(m.CHARGER)), cal.band(c.one(m.CHARGER), c.CHARGER, m.NOW)),
    ("Battery", f'<div class="num">{m.LEVEL[m.NOW]:.0f}<small>% now</small></div>', c.level_bars())]) + cal.DOCK(3)

sample = cal.band(c.one(m.SCREEN), c.SCREEN, m.NOW) + '<div style="height:16px"></div><div class="card" style="margin:0 -8px">' + c.paint(m.track("screen", 0, 1440)) + '<div style="height:12px"></div>' + cal.columns(0, c.SCREEN) + "</div>"

# Few to many in one colour: nearly the card's grey to bright.
BLUE = ["#17293D", "#174A80", "#1565C0", "#3F90E8", "#8CC4FF"]
RED = ["#3A1D1F", "#7A2023", "#C62828", "#EE5A50", "#FFA79E"]
TEAL = ["#15302F", "#175A5C", "#1B8792", "#2DB8C6", "#92E6EE"]

if __name__ == "__main__":
    strip = lambda t, s, g: f'<div><div class="cap">{t}</div><div class="sub">{s}</div><div style="background:#121212;border-radius:28px;padding:22px 20px;color:#E3E3E3">{tone(sample, g)}</div></div>'
    mock.SCRIPT = '<div class="cards">' + strip("Grey now", "Time off, and the outlines", NOW) + strip("Darker", "Used in 1 to 3", DARKER) + strip("Darkest", "Off is hard to tell from still to come", DARKEST) + "</div>" + mock.SCRIPT
    key = lambda colours: cal.keyboard(colours)
    sheet = [("1  Overview", "Darker grey for time off", tone(overview, DARKER)), ("2  Detailed, day", "The outlines are darker too", tone(day, DARKER)), ("3  Detailed, month", "The same greys", tone(cal.month_detailed, DARKER)),
             ("4  Keyboard C: blue", "The blue of your graphs, dark to bright", key(BLUE)), ("5  Keyboard D: red", "The red of the highest bars", key(RED)), ("6  Keyboard E: teal", "The icon's teal", key(TEAL))]
    mock.sheet("Darker greys, and a keyboard in one colour", "All numbers are made up.", sheet, "build/mock10.html", cal.EXTRA + ".cards .card{padding:16px 18px}")
