"""Writes CapyTube's launcher and notification icons over the upstream branding files.

Run by rebrand.py. The capybara comes from app/src/main/res/drawable/ic_capy*.xml, so the patched
app wears the same mark as the rest of the Capy apps.
"""
import pathlib
import re

REPO = pathlib.Path(__file__).resolve().parents[2]
RES = REPO / "patches/patches/src/main/resources/custom-branding"
APP_RES = REPO / "app/src/main/res/drawable"

HEAD = '<?xml version="1.0" encoding="utf-8"?>\n<!-- CapyTube icon, written by patches/capytube/make_icons.py. -->\n'
NS = 'xmlns:android="http://schemas.android.com/apk/res/android" xmlns:aapt="http://schemas.android.com/aapt"'
VEC = f'<vector {NS}\n    android:width="108dp" android:height="108dp" android:viewportWidth="108" android:viewportHeight="108">\n'


def body(xml: str) -> str:
    """The paths inside a <vector>."""
    return re.search(r"<vector[^>]*>(.*)</vector>", xml, re.S).group(1).strip("\n") + "\n"


def gradient_rect(top: str, bottom: str) -> str:
    return f"""{VEC}    <path android:pathData="M0,0h108v108h-108z">
        <aapt:attr name="android:fillColor">
            <gradient android:type="linear" android:startX="54" android:startY="0" android:endX="54" android:endY="108"
                android:startColor="{top}" android:endColor="{bottom}" />
        </aapt:attr>
    </path>
</vector>
"""


def solid(color: str) -> str:
    return f'<color xmlns:android="http://schemas.android.com/apk/res/android" android:color="{color}" />\n'


def tinted(mono_body: str, fill: str) -> str:
    """The one-shape capybara (play cut out) in one colour or gradient."""
    if fill.startswith("#"):
        return VEC + mono_body.replace('android:fillColor="#FFFFFFFF"', f'android:fillColor="{fill}"') + "</vector>\n"
    top, bottom = fill.split(">")
    grad = f"""
        <aapt:attr name="android:fillColor">
            <gradient android:type="linear" android:startX="54" android:startY="31" android:endX="54" android:endY="82"
                android:startColor="{top}" android:endColor="{bottom}" />
        </aapt:attr>
    </path>"""
    out = re.sub(r'android:fillColor="#FFFFFFFF"\s*', "", mono_body)
    out = re.sub(r"\s*/>", ">" + grad, out)
    return VEC + out + "</vector>\n"


def main():
    capy = body((APP_RES / "ic_capy.xml").read_text(encoding="utf-8"))
    mono = body((APP_RES / "ic_capy_mono.xml").read_text(encoding="utf-8"))
    full = VEC + capy + "</vector>\n"
    tangerine = "#FFF7B06C>#FFE78E48"

    styles = {
        # style: (background, foreground)
        "light": (gradient_rect("#FFFFFFFF", "#FFFFF1E0"), full),
        "dark": (gradient_rect("#FF2E241D", "#FF17120F"), full),
        "black": (solid("#FF000000"), full),
        "play": (gradient_rect("#FFF7B06C", "#FFE07F38"), tinted(mono, "#FFFFFFFF")),
        "play_black": (solid("#FF000000"), tinted(mono, tangerine)),
    }
    d = RES / "drawable"
    for style, (bg, fg) in styles.items():
        (d / f"morphe_adaptive_background_{style}.xml").write_text(HEAD + bg, encoding="utf-8")
        (d / f"morphe_adaptive_foreground_{style}.xml").write_text(HEAD + fg, encoding="utf-8")

    mono_xml = HEAD + VEC + mono + "</vector>\n"
    # The notification icon: the capybara filling a 24dp status bar icon.
    notif = HEAD + (
        f'<vector {NS}\n    android:width="24dp" android:height="24dp" android:viewportWidth="108" android:viewportHeight="108">\n'
        '    <group android:pivotX="54" android:pivotY="54" android:scaleX="1.65" android:scaleY="1.65" android:translateY="-4.1">\n'
        + mono + "    </group>\n</vector>\n"
    )
    for style in [*styles, "custom"]:
        (d / f"morphe_adaptive_monochrome_{style}.xml").write_text(mono_xml, encoding="utf-8")
        (d / f"morphe_notification_icon_{style}.xml").write_text(notif, encoding="utf-8")

    write_custom_pngs()
    write_settings_icons(mono, capy)
    write_share_icons(mono)
    write_header(capy)


