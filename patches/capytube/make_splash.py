"""CapyTube's startup animation (Lottie), drawn from the capybara of ic_capy.xml.

The splash CapyTube had as its own app (app/src/main/java/app/capytube/ui/Splash.kt, gone since
2026-12-14), baked frame by frame: the same spring, easings and paint. 432x432 at 60 fps; the app
draws it full width, so the paint reaches the sides of the screen. Run by rebrand.py.
"""
import json
import math
import pathlib
import re

REPO = pathlib.Path(__file__).resolve().parents[2]
RAW = REPO / "patches/patches/src/main/resources/custom-branding/raw"
CAPY = REPO / "app/src/main/res/drawable/ic_capy.xml"

TOKEN = re.compile(r"[a-zA-Z]|-?\d*\.?\d+(?:e-?\d+)?")


def svg_to_lottie(d: str) -> dict:
    """An SVG path of M/L/H/V/C/S/Z (absolute or relative) as a closed Lottie bezier."""
    toks = TOKEN.findall(d)
    i, cmd = 0, None
    x = y = 0.0
    last_c2 = None
    v, tin, tout = [], [], []

    def num():
        nonlocal i
        i += 1
        return float(toks[i - 1])

    def add(px, py):
        v.append([px, py]); tin.append([0, 0]); tout.append([0, 0])

    while i < len(toks):
        if toks[i].isalpha():
            cmd = toks[i]; i += 1
        rel = cmd.islower()
        c = cmd.lower()
        if c == "z":
            if len(v) > 1 and abs(v[-1][0] - v[0][0]) < 1e-6 and abs(v[-1][1] - v[0][1]) < 1e-6:
                tin[0] = tin[-1]; v.pop(); tin.pop(); tout.pop()
            continue
        if c == "m":
            x, y = (x + num(), y + num()) if rel else (num(), num())
            add(x, y); last_c2 = None; cmd = "l" if rel else "L"; continue
        if c in "lhv":
            if c == "l":
                nx, ny = (x + num(), y + num()) if rel else (num(), num())
            elif c == "h":
                nx, ny = (x + num() if rel else num()), y
            else:
                nx, ny = x, (y + num() if rel else num())
            x, y = nx, ny; add(x, y); last_c2 = None; continue
        if c in "cs":
            if c == "c":
                c1 = (x + num(), y + num()) if rel else (num(), num())
            else:
                c1 = (2 * x - last_c2[0], 2 * y - last_c2[1]) if last_c2 else (x, y)
            c2 = (x + num(), y + num()) if rel else (num(), num())
            p = (x + num(), y + num()) if rel else (num(), num())
            tout[-1] = [c1[0] - x, c1[1] - y]
            x, y = p; add(x, y); tin[-1] = [c2[0] - x, c2[1] - y]; last_c2 = c2; continue
        raise ValueError(f"unsupported path command {cmd}")
    return {"ty": "sh", "ks": {"a": 0, "k": {"i": tin, "o": tout, "v": v, "c": True}}}


def static(v):
    return {"a": 0, "k": v}


def keys(frames, ease=(0.25, 0.1, 0.25, 1)):
    """frames: [(t, value list)], each eased in and out."""
    out = []
    for t, s in frames:
        n = len(s)
        out.append({"t": t, "s": s, "o": {"x": [ease[0]] * n, "y": [ease[1]] * n},
                    "i": {"x": [ease[2]] * n, "y": [ease[3]] * n}})
    return {"a": 1, "k": out}


def color(argb: str):
    h = argb[-6:]
    return [int(h[k:k + 2], 16) / 255 for k in (0, 2, 4)]


def transform(anchor=(0, 0), pos=(0, 0), scale=static([100, 100]), opacity=static(100)):
    return {"ty": "tr", "a": static(list(anchor)), "p": static(list(pos)), "s": scale,
            "r": static(0), "o": opacity, "sk": static(0), "sa": static(0)}


