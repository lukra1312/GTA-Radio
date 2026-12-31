#!/usr/bin/env python3
"""Draws two original scenes per game for the phone's background, in a style that suits the game.

They show generic places without characters, names or logos. Each scene has a back layer and a transparent
front layer, which the app moves at different speeds. Needs rsvg-convert and Pillow.
Usage: draw_scenes.py app/src/main/assets/art/scenes
"""
import io, math, random, subprocess, sys
from pathlib import Path
from PIL import Image, ImageDraw

W, H = 1080, 1920
INK = '#0d0a12'


def poly(points, fill, ink=0, extra=''):
    d = ' '.join(f'{x:.1f},{y:.1f}' for x, y in points)
    edge = f' stroke="{INK}" stroke-width="{ink}" stroke-linejoin="round"' if ink else ''
    return f'<polygon points="{d}" fill="{fill}"{edge} {extra}/>'


def rect(x, y, w, h, fill, ink=0, r=0, extra=''):
    edge = f' stroke="{INK}" stroke-width="{ink}"' if ink else ''
    return f'<rect x="{x:.1f}" y="{y:.1f}" width="{w:.1f}" height="{h:.1f}" rx="{r}" fill="{fill}"{edge} {extra}/>'


def path(d, fill='none', ink=0, colour=INK, extra=''):
    edge = f' stroke="{colour}" stroke-width="{ink}" stroke-linejoin="round" stroke-linecap="round"' if ink else ''
    return f'<path d="{d}" fill="{fill}"{edge} {extra}/>'


def circle(x, y, r, fill, ink=0, extra=''):
    edge = f' stroke="{INK}" stroke-width="{ink}"' if ink else ''
    return f'<circle cx="{x:.1f}" cy="{y:.1f}" r="{r:.1f}" fill="{fill}"{edge} {extra}/>'


def move(x, y, s, body, flip=False):
    return f'<g transform="translate({x} {y}) scale({-s if flip else s} {s})">{body}</g>'


def bands(colours, top=0, bottom=H, wave=0, seed=1):
    """Flat steps of colour, like a poster sky."""
    rng, out, n = random.Random(seed), '', len(colours)
    for i, c in enumerate(colours):
        y = top + (bottom - top) * i / n
        if i == 0 or not wave:
            out += rect(-10, y if i else -10, W + 20, H + 20, c)
            continue
        d, x = f'M-10 {y:.0f}', -10
        while x < W + 10:
            step = rng.randint(140, 340); lift = rng.randint(-wave, wave)
            d += f' q{step / 2:.0f} {lift} {step} 0'; x += step
        out += path(d + f' V{H + 10} H-10 Z', c)
    return out


def cloud(x, y, w, fill, seed=1):
    rng, d, n = random.Random(seed), f'M{x} {y}', 6
    for i in range(n):
        s = w / n; d += f' q{s / 2:.0f} {-rng.randint(25, 70) * (1.4 if 1 < i < 4 else 1):.0f} {s:.0f} 0'
    return path(d + ' Z', fill)


def skyline(base, colour, lights=None, seed=1, low=120, high=460, wide=(60, 130), ink=0, density=.35, side=None, peaks=True):
    rng, out, x = random.Random(seed), '', -30
    while x < W + 30:
        w = rng.randint(*wide); h = rng.randint(low, high)
        out += rect(x, base - h, w + 1, h + 4, colour, ink)
        if side: out += rect(x + w * .62, base - h, w * .38 + 1, h + 4, side)
        top = rng.random()
        if peaks and top < .2: out += poly([(x + w * .3, base - h), (x + w * .5, base - h - 70), (x + w * .7, base - h)], colour, ink)
        elif peaks and top < .4: out += rect(x + w * .46, base - h - 80, 6, 82, colour)
        elif top < .6: out += rect(x + w * .2, base - h - 26, w * .4, 28, colour, ink)
        if lights:
            for yy in range(int(base - h + 18), int(base - 16), 28):
                for xx in range(int(x + 12), int(x + w - 14), 22):
                    if rng.random() < density: out += rect(xx, yy, 10, 14, rng.choice(lights))
        x += w
    return out


def palm(h, trunk, leaf, shade, seed=1, ink=6):
    """Stands on the origin."""
    rng, out = random.Random(seed), ''
    lean = rng.choice((-1, 1)) * h * .1
    out += path(f'M-14 0 Q{lean * .1 - 10:.0f} {-h * .5:.0f} {lean - 7:.0f} {-h:.0f} L{lean + 7:.0f} {-h:.0f} Q{lean * .1 + 14:.0f} {-h * .5:.0f} 16 0 Z', trunk, ink)
    for i in range(1, 11):
        y = -h * i / 11; cx = lean * (i / 11) ** 1.7
        out += path(f'M{cx - 10:.0f} {y:.0f} q10 8 20 0', ink=3)
    size = h * .42
    for i, a in enumerate((-172, -8, -150, -30, -118, -62, 160, 20, -104)):
        a = math.radians(a + rng.randint(-6, 6)); dx, dy = math.cos(a) * size, math.sin(a) * size * .75
        droop = size * .42
        tip = (lean + dx, -h + dy + droop)
        c1 = (lean + dx * .5, -h + dy * 1.15 - size * .12)
        nx, ny = -dy * .1, dx * .1
        d = f'M{lean:.0f} {-h:.0f} Q{c1[0]:.0f} {c1[1]:.0f} {tip[0]:.0f} {tip[1]:.0f} '
        # Jagged lower edge.
        steps = 7
        for k in range(1, steps + 1):
            t = 1 - k / steps
            x = (1 - t) ** 2 * lean + 2 * t * (1 - t) * c1[0] + t * t * tip[0]
            y = (1 - t) ** 2 * -h + 2 * t * (1 - t) * c1[1] + t * t * tip[1]
            tt = t + .5 / steps
            xx = (1 - tt) ** 2 * lean + 2 * tt * (1 - tt) * c1[0] + tt * tt * tip[0]
            yy = (1 - tt) ** 2 * -h + 2 * tt * (1 - tt) * c1[1] + tt * tt * tip[1]
            d += f'L{xx:.0f} {yy + size * .2 * math.sin(math.pi * min(1, tt)) + 8:.0f} L{x:.0f} {y + 5:.0f} '
        out += path(d + 'Z', shade if i % 2 else leaf, ink * .8)
    return out


def car(body, dark, glass='#20222e', light='#ff3b30', kind='sport', ink=9):
    """Seen from behind, about 440 wide, standing on the origin."""
    out = f'<ellipse cx="0" cy="4" rx="245" ry="22" fill="#000" opacity=".45"/>'
    for s in (-1, 1): out += rect(s * 178 - 36, -74, 72, 78, '#15131a', ink, 12)
    if kind == 'sport':
        out += path('M-150 -128 Q-118 -212 -84 -218 H84 Q118 -212 150 -128 Z', body, ink)
        out += path('M-118 -134 Q-92 -196 -72 -200 H72 Q92 -196 118 -134 Z', glass, ink * .7)
        out += path('M-60 -196 L-92 -138 H-40 L-20 -196 Z', '#fff', extra='opacity=".22"')
        out += path('M-216 -40 Q-226 -116 -168 -134 H168 Q226 -116 216 -40 Q214 -24 196 -24 H-196 Q-214 -24 -216 -40 Z', body, ink)
        out += path('M-218 -62 H218 L214 -34 Q212 -24 196 -24 H-196 Q-212 -24 -214 -34 Z', dark)
        out += rect(-196, -152, 392, 14, dark, ink * .7, 6)
    else:
        out += path('M-140 -136 L-112 -226 Q-110 -234 -98 -234 H98 Q110 -234 112 -226 L140 -136 Z', body, ink)
        out += path('M-108 -144 L-90 -210 H90 L108 -144 Z', glass, ink * .7)
        out += path('M-70 -208 L-88 -146 H-44 L-26 -208 Z', '#fff', extra='opacity=".2"')
        out += rect(-214, -142, 428, 112, body, ink, 16)
        out += rect(-212, -76, 424, 44, dark, 0, 10)
        out += rect(-226, -52, 452, 26, '#c9ccd4', ink * .8, 10)
        if kind == 'taxi': out += rect(-46, -262, 92, 30, '#fff3c0', ink * .8, 8)
    for s in (-1, 1):
        x = s * 150 - 46
        out += rect(x, -112, 92, 30, light, ink * .7, 7) + rect(x + 8, -107, 44, 8, '#fff', extra='opacity=".55"')
    out += rect(-48, -78, 96, 34, '#f4f1e6', ink * .6, 4) + rect(-34, -65, 68, 8, '#5a5d70')
    return out