def small_capy(mono: str, color: str, size: str = "24dp") -> str:
    """The one-shape capybara filling a small square icon."""
    return HEAD + (
        f'<vector {NS}\n    android:width="{size}" android:height="{size}" android:viewportWidth="108" android:viewportHeight="108">\n'
        '    <group android:pivotX="54" android:pivotY="54" android:scaleX="1.65" android:scaleY="1.65" android:translateY="-4.1">\n'
        + mono.replace('android:fillColor="#FFFFFFFF"', f'android:fillColor="{color}"') + "    </group>\n</vector>\n"
    )


def write_settings_icons(mono: str, capy: str):
    """The row that opens CapyTube's settings inside YouTube's, and the logo of the About dialog."""
    d = REPO / "patches/patches/src/main/resources/settings/drawable"
    for name, color in {
        "light": "@color/yt_black0", "bold_light": "@color/yt_black0",
        "dark": "@color/yt_white1", "bold_dark": "@color/yt_white1",
        "reddit": "#FF000000",
    }.items():
        (d / f"morphe_settings_icon_{name}.xml").write_text(small_capy(mono, color), encoding="utf-8")
    (d / "morphe_settings_logo.xml").write_text(HEAD + VEC + capy + "</vector>\n", encoding="utf-8")


# The tags of YT Music's lyrics share card, drawn for CapyTube: 24dp, white, 1.5 strokes.
SHARE_TAGS = {
    "bg": ["M5,5h14a1,1 0 0,1 1,1v12a1,1 0 0,1 -1,1h-14a1,1 0 0,1 -1,-1v-12a1,1 0 0,1 1,-1z",
           "M4.5,16.5l4.5,-4.5 3.5,3.5 2.5,-2.5 4.5,4.5", "~M15.5,9.25m-1.25,0a1.25,1.25 0 1,0 2.5,0a1.25,1.25 0 1,0 -2.5,0"],
    "date": ["M5.5,6.5h13a1,1 0 0,1 1,1v11a1,1 0 0,1 -1,1h-13a1,1 0 0,1 -1,-1v-11a1,1 0 0,1 1,-1z",
             "M8.5,4.5v4M15.5,4.5v4M4.5,11h15", "~M8,13.5h2.5v2.5h-2.5z"],
    "weekday": ["M5.5,6.5h13a1,1 0 0,1 1,1v11a1,1 0 0,1 -1,1h-13a1,1 0 0,1 -1,-1v-11a1,1 0 0,1 1,-1z",
                "M8.5,4.5v4M15.5,4.5v4M4.5,11h15",
                "~M7.25,14.5m-1,0a1,1 0 1,0 2,0a1,1 0 1,0 -2,0M12,14.5m-1,0a1,1 0 1,0 2,0a1,1 0 1,0 -2,0M16.75,14.5m-1,0a1,1 0 1,0 2,0a1,1 0 1,0 -2,0"],
    "time": ["M12,4a8,8 0 1,0 0.001,0z", "M12,7.5v4.75l3,2"],
    "guess": ["M12,4a8,8 0 1,0 0.001,0z", "M9.6,9.6a2.5,2.5 0 1,1 3.4,2.3c-0.6,0.3 -1,0.8 -1,1.5v0.6",
              "~M12,16.75m-1,0a1,1 0 1,0 2,0a1,1 0 1,0 -2,0"],
    "mood": ["M12,4a8,8 0 1,0 0.001,0z", "M8.75,13.75c1.75,2 4.75,2 6.5,0",
             "~M9.5,10m-1,0a1,1 0 1,0 2,0a1,1 0 1,0 -2,0M14.5,10m-1,0a1,1 0 1,0 2,0a1,1 0 1,0 -2,0"],
    "hook": ["M15,4.5v9.5a4.5,4.5 0 0,1 -9,0v-1.5l2.5,2", "M13,4.5h4"],
    "keyword": ["M9.5,4.5l-2,15M16.5,4.5l-2,15M5,9h14.5M4.5,15h14.5"],
    "source": ["M9.5,17V6.5l9,-2V15", "M7.25,17m-2.25,0a2.25,2.25 0 1,0 4.5,0a2.25,2.25 0 1,0 -4.5,0",
               "M16.25,15m-2.25,0a2.25,2.25 0 1,0 4.5,0a2.25,2.25 0 1,0 -4.5,0"],
    "story": ["M12,7c-1.75,-1.5 -4.5,-2 -8,-1.5v12c3.5,-0.5 6.25,0 8,1.5c1.75,-1.5 4.5,-2 8,-1.5v-12c-3.5,-0.5 -6.25,0 -8,1.5z",
              "M12,7v12"],
}