def fill_of(attrs: str) -> dict:
    g = re.search(r'startX="([\d.]+)" android:startY="([\d.]+)" android:endX="([\d.]+)" android:endY="([\d.]+)"\s*'
                  r'android:startColor="(#\w+)" android:endColor="(#\w+)"', attrs)
    if g:
        sx, sy, ex, ey, c0, c1 = g.groups()
        return {"ty": "gf", "o": static(100), "r": 1, "t": 1, "s": static([float(sx), float(sy)]),
                "e": static([float(ex), float(ey)]), "g": {"p": 2, "k": static([0, *color(c0), 1, *color(c1)])}}
    solid = re.search(r'android:fillColor="(#\w+)"', attrs).group(1)
    return {"ty": "fl", "o": static(100), "r": 1, "c": static([*color(solid), 1])}


def capy_shapes(tint: str | None):
    """The paths of ic_capy.xml, top first as Lottie wants; `tint` draws them all in one colour."""
    xml = CAPY.read_text(encoding="utf-8")
    groups = []
    for m in re.finditer(r'<path (.*?)(?:/>|</path>)', xml, re.S):
        attrs = m.group(1) + m.group(0)
        d = re.search(r'pathData="([^"]+)"', attrs).group(1)
        d = re.sub(r"a8\.500,8\.500 0 1,1 17,0a8\.500,8\.500 0 1,1 -17,0", "", d)  # ears are circles
        ear = re.match(r"M([\d.]+),([\d.]+)z?$", d)
        if ear:
            shape = {"ty": "el", "p": static([float(ear.group(1)) + 8.5, float(ear.group(2))]), "s": static([17, 17]), "d": 1}
        else:
            shape = svg_to_lottie(d)
        fill = fill_of(attrs) if not tint else fill_of(f'android:fillColor="{tint}"')
        groups.append((shape, fill, d))
    return groups


def spring(t: float, damping: float = 0.45, stiffness: float = 260) -> float:
    """Compose's spring(0.45, 260) from 0 to 1, at t seconds."""
    w = math.sqrt(stiffness)
    wd = w * math.sqrt(1 - damping * damping)
    return 1 - math.exp(-damping * w * t) * (math.cos(wd * t) + damping * w / wd * math.sin(wd * t))


def fast_out_slow_in(p: float) -> float:
    """Compose's FastOutSlowInEasing, cubic-bezier(0.4, 0, 0.2, 1)."""
    p = min(max(p, 0.0), 1.0)
    bx = lambda u: 3 * (1 - u) ** 2 * u * 0.4 + 3 * (1 - u) * u * u * 0.2 + u ** 3
    by = lambda u: 3 * (1 - u) * u * u + u ** 3
    lo, hi = 0.0, 1.0
    for _ in range(40):
        mid = (lo + hi) / 2
        lo, hi = (mid, hi) if bx(mid) < p else (lo, mid)
    return by((lo + hi) / 2)


FPS, STEP = 60, 2  # a keyframe every other frame, eased linearly in between
SWIRL_MS, LEAVE_MS = 1500, 380
END = round((SWIRL_MS + LEAVE_MS) * FPS / 1000)
SIDE = 432
C = SIDE / 2
REACH = 223  # the paint's outer edge (0.968 x REACH) stays inside the square, so nothing is cut
CAPY_SCALE = 256  # the head is 64 % of the launcher foreground, as on the old splash
BLOBS = ["#F7B06C", "#E78E48", "#F2B27A", "#D17F3C"]


def state(frame: int) -> dict:
    """The old splash at one frame: the values its Compose code animated."""
    ms = frame * 1000 / FPS
    spread = fast_out_slow_in(ms / 1100)
    swirl = min(ms / SWIRL_MS, 1.0)
    leave = fast_out_slow_in((ms - SWIRL_MS) / LEAVE_MS) if ms > SWIRL_MS else 0.0
    return {"pop": spring(ms / 1000), "spread": spread, "swirl": swirl, "leave": leave}


def track(values):
    """[(frame, value list)] as linear keyframes."""
    return keys([(f, [round(x, 2) for x in v]) for f, v in values], ease=(0, 0, 1, 1))


