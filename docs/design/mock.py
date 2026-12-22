"""Draws the mockup of Pulse 1.0 (docs/design/pulse-1.0-mockup.png) as HTML in Chromium. All numbers are made up.

    python3 docs/design/mock.py && node docs/design/mock.js build/mock.html docs/design/pulse-1.0-mockup.png   (needs Playwright; run from the repo root)
"""
import base64
import re

ICONS = "app-common/common/src/main/res/drawable/ic_%s.xml"


def ic(name, size=24, color="#C4C7C5"):
    paths = re.findall(r'pathData="([^"]+)"', open(ICONS % name).read())
    return f'<svg width="{size}" height="{size}" viewBox="0 0 24 24" fill="{color}" style="flex:none">' + "".join(f'<path d="{p}"/>' for p in paths) + "</svg>"


APPS = {"Chrome": "#4C8BF5", "Instagram": "#D6336C", "WhatsApp": "#2FA866", "Reddit": "#E8590C", "YouTube": "#E03131", "Maps": "#1098AD"}


def app(name, size=40):
    return f'<div class="app" style="width:{size}px;height:{size}px;background:{APPS[name]};font-size:{size * .45}px">{name[0]}</div>'


def tiles(rows):
    return '<div class="tiles">' + "".join(f'<div class="tile">{r}</div>' for r in rows) + "</div>"


def row(icon, title, sub="", end=""):
    return f'<div class="row">{icon}<div class="grow"><div class="b">{title}</div>' + (f'<div class="s">{sub}</div>' if sub else "") + f"</div>{end}</div>"


def group(labels, on):
    return '<div class="group">' + "".join(f'<div class="{"on" if i == on else ""}">{ic("check", 18, "#1B1B1B") if i == on else ""}{l}</div>' for i, l in enumerate(labels)) + "</div>"


def dock(on):
    names = ["home", "touch_app", "grid_view", "emoji_events"]
    return '<div class="dock">' + "".join(f'<div class="{"on" if i == on else ""}">{ic(n, 24, "#E3E3E3" if i == on else "#C4C7C5")}</div>' for i, n in enumerate(names)) + "</div>"


def bars(values, labels, h=96, mark=None):
    top = max(values)
    b = "".join(f'<div style="height:{max(2, v / top * h):.0f}px" class="{"hot" if i == mark else ""}"></div>' for i, v in enumerate(values))
    return f'<div class="bars" style="height:{h}px">{b}</div><div class="axis">' + "".join(f"<span>{l}</span>" for l in labels) + "</div>"


def switch(on=True):
    return f'<div class="switch {"on" if on else ""}"><i></i></div>'


HOURS = [14, 2, 0, 0, 0, 6, 62, 188, 246, 171, 150, 205, 338, 262, 180, 166, 224, 301, 356, 402, 498, 561, 340, 140]
HOURS_AXIS = ["00", "06", "12", "18", "24"]
CHEVRON = ic("chevron_right", 22, "#8E918F")

today = f'''<div class="actions">{ic("settings")}</div><h1>Today</h1>
<div class="card hero"><div class="grow"><div class="big">4,812</div><div class="s">touches so far · 12% more than usual</div>
<div class="legend"><span><b>3,214</b> taps</span><span><b>1,486</b> swipes</span><span><b>112</b> long presses</span></div></div>
<canvas data-heat="all" style="width:74px;height:160px;border-radius:14px"></canvas></div>
<div class="stats"><div class="card">{ic("route")}<b>124 m</b><span>finger travel</span></div><div class="card">{ic("schedule")}<b>4 h 37 m</b><span>screen time</span></div><div class="card">{ic("lock")}<b>63</b><span>unlocks</span></div></div>
<div class="card"><div class="line"><span class="b">Hour by hour</span><span class="s">Busiest: 21:00</span></div>{bars(HOURS, HOURS_AXIS, 84, 21)}</div>
<div class="head">Most touched</div>''' + tiles([
    row(app("Chrome"), "Chrome", "52 min", "<b>1,106</b>"), row(app("Instagram"), "Instagram", "1 h 8 min", "<b>962</b>"),
    row(app("WhatsApp"), "WhatsApp", "41 min", "<b>744</b>")]) + dock(0)

heat = f'''<h1 class="small">Heatmap</h1>
<div class="chips"><div class="chip on">{ic("grid_view", 18, "#E3E3E3")}All apps{ic("expand_more", 18, "#E3E3E3")}</div><div class="chip">This week{ic("expand_more", 18)}</div><div class="chip">Upright{ic("expand_more", 18)}</div></div>
<div class="phoneheat"><canvas data-heat="all" style="width:100%;height:100%"></canvas><div class="kb">{ic("lock", 16)}Keyboard · 9,340 taps, places not kept</div></div>
<div class="ramp"><span>Few</span><i></i><span>Many</span></div>
{group(["All", "Taps", "Swipes"], 0)}
<div class="note">31,206 touches · hottest at the bottom right, where your thumb rests</div>''' + dock(1)

