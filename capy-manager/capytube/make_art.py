"""Capy Manager's icons and wordmark, drawn over the upstream ones. Run by rebrand.py.

The mark is the parcel of the Capy Manager icon (manager/src/main/res/drawable/logo_manager*.xml);
the name is set in Roboto Flex like the CapyTube header (patches/capytube/make_icons.py).
"""
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
REPO = ROOT.parent
RES = ROOT / "app/src/main/res/drawable"
LOGO = REPO / "manager/src/main/res/drawable"
KOTLIN = ROOT / "app/src/main/java/app/morphe/manager/ui/screen/shared/MorpheLogo.kt"

sys.path.insert(0, str(REPO / "patches/capytube"))
from make_icons import wordmark_path, FONT  # noqa: E402

HEAD = '<?xml version="1.0" encoding="utf-8"?>\n<!-- Capy Manager, drawn by capy-manager/capytube/make_art.py. -->\n'
NS = 'xmlns:android="http://schemas.android.com/apk/res/android" xmlns:aapt="http://schemas.android.com/aapt"'


def inner(xml: str) -> str:
    return re.search(r"<vector[^>]*>(.*)</vector>", xml, re.S).group(1).strip("\n") + "\n"


def vector(w, h, vw, vh, body):
    return HEAD + (f'<vector {NS}\n    android:width="{w}dp" android:height="{h}dp"'
                   f' android:viewportWidth="{vw}" android:viewportHeight="{vh}">\n{body}</vector>\n')


def main():
    recolour()
    colour = inner((LOGO / "logo_manager.xml").read_text(encoding="utf-8"))
    outline = inner((LOGO / "logo_manager_mono.xml").read_text(encoding="utf-8"))

    (RES / "ic_launcher_foreground.xml").write_text(vector(108, 108, 108, 108, colour), encoding="utf-8")
    for name, c in {"black": "#FF000000", "white": "#FFFFFFFF"}.items():
        (RES / f"ic_launcher_foreground_{name}.xml").write_text(
            vector(108, 108, 108, 108, outline.replace('#FFFFFFFF', c)), encoding="utf-8")
    # The status bar icon: the parcel, as in the app icon.
    (RES / "ic_notification.xml").write_text(vector(24, 24, 108, 108,
        '    <group android:pivotX="54" android:pivotY="55.5" android:scaleX="1.6" android:scaleY="1.6" android:translateY="-1.5">\n'
        + outline.replace('android:strokeWidth="4"', 'android:strokeWidth="5.5"') + "    </group>\n"), encoding="utf-8")

    # Small white icons: a patches file (also the About logo), patching done, patching failed.
    lid = "M4,3.5h16a1.5,1.5 0 0 1 1.5,1.5v2a1.5,1.5 0 0 1 -1.5,1.5h-16a1.5,1.5 0 0 1 -1.5,-1.5v-2a1.5,1.5 0 0 1 1.5,-1.5z"
    box = "M4,8.5v10a2,2 0 0 0 2,2h12a2,2 0 0 0 2,-2v-10"
    for name, mark in {"ic_mpp": "M12,11v6M9.5,14.5l2.5,2.5 2.5,-2.5", "ic_notification_done": "M8.5,14l2.5,2.5 4.5,-4.5",
                       "ic_notification_failed": "M9.75,11.75l4.5,4.5M14.25,11.75l-4.5,4.5"}.items():
        body = "".join(f'    <path android:strokeColor="#FFFFFFFF" android:strokeWidth="1.8" android:strokeLineCap="round"'
                       f' android:strokeLineJoin="round" android:pathData="{d}" />\n' for d in (lid + box, mark))
        (RES / f"{name}.xml").write_text(vector(24, 24, 24, 24, body), encoding="utf-8")

    # CapyTube's icon, on its cream disc, for the CapyTube card and the ring.
    capy = inner((REPO / "app/src/main/res/drawable/ic_capy.xml").read_text(encoding="utf-8"))
    disc = ('    <path android:pathData="M54,8a46,46 0 1,1 -0.01,0z">\n'
            '        <aapt:attr name="android:fillColor">\n'
            '            <gradient android:type="linear" android:startX="54" android:startY="8" android:endX="54" android:endY="100"\n'
            '                android:startColor="#FFFFFFFF" android:endColor="#FFFFF1E0" />\n'
            '        </aapt:attr>\n    </path>\n')
    (RES / "capytube_logo.xml").write_text(vector(108, 108, 108, 108,
        disc + '    <group android:pivotX="54" android:pivotY="56.5" android:scaleX="1.25" android:scaleY="1.25">\n' + capy + "    </group>\n"),
        encoding="utf-8")

    if not pathlib.Path(FONT).exists():
        print("make_art: Roboto Flex not found, wordmark left as it is")
        return
    # The wordmark: the parcel, then "Capy Manager", 106 units tall like the upstream one.
    H, s = 106, 1.62
    tx, ty = 4 - 27 * s, 13 - 31 * s
    letter_w = 4 + 54 * s
    text, end = wordmark_path("Capy Manager", cap_height=50, x=letter_w + 12, baseline=H / 2 + 25)
    W = round(end + 6)
    group = (f'    <group android:scaleX="{s}" android:scaleY="{s}" android:translateX="{tx:.2f}" android:translateY="{ty:.2f}">\n'
             + colour + "    </group>\n")
    dp_w = round(32 * W / H)
    (RES / "ic_morphe_wordmark_letter.xml").write_text(vector(dp_w, 32, W, H, group), encoding="utf-8")
    (RES / "ic_morphe_wordmark_text.xml").write_text(
        vector(dp_w, 32, W, H, f'    <path android:fillColor="#FFFFFFFF" android:pathData="{text}" />\n'), encoding="utf-8")

    k = KOTLIN.read_text(encoding="utf-8")
    k = re.sub(r"WORDMARK_ASPECT_RATIO = [\d.]+f / 106f", f"WORDMARK_ASPECT_RATIO = {W}f / 106f", k)
    k = re.sub(r"WORDMARK_LETTER_SHARE = [\d.]+f", f"WORDMARK_LETTER_SHARE = {letter_w / W:.3f}f", k)
    KOTLIN.write_text(k, encoding="utf-8")
    print(f"make_art: wordmark {W}x{H}")


