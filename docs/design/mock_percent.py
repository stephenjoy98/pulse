"""Draws the keyboard with percentages, and with more keys than letters (docs/design/percent-and-keys-mockup.png).
The letters are the owner's week of 2026-12-23; the other keys are made up. Icons as in mock_records.py:

    python3 docs/design/mock_percent.py <icons> && node docs/design/mock.js build/mock12.html docs/design/percent-and-keys-mockup.png
"""
import mock_greys as g  # first: it sets the grey the pages are drawn with

import mock
import mock_calendar as cal
import mock_records as m
from mock import group

LETTERS = dict(q=1, w=75, e=500, r=284, t=331, y=63, u=122, i=214, o=335, p=130, a=369, s=238, d=176, f=77, g=99, h=234, j=12, k=57, l=160, z=13, x=17, c=147, v=33, b=90, n=213, m=117)
MORE = dict(space=812, back=356, shift=97, enter=64, comma=21, dot=118)
ICONS = dict(space="space_bar", back="backspace", shift="keyboard_capslock", enter="keyboard_return")
SIGNS = dict(comma=",", dot=".")
NAMES = dict(space="Space", back="Backspace", shift="Shift", enter="Enter", comma="Comma", dot="Full stop")


def pct(n, total):
    """One decimal; what would round to nothing isn't shown as nothing."""
    p = n / total * 100
    return "0%" if n == 0 else "<0.1%" if p < .05 else f"{p:.1f}%"


def page(counts, more):
    total, most = sum(counts.values()), max(counts.values())
    of = lambda n: cal.at(g.TEAL, (n / most) ** .7)
    css = lambda k: "rgb(%d,%d,%d)" % tuple(k)
    ink = lambda k: "#0E0E0E" if sum(w * ((v / 255) ** 2.2) for w, v in zip((.21, .72, .07), k)) > .18 else "#F2F2F2"

    def key(l, flex=1):
        k = of(counts[l])
        face = m.icon(ICONS[l], 17, ink(k)) if l in ICONS else SIGNS.get(l, l.upper())
        return f'<div style="flex:{flex};min-width:0;background:{css(k)};color:{ink(k)}"><b style="height:18px;line-height:18px">{face}</b>{pct(counts[l], total).replace("<", "&lt;")}</div>'

    line = lambda keys, side: f'<div class="kr" style="padding:0 {side}px">{"".join(keys)}</div>'
    if more:
        rows = [line(map(key, "qwertyuiop"), 0), line(map(key, "asdfghjkl"), 17.5), line([key("shift", 1.55), *map(key, "zxcvbnm"), key("back", 1.55)], 0),
                line([key("comma"), key("space", 6), key("dot"), key("enter", 1.55)], 17.5)]
    else:
        rows = [line(map(key, w), (10 - len(w)) * 17.5) for w in ("qwertyuiop", "asdfghjkl", "zxcvbnm")]
    top = sorted(counts, key=counts.get, reverse=True)[:7]
    lead = lambda l: m.icon(ICONS[l], 20, "#E3E3E3") if l in ICONS else SIGNS.get(l, l.upper())
    tiles = m.tiles([f'<div class="row" style="padding:11px 18px"><b style="width:22px;text-align:center">{lead(l)}</b><div class="grow kbar"><i style="width:{counts[l] / most * 100:.0f}%;background:{css(of(counts[l]))}"></i></div><b style="width:52px;text-align:right">{pct(counts[l], total)}</b></div>' for l in top])
    return (f'<h1 class="small">Keyboard</h1>{group(["Day", "Week", "Month", "All"], 1)}<div class="card" style="margin-top:12px"><div class="line" style="margin-bottom:12px"><span style="font-size:22px;font-weight:600">{total:,}</span>'
            f'<span class="s" style="align-self:center">{"keys" if more else "letters"} pressed this week</span></div>{"".join(rows)}<div class="ramp" style="margin:14px 0 0"><span>Few</span><i style="background:linear-gradient(90deg,{",".join(g.TEAL)})"></i><span>Many</span></div></div>'
            f'<div class="head">Most pressed</div>{tiles}')


if __name__ == "__main__":
    mock.sheet("Keyboard: percentages, and more keys", "Letters from your screenshot. The other keys' numbers are made up.", [
        ("1  Percentages", "Share of all letters; the total stays a number", page(LETTERS, False)),
        ("2  With more keys", "Space, Backspace, Shift, Enter, comma, full stop", page({**LETTERS, **MORE}, True))], "build/mock12.html", cal.EXTRA)