def road(horizon, colour, line, edge, half=60, centre=540, dashes=True, spread=900):
    out = poly([(centre - half, horizon), (centre + half, horizon), (centre + spread, H + 40), (centre - spread, H + 40)], colour)
    for s in (-1, 1):
        out += poly([(centre + s * half, horizon), (centre + s * (half + 5), horizon), (centre + s * (spread + 90), H + 40), (centre + s * spread, H + 40)], edge)
    if dashes:
        t = .04
        while t < 1:
            e = min(1, t * 1.38); y1, y2 = horizon + (H + 40 - horizon) * t, horizon + (H + 40 - horizon) * e
            out += poly([(centre - 16 * t, y1), (centre + 16 * t, y1), (centre + 16 * e, y2), (centre - 16 * e, y2)], line); t *= 1.85
    return out


def pole(h, colour=INK, wires=True):
    out = rect(-8, -h, 16, h, colour) + rect(-90, -h + 40, 180, 12, colour) + rect(-66, -h + 86, 132, 10, colour)
    for x in (-84, -44, 44, 84): out += rect(x - 4, -h + 24, 8, 18, colour)
    return out


def lamp(h, glow, colour=INK):
    return (rect(-6, -h, 12, h, colour) + path(f'M0 {-h} q0 -46 62 -46 h30', ink=11, colour=colour)
            + rect(76, -h - 54, 58, 16, colour, 0, 6) + rect(82, -h - 40, 46, 9, glow, 0, 4)
            + poly([(84, -h - 32), (126, -h - 32), (250, 0), (-20, 0)], glow, extra='opacity=".13"'))


def bridge(base, colour, ink=0, towers=(200, 830), high=520, deck=150):
    out = ''
    for x in towers:
        for s in (-34, 34): out += rect(x + s - 12, base - high, 24, high, colour, ink)
        for y in (high - 30, high * .72, high * .45): out += rect(x - 46, base - y, 92, 22, colour, ink)
    a, b = towers; mid = (a + b) / 2; y0 = base - high + 14; low = base - deck - 30
    for d in (f'M{a} {y0} Q{mid} {2 * low - y0} {b} {y0}', f'M{a} {y0} Q{a - 160} {low} {a - 420} {low}', f'M{b} {y0} Q{b + 160} {low} {b + 420} {low}'):
        out += path(d, ink=10, colour=colour)
    for x in range(int(a) + 30, int(b) - 10, 34):
        t = (x - a) / (b - a); y = (1 - t) ** 2 * y0 + 2 * t * (1 - t) * (2 * low - y0) + t * t * y0
        out += rect(x, y, 3.5, base - deck - y, colour)
    return out + rect(-20, base - deck, W + 40, 26, colour, ink) + rect(-20, base - deck + 38, W + 40, 8, colour)


def ripples(top, colour, seed, n=70, opacity=.5):
    rng, out = random.Random(seed), ''
    for _ in range(n):
        t = rng.random() ** 1.5; y = top + (H - top) * t; w = 40 + 260 * t
        out += rect(rng.randint(-60, W), y, w * rng.uniform(.4, 1), 3 + 9 * t, colour, 0, 4, f'opacity="{opacity}"')
    return out


def boat(body, dark, ink=8):
    return (path('M-250 -66 H262 Q214 -8 150 6 H-216 Z', body, ink) + path('M-234 -30 H238 Q206 -4 150 6 H-216 Z', dark)
            + path('M-90 -66 L-54 -128 H70 L128 -66 Z', '#e9eef5', ink) + path('M-40 -118 H62 L98 -76 H-62 Z', '#27324a', ink * .6)
            + path('M-300 20 q50 -26 100 0 t100 0 t100 0 t100 0 t100 0 t100 0', ink=9, colour='#ffffff', extra='opacity=".8"'))