def write_share_icons(mono: str):
    d = REPO / "patches/patches/src/main/resources/lyricsbrand/drawable"
    for name, paths in SHARE_TAGS.items():
        body = ""
        for p in paths:
            if p.startswith("~"):  # filled dot or square
                body += f'    <path android:fillColor="#FFFFFFFF" android:pathData="{p[1:]}" />\n'
            else:
                body += ('    <path android:fillColor="@android:color/transparent" android:strokeColor="#FFFFFFFF"'
                         ' android:strokeWidth="1.5" android:strokeLineCap="round" android:strokeLineJoin="round"'
                         f' android:pathData="{p}" />\n')
        xml = HEAD + (f'<vector {NS}\n    android:width="24dp" android:height="24dp"'
                      f' android:viewportWidth="24" android:viewportHeight="24">\n{body}</vector>\n')
        (d / f"morphe_share_{name}_tag.xml").write_text(xml, encoding="utf-8")
    (d / "morphe_lyrics_brand.xml").write_text(small_capy(mono, "#FFFFFFFF"), encoding="utf-8")


FONT = r"C:/Program Files/Android/Android Studio/plugins/design-tools/resources/layoutlib/data/fonts/RobotoFlex-Regular.ttf"


def wordmark_path(text: str, cap_height: float, x: float, baseline: float, tracking: float = -0.02) -> tuple[str, float]:
    """The text as one SVG/Android path in Roboto Flex Bold (OFL), and where it ends."""
    from fontTools.pens.svgPathPen import SVGPathPen
    from fontTools.pens.transformPen import TransformPen
    from fontTools.ttLib import TTFont
    from fontTools.varLib.instancer import instantiateVariableFont

    font = instantiateVariableFont(TTFont(FONT), {"wght": 700, "opsz": 36})
    glyphs, cmap = font.getGlyphSet(), font.getBestCmap()
    scale = cap_height / font["OS/2"].sCapHeight
    pen = SVGPathPen(glyphs, ntos=lambda v: f"{v:.2f}".rstrip("0").rstrip("."))
    for ch in text:
        g = cmap[ord(ch)]
        glyphs[g].draw(TransformPen(pen, (scale, 0, 0, -scale, x, baseline)))
        x += glyphs[g].width * scale + tracking * font["head"].unitsPerEm * scale
    return pen.getCommands(), x


