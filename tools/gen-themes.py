#!/usr/bin/env python3
"""Generates the theme data of all apps from the web ui-kit.

Usage: tools/gen-themes.py <ui-kit/tema directory>   (reads tema.css and tema.js)
Writes core/ui ThemeData.kt (Compose apps) and Portal Palet.java (plain Java build).
"""
import math, os, re, sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
KIT = sys.argv[1]
css = open(os.path.join(KIT, 'tema.css'), encoding='utf-8').read()
js = open(os.path.join(KIT, 'tema.js'), encoding='utf-8').read()

ids = re.findall(r"'([a-z]+)'", re.search(r"var LISTE = \[(.*?)\]", js).group(1))
light = set(re.findall(r"(\w+):", re.search(r"var ACIK = \{(.*?)\}", js).group(1)))
name_tr = dict(re.findall(r"(\w+): '([^']*)'", re.search(r"var AD = \{(.*?)\};", js).group(1)))
name_en = dict(sistem='System', sakura='Sakura', safak='Dawn Balloons', limon='Lemon Grove', kraft='Kraft Paper',
               zeytin='Olive Grove', bambu='Bamboo Garden', gelincik='Poppy Field', cini='Iznik Tile',
               mimar='Blueprint', lavanta='Lavender Field', mermer='Marble', dalga='Great Wave',
               takimyildiz='Constellation', uzay='Space', mor='Violet Sky', gravur='Engraving',
               kutup='Northern Lights', derin='Deep Sea', yagmur='Rainy Night', kar='Snow Forest',
               bocek='Fireflies', neon='Neon Sunset', col='Desert Night', fosfor='Phosphor Terminal')
assert len(ids) == 25 and set(ids) == set(name_en) == set(name_tr)

# ---- colours -----------------------------------------------------------------
def color(v):
    v = v.strip()
    m = re.fullmatch(r"#([0-9a-fA-F]{6})", v)
    if m:
        return 0xFF000000 | int(m.group(1), 16)
    m = re.fullmatch(r"color-mix\(in srgb,\s*(#[0-9a-fA-F]{6}) (\d+)%,\s*transparent\)", v)
    if m:
        return (round(int(m.group(2)) * 2.55) << 24) | (color(m.group(1)) & 0xFFFFFF)
    m = re.fullmatch(r"rgb\((\d+) (\d+) (\d+) / (\.\d+)\)", v)
    if m:
        r, g, b = (int(m.group(i)) for i in (1, 2, 3))
        return (round(float(m.group(4)) * 255) << 24) | r << 16 | g << 8 | b
    raise ValueError(v)

def over(top, bottom):
    a = (top >> 24) / 255
    return 0xFF000000 | sum(round((top >> s & 255) * a + (bottom >> s & 255) * (1 - a)) << s for s in (16, 8, 0))

def lum(c):
    def ch(x):
        x /= 255
        return x / 12.92 if x <= .03928 else ((x + .055) / 1.055) ** 2.4
    return .2126 * ch(c >> 16 & 255) + .7152 * ch(c >> 8 & 255) + .0722 * ch(c & 255)

def contrast(a, b):
    hi, lo = sorted((lum(a), lum(b)), reverse=True)
    return (hi + .05) / (lo + .05)

def variables(theme):
    out = {}
    for body in re.findall(r'html\[data-tema="%s"\]\{([^}]*)\}' % theme, css):
        for k, v in re.findall(r"--color-([a-z0-9-]+):\s*([^;]+)", body):
            out[k] = v
        # later blocks only override (gravur), except takimyildiz whose first block is complete
    return out

ORDER = ['bg', 'surface', 'surface-2', 'well', 'line', 'ink', 'ink-2', 'ink-3', 'accent', 'accent-ink', 'on-accent',
         'accent-soft', 'ok', 'warn', 'danger', 'info']
pal = {t: {k: color(variables(t)[k]) for k in ORDER} for t in ids if t != 'sistem'}
for t, p in pal.items():
    assert contrast(p['ink'], p['bg']) >= 4.5 and contrast(p['ink'], p['surface']) >= 4.5, t
    assert contrast(p['on-accent'], p['accent']) >= 4.5, t