def building(x, y, w, h, fill, side, window, lit, seed, ink=7, floors=88, trim=None, escape=False):
    """Front of a house whose foot is at y."""
    rng = random.Random(seed); out = rect(x, y - h, w, h, fill, ink) + rect(x + w * .8, y - h, w * .2, h, side)
    out += rect(x - 12, y - h - 18, w + 24, 26, trim or side, ink)
    cols = max(2, int(w // 88)); gap = w / cols
    for r in range(int((h - 60) // floors)):
        for c in range(cols):
            wx, wy = x + gap * c + gap * .24, y - h + 38 + r * floors
            out += rect(wx, wy, gap * .52, floors * .56, lit if rng.random() < .34 else window, ink * .6)
            out += rect(wx - 5, wy + floors * .56, gap * .52 + 10, 8, trim or side)
    if escape:
        ex = x + w * .3
        for r in range(1, int((h - 100) // floors)):
            yy = y - h + 30 + r * floors
            out += rect(ex, yy, w * .46, 7, INK) + rect(ex, yy - 34, w * .46, 4, INK)
            for k in range(8): out += rect(ex + w * .46 * k / 7 - 1.5, yy - 34, 3, 36, INK)
            out += path(f'M{ex + (10 if r % 2 else w * .4):.0f} {yy} L{ex + (w * .4 if r % 2 else 10):.0f} {yy + floors}', ink=5)
    return out


def rain(colour, seed, n=130, opacity=.35):
    rng = random.Random(seed)
    return ''.join(path(f'M{(x := rng.randint(-40, W + 80))} {(y := rng.randint(-60, H))} l-{(k := rng.randint(20, 60)) * .3:.0f} {k * 1.6:.0f}', ink=rng.choice((2, 3)), colour=colour, extra=f'opacity="{opacity}"') for _ in range(n))


def stars(n, seed, bottom, colour='#fff'):
    rng = random.Random(seed)
    return ''.join(circle(rng.randint(0, W), rng.randint(0, bottom), rng.choice((1.5, 2, 3)), colour) for _ in range(n))


def lantern(x, y, s=1, c='#e23a2a', glow='#ffd36a'):
    return move(x, y, s, rect(-3, -60, 6, 34, INK) + rect(-20, -30, 40, 12, '#c8952c', 5) + f'<ellipse cx="0" cy="12" rx="44" ry="34" fill="{c}" stroke="{INK}" stroke-width="6"/>'
                + f'<ellipse cx="0" cy="12" rx="17" ry="33" fill="{glow}" opacity=".8"/>' + rect(-20, 40, 40, 10, '#c8952c', 5) + path('M0 52 v34', ink=6, colour=c))


def vice_city_beach():
    back = bands(['#3a1a78', '#7a2590', '#c4318f', '#f2547f', '#ff8763', '#ffb75c'], 0, 1080, 26, 4)
    back += circle(560, 900, 210, '#ffe28a') + ''.join(rect(330, 880 + i * 34, 460, 8 + i * 3, '#ff8763') for i in range(6))
    back += cloud(-60, 430, 520, '#e0468f', 3) + cloud(620, 290, 560, '#8d2c98', 8)
    back += skyline(1096, '#5a1d7c', ['#ffd36a', '#ff8bd0'], 5, 60, 260) + rect(0, 1090, W, 900, '#2b2f8e') + ripples(1100, '#ff8bb0', 6)
    back += poly([(440, 1100), (690, 1100), (760, 1500), (360, 1500)], '#ffb75c', extra='opacity=".35"')
    front = path(f'M-20 1450 Q400 1370 1100 1480 V1960 H-20 Z', '#f0a45c', 8) + path('M-20 1560 Q500 1480 1100 1580 V1960 H-20 Z', '#d97b4d')
    front += move(150, 1540, 1.5, palm(560, '#5a2a4a', '#134a4c', '#0c2f3c', 2)) + move(960, 1500, 1.25, palm(500, '#5a2a4a', '#134a4c', '#0c2f3c', 5))
    front += move(560, 1760, 1.35, car('#ffffff', '#b9bdd6', light='#ff2f62'))
    return back, front


def deco_front(x, base, w, h, fill, neon, sign, seed):
    out = rect(x, base - h, w, h, fill, 9) + rect(x + w * .36, base - h - 150, w * .28, h + 150, fill, 9)
    for k in range(3): out += rect(x + w * (.42 + k * .06), base - h - 130, 7, h + 60, neon)
    rng = random.Random(seed)
    for r in range(int((h - 190) // 110)):
        yy = base - h + 50 + r * 110
        for side in (0, .66):
            out += rect(x + w * (side + .04), yy, w * .27, 58, '#ffe9a8' if rng.random() < .6 else '#26305e', 6, 24)
            out += rect(x + w * side, yy + 72, w * .34, 9, neon)
    out += rect(x - 20, base - 160, w + 40, 26, neon, 6, 10) + rect(x + 20, base - 132, w - 40, 132, '#1b1440', 6)
    out += f'<text x="{x + w / 2}" y="{base - 172}" font-family="DejaVu Sans" font-weight="bold" font-size="58" letter-spacing="14" text-anchor="middle" fill="{sign}" stroke="{INK}" stroke-width="3">HOTEL</text>'
    return out


def vice_city_strip():
    back = bands(['#0b1040', '#141a62', '#2c2288', '#5a2aa0', '#a035a8'], 0, 1200) + stars(70, 3, 700) + circle(820, 330, 95, '#fff3d0')
    back += skyline(1260, '#1a1658', ['#ff8bd0', '#7fe9ff', '#ffe9a8'], 9, 200, 560)
    front = deco_front(-90, 1500, 520, 820, '#3fa9c9', '#ff5fc0', '#fff', 2) + deco_front(560, 1500, 580, 980, '#f07aa8', '#6ff3ff', '#fff', 7)
    front += rect(-20, 1490, W + 40, 50, '#8a78b8', 8) + rect(-20, 1540, W + 40, 460, '#2a2350')
    front += ''.join(rect(-60 + i * 250, 1720, 150, 14, '#ffe9a8') for i in range(6))
    front += ''.join(rect(random.Random(i).randint(0, W), 1560 + i * 16, 120, 6, ('#ff5fc0', '#6ff3ff')[i % 2], 0, 3, 'opacity=".4"') for i in range(20))
    front += move(490, 1530, 1.15, palm(620, '#1c1440', '#0c4a50', '#08303c', 4)) + move(760, 1850, 1.25, car('#ffd23e', '#c98a1c'))
    return back, front


def hood():
    back = bands(['#e7c069', '#efcf80', '#f6dd9d', '#fbe9bd'], 0, 1150, 18, 2) + circle(790, 520, 120, '#fff6d8')
    back += skyline(1180, '#d9b679', None, 7, 160, 520, ink=0) + path('M-10 1190 Q240 1040 520 1150 T1100 1120 V1960 H-10 Z', '#bf995c')
    front = road(1160, '#4b4238', '#e8b93c', '#c9b38a', 70, 540, spread=760)
    for x, c, s in ((-140, '#8aa07a', 2), (-60, '#b06a4a', 3)):
        front += ''
    for side in (-1, 1):
        for i, (d, c, r) in enumerate(((.30, '#c98a5e', '#6d3a2c'), (.62, '#8fa88c', '#4a4038'))):
            y = 1160 + 520 * d; w = 210 + 620 * d; h = 110 + 300 * d; x = 540 + side * (120 + 700 * d) - (w if side < 0 else 0)
            front += rect(x, y - h, w, h, c, 8) + rect(x + w * .1, y - h * .7, w * .26, h * .36, '#33404a', 7) + rect(x + w * .58, y - h * .75, w * .22, h * .75, '#5b3626', 7)
            front += poly([(x - w * .08, y - h), (x + w * .5, y - h * 1.5), (x + w * 1.08, y - h)], r, 8)
            for k in range(9): front += rect(x - 10 + (w + 20) * k / 9, y - 12, 8, 52 + 40 * d, '#efe6cf')
            front += rect(x - 14, y + 4, w + 28, 9, '#efe6cf')
    for x, y, h in ((70, 1560, 1050), (900, 1380, 700), (300, 1260, 380)): front += move(x, y, 1, pole(h, '#2f241c'))
    front += path('M-20 600 Q40 640 70 556 Q460 860 900 726 Q560 900 300 926', ink=4, colour='#2f241c') + path('M900 726 Q1000 760 1100 700', ink=4, colour='#2f241c')
    front += move(1000, 1640, 1.35, palm(640, '#6b4a2c', '#5d7a34', '#3c5424', 6)) + move(500, 1800, 1.45, car('#b5281e', '#6d140f', kind='low'))
    return back, front


def desert():
    back = bands(['#3b6fa0', '#6fa3b8', '#c9c39a', '#eec27a', '#f0a558'], 0, 1150, 22, 9) + circle(300, 760, 130, '#fff0c0')
    def mesa(x, w, h, c, d): return poly([(x, 1190), (x + w * .14, 1190 - h * .6), (x + w * .2, 1190 - h), (x + w * .8, 1190 - h), (x + w * .86, 1190 - h * .55), (x + w, 1190)], c) + poly([(x + w * .62, 1190 - h), (x + w * .8, 1190 - h), (x + w * .86, 1190 - h * .55), (x + w, 1190), (x + w * .7, 1190)], d)
    back += mesa(-120, 480, 300, '#c06a3c', '#8d4528') + mesa(620, 620, 430, '#b85c34', '#7f3a24') + mesa(330, 330, 190, '#cc7d4a', '#9d5130')
    back += rect(-10, 1180, W + 20, 800, '#dda057')
    front = path('M-20 1240 Q300 1200 540 1220 T1100 1230 V1960 H-20 Z', '#cf8a45') + road(1190, '#54463e', '#f3c83e', '#e9c58a', 34, 560, spread=620)
    def cactus(): return path('M0 0 V-250 M0 -90 H-70 V-170 M0 -130 H70 V-215', ink=58) + path('M0 -4 V-250 M0 -90 H-70 V-170 M0 -130 H70 V-215', ink=42, colour='#4d7a3a') + path('M-9 -10 V-248', ink=5, colour='#7fae58')
    front += move(150, 1560, 1.7, cactus()) + move(950, 1420, 1.05, cactus()) + move(1010, 1750, 1.3, path('M-130 0 Q-110 -90 -20 -110 Q80 -120 130 0 Z', '#9d5130', 8))
    front += move(300, 1330, .5, cactus()) + move(565, 1740, 1.15, car('#2f8a84', '#174f4d', kind='low'))
    for x, y, h in ((860, 1300, 330), (760, 1240, 190)): front += move(x, y, 1, pole(h, '#3a2a20'))
    return back, front


def harbour():
    back = bands(['#050a1c', '#0a1836', '#12305a', '#1d4d78'], 0, 1150) + skyline(1150, '#081226', ['#ffd36a', '#8fb8e8'], 3, 200, 620, density=.18)
    back += bridge(1150, '#0b1a34', 0, (180, 800), 640, 170) + rect(-10, 1150, W + 20, 800, '#0b2342') + ripples(1160, '#5a9ac8', 4, 80, .35)
    front = ''
    for x, s in ((210, 1.5), (850, 1.05)):
        c = '#c2571f' if s > 1.2 else '#3f6d96'
        front += move(x, 1500, s, rect(-90, -520, 22, 520, c, 7) + rect(70, -520, 22, 520, c, 7) + rect(-300, -560, 640, 40, c, 7) + rect(-90, -330, 180, 16, c, 5)
                      + path('M-80 -330 L80 -14 M80 -330 L-80 -14 M0 -760 L-290 -560 M0 -760 L330 -560', ink=8) + poly([(-24, -560), (0, -770), (24, -560)], c, 7) + rect(-190, -520, 6, 210, INK) + rect(-230, -310, 86, 50, '#8c2020', 7))
    front += rect(-20, 1490, W + 40, 470, '#141a26', 8)
    rng = random.Random(2)
    for r in range(3):
        for k in range(5): front += (lambda x, y, c: rect(x, y, 240, 118, c, 8) + ''.join(rect(x + 18 + i * 26, y + 14, 6, 90, '#000', extra='opacity=".28"') for i in range(9)))(-60 + k * 244 + (r % 2) * 40, 1480 + r * 122, rng.choice(('#8c2020', '#1f5a78', '#a8641c', '#3f5a34', '#4a3f6a')))
    return back, front + rain('#bcd8f0', 5)


def red_alley():
    back = bands(['#1a0508', '#3d090d', '#7a1414', '#b32a1a'], 0, 1200) + skyline(1200, '#1d060a', ['#ffb35a'], 11, 300, 760, density=.12)
    front = building(-120, 1620, 420, 1250, '#3a3036', '#1d181e', '#0f0d14', '#ffc05a', 3, escape=True, trim='#5a4a4a') + building(800, 1620, 420, 1420, '#4a2c28', '#241518', '#0f0d14', '#ffc05a', 8, escape=True, trim='#6a4038')
    front += rect(-20, 1010, W + 40, 56, '#2a2a34', 9) + rect(-20, 1066, W + 40, 26, '#15151c')
    for x in range(-20, W, 90): front += path(f'M{x} 1092 l45 -26 l45 26', ink=6)
    for x in (330, 730): front += rect(x, 1080, 44, 560, '#2a2a34', 9)
    front += rect(-60, 830, 700, 176, '#7d8792', 9, 14) + rect(-60, 930, 700, 26, '#a02020') + ''.join(rect(-30 + i * 112, 858, 78, 58, '#ffe2a0', 6, 8) for i in range(6))
    front += poly([(-20, 1960), (300, 1500), (800, 1500), (1100, 1960)], '#1b161c', 8) + ''.join(rect(380 + (i % 2) * 60, 1560 + i * 60, 220, 9, '#c23a24', 0, 4, 'opacity=".5"') for i in range(6))
    front += move(180, 1720, 1.1, rect(-90, -130, 180, 130, '#3f5a34', 8) + rect(-100, -150, 200, 26, '#2c4024', 8))
    return back, front + rain('#e8b0a0', 8, 110, .25)


def taxi_street():
    back = bands(['#7d9a78', '#9db48a', '#c0cb9c', '#dde0b4'], 0, 1150) + skyline(1170, '#86a080', None, 12, 260, 700)
    front = road(1150, '#3f4a42', '#e8c040', '#8a9a80', 60, 560, spread=820)
    front += building(-160, 1500, 400, 1080, '#8c5a40', '#5c382a', '#28342f', '#f4e09a', 4, escape=True) + building(-160, 1700, 230, 560, '#546b5c', '#36483e', '#1d2822', '#f4e09a', 5)
    front += building(840, 1480, 420, 940, '#6d7f70', '#47564b', '#28342f', '#f4e09a', 9) + move(760, 1500, 1, lamp(560, '#fff0b0', '#26302a'))
    front += move(300, 1330, .42, car('#38658a', '#1f3c56', kind='low')) + move(600, 1780, 1.5, car('#f2b51e', '#b0700e', kind='taxi'))
    return back, front


def helicopter():
    c = '#d8e2ea'
    return (path('M-60 -70 Q40 -120 130 -60 Q170 -20 120 30 H-30 Q-90 20 -90 -20 Z', c, 9) + path('M60 -88 Q130 -60 134 -10 H40 Z', '#1f4a6a', 7)
            + path('M-84 -40 L-330 -66 L-334 -40 L-80 4 Z', c, 9) + path('M-330 -66 l-44 -66 l30 -4 l50 72', '#c23a24', 8) + rect(-90, 0, 200, 16, '#c23a24')
            + rect(14, -128, 14, 40, INK) + rect(-330, -138, 700, 10, INK, 0, 5) + path('M-60 34 l-14 44 M80 34 l14 44 M-130 80 H150', ink=11))


def ferry_port():
    back = bands(['#1e3f56', '#2f6a80', '#5a9a9a', '#a8c49a', '#e8d8a0'], 0, 1130, 16, 5) + cloud(480, 380, 620, '#4a8890', 3) + skyline(1140, '#2c5a68', ['#ffe9a8'], 14, 140, 520, density=.2)
    back += rect(-10, 1130, W + 20, 830, '#2d6470') + ripples(1140, '#cfe0b8', 9, 80, .4)
    front = move(560, 640, 1.35, helicopter()) + move(300, 1330, 1.0, rect(-420, -110, 840, 120, '#c2571f', 9, 10) + rect(-360, -230, 700, 124, '#efe9d6', 9) + ''.join(rect(-330 + i * 84, -196, 54, 48, '#26404a', 6) for i in range(8)) + rect(-60, -330, 200, 100, '#efe9d6', 9) + rect(150, -380, 70, 150, '#1c2a30', 8) + rect(150, -350, 70, 26, '#c2571f'))
    front += rect(-20, 1540, W + 40, 420, '#4a4034', 9) + ''.join(rect(-20 + i * 120, 1540, 8, 420, INK) for i in range(10))
    for x in (90, 500, 940): front += rect(x, 1460, 56, 180, '#6d5a42', 9, 8) + rect(x - 8, 1450, 72, 26, '#8a7454', 7, 8)
    return back, front


def marina():
    back = bands(['#2a1758', '#4d2a88', '#8446a8', '#c468b0', '#f09aa8'], 0, 1150, 24, 6) + circle(780, 560, 130, '#ffe6b8') + skyline(1160, '#3f2378', ['#ffe6b8', '#7fe9ff'], 21, 120, 430)
    back += rect(-10, 1150, W + 20, 820, '#4a3a98') + ripples(1160, '#ff9ed0', 12, 90, .45)
    front = move(690, 1290, .7, boat('#f3f3fa', '#a8a0d0')) + move(400, 1560, 1.35, boat('#ff5f9a', '#a82a6a'))
    front += move(60, 1900, 1.7, palm(640, '#2a1746', '#1a5a62', '#103a48', 3)) + rect(700, 1780, 420, 60, '#5a3a5c', 9) + rect(760, 1700, 44, 260, '#3f2744', 8) + rect(980, 1700, 44, 260, '#3f2744', 8)
    return back, front


def causeway():
    back = bands(['#0c1a40', '#1a3a78', '#2f6aa0', '#ff8a7a', '#ffc27a'], 0, 1120) + stars(50, 7, 500) + skyline(1140, '#15275c', ['#ffe6b8', '#ff8bd0', '#7fe9ff'], 31, 180, 600) + rect(-10, 1130, W + 20, 830, '#1d4a86') + ripples(1140, '#ffb08a', 2)
    front = road(1150, '#2b2748', '#ffe08a', '#f0e0e8', 46, 540, spread=560)
    for i, d in enumerate((.12, .28, .55, .95)):
        y = 1150 + 700 * d; s = .28 + 1.35 * d
        for side in (-1, 1): front += move(540 + side * (90 + 640 * d), y, s, palm(560, '#2c1c40', '#1c6a5c', '#114442', i * 2 + (side > 0) + 2))
    front += move(550, 1790, 1.35, car('#37c6d0', '#1a7480'))
    return back, front


def grey_bridge():
    back = bands(['#e9e9ea', '#dcdcde', '#cfcfd2', '#c2c2c6'], 0, 1150, 30, 5) + skyline(1150, '#b2b2b8', None, 17, 220, 720) + skyline(1156, '#9c9ca4', ['#d8d8dc'], 19, 100, 400)
    back += rect(-10, 1150, W + 20, 820, '#aeb0b6') + ripples(1160, '#e6e6ea', 8)
    front = bridge(1240, '#4c4c54', 5, (150, 930), 900, 60) + road(1190, '#5c5c64', '#e0e0e4', '#8a8a92', 80, 540, spread=760)
    for side in (-1, 1): front += path(f'M{540 + side * 130} 1190 L{540 + side * 960} 1700', ink=16, colour='#3c3c44')
    front += move(300, 1400, .5, car('#7a7a82', '#55555c', kind='low', light='#c04038')) + move(620, 1770, 1.45, car('#e8a818', '#a86c0c', kind='taxi'))
    return back, front


def grey_street():
    back = bands(['#d9d9dc', '#c9c9cd', '#b6b6bc'], 0, 1200) + skyline(1210, '#a6a6ae', None, 23, 300, 860) + circle(540, 700, 150, '#ececee')
    front = road(1200, '#4c4c54', '#cfcfd4', '#7a7a82', 60, 540, spread=700)
    front += building(-150, 1640, 430, 1380, '#77777f', '#56565e', '#33333a', '#e8c878', 6, escape=True, trim='#8e8e96') + building(790, 1640, 440, 1240, '#8a8a92', '#64646c', '#33333a', '#e8c878', 12, escape=True, trim='#a2a2aa')
    front += rect(230, 1230, 20, 330, '#2c2c32') + rect(196, 1130, 88, 190, '#2c2c32', 6, 12) + circle(240, 1166, 22, '#c8402c') + circle(240, 1224, 22, '#4a4232') + circle(240, 1282, 22, '#2f4434')
    front += ''.join(f'<ellipse cx="{x}" cy="{y}" rx="{r}" ry="{r * .3:.0f}" fill="#e4e4e8" opacity="{o}"/>' for x, y, r, o in ((520, 1560, 120, .5), (560, 1500, 90, .4), (500, 1440, 70, .35)))
    front += move(560, 1800, 1.4, car('#2a3f66', '#182540', kind='low'))
    return back, front + rain('#ffffff', 3, 120, .5)


def lantern_street():
    back = bands(['#16342e', '#1f5044', '#3a7a5c', '#8aa860', '#e0b850'], 0, 1180) + skyline(1190, '#1f4a40', ['#ffd36a'], 27, 240, 760, density=.2)
    front = road(1190, '#2a2c2a', '#e8c040', '#5a6a50', 60, 540, spread=640)
    front += building(-150, 1640, 420, 1240, '#a84428', '#6d2a1c', '#1f2a28', '#ffd36a', 14, trim='#d8a030') + building(800, 1640, 430, 1340, '#4a7a58', '#2f5040', '#1f2a28', '#ffd36a', 15, trim='#d8a030')
    rng = random.Random(4)
    for x, y, c in ((276, 700, '#e23a2a'), (276, 1080, '#f0b428'), (716, 620, '#2f9a8a'), (716, 1010, '#e23a2a')):
        front += rect(x, y, 86, 300, c, 9, 6) + rect(x + 9, y + 9, 68, 282, 'none', 0, 4, 'stroke="#fff3d0" stroke-width="5"')
        for k in range(3):  # Abstract marks, not real writing.
            cy = y + 58 + k * 92
            for _ in range(4):
                a, b = rng.randint(-24, 4), rng.randint(-26, 22); h = rng.random() < .55
                front += rect(x + 43 + a, cy + b, rng.randint(20, 30) if h else 6, 6 if h else rng.randint(20, 34), '#fff3d0')
    front += path('M150 830 Q540 1010 930 800 M150 1060 Q540 1250 930 1040', ink=5)
    for i, x in enumerate(range(250, 900, 130)):
        front += lantern(x, 940 - abs(x - 540) * .18 + 30, 1.0) + lantern(x + 40, 1180 - abs(x - 500) * .18 + 30, .85, '#f0a028')
    front += move(540, 1780, 1.35, car('#e0641c', '#8f3510'))
    return back, front


def rooftop():
    back = bands(['#1c1238', '#33205c', '#553284', '#8a4a9a', '#d8788a'], 0, 1300, 20, 3) + circle(760, 480, 170, '#ffe9b8') + circle(700, 440, 26, '#f0d090') + circle(810, 540, 38, '#f0d090')
    back += skyline(1360, '#2a1a4c', ['#ffd36a', '#ff8a5a'], 33, 240, 760, density=.28)
    tank = (rect(-130, -260, 14, 260, INK) + rect(116, -260, 14, 260, INK) + rect(-40, -260, 12, 260, INK) + rect(30, -260, 12, 260, INK) + path('M-124 -20 L120 -240 M120 -20 L-124 -240', ink=8)
            + rect(-160, -560, 320, 310, '#8a5a3a', 10) + ''.join(rect(-160 + i * 32, -560, 4, 310, INK) for i in range(1, 10)) + rect(60, -555, 95, 300, '#000', extra='opacity=".25"') + rect(-168, -480, 336, 12, INK) + rect(-168, -350, 336, 12, INK) + poly([(-180, -555), (0, -690), (180, -555)], '#5c3a28', 10))
    front = move(290, 1560, 1.35, tank) + rect(-20, 1540, W + 40, 420, '#3a2a4c', 10) + rect(-20, 1500, W + 40, 64, '#5c447a', 10)
    front += rect(700, 1370, 230, 140, '#7a6a8c', 9) + circle(770, 1440, 46, '#2a1f38', 7) + path('M738 1408 L802 1472 M802 1408 L738 1472', ink=7, colour='#7a6a8c') + rect(850, 1390, 60, 100, '#2a1f38', 6)
    front += path('M620 1500 V1130 M560 1190 H690 M575 1240 H675 M590 1290 H660', ink=10) + ''.join(rect(60 + i * 170, 1640 + (i % 2) * 90, 110, 8, '#5c447a') for i in range(6))
    front += path('M-20 1330 Q200 1420 620 1150 Q860 1300 1100 1260', ink=4)
    return back, front


def hill_view():
    back = bands(['#3f4f9a', '#7a68b0', '#c882a8', '#f0a08a', '#ffc888'], 0, 1120, 26, 8) + cloud(120, 360, 640, '#a878b4', 4) + cloud(540, 620, 700, '#f0a8a0', 7)
    back += path('M-10 1080 Q180 900 420 1010 T820 930 T1100 1000 V1960 H-10 Z', '#8a6aa0') + skyline(1200, '#5f5390', ['#ffe0a0'], 41, 90, 480, (44, 90)) + rect(-10, 1190, W + 20, 800, '#3a3a66')
    rng = random.Random(8)
    for i in range(320):
        t = rng.random() ** 1.3; y = 1200 + 420 * t
        back += rect(rng.randint(0, W), y, 5 + 9 * t, 4 + 5 * t, rng.choice(('#ffd890', '#ffb070', '#fff2cc', '#c8e0ff')))
    front = path('M-20 1560 Q220 1440 520 1540 T1100 1600 V1960 H-20 Z', '#4a3c34', 8) + path('M-20 1690 Q300 1600 640 1700 T1100 1740 V1960 H-20 Z', '#6d5638')
    front += move(170, 1660, 1.75, palm(640, '#4a3428', '#3f6238', '#26422c', 2)) + move(980, 1700, 1.35, palm(560, '#4a3428', '#3f6238', '#26422c', 7))
    for x in range(330, 860, 76): front += rect(x, 1510 + (x - 330) * .1, 14, 110, '#d8d0c0', 5)
    front += path('M320 1530 L870 1586 M320 1574 L870 1630', ink=12, colour='#d8d0c0') + move(620, 1810, 1.25, car('#c8202c', '#7a0f18'))
    return back, front


def pier():
    back = bands(['#2f7ab0', '#5aa4c4', '#a8ccc0', '#f4dca0', '#ffbe7a'], 0, 1130, 14, 6) + circle(250, 800, 110, '#fff6d8') + cloud(520, 330, 620, '#d4e4dc', 5) + rect(-10, 1130, W + 20, 830, '#2f86a0') + ripples(1140, '#ffe8b8', 15, 90, .5)
    cx, cy, r = 680, 800, 270; front = ''
    front += path(f'M{cx} {cy} L{cx - 150} 1180 M{cx} {cy} L{cx + 150} 1180', ink=26) + path(f'M{cx} {cy} L{cx - 150} 1180 M{cx} {cy} L{cx + 150} 1180', ink=14, colour='#e8e4dc')
    front += circle(cx, cy, r, 'none', extra=f'stroke="{INK}" stroke-width="24"') + circle(cx, cy, r, 'none', extra='stroke="#e84a5a" stroke-width="12"') + circle(cx, cy, r * .62, 'none', extra='stroke="#e8e4dc" stroke-width="8"')
    for k in range(12):
        a = math.pi * k / 6; x, y = cx + r * math.cos(a), cy + r * math.sin(a)
        front += path(f'M{cx} {cy} L{x:.0f} {y:.0f}', ink=6, colour='#e8e4dc') + rect(x - 26, y, 52, 44, ('#ffd23e', '#37a8c0', '#e84a5a')[k % 3], 6, 12)
    front += circle(cx, cy, 34, '#ffd23e', 8) + rect(-20, 1170, W + 40, 54, '#9a6a44', 9) + ''.join(rect(x, 1220, 26, 330, '#6d4830', 7) for x in range(30, W, 130)) + ''.join(path(f'M{x} 1240 L{x + 130} 1400 M{x + 130} 1240 L{x} 1400', ink=7) for x in range(43, W, 260))
    front += rect(80, 1040, 240, 134, '#f0e4c8', 9) + poly([(50, 1044), (200, 940), (350, 1044)], '#37a8c0', 9) + ''.join(poly([(80 + i * 60, 1090), (140 + i * 60, 1090), (130 + i * 60, 1124), (90 + i * 60, 1124)], ('#e84a5a', '#fff')[i % 2], 4) for i in range(4))
    front += path('M-20 1580 Q360 1500 1100 1610 V1960 H-20 Z', '#ecc888', 8) + move(960, 1800, 1.5, palm(520, '#7a5434', '#4c8a4a', '#2f5c38', 5))
    front += move(330, 1760, 1.2, path('M0 0 V-300', ink=14, colour='#f4f0e4') + path('M-190 -200 Q0 -420 190 -200 Z', '#e84a5a', 9) + path('M-70 -204 Q0 -400 70 -204 Z', '#fff', 6))
    return back, front


def flamingo(c='#ff6fa8', ink=6):
    return (path('M-8 0 V-150 M22 0 V-80 L44 -110 L22 -150', ink=9, colour='#c43a72') + path('M-70 -160 Q-40 -230 50 -210 Q96 -196 84 -160 Q30 -120 -70 -160 Z', c, ink)
            + path('M66 -190 Q130 -240 92 -300 Q64 -350 104 -372', ink=26) + path('M66 -190 Q130 -240 92 -300 Q64 -350 104 -372', ink=16, colour=c)
            + circle(110, -374, 18, c, ink) + path('M124 -380 q30 2 26 32 q-14 -14 -30 -14 Z', '#241424', 3) + circle(114, -378, 3.5, '#fff'))


def leonida_bay():
    back = bands(['#2c1a6a', '#6a2f9a', '#c0479a', '#ff7a8a', '#ffb87a', '#ffe0a0'], 0, 1100, 30, 11) + circle(540, 960, 180, '#fff2c0') + cloud(-80, 420, 620, '#a03c9c', 5) + cloud(560, 250, 640, '#5c2f94', 9)
    back += skyline(1110, '#5a2a88', ['#ffe0a0', '#ff9ed0', '#7fe9ff'], 51, 120, 520, (40, 84)) + rect(-10, 1104, W + 20, 860, '#e0688a') + rect(-10, 1320, W + 20, 640, '#a84a94') + ripples(1110, '#ffe0a0', 21, 110, .55)
    front = move(800, 1270, .55, boat('#ffffff', '#c0b0d8')) + path('M-20 1700 Q300 1620 620 1700 T1100 1690 V1960 H-20 Z', '#2f3a5a', 8)
    front += move(330, 1730, 1.5, flamingo()) + move(640, 1790, 1.15, flamingo('#ff8ab8'), True) + move(150, 1790, .9, flamingo('#ff5a98'))
    rng = random.Random(3)
    for _ in range(46):
        x = rng.randint(-20, W); h = rng.randint(90, 330); front += path(f'M{x} 1930 q{rng.randint(-30, 30)} {-h * .6:.0f} {rng.randint(-70, 70)} {-h}', ink=9, colour=rng.choice(('#1c5a58', '#2a7a62', '#134044')))
    return back, front + move(990, 1860, 1.6, palm(700, '#3a2248', '#1c6a62', '#124648', 6))


def neon_drive():
    back = bands(['#08102c', '#141a4c', '#33206c', '#6a2a84', '#c03f88'], 0, 1160) + stars(60, 9, 600) + skyline(1180, '#120f3c', ['#ff8bd0', '#7fe9ff', '#ffe9a8', '#b58aff'], 61, 260, 860, (54, 100), density=.42)
    front = road(1170, '#1c1838', '#7fe9ff', '#ff5fc0', 60, 540, spread=700) + ''.join(rect(random.Random(i).randint(200, 820), 1380 + i * 22, 60 + i * 4, 7, ('#ff5fc0', '#7fe9ff', '#ffe9a8')[i % 3], 0, 3, 'opacity=".45"') for i in range(24))
    for side in (-1, 1):
        for i, d in enumerate((.1, .3, .75)): front += move(540 + side * (110 + 640 * d), 1190 + 620 * d, .3 + 1.25 * d, palm(600, '#241446', '#1f8a80', '#145a5c', i * 3 + (side > 0) + 1))
    sign = rect(-10, 0, 20, 330, INK) + rect(-190, -190, 380, 200, '#1c1040', 9, 26) + rect(-172, -172, 344, 164, 'none', 0, 18, 'stroke="#ff5fc0" stroke-width="9"') + '<text x="0" y="-62" font-family="DejaVu Sans" font-weight="bold" font-size="82" text-anchor="middle" fill="#7fe9ff">MOTEL</text>'
    front += move(830, 1130, 1, sign) + move(540, 1790, 1.5, car('#8a3ae0', '#4a1a88', light='#ff2f8a'))
    return back, front


def bus_stop():
    dots = ''.join(circle(x + (y // 44 % 2) * 22, y, 3 + 11 * y / 1100, '#f7d23e') for y in range(20, 1100, 44) for x in range(0, W + 30, 44))
    back = rect(-10, -10, W + 20, H + 20, '#e8402c') + dots + skyline(1240, '#7a1d2c', None, 71, 120, 380, ink=6)
    tower = rect(-80, -820, 160, 820, '#e8dcb8', 10) + rect(-96, -1000, 192, 190, '#e8dcb8', 10) + circle(0, -906, 72, '#fff', 10) + path('M0 -906 V-956 M0 -906 L34 -886', ink=10) + poly([(-104, -1000), (0, -1200), (104, -1000)], '#2c4a78', 10) + ''.join(rect(-50 + k * 40, -770, 18, 700, '#b8a878') for k in range(3))
    front = move(230, 1420, 1.05, tower) + rect(-20, 1400, W + 40, 560, '#20366a', 10) + ''.join(rect(-60 + i * 230, 1800, 130, 22, '#fff') for i in range(6))
    bus = rect(-330, -640, 660, 600, '#d8202c', 12, 34) + ''.join(rect(-292 + k * 122, y, 98, 120, '#cfe8f0', 9, 8) for y in (-590, -320) for k in range(5)) + rect(-330, -430, 660, 62, '#f4ecd8', 8) + rect(-330, -170, 660, 26, '#f7d23e', 6) + ''.join(circle(x, -40, 66, '#15131a', 9) + circle(x, -40, 28, '#c9ccd4', 7) for x in (-200, 200)) + ''.join(path(f'M{-280 + k * 122} -500 l40 -76 h26 l-40 76 Z', '#fff', extra='opacity=".7"') for k in range(5))
    front += move(620, 1760, 1.25, bus)
    return back, front


def river_pop():
    back = rect(-10, -10, W + 20, H + 20, '#f2c81e') + ''.join(poly([(540, 760), (540 + 2000 * math.cos(a), 760 + 2000 * math.sin(a)), (540 + 2000 * math.cos(a + .13), 760 + 2000 * math.sin(a + .13))], '#e8901c') for a in (i * .2618 for i in range(24)))
    back += circle(540, 760, 230, '#fff4d0', 10) + skyline(1190, '#1f3a78', ['#f2c81e'], 77, 90, 330, ink=6, density=.25) + rect(-10, 1190, W + 20, 800, '#1c7a9a') + ripples(1200, '#ffffff', 31, 80, .6)
    front = ''
    for x in (240, 840): front += rect(x - 74, 760, 148, 560, '#c8b48a', 11) + ''.join(rect(x - 40 + k * 46, 830 + r * 120, 28, 72, '#3a2c3c', 6, 14) for k in range(2) for r in range(3)) + poly([(x - 90, 764), (x, 610), (x + 90, 764)], '#2f5a78', 11) + rect(x - 96, 1180, 192, 150, '#a8946a', 11)
    front += rect(240, 800, 600, 34, '#2f8ab0', 10) + path('M-20 1100 Q120 1080 168 800 M912 800 Q960 1080 1100 1100', ink=20, colour='#2f8ab0') + rect(-20, 1120, W + 40, 44, '#d8202c', 10)
    front += move(500, 1090 + 32, .34, car('#1c1c24', '#000', kind='low')) + move(470, 1560, 1.3, boat('#d8202c', '#7a0f18'))
    return back, front


def pixels(draw, colours, seed):
    """Low-resolution picture, enlarged without smoothing."""
    size = (216, 384); image = Image.new('RGBA', size, colours[0]); draw(ImageDraw.Draw(image), random.Random(seed))
    return image.resize((W, H), Image.NEAREST)


def top_car(d, x, y, c, dark, vertical=True, lights=None):
    if vertical:
        d.rectangle((x - 1, y + 3, x + 17, y + 8), '#111'); d.rectangle((x - 1, y + 23, x + 17, y + 28), '#111')
        d.rounded_rectangle((x, y, x + 16, y + 32), 4, c, '#0c0c10'); d.rectangle((x + 3, y + 9, x + 13, y + 13), '#a8d8e8'); d.rectangle((x + 3, y + 14, x + 13, y + 22), dark); d.rectangle((x + 4, y + 23, x + 12, y + 25), '#6090a0')
        d.rectangle((x + 2, y, x + 4, y + 1), '#fff6b0'); d.rectangle((x + 12, y, x + 14, y + 1), '#fff6b0'); d.rectangle((x + 2, y + 31, x + 4, y + 32), '#ff3020'); d.rectangle((x + 12, y + 31, x + 14, y + 32), '#ff3020')
        if lights: d.rectangle((x + 3, y + 16, x + 7, y + 18), '#ff2020'); d.rectangle((x + 9, y + 16, x + 13, y + 18), '#2050ff')
    else:
        d.rounded_rectangle((x, y, x + 32, y + 16), 4, c, '#0c0c10'); d.rectangle((x + 9, y + 3, x + 13, y + 13), '#a8d8e8'); d.rectangle((x + 14, y + 3, x + 22, y + 13), dark)


def top_down(night):
    def ground(d, rng):
        road_c, walk, line = ('#26262e', '#4a4a5a', '#5ad8c0') if night else ('#5a5a5e', '#a8a498', '#e8e0c0')
        d.rectangle((0, 0, 216, 384), walk)
        for x0, x1 in ((70, 146),): d.rectangle((x0, 0, x1, 384), road_c)
        for y0, y1 in ((150, 214),): d.rectangle((0, y0, 216, y1), road_c)
        for y in range(4, 384, 18):
            if not 142 < y < 216: d.rectangle((107, y, 109, y + 9), line)
        for x in range(4, 216, 18):
            if not 62 < x < 148: d.rectangle((x, 181, x + 9, 183), line)
        for k in range(8):
            d.rectangle((74 + k * 9, 138, 78 + k * 9, 147), '#d8d8d0'); d.rectangle((74 + k * 9, 217, 78 + k * 9, 226), '#d8d8d0')
        for _ in range(500): d.point((rng.randint(0, 215), rng.randint(0, 383)), '#00000030' if rng.random() < .5 else road_c)

    def blocks(d, rng):
        roofs = ('#5c2a30', '#2a4a50', '#3a3a58', '#6a4a2a', '#2f5a3a') if night else ('#b05a3c', '#c8a868', '#7a8a9a', '#8a4a3a', '#6a8a5a')
        for x0, x1 in ((-8, 58), (158, 224)):
            for y0, y1 in ((-10, 62), (74, 138), (226, 300), (312, 394)):
                c = rng.choice(roofs); lean = 6 if x0 > 100 else -6
                d.rectangle((x0 + 5, y0 + 6, x1 + 5, y1 + 6), '#00000070'); d.rectangle((x0, y0, x1, y1), '#1a1a20'); d.rectangle((x0 + lean, y0 - 5, x1 + lean, y1 - 7), c, '#101014'); d.rectangle((x0 + lean + 4, y0 - 1, x1 + lean - 4, y1 - 11), None, '#00000060')
                for _ in range(3):
                    vx, vy = rng.randint(x0 + 10, x1 - 16), rng.randint(y0 + 6, y1 - 24); d.rectangle((vx, vy, vx + 9, vy + 8), '#8a8a90' if not night else '#50505c', '#101014'); d.line((vx + 2, vy + 3, vx + 7, vy + 3), '#303036')
                if night: d.rectangle((x0 + lean + 8, y1 - 12, x1 + lean - 8, y1 - 9), rng.choice(('#ff3a6a', '#3affd0', '#ffd23a')))
        for x, y in ((64, 128), (152, 128), (64, 236), (152, 236), (64, 330), (152, 50)):
            if night: d.ellipse((x - 11, y - 11, x + 11, y + 11), '#ffe08a50'); d.ellipse((x - 3, y - 3, x + 3, y + 3), '#fff2c0')
            else: d.ellipse((x - 9, y - 9, x + 9, y + 9), '#3f7a34', '#1f3f1c'); d.ellipse((x - 6, y - 7, x + 1, y - 1), '#6aa850')
        cars = (('#e8c020', '#a88010'), ('#d02828', '#801414')) if not night else (('#20c0a0', '#107060'), ('#c03060', '#701838'))
        top_car(d, 84, 256, *cars[0]); top_car(d, 118, 300, '#e8e8f0', '#303a60', lights=True); top_car(d, 118, 60, '#e8e8f0', '#303a60', lights=True); top_car(d, 84, 20, *cars[1]); top_car(d, 160, 158, *cars[1], vertical=False); top_car(d, 14, 190, *cars[0], vertical=False)
    clear = (0, 0, 0, 0)
    return pixels(ground, ['#5a5a5e'], 3), pixels(blocks, [clear], 5 if night else 4)


def pixel_highway():
    def sky(d, rng):
        for i, c in enumerate(('#20104a', '#4a1a5c', '#8a2a50', '#d04a38', '#f08a30', '#ffc84a')): d.rectangle((0, i * 37, 216, 384), c)
        d.ellipse((78, 136, 138, 196), '#fff0a0')
        for y in range(166, 196, 7): d.rectangle((70, y, 146, y + 2), '#f08a30')
        x = -4
        while x < 216:
            w, h = rng.randint(9, 22), rng.randint(24, 96); d.rectangle((x, 220 - h, x + w, 222), '#2a1440')
            for yy in range(224 - h, 216, 6):
                for xx in range(x + 2, x + w - 2, 4):
                    if rng.random() < .35: d.rectangle((xx, yy, xx + 1, yy + 2), '#ffd860')
            x += w
    def street(d, rng):
        d.rectangle((0, 220, 216, 384), '#5a3a2c'); d.polygon([(98, 220), (118, 220), (236, 384), (-20, 384)], '#38343c')
        for t0, t1 in ((.05, .1), (.15, .24), (.34, .5), (.66, .92)): d.polygon([(108 - 2 * t0, 220 + 164 * t0), (108 + 2 * t0, 220 + 164 * t0), (108 + 4 * t1, 220 + 164 * t1), (108 - 4 * t1, 220 + 164 * t1)], '#ffd23a')
        for s in (-1, 1):
            d.polygon([(108 + s * 11, 220), (108 + s * 13, 220), (108 + s * 140, 384), (108 + s * 128, 384)], '#d8d0c0')
            for t in (.12, .3, .62): x, y, h = 108 + s * (16 + 128 * t), 220 + 164 * t, 34 + 150 * t; d.rectangle((x, y - h, x + 2 + 2 * t, y), '#18141c'); d.rectangle((min(x, x - s * 16 * (t + .4)), y - h, max(x, x - s * 16 * (t + .4)) + 2, y - h + 2), '#18141c'); d.rectangle((x - s * 16 * (t + .4) - 2, y - h + 2, x - s * 16 * (t + .4) + 3, y - h + 5), '#fff0a0')
        def rear(cx, y, w, c, k):
            h = w * .5; d.rectangle((cx - w * .46, y - h * .3, cx - w * .3, y), '#0c0c10'); d.rectangle((cx + w * .3, y - h * .3, cx + w * .46, y), '#0c0c10')
            d.polygon([(cx - w * .34, y - h * .62), (cx - w * .24, y - h), (cx + w * .24, y - h), (cx + w * .34, y - h * .62)], c, '#0c0c10'); d.polygon([(cx - w * .27, y - h * .66), (cx - w * .2, y - h * .93), (cx + w * .2, y - h * .93), (cx + w * .27, y - h * .66)], '#3a5a78')
            d.rectangle((cx - w * .5, y - h * .64, cx + w * .5, y - h * .14), c, '#0c0c10'); d.rectangle((cx - w * .49, y - h * .3, cx + w * .49, y - h * .16), k); d.rectangle((cx - w * .46, y - h * .54, cx - w * .28, y - h * .38), '#ff3020'); d.rectangle((cx + w * .28, y - h * .54, cx + w * .46, y - h * .38), '#ff3020'); d.rectangle((cx - w * .12, y - h * .34, cx + w * .12, y - h * .2), '#f0ead0')
        rear(132, 268, 30, '#3060b0', '#1c3a70'); rear(98, 352, 88, '#e8a020', '#a05c10')
    return pixels(sky, ['#20104a'], 6), pixels(street, [(0, 0, 0, 0)], 7)


def factory():
    back = bands(['#0a1614', '#12302a', '#1f5a44', '#3f8a54', '#a0b850'], 0, 1200, 26, 6) + skyline(1210, '#0e2620', ['#c8e86a'], 81, 160, 480, density=.16)
    front = ''
    for x, h, w in ((90, 1000, 110), (300, 820, 90), (820, 1120, 120)):
        front += poly([(x, 1560), (x + 18, 1560 - h), (x + w - 18, 1560 - h), (x + w, 1560)], '#4a4e4c', 9) + poly([(x + w * .62, 1560 - h), (x + w - 18, 1560 - h), (x + w, 1560), (x + w * .66, 1560)], '#262a2a') + rect(x + 10, 1560 - h, w - 20, 60, '#b02a2a', 8)
        front += ''.join(circle(x + w / 2 + (i * 37) % 70 - 20 + i * 14, 1500 - h - i * 62, 40 + i * 15, '#6a7a5c', extra=f'opacity="{.75 - i * .1:.2f}"') for i in range(6))
    front += rect(-20, 1380, W + 40, 200, '#353a3c', 10) + ''.join(poly([(-20 + i * 220, 1384), (-20 + i * 220, 1270), (200 + i * 220, 1384)], '#484e50', 9) for i in range(5)) + ''.join(rect(20 + i * 130, 1430, 84, 78, '#c8e86a' if i % 3 else '#16201e', 7) for i in range(8))
    front += path('M-20 1200 H480 V1390 M560 1390 V1100 H1100', ink=50) + path('M-20 1200 H480 V1390 M560 1390 V1100 H1100', ink=34, colour='#8a5a34')
    front += rect(-20, 1570, W + 40, 400, '#1f2322', 9) + path('M-20 1700 H1100 M-20 1800 H1100', ink=16, colour='#7a8080') + ''.join(rect(-10 + i * 90, 1680, 26, 150, '#4a3828', 5) for i in range(13))
    return back, front


SCENES = {'gta1': (lambda: top_down(False), pixel_highway), 'london': (bus_stop, river_pop), 'gta2': (lambda: top_down(True), factory), 'gta3': (harbour, red_alley),
          'vc': (vice_city_beach, vice_city_strip), 'sa': (hood, desert), 'lcs': (taxi_street, ferry_port), 'vcs': (marina, causeway), 'iv': (grey_bridge, grey_street),
          'ctw': (lantern_street, rooftop), 'v': (hill_view, pier), 'vi': (leonida_bay, neon_drive)}


def render(layer):
    if isinstance(layer, Image.Image): return layer
    svg = f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {W} {H}" width="{W}" height="{H}">{layer}</svg>'
    return Image.open(io.BytesIO(subprocess.run(['rsvg-convert'], input=svg.encode(), capture_output=True, check=True).stdout)).convert('RGBA')


if __name__ == '__main__':
    out = Path(sys.argv[1]); out.mkdir(parents=True, exist_ok=True)
    for game, scenes in SCENES.items():
        for i, scene in enumerate(scenes, 1):
            back, front = map(render, scene())
            back.convert('RGB').save(out / f'{game}-{i}-back.webp', quality=82, method=6)
            front.save(out / f'{game}-{i}-front.webp', quality=82, method=6)