if __name__ == "__main__":
    main()


# CapyTube's tangerine as a Material 3 scheme (seed #E78E48), in place of the upstream blue.
PALETTE = {
    "MorpheBrandBlue": "E78E48", "MorpheBrandTeal": "F7B06C",
    "theme_light_primary": "9A4600", "theme_light_onPrimary": "FFFFFF", "theme_light_primaryContainer": "FFDBC9",
    "theme_light_onPrimaryContainer": "321200", "theme_light_secondary": "765848", "theme_light_onSecondary": "FFFFFF",
    "theme_light_secondaryContainer": "FFDBCA", "theme_light_onSecondaryContainer": "2B160A",
    "theme_light_tertiary": "646032", "theme_light_onTertiary": "FFFFFF", "theme_light_tertiaryContainer": "EBE4AA",
    "theme_light_onTertiaryContainer": "1F1C00", "theme_light_background": "FFF8F5", "theme_light_onBackground": "221A15",
    "theme_light_surface": "FFF8F5", "theme_light_onSurface": "221A15", "theme_light_surfaceVariant": "F4DED4",
    "theme_light_onSurfaceVariant": "52443C", "theme_light_outline": "85736B", "theme_light_inverseOnSurface": "FFEDE5",
    "theme_light_inverseSurface": "382E29", "theme_light_inversePrimary": "FFB68C", "theme_light_surfaceTint": "9A4600",
    "theme_light_outlineVariant": "D7C2B9", "theme_light_surfaceContainerLowest": "FFFFFF",
    "theme_light_surfaceContainerLow": "FFF1EA", "theme_light_surfaceContainer": "FCEAE2",
    "theme_light_surfaceContainerHigh": "F6E5DC", "theme_light_surfaceContainerHighest": "F0DFD7",
    "theme_light_surfaceBright": "FFF8F5", "theme_light_surfaceDim": "E8D7CF",
    "theme_dark_primary": "FFB68C", "theme_dark_onPrimary": "532200", "theme_dark_primaryContainer": "763300",
    "theme_dark_onPrimaryContainer": "FFDBC9", "theme_dark_secondary": "E6BEAB", "theme_dark_onSecondary": "432B1E",
    "theme_dark_secondaryContainer": "5C4133", "theme_dark_onSecondaryContainer": "FFDBCA",
    "theme_dark_tertiary": "CFC891", "theme_dark_onTertiary": "353107", "theme_dark_tertiaryContainer": "4C481C",
    "theme_dark_onTertiaryContainer": "EBE4AA", "theme_dark_background": "1A120D", "theme_dark_onBackground": "F0DFD7",
    "theme_dark_surface": "1A120D", "theme_dark_onSurface": "F0DFD7", "theme_dark_surfaceVariant": "52443C",
    "theme_dark_onSurfaceVariant": "D7C2B9", "theme_dark_outline": "A08D84", "theme_dark_inverseOnSurface": "382E29",
    "theme_dark_inverseSurface": "F0DFD7", "theme_dark_inversePrimary": "9A4600", "theme_dark_surfaceTint": "FFB68C",
    "theme_dark_outlineVariant": "52443C", "theme_dark_surfaceContainerLowest": "140D09",
    "theme_dark_surfaceContainerLow": "221A15", "theme_dark_surfaceContainer": "271E19",
    "theme_dark_surfaceContainerHigh": "322823", "theme_dark_surfaceContainerHighest": "3D332D",
    "theme_dark_surfaceBright": "423731", "theme_dark_surfaceDim": "1A120D",
}


def recolour():
    p = ROOT / "app/src/main/java/app/morphe/manager/ui/theme/Color.kt"
    t = p.read_text(encoding="utf-8")
    for name, hex6 in PALETTE.items():
        t, n = re.subn(rf"(val {name} = Color\(0xFF)[0-9A-Fa-f]{{6}}\)", rf"\g<1>{hex6})", t)
        if n != 1:
            print(f"make_art: colour {name} not found")
    p.write_text(t, encoding="utf-8")