def animation(tint: str | None = None, play_cut: str | None = None) -> dict:
    """The splash of CapyTube before it became patches (2026-12-13): the head pops up with a
    springy turn while tangerine paint swirls out from it in soft blobs and a ring of light runs
    out, then the paint fades. The head stays, so the app's own hand-over finds it there.
    tint: one colour for the whole capybara. play_cut: the colour of the play mark then."""
    parts = capy_shapes(tint)
    if play_cut:
        parts[-1] = (parts[-1][0], fill_of(f'android:fillColor="{play_cut}"'), parts[-1][2])
    frames = list(range(0, END, STEP)) + [END]
    states = [(f, state(f)) for f in frames]

    head = [(f, s["pop"]) for f, s in states]
    body = [{"ty": "gr", "nm": f"part {n}", "it": [sh, fl, transform()]} for n, (sh, fl, _) in enumerate(parts)]
    capy = {"ty": "gr", "nm": "capybara", "it": [*reversed(body), {
        **transform((54, 54), (C, C),
                    track([(f, [CAPY_SCALE * (0.4 + 0.6 * p)] * 2) for f, p in head]),
                    track([(f, [100 * min(max(p, 0), 1)]) for f, p in head])),
        "r": track([(f, [(1 - p) * -18]) for f, p in head])}]}

    # A ring of light that runs out from the head, out to the edge of the square.
    ring_color = color(BLOBS[0])
    ring = {"ty": "gr", "nm": "ring", "it": [
        {"ty": "el", "d": 1, "p": static([C, C]),
         "s": track([(f, [2 * C * (0.2 + 0.9 * s["spread"]) / 1.1] * 2) for f, s in states])},
        {"ty": "st", "c": static([*ring_color, 1]), "lc": 2, "lj": 2, "ml": 4,
         "o": track([(f, [35 * (1 - s["spread"])]) for f, s in states]),
         "w": track([(f, [11 * (1 - s["spread"])]) for f, s in states])},
        transform()]}

    # Blobs of paint drift round the head and spread outwards, thinning as they go. Each is a
    # radial gradient of radius 100 at the origin, moved and sized by its group.
    blobs = []
    for i, hex_ in enumerate(BLOBS):
        rgb = color(hex_)
        pos, size, alpha = [], [], []
        for f, s in states:
            angle = (s["swirl"] * 1.4 + i / 4) * 2 * math.pi
            distance = REACH * 0.32 * s["spread"]
            radius = REACH * (0.28 + 0.32 * s["spread"]) * (1 + 0.08 * math.sin((s["swirl"] * 6 + i) * math.pi))
            assert distance + radius <= C, "paint would be cut at the edge of the square"
            pos.append((f, [C + math.cos(angle) * distance, C + math.sin(angle) * distance]))
            size.append((f, [radius] * 2))
            alpha.append((f, [100 * 0.55 * (1.1 - s["spread"] * 0.6) * (1 - s["leave"])]))
        blobs.append({"ty": "gr", "nm": f"paint {i}", "it": [
            {"ty": "el", "d": 1, "p": static([0, 0]), "s": static([200, 200])},
            {"ty": "gf", "o": track(alpha), "r": 1, "t": 2, "s": static([0, 0]), "e": static([100, 0]),
             "h": static(0), "a": static(0), "g": {"p": 2, "k": static([0, *rgb, 1, *rgb, 0, 1, 1, 0])}},
            transform(pos=(0, 0), scale=track(size)) | {"p": track(pos)}]})

    layer = {"ddd": 0, "ind": 1, "ty": 4, "nm": "splash", "sr": 1, "ao": 0, "ip": 0, "op": END, "st": 0, "bm": 0,
             "ks": {"o": static(100), "r": static(0), "p": static([0, 0, 0]),
                    "a": static([0, 0, 0]), "s": static([100, 100, 100])},
             "shapes": [capy, ring, *reversed(blobs)]}
    return {"meta": {"a": "CapyTube", "d": "CapyTube startup animation, made by patches/capytube/make_splash.py"},
            "v": "5.12.1", "fr": FPS, "ip": 0, "op": END, "w": SIDE, "h": SIDE, "nm": "capytube_startup_animation",
            "ddd": 0, "assets": [], "layers": [layer]}


def main():
    (RAW / "morphe_startup_animation.json").write_text(json.dumps(animation(), separators=(",", ":")), encoding="utf-8")
    # The Play icon styles draw a one-colour capybara: tangerine, with the play mark cut out in white.
    (RAW / "morphe_startup_animation_play.json").write_text(
        json.dumps(animation(tint="#FFE98F4A", play_cut="#FFFFFFFF"), separators=(",", ":")), encoding="utf-8")
    for riv in RAW.glob("*.riv"):  # Morphe's glow animations: their logo, not ours.
        riv.unlink()


if __name__ == "__main__":
    main()
