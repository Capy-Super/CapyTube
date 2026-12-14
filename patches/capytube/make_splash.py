"""CapyTube's startup animation (Lottie), drawn from the capybara of ic_capy.xml.

The capybara fades in and settles with a small overshoot, then the play mark pops. 432x432 at 60 fps,
the size of the launcher foreground, so it lands where Android's own splash icon was.
Run by rebrand.py.
"""
import json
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


def animation(tint: str | None = None, play_cut: str | None = None) -> dict:
    """tint: one colour for the whole capybara. play_cut: the colour of the play mark then."""
    parts = capy_shapes(tint)
    play_shape, play_fill, _ = parts[-1]
    if play_cut:
        play_fill = fill_of(f'android:fillColor="{play_cut}"')
    # The play mark pops from its centre after the capybara has landed.
    pop = keys([(14, [0, 0]), (28, [118, 118]), (38, [100, 100])])
    play = {"ty": "gr", "nm": "play", "it": [play_shape, play_fill, transform((56.5, 65.8), (56.5, 65.8), pop)]}
    body = [{"ty": "gr", "nm": f"part {n}", "it": [s, f, transform()]} for n, (s, f, _) in enumerate(parts[:-1])]
    capy = {"ty": "gr", "nm": "capybara", "it": [play, *reversed(body),
            transform((54, 56.5), (216, 226), keys([(0, [280, 280]), (16, [412, 412]), (28, [392, 392]), (36, [400, 400])]))]}
    layer = {"ddd": 0, "ind": 1, "ty": 4, "nm": "capybara", "sr": 1, "ao": 0, "ip": 0, "op": 60, "st": 0, "bm": 0,
             "ks": {"o": keys([(0, [0]), (10, [100])]), "r": static(0), "p": static([0, 0, 0]),
                    "a": static([0, 0, 0]), "s": static([100, 100, 100])},
             "shapes": [capy]}
    return {"meta": {"a": "CapyTube", "d": "CapyTube startup animation, made by patches/capytube/make_splash.py"},
            "v": "5.12.1", "fr": 60, "ip": 0, "op": 60, "w": 432, "h": 432, "nm": "capytube_startup_animation",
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