# ---- icons: SVG path data -> absolute M/L/C/Z so every platform can read it ----
def arc(x1, y1, rx, ry, phi, large, sweep, x2, y2):
    if (x1, y1) == (x2, y2):
        return []
    rx, ry, phi = abs(rx), abs(ry), math.radians(phi)
    c, s = math.cos(phi), math.sin(phi)
    dx, dy = (x1 - x2) / 2, (y1 - y2) / 2
    xp, yp = c * dx + s * dy, -s * dx + c * dy
    lam = xp * xp / (rx * rx) + yp * yp / (ry * ry)
    if lam > 1:
        rx, ry = rx * math.sqrt(lam), ry * math.sqrt(lam)
    num = rx * rx * ry * ry - rx * rx * yp * yp - ry * ry * xp * xp
    co = math.sqrt(max(0, num / (rx * rx * yp * yp + ry * ry * xp * xp)))
    if large == sweep:
        co = -co
    cxp, cyp = co * rx * yp / ry, -co * ry * xp / rx
    cx, cy = c * cxp - s * cyp + (x1 + x2) / 2, s * cxp + c * cyp + (y1 + y2) / 2
    t1 = math.atan2((yp - cyp) / ry, (xp - cxp) / rx)
    dt = math.atan2((-yp - cyp) / ry, (-xp - cxp) / rx) - t1
    if sweep and dt < 0:
        dt += 2 * math.pi
    if not sweep and dt > 0:
        dt -= 2 * math.pi
    n = max(1, math.ceil(abs(dt) / (math.pi / 2)))
    d = dt / n
    k = 4 / 3 * math.tan(d / 4)
    def pt(a, da=0):
        ex, ey = rx * (math.cos(a) - da * math.sin(a)), ry * (math.sin(a) + da * math.cos(a))
        return c * ex - s * ey + cx, s * ex + c * ey + cy
    return [('C', *pt(t1 + i * d, k), *pt(t1 + (i + 1) * d, -k), *pt(t1 + (i + 1) * d)) for i in range(n)]

def normalize(data):
    tok = re.findall(r"[A-Za-z]|-?(?:\d+\.?\d*|\.\d+)", data)
    out, i, cmd = [], 0, None
    x = y = sx = sy = 0.0
    last = None  # previous cubic control point
    def take(n):
        nonlocal i
        v = [float(t) for t in tok[i:i + n]]
        i += n
        return v
    while i < len(tok):
        if tok[i].isalpha():
            cmd = tok[i]
            i += 1
        u, rel = cmd.upper(), cmd.islower()
        ox, oy = (x, y) if rel else (0, 0)
        ctrl = None
        if u == 'Z':
            out.append(('Z',))
            x, y = sx, sy
        elif u == 'M':
            a, b = take(2)
            x, y = sx, sy = ox + a, oy + b
            out.append(('M', x, y))
            cmd = 'l' if rel else 'L'
        elif u in 'LHV':
            if u == 'L':
                a, b = take(2)
                x, y = ox + a, oy + b
            elif u == 'H':
                x = ox + take(1)[0]
            else:
                y = oy + take(1)[0]
            out.append(('L', x, y))
        elif u in 'CS':
            if u == 'C':
                a, b = take(2)
                c1 = (ox + a, oy + b)
            else:
                c1 = (2 * x - last[0], 2 * y - last[1]) if last else (x, y)
            a, b, e, f = take(4)
            ctrl = (ox + a, oy + b)
            x, y = ox + e, oy + f
            out.append(('C', *c1, *ctrl, x, y))
        elif u == 'Q':
            a, b, e, f = take(4)
            q, end = (ox + a, oy + b), (ox + e, oy + f)
            out.append(('C', x + 2 / 3 * (q[0] - x), y + 2 / 3 * (q[1] - y),
                        end[0] + 2 / 3 * (q[0] - end[0]), end[1] + 2 / 3 * (q[1] - end[1]), *end))
            x, y = end
        elif u == 'A':
            rx, ry, phi, large, sweep, e, f = take(7)
            end = (ox + e, oy + f)
            out += arc(x, y, rx, ry, phi, int(large), int(sweep), *end)
            x, y = end
        else:
            raise ValueError(cmd)
        last = ctrl
    num = lambda v: ('%.2f' % v).rstrip('0').rstrip('.').replace('-0', '-0') or '0'
    return ' '.join(' '.join([s[0]] + [num(v) for v in s[1:]]) for s in out)

icon_block = re.search(r"var IKON = \{.*?\n(.*?)\n  \};", js, re.S).group(1)
icons = {}
for theme, markup in re.findall(r"^    (\w+): '(.*)',?$", icon_block, re.M):
    parts = [normalize(d) for d in re.findall(r' d="([^"]+)"', markup)]
    for cx, cy, r in re.findall(r'<circle cx="([\d.]+)" cy="([\d.]+)" r="([\d.]+)"', markup):
        cx, cy, r = float(cx), float(cy), float(r)
        parts.append(normalize(f"M{cx - r} {cy}a{r} {r} 0 1 0 {2 * r} 0a{r} {r} 0 1 0 {-2 * r} 0Z"))
    icons[theme] = ' '.join(parts)
assert set(icons) == set(ids)