LIST = [("Instagram", "7 h 52 min", 6480), ("Chrome", "6 h 5 min", 6112), ("WhatsApp", "4 h 48 min", 5037), ("Reddit", "3 h 30 min", 4321), ("YouTube", "9 h 14 min", 1874), ("Maps", "1 h 2 min", 703)]
apps = f'''<div class="actions">{ic("search")}</div><h1>Apps</h1>{group(["Day", "Week", "Month", "All"], 1)}
<div class="chips" style="margin-top:12px"><div class="chip on">Touches</div><div class="chip">Time</div><div class="chip">Per minute</div><div class="chip">Opened</div></div>
<div style="height:12px"></div>''' + tiles([
    row(app(n), n, f'<div class="meter"><i style="width:{v / 6480 * 100:.0f}%"></i></div>{t}', f"<b>{v:,}</b>") for n, t, v in LIST]) + dock(2)

one = f'''<div class="bar">{ic("arrow_back")}<div class="grow"></div>{ic("more_vert")}</div>
<div class="apphead">{app("Instagram", 56)}<div><div class="t">Instagram</div><div class="s">This week · most touched app</div></div></div>
<div class="two"><div class="phoneheat mini"><canvas data-heat="feed" style="width:100%;height:100%"></canvas></div>
<div class="col"><div class="card"><b>6,480</b><span>touches</span></div><div class="card"><b>71%</b><span>swipes</span></div><div class="card"><b>214 m</b><span>finger travel</span></div><div class="card"><b>14</b><span>touches a minute</span></div></div></div>
<div class="card"><div class="line"><span class="b">Day by day</span><span class="s">926 a day</span></div>{bars([780, 845, 690, 912, 1004, 1287, 962], ["Wed", "Thu", "Fri", "Sat", "Sun", "Mon", "Tue"], 84, 5)}</div>
''' + tiles([row(ic("schedule"), "7 h 52 min on screen", "Opened 118 times, 4 minutes each"), row(ic("visibility_off"), "Don't count this app", "", switch(False))])

records = f'''<h1>Records</h1>
<div class="card hero"><div class="ring"><span>62%</span></div><div class="grow"><div class="b" style="font-size:19px">3.1 of 5 km</div><div class="s">Next milestone: your finger walks 5 km</div></div></div>
<div class="head">Bests</div>''' + tiles([
    row(ic("bar_chart"), "Busiest day", "Saturday, 12 December", "<b>8,941</b>"), row(ic("timer"), "Fastest minute", "Most taps in one minute", "<b>214</b>"),
    row(ic("route"), "Longest day of scrolling", "Sunday, 6 December", "<b>311 m</b>")]) + '<div class="head">Milestones</div>' + tiles([
    row(ic("emoji_events", 24, "#F7D038"), "100,000 touches", "Reached 18 December", ic("check_circle", 22, "#63C96F")),
    row(ic("emoji_events", 24, "#F7D038"), "Climbed the CN Tower", "553 m of finger travel", ic("check_circle", 22, "#63C96F")),
    row(ic("emoji_events", 24, "#6B6E70"), "A marathon of scrolling", "3.1 of 42.2 km")]) + dock(3)

settings = f'''<div class="bar">{ic("arrow_back")}</div><h1 style="margin-top:4px">Settings</h1><div class="head">Counting</div>''' + tiles([
    row(ic("touch_app"), "Count touches", "On since 09:12 today", switch()), row(ic("link"), "Precise, through Shevery", "Connected · exact places in every app", CHEVRON),
    row(ic("accessibility_new"), "Basic, when Shevery is off", "Buttons and lists only, less exact", switch())]) + '<div class="head">Privacy</div>' + tiles([
    row(ic("visibility_off"), "Apps not counted", "2 apps", CHEVRON), row(ic("lock"), "Always left out", "Lock screen, and where you tap on the keyboard"),
    row(ic("delete"), "Delete counts", "A day, an app or everything", CHEVRON)]) + '<div class="head">Look</div>' + tiles([
    row(ic("palette"), "Theme", "Dark", CHEVRON), row(ic("info"), "About Pulse", "Version 1.0.0", CHEVRON)])