def write_header(capy: str):
    """The logo at the top left of YouTube: the capybara and 'CapyTube', 129x48dp like YouTube's."""
    if not pathlib.Path(FONT).exists():
        print("make_icons: Roboto Flex not found, header left as it is")
        return
    W, H = 516, 192
    icon, gap = 74, 10
    # ic_capy spans 27.5..80.5 x 31..82 of its 108 box: scale that box so the head is `icon` tall.
    s = icon / 51
    tx, ty = 36 - 27.5 * s, (H - icon) / 2 - 31 * s - 2
    text, end = wordmark_path("CapyTube", cap_height=52, x=36 + 53 * s + gap, baseline=H / 2 + 26)
    group = (f'    <group android:scaleX="{s:.4f}" android:scaleY="{s:.4f}" android:translateX="{tx:.2f}" android:translateY="{ty:.2f}">\n'
             + capy + "    </group>\n")
    d = REPO / "patches/patches/src/main/resources/change-header"
    svgs = {}
    for theme, color in {"light": "#FF0F0F0F", "dark": "#FFFFFFFF"}.items():
        xml = HEAD + (f'<vector {NS}\n    android:width="129dp" android:height="48dp"'
                      f' android:viewportWidth="{W}" android:viewportHeight="{H}">\n'
                      + group + f'    <path android:fillColor="{color}" android:pathData="{text}" />\n</vector>\n')
        (d / "drawable" / f"morphe_header_{theme}.xml").write_text(xml, encoding="utf-8")
        svgs[theme] = (f'<svg xmlns="http://www.w3.org/2000/svg" width="{W}" height="{H}" viewBox="0 0 {W} {H}">'
                       + header_svg_icon(s, tx, ty) + f'<path fill="#{color[3:]}" d="{text}"/></svg>')
    print(f"make_icons: header text ends at {end:.0f} of {W}")
    for theme, svg in svgs.items():
        for dpi, h in {"hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}.items():
            render_png(svg, round(W * h / H), h, d / f"drawable-{dpi}" / f"morphe_header_custom_{theme}.png")


def header_svg_icon(s, tx, ty) -> str:
    svg = (REPO / "docs/images/capytube.svg").read_text(encoding="utf-8")
    defs = re.search(r"<defs>.*?</defs>", svg, re.S).group(0)
    defs = re.sub(r"<clipPath.*?</clipPath>", "", defs, flags=re.S)
    paths = re.findall(r"<path[^>]*/>", svg)[1:]  # without the cream background
    return defs + f'<g transform="translate({tx:.2f} {ty:.2f}) scale({s:.4f})">' + "".join(paths) + "</g>"


def render_png(svg: str, w: int, h: int, out: pathlib.Path):
    import shutil, subprocess, tempfile
    browser = next((b for b in BROWSERS if pathlib.Path(b).exists()), None)
    if not browser:
        return
    svg = re.sub(r'width="\d+" height="\d+"', f'width="{w}" height="{h}"', svg, count=1)
    with tempfile.TemporaryDirectory() as tmp:
        page, png = pathlib.Path(tmp) / "p.html", pathlib.Path(tmp) / "p.png"
        page.write_text(f"<html><body style='margin:0;background:transparent'>{svg}</body></html>", encoding="utf-8")
        subprocess.run([browser, "--headless", "--disable-gpu", "--hide-scrollbars",
                        "--default-background-color=00000000", f"--window-size={w},{h}",
                        f"--screenshot={png}", page.as_uri()], check=True, capture_output=True)
        shutil.copy(png, out)


SIZES = {"mdpi": 108, "hdpi": 162, "xhdpi": 216, "xxhdpi": 324, "xxxhdpi": 432}
BROWSERS = [
    r"C:/Program Files/Google/Chrome/Application/chrome.exe",
    r"C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe",
]


def write_custom_pngs():
    """The 'custom' style ships PNGs: drawn from docs/images/capytube.svg by a headless browser."""
    import shutil, subprocess, tempfile

    browser = next((b for b in BROWSERS if pathlib.Path(b).exists()), None)
    if not browser:
        print("make_icons: no Chrome or Edge, custom PNG icons left as they are")
        return
    svg = (REPO / "docs/images/capytube.svg").read_text(encoding="utf-8")
    svg = re.sub(r'viewBox="[^"]*"', 'viewBox="0 0 108 108"', svg)
    svg = svg.replace(' clip-path="url(#r)"', "")  # The launcher masks the layers into its own shape.
    first = re.search(r'<path d="M0,0h108v108h-108z"[^>]*/>', svg).group(0)
    parts = {
        "background": re.sub(r"</svg>$", "", svg.split(first)[0] + first) + "</svg>",
        "foreground": svg.replace(first, ""),
    }
    with tempfile.TemporaryDirectory() as tmp:
        tmp = pathlib.Path(tmp)
        for layer, content in parts.items():
            for dpi, px in SIZES.items():
                page = tmp / f"{layer}_{px}.html"
                sized = re.sub(r'width="\d+" height="\d+"', f'width="{px}" height="{px}"', content)
                page.write_text(f"<html><body style='margin:0;background:transparent'>{sized}</body></html>", encoding="utf-8")
                out = tmp / f"{layer}_{px}.png"
                subprocess.run([browser, "--headless", "--disable-gpu", "--hide-scrollbars",
                                "--default-background-color=00000000", f"--window-size={px},{px}",
                                f"--screenshot={out}", page.as_uri()], check=True, capture_output=True)
                shutil.copy(out, RES / f"mipmap-{dpi}" / f"morphe_adaptive_{layer}_custom.png")


if __name__ == "__main__":
    main()