# ---- outputs -----------------------------------------------------------------
NOTE = 'Generated by tools/gen-themes.py from the web ui-kit; do not edit by hand.'
hx = lambda c: '0x%08X' % c
up = lambda t: 'SYSTEM' if t == 'sistem' else t.upper()

kt = ['// ' + NOTE, 'package io.github.makolay322.core.ui.theme', '', 'import androidx.compose.ui.graphics.Color', '',
      '/** The 25 themes, in picker order. [light] is null when the theme follows the device. */',
      'enum class ThemePreset(', '    val key: String,', '    val nameEn: String,', '    val nameTr: String,',
      '    val light: Boolean?,', '    /** Flat 24x24 icon as absolute M/L/C/Z path data. */', '    val icon: String,', ') {']
for t in ids:
    flag = 'null' if t == 'sistem' else str(t in light).lower()
    kt.append(f'    {up(t)}("{"system" if t == "sistem" else t}", "{name_en[t]}", "{name_tr[t]}", {flag}, "{icons[t]}"),')
kt[-1] = kt[-1][:-1] + ';'
kt += ['', '    companion object {', '        fun fromKey(key: String?): ThemePreset {',
       '            val wanted = key?.trim()?.lowercase()',
       '            return entries.firstOrNull { it.key == wanted } ?: SYSTEM', '        }', '',
       '        fun available(): List<ThemePreset> = entries', '    }', '}', '',
       '/** Palettes of the fixed themes (System and Takımyıldız are defined in KolayColors.kt). */',
       'internal val FixedThemeColors: Map<ThemePreset, KolayColors> = mapOf(']
for t in ids:
    if t in ('sistem', 'takimyildiz'):
        continue
    p = pal[t]
    primary, on_primary = p['accent'], p['on-accent']
    if contrast(primary, p['surface']) < 3:
        primary, on_primary = p['accent-ink'], p['bg']
    soft = over(p['accent-soft'], p['surface'])
    fields = [('bg', p['bg']), ('surface', p['surface']), ('surface2', p['surface-2']),
              ('line', over(p['line'], p['surface'])), ('ink', p['ink']), ('ink2', p['ink-2']), ('ink3', p['ink-3']),
              ('primary', primary), ('onPrimary', on_primary), ('primarySoft', soft), ('onPrimarySoft', p['ink']),
              ('accent', p['accent']), ('accentInk', p['accent-ink']), ('onAccent', p['on-accent']),
              ('ok', p['ok']), ('warn', p['warn']), ('danger', p['danger']), ('info', p['info'])]
    kt.append(f'    ThemePreset.{up(t)} to KolayColors(')
    kt.append(f'        isDark = {str(t not in light).lower()},')
    kt += [f'        {k} = Color({hx(v)}),' for k, v in fields]
    kt.append('    ),')
kt.append(')')
open(os.path.join(ROOT, 'core/ui/src/main/java/io/github/makolay322/core/ui/theme/ThemeData.kt'), 'w',
     encoding='utf-8').write('\n'.join(kt) + '\n')

java = ['package app.kolay.panel;', '',
        f'/** {NOTE} Saf Java. "sistem" paleti Th\'de: cihaz açık/koyusunu izler. */',
        'final class Palet {', '    private Palet() {}',
        '    static final String[] IDS = {' + ', '.join(f'"{t}"' for t in ids) + '};',
        '    private static final String[][] NAMES = {']
java += [f'        {{"{name_en[t]}", "{name_tr[t]}"}},' for t in ids]
java += ['    };', '    /** 24x24 simge: mutlak M/L/C/Z yol verisi. */', '    private static final String[] ICONS = {']
java += [f'        "{icons[t]}",' for t in ids]
java += ['    };', '    /* sıra: bg surface surface2 well line ink ink2 ink3 accent accentInk onAccent accentSoft ok warn danger info */',
         '    private static final int[][] COLORS = {']
java += ['        {' + ', '.join(hx(pal[t][k]) for k in ORDER) + '},   // ' + t for t in ids if t != 'sistem']
java += ['    };', '',
         '    static int index(String id) { for (int i = 0; i < IDS.length; i++) if (IDS[i].equals(id)) return i; return -1; }',
         '    /** Sabit palet; "sistem" ve bilinmeyen kimlik için null. */',
         '    static int[] colors(String id) { int i = index(id); return i > 0 ? COLORS[i - 1].clone() : null; }',
         '    static String name(String id) { int i = Math.max(0, index(id)); return Language.text(NAMES[i][0], NAMES[i][1]); }',
         '    static String icon(String id) { return ICONS[Math.max(0, index(id))]; }', '}']
open(os.path.join(ROOT, 'apps/portal/app/src/main/java/app/kolay/panel/Palet.java'), 'w',
     encoding='utf-8').write('\n'.join(java) + '\n')
print('ok', len(ids), 'themes,', sum(t in light for t in ids), 'light')