STATUS = f'<div class="status"><span>21:34</span><span>{ic("wifi", 17, "#E3E3E3")}{ic("battery_charging_full", 17, "#E3E3E3")}</span></div>'
logo = base64.b64encode(open("docs/design/icon-256.png", "rb").read()).decode()
CSS = '''<!doctype html><meta charset="utf-8"><style>
*{box-sizing:border-box}body{margin:0;background:#FAFAFA;font-family:Inter;color:#1C1C1E;width:1420px;padding:44px}
.top{display:flex;gap:18px;align-items:center;margin-bottom:34px}.top img{width:64px;border-radius:16px}.top h2{margin:0;font-size:30px}.top p{margin:4px 0 0;color:#6B6B70;font-size:16px}
.sheet{display:grid;grid-template-columns:repeat(3,412px);gap:44px 48px}.cap{font-size:20px;font-weight:600}.sub{color:#6B6B70;font-size:15px;margin:4px 0 14px}
.ph{position:relative;width:412px;height:892px;border-radius:44px;background:#121212;color:#E3E3E3;overflow:hidden;padding:0 12px;font-size:16px}
.status{display:flex;justify-content:space-between;padding:16px 20px 0;font-size:15px;font-weight:500;height:46px}.status span{display:flex;gap:6px}
h1{font-size:34px;font-weight:500;margin:34px 12px 18px}h1.small{margin-top:14px;margin-bottom:12px}.actions{position:absolute;right:24px;top:58px}.bar{display:flex;padding:14px 12px 6px}.grow{flex:1;min-width:0}
.card{background:#1E1F20;border-radius:24px;padding:16px 18px;margin-bottom:8px}.hero{display:flex;gap:16px;align-items:center}.big{font-size:52px;font-weight:600;line-height:1.1}.s{color:#C4C7C5;font-size:14px;line-height:1.4}.b{font-size:16px}
.legend{display:flex;flex-direction:column;gap:3px;margin-top:12px;font-size:14px;color:#C4C7C5}.legend b{color:#E3E3E3}
.stats{display:grid;grid-template-columns:repeat(3,1fr);gap:8px}.stats .card,.col .card{display:flex;flex-direction:column;gap:3px;padding:14px}.stats b,.col b{font-size:19px;font-weight:600}.stats span,.col span{font-size:13px;color:#C4C7C5}
.line{display:flex;justify-content:space-between;margin-bottom:14px}.bars{display:flex;align-items:flex-end;gap:3px}.bars div{flex:1;background:#2E93A0;border-radius:4px 4px 0 0}.bars .hot{background:#F7D038}.axis{display:flex;justify-content:space-between;color:#8E918F;font-size:12px;border-top:1px solid #444746;padding-top:5px}
.head{color:#C4C7C5;font-size:14px;font-weight:600;margin:16px 16px 8px}.tiles{display:flex;flex-direction:column;gap:2px}.tile{background:#1E1F20;border-radius:4px}.tile:first-child{border-radius:24px 24px 4px 4px}.tile:last-child{border-radius:4px 4px 24px 24px}
.row{display:flex;align-items:center;gap:16px;padding:13px 16px}.row>b{font-weight:600}.app{border-radius:28%;display:grid;place-items:center;color:#fff;font-weight:700;flex:none}
.dock{position:absolute;bottom:22px;left:50%;transform:translateX(-50%);display:flex;background:#282A2C;border-radius:32px;padding:8px;gap:4px;box-shadow:0 6px 18px #000a}.dock div{width:68px;height:48px;border-radius:24px;display:grid;place-items:center}.dock .on{background:#474747}
.group{display:flex;gap:2px}.group div{flex:1;height:44px;background:#282A2C;border-radius:8px;display:flex;align-items:center;justify-content:center;gap:6px;font-size:15px;font-weight:500}.group div:first-child{border-radius:22px 8px 8px 22px}.group div:last-child{border-radius:8px 22px 22px 8px}.group .on{background:#E3E3E3!important;color:#1B1B1B;border-radius:22px!important}
.chips{display:flex;gap:8px;margin-bottom:12px}.chip{display:flex;align-items:center;gap:5px;background:#282A2C;border-radius:12px;padding:9px 12px;font-size:14px;font-weight:500;white-space:nowrap}.chip.on{background:#474747}
.phoneheat{position:relative;width:246px;height:533px;margin:0 auto;border-radius:28px;border:2px solid #444746;overflow:hidden;background:#101820}.kb{position:absolute;left:0;right:0;bottom:36px;height:124px;border:1.5px dashed #6B6E70;border-width:1.5px 0;background:#101820;display:flex;align-items:center;justify-content:center;gap:6px;font-size:12px;color:#C4C7C5;padding:0 26px;text-align:center}
.ramp{display:flex;align-items:center;justify-content:center;gap:10px;font-size:12px;color:#C4C7C5;margin:10px 0}.ramp i{width:170px;height:8px;border-radius:4px;background:linear-gradient(90deg,#21B6C9,#63C96F,#F7D038,#F5722A,#C2183F)}.note{display:none}
.meter{height:5px;border-radius:3px;background:#333537;margin:6px 0}.meter i{display:block;height:5px;border-radius:3px;background:#2E93A0}
.apphead{display:flex;gap:16px;align-items:center;padding:4px 12px 16px}.t{font-size:26px;font-weight:500}.two{display:flex;gap:8px;margin-bottom:8px}.mini{width:180px;height:390px;margin:0;flex:none}.col{flex:1;display:flex;flex-direction:column;gap:8px}.col .card{flex:1;margin:0;justify-content:center}
.switch{width:52px;height:32px;border-radius:16px;border:2px solid #8E918F;background:#333537;position:relative;flex:none}.switch i{position:absolute;left:6px;top:6px;width:16px;height:16px;border-radius:8px;background:#8E918F}.switch.on{background:#E3E3E3;border-color:#E3E3E3}.switch.on i{left:22px;top:2px;width:24px;height:24px;border-radius:12px;background:#1B1B1B}
.ring{width:84px;height:84px;border-radius:50%;background:conic-gradient(#2E93A0 62%,#333537 0);display:grid;place-items:center}.ring span{width:64px;height:64px;border-radius:50%;background:#1E1F20;display:grid;place-items:center;font-weight:600}
EXTRA</style>'''


def sheet(title, note, pages, out, extra=""):
    """Writes one page of phone screens: (heading, what it shows, the screen's HTML)."""
    body = "".join(f'<div><div class="cap">{t}</div><div class="sub">{s}</div><div class="ph">{STATUS}{p}</div></div>' for t, s, p in pages)
    top = f'<div class="top"><img src="data:image/png;base64,{logo}"><div><h2>{title}</h2><p>{note}</p></div></div>'
    open(out, "w").write(CSS.replace("EXTRA", extra) + top + '<div class="sheet">' + body + SCRIPT)


SCRIPT = '''</div><script>
const R=[[33,182,201,0],[33,182,201,255],[99,201,111,255],[247,208,56,255],[245,114,42,255],[194,24,63,255]];
const S={all:[[.8,.72,.10,1],[.72,.62,.13,.8],[.5,.97,.07,1],[.2,.97,.05,.45],[.8,.97,.05,.5],[.12,.07,.05,.45],[.9,.07,.05,.4],[.5,.45,.14,.35],[.45,.3,.1,.22],[.25,.6,.08,.2]],
keys:[[.8,.60,.10,1],[.72,.50,.13,.7],[.5,.97,.05,.9],[.2,.97,.05,.45],[.8,.97,.05,.5],[.12,.07,.05,.45],[.9,.07,.05,.4],[.5,.45,.14,.35],[.5,.89,.12,.75],[.26,.765,.05,.8],[.47,.765,.05,.65],[.86,.765,.05,.6],[.1,.81,.05,.6],[.55,.81,.05,.45],[.75,.86,.05,.5],[.95,.86,.04,.7]],
feed:[[.74,.66,.09,1],[.71,.56,.09,.9],[.68,.46,.09,.7],[.64,.36,.09,.4],[.1,.95,.05,.5],[.5,.95,.05,.3],[.9,.95,.05,.45],[.12,.7,.05,.4],[.5,.12,.07,.25]]};
document.querySelectorAll('canvas').forEach(c=>{const w=c.width=180,h=c.height=390,x=c.getContext('2d'),d=x.createImageData(w,h);
for(let j=0;j<h;j++)for(let i=0;i<w;i++){let v=0;for(const[a,b,r,k]of S[c.dataset.heat]){const dx=i/w-a,dy=(j/h-b)*h/w;v+=k*Math.exp(-(dx*dx+dy*dy)/(2*r*r*1.6))}
v=Math.min(1,v)*5;const n=Math.min(4,Math.floor(v)),f=v-n;for(let q=0;q<4;q++)d.data[(j*w+i)*4+q]=R[n][q]+(R[n+1][q]-R[n][q])*f}x.putImageData(d,0,0);c.style.background='#101820'});</script>'''

PAGES = [("1  Today", "Counts, time and busiest hours", today), ("2  Heatmap", "Any app, period and way of holding the phone", heat), ("3  Apps", "Sorted by touches, time or taps a minute", apps),
         ("4  One app", "Tap any app, anywhere", one), ("5  Records", "Bests and milestones", records), ("6  Settings", "What's counted, and what never is", settings)]
if __name__ == "__main__":
    sheet("Pulse 1.0 mockup", "All numbers are made up. App pictures will be the real icons.", PAGES, "build/mock.html")
