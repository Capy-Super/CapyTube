"""Turn the upstream patches into CapyTube's: run from anywhere after every `git subtree pull`.

Upstream: https://github.com/MorpheApp/morphe-patches (branch main).

Idempotent. Changes only what a user sees (texts, app name, package names, the sign-in app, the
bundle's name); copyright headers, NOTICE and internal identifiers stay as GPLv3 section 7 and
upstream merges need them.
"""
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent  # patches/
SRC = ROOT / "patches/src/main"

EXT = "../../../extensions/"
SHARED = EXT + "shared/library/src/main/java/app/morphe/extension/shared/"
ABOUT = SHARED + "settings/preference/about/"
GMS = EXT + "shared-youtube/library/src/main/java/app/morphe/extension/shared/patches/GmsCoreSupportPatch.java"
GLASS = EXT + "shared-youtube/library/src/main/java/app/morphe/extension/shared/patches/glassmenus/"

# Exact edits in code: (file, old, new). A missing `old` is fine once applied, so check `new` too.
CODE = [
    ("kotlin/app/morphe/patches/youtube/misc/gms/Constants.kt",
     '"app.morphe.android.youtube"', '"app.capytube.android.youtube"'),
    ("kotlin/app/morphe/patches/music/misc/gms/Constants.kt",
     '"app.morphe.android.apps.youtube.music"', '"app.capytube.android.apps.youtube.music"'),
    # Capycro-G is app.capytube.android.gms.
    ("kotlin/app/morphe/patches/shared/misc/gms/GmsCoreSupportPatch.kt",
     'GMS_CORE_VENDOR_GROUP_ID = "app.revanced"', 'GMS_CORE_VENDOR_GROUP_ID = "app.capytube"'),
    ("kotlin/app/morphe/patches/all/misc/clone/CloneAppPatch.kt",
     '"$originalPackageName.morphe"', '"$originalPackageName.capytube"'),
    ("kotlin/app/morphe/patches/reddit/misc/settings/SettingsPatch.kt",
     '?.text = "Morphe"', '?.text = "CapyTube"'),
    # CapyTube's own icon, the capybara on cream, unless the user picks another.
    ("kotlin/app/morphe/patches/shared/layout/branding/BaseCustomBrandingPatch.kt",
     'DEFAULT_ICON_STYLE_NAME = "black"', 'DEFAULT_ICON_STYLE_NAME = "light"'),
    ("kotlin/app/morphe/patches/shared/layout/branding/BaseCustomBrandingPatch.kt",
     "and otherwise 'Black'.", "and otherwise 'Light'."),
    # The launcher shows "CapyTube" (preset name 2) out of the box, not YouTube's own name (1).
    ("kotlin/app/morphe/patches/shared/layout/branding/BaseCustomBrandingPatch.kt",
     "val enabledNameIndex = if (useCustomName) numberOfPresetAppNames else 1 // 1 indexing",
     "val enabledNameIndex = if (useCustomName) numberOfPresetAppNames else 2 // 1 indexing, 2 is CapyTube"),
    (EXT + "shared-youtube/library/src/main/java/app/morphe/extension/shared/patches/CustomBrandingPatch.java",
     "                ? numberOfPresetAppNames()\n                : 1;",
     "                ? numberOfPresetAppNames()\n                : 2; // CapyTube"),
    # The Rive glow splash styles animate Morphe's logo: make_splash.py deletes them, and the
    # CapyTube animation (Lottie) becomes the default splash.
    ("kotlin/app/morphe/patches/youtube/layout/theme/SplashAnimationPatch.kt",
     "SplashAnimationIsRiveIncludedFingerprint.method.returnEarly(true)",
     "SplashAnimationIsRiveIncludedFingerprint.method.returnEarly(false)"),
    ("kotlin/app/morphe/patches/youtube/layout/theme/GlowMorpheAnimationPatch.kt",
     "        if (is_21_30_or_greater) {\n            copyResources(",
     "        if (false) { // CapyTube ships no glow animation.\n            copyResources("),
    ("resources/addresources/values/youtube/arrays.xml",
     "        <item>@string/morphe_splash_screen_style_entry_7</item>\n"
     "        <item>@string/morphe_splash_screen_style_entry_8</item>\n", ""),
    ("resources/addresources/values/youtube/arrays.xml",
     "        <item>RIVE_GLOW_MORPHE</item>\n        <item>RIVE_GLOW_MORPHE_2</item>\n", ""),
    # The CapyTube logo at the top of Home, not YouTube's, unless the user picks another.
    (EXT + "youtube/src/main/java/app/morphe/extension/youtube/settings/Settings.java",
     '("morphe_header_logo", HeaderLogo.DEFAULT, true)', '("morphe_header_logo", HeaderLogo.MORPHE, true)'),

    # About dialog: CapyTube's name, colours and links; no calls to the upstream servers. The
    # contributors and supporters tiles become the licence notices (GPLv3 5d wants them in the UI).
    (ABOUT + "AboutDialogStyle.java", 'MORPHE_BLUE = "#1E5AA8"', 'MORPHE_BLUE = "#D9772F"'),
    (ABOUT + "AboutDialogStyle.java", 'MORPHE_TEAL = "#00AFAE"', 'MORPHE_TEAL = "#F7B06C"'),
    (ABOUT + "AboutDialogStyle.java", '"https://morphe.software/close/"', '"https://capytube.invalid/close/"'),
    (ABOUT + "MorpheAboutPreference.java", '<div class=\\"app-name\\">Morphe</div>', '<div class=\\"app-name\\">CapyTube</div>'),
    (ABOUT + "MorpheAboutPreference.java", '"https://morphe.software/credits/"', '"https://capytube.invalid/credits/"'),
    (ABOUT + "MorpheAboutPreference.java", '"https://morphe.software/supporters/"', '"https://capytube.invalid/supporters/"'),
    (ABOUT + "MorpheAboutPreference.java", '"https://morphe.software/manager/"', '"https://capytube.invalid/manager/"'),
    (ABOUT + "MorpheAboutPreference.java",
     '        appendTile(html, CREDITS_LINK_PLACEHOLDER_URL, getString("morphe_settings_about_contributors"),\n'
     '                AboutDialogStyle.linkIcon(CREDITS_LINK_PLACEHOLDER_URL), false);\n'
     '        appendTile(html, SUPPORTERS_LINK_PLACEHOLDER_URL, getString("morphe_settings_about_supporters"),\n'
     '                AboutDialogStyle.linkIcon(SUPPORTERS_LINK_PLACEHOLDER_URL), false);\n',
     '        appendTile(html, MorpheCreditsDialog.LICENSES_LINK_PLACEHOLDER_URL, getString("morphe_settings_about_links_licenses"),\n'
     '                AboutDialogStyle.linkIcon(MorpheCreditsDialog.LICENSES_LINK_PLACEHOLDER_URL), false);\n'),
    (ABOUT + "AboutRoutes.java", 'new MorpheAboutPreference.WebLink("Website", "https://morphe.software")',
     'new MorpheAboutPreference.WebLink("GitHub", "https://github.com/CodeForFee/CapyTube")'),
    (ABOUT + "AboutRoutes.java", "            if (hasFetchedLinks()) return fetchedLinks;\n",
     "            if (true) return NO_CONNECTION_STATIC_LINKS; // CapyTube's links are fixed.\n"
     "            if (hasFetchedLinks()) return fetchedLinks;\n"),
    (ABOUT + "AboutRoutes.java", '"/MorpheApp/morphe-patches/refs/heads/dev/patches-bundle.json"',
     '"/CodeForFee/CapyTube/refs/heads/main/patches/capytube/patches-bundle.json"'),
    (ABOUT + "AboutRoutes.java", '"/MorpheApp/morphe-patches/refs/heads/main/patches-bundle.json"',
     '"/CodeForFee/CapyTube/refs/heads/main/patches/capytube/patches-bundle.json"'),
    (ABOUT + "LicensesDialog.java", 'new License("Morphe", List.of(', 'new License("CapyTube", List.of('),

    # Capy Manager patches the app and keeps it up to date, so it is the one app to open.
    (SHARED + "patches/PatchesUpdateNoticePatch.java", '"app.morphe.manager"', '"app.capytube.manager"'),
    (SHARED + "patches/PatchesUpdateNoticePatch.java", 'WEBSITE_URL = "https://morphe.software"',
     'WEBSITE_URL = "https://github.com/CodeForFee/CapyTube/releases/latest"'),
    (SHARED + "patches/PatchesUpdateNoticePatch.java", "    public static void showNoticeIfNeeded(Activity activity) {\n",
     "    public static void showNoticeIfNeeded(Activity activity) {\n"
     "        if (true) return; // Capy Manager updates the patches by itself.\n"),
    (SHARED + "checks/CheckEnvironmentPatch.java", 'MANAGER("app.morphe.manager",\n                "app.morphe.manager.debug")',
     'MANAGER("app.capytube.manager",\n                "app.capytube.manager.debug")'),
    (SHARED + "patches/ExperimentalAppNoticePatch.java", 'Utils.openLink("https://morphe.software");',
     'Utils.openLink("https://github.com/CodeForFee/CapyTube");'),

    # Sign-in: Capycro-G, signed with the CapyTube key, updated from this repository.
    (GMS, '"https://raw.githubusercontent.com/MorpheApp/MicroG-RE/main/app-release.json"',
     '"https://raw.githubusercontent.com/CodeForFee/CapyTube/main/capycro-g/app-release.json"'),
    (GMS, '"0b6c9515afb195fac59601696ba0a7907a0b217ccf720b43148427ccf64343e7"',
     '"f0ef0dbe75c03fab800c502d8e3fb4cb1886a3c88d15b737e52ca33768f4df37"'),
    (GMS, 'open(context, "https://morphe.software");', 'open(context, "https://github.com/CodeForFee/CapyTube");'),
    (GMS, 'case "app.revanced" -> "https://morphe.software/microg";',
     'case "app.capytube" -> "https://github.com/CodeForFee/CapyTube/releases/latest";'),

    # Names people see outside the settings: Discord status, the download folders, the cast server.
    (EXT + "shared-youtube/library/src/main/java/app/morphe/extension/shared/discordrpc/DiscordRpcPatch.java",
     '("YouTube Morphe")', '("YouTube CapyTube")'),
    (EXT + "shared-youtube/library/src/main/java/app/morphe/extension/shared/discordrpc/DiscordRpcPatch.java",
     '("YouTube Music Morphe")', '("YouTube Music CapyTube")'),
    (EXT + "shared-youtube/library/src/main/java/app/morphe/extension/shared/discordrpc/DiscordRpcPatch.java",
     '("YT Music Morphe")', '("YT Music CapyTube")'),
    (EXT + "shared-youtube/library/src/main/java/app/morphe/extension/shared/patches/OfflineVideoExporter.java",
     '"Morphe music" : "Morphe videos"', '"CapyTube music" : "CapyTube videos"'),
    (EXT + "youtube/src/main/java/app/morphe/extension/youtube/cast/CastStreamServer.java",
     '"Morphe cast server"', '"CapyTube cast server"'),
    # CapyTube's look out of the box: the floating glass navigation bar, glass menus and glass
    # badges on thumbnails (all can be turned off in the settings).
    (EXT + "youtube/src/main/java/app/morphe/extension/youtube/settings/Settings.java", '("morphe_navigation_bar_style", NavigationBarStyle.DEFAULT,', '("morphe_navigation_bar_style", NavigationBarStyle.TRANSLUCENT,'),
    (EXT + "youtube/src/main/java/app/morphe/extension/youtube/settings/Settings.java", '("morphe_navigation_bar_glass", FALSE,', '("morphe_navigation_bar_glass", TRUE,'),
    (EXT + "youtube/src/main/java/app/morphe/extension/youtube/settings/Settings.java", '("morphe_navigation_bar_glass_round", FALSE,', '("morphe_navigation_bar_glass_round", TRUE,'),
    (EXT + "youtube/src/main/java/app/morphe/extension/youtube/settings/Settings.java", '("morphe_feed_glass_badges", FALSE,', '("morphe_feed_glass_badges", TRUE,'),
    (EXT + "shared-youtube/library/src/main/java/app/morphe/extension/shared/settings/SharedYouTubeSettings.java", '("morphe_glass_menus", FALSE,', '("morphe_glass_menus", TRUE,'),
    # Capycro-G does not need to run, or be allowed to autostart: when CapyTube cannot reach it,
    # it opens Capycro-G's invisible wake screen, which starts it (some phones block binding to an
    # app that is not running, but not opening its screen).
    (GMS, "    public static void checkGmsCore(Activity context) {\n",
     "    /** Starts Capycro-G when it is not running, see CapyWakeActivity in Capycro-G. */\n"
     "    private static void wakeGmsCore(Activity context) {\n"
     "        try (var client = context.getContentResolver().acquireContentProviderClient(GMS_CORE_PROVIDER)) {\n"
     "            if (client != null) return;\n"
     "        } catch (Exception ignored) {\n"
     "        }\n"
     "        try {\n"
     "            context.startActivity(new Intent(GMS_CORE_PACKAGE_NAME + \".WAKE\").setPackage(GMS_CORE_PACKAGE_NAME)\n"
     "                    .addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION));\n"
     "            Logger.printInfo(() -> \"Woke GmsCore\");\n"
     "        } catch (Exception ex) {\n"
     "            Logger.printInfo(() -> \"Could not wake GmsCore\", ex);\n"
     "        }\n"
     "    }\n\n"
     "    public static void checkGmsCore(Activity context) {\n"),
    (GMS, "            // Find every MicroG install and verify the installed MicroG-RE is signed by the\n",
     "            wakeGmsCore(context);\n\n"
     "            // Find every MicroG install and verify the installed MicroG-RE is signed by the\n"),
    # Capycro-G does not need to run in the background for CapyTube (its Cloud Messaging is off),
    # so CapyTube does not ask for a battery exemption or warn that it is not running.
    (SHARED + "settings/SharedSettings.java", '("morphe_gms_core_battery_optimization_dialog", TRUE,',
     '("morphe_gms_core_battery_optimization_dialog", FALSE,'),
    # The floating bar covers the title and buttons of a Short, so the Shorts player goes without it
    # (back leaves the Shorts).
    (EXT + "youtube/src/main/java/app/morphe/extension/youtube/settings/Settings.java", '("morphe_hide_shorts_navigation_bar", FALSE,', '("morphe_hide_shorts_navigation_bar", TRUE,'),
    # Fullscreen gestures out of the box: brightness on the left, volume on the right, swipe across to seek.
    (EXT + "youtube/src/main/java/app/morphe/extension/youtube/settings/Settings.java", '("morphe_swipe_left_zone", SwipeZoneAction.OFF,', '("morphe_swipe_left_zone", SwipeZoneAction.BRIGHTNESS,'),
    (EXT + "youtube/src/main/java/app/morphe/extension/youtube/settings/Settings.java", '("morphe_swipe_right_zone", SwipeZoneAction.OFF,', '("morphe_swipe_right_zone", SwipeZoneAction.VOLUME,'),
    (EXT + "youtube/src/main/java/app/morphe/extension/youtube/settings/Settings.java", '("morphe_swipe_seek", FALSE,', '("morphe_swipe_seek", TRUE,'),
    # Vietnamese: seeking is "tua", not "tìm kiếm" (searching).
    ("resources/addresources/values-vi-rVN/youtube/strings.xml",
     '<string name="morphe_swipe_seek_category_title">Tìm kiếm</string>',
     '<string name="morphe_swipe_seek_category_title">Tua video</string>'),
    ("resources/addresources/values-vi-rVN/youtube/strings.xml",
     '<string name="morphe_swipe_seek_title">Vuốt để tìm kiếm</string>',
     '<string name="morphe_swipe_seek_title">Vuốt ngang để tua</string>'),
    ("resources/addresources/values-vi-rVN/youtube/strings.xml",
     '<string name="morphe_swipe_seek_summary">Vuốt sang trái hoặc phải trên trình phát toàn màn hình để di chuyển thanh tìm kiếm, và thả ra để tìm kiếm</string>',
     '<string name="morphe_swipe_seek_summary">Vuốt sang trái hoặc phải trên trình phát toàn màn hình để kéo thanh tua, thả ra để tua đến đó</string>'),
    ("resources/addresources/values-vi-rVN/youtube/strings.xml",
     '<string name="morphe_swipe_seek_sensitivity_title">Độ nhạy vuốt tìm kiếm</string>',
     '<string name="morphe_swipe_seek_sensitivity_title">Độ nhạy vuốt để tua</string>'),
    ("resources/addresources/values-vi-rVN/youtube/strings.xml",
     '<string name="morphe_swipe_seek_sensitivity_summary">Khoảng cách thanh tìm kiếm di chuyển cho mỗi lần vuốt</string>',
     '<string name="morphe_swipe_seek_sensitivity_summary">Thanh tua di chuyển bao xa mỗi lần vuốt</string>'),
    # On Android 11 nothing is blurred behind the glass bar, so in the light theme its fill is nearly
    # opaque: at the default 20% the icons and labels were lost over the thumbnails behind them.
    (EXT + "shared-youtube/library/src/main/java/app/morphe/extension/shared/ui/glass/GlassCapsuleDrawable.java",
     "        fillPaint.setColor(fillOverBlur && tintColor == 0 ? Color.TRANSPARENT : fillColor);\n",
     "        int color = fillOverBlur && tintColor == 0 ? Color.TRANSPARENT : fillColor;\n"
     "        if (!fillOverBlur && style == STYLE_LIGHT\n"
     "                && android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.S) { // CapyTube\n"
     "            color = withAlpha(color, Math.max(Color.alpha(color) / 255f, 0.82f));\n"
     "        }\n"
     "        fillPaint.setColor(color);\n"),
    # The selected button of a glass bar is an orange rim with a glow inside (overlay/.../CapyIndicator.java),
    # not a faint gray pill that was hard to find on the glass.
    (EXT + "shared-youtube/library/src/main/java/app/morphe/extension/shared/ui/glass/GlassCapsuleDrawable.java",
     "        canvas.drawRoundRect(scratch, radius, radius, indicatorPaint);\n",
     "        CapyIndicator.draw(canvas, scratch, radius, style != STYLE_LIGHT); // CapyTube\n"),
    # The selection moves like a drop of liquid: the edge in front leads, the one behind follows, and both
    # settle with a small overshoot, instead of a short slide that looked stiff.
    (EXT + "shared-youtube/library/src/main/java/app/morphe/extension/shared/ui/glass/GlassCapsuleDrawable.java",
     "INDICATOR_ANIMATION_MILLISECONDS = 200;", "INDICATOR_ANIMATION_MILLISECONDS = 460; // CapyTube"),
    (EXT + "shared-youtube/library/src/main/java/app/morphe/extension/shared/ui/glass/GlassCapsuleDrawable.java",
     "indicatorAnimator.setInterpolator(new DecelerateInterpolator());",
     "indicatorAnimator.setInterpolator(new android.view.animation.LinearInterpolator()); // CapyTube: see draw"),
    (EXT + "shared-youtube/library/src/main/java/app/morphe/extension/shared/ui/glass/GlassCapsuleDrawable.java",
     "            left = animationFromLeft + (targetLeft - animationFromLeft) * fraction;\n"
     "            right = animationFromRight + (targetRight - animationFromRight) * fraction;\n",
     "            final boolean toRight = targetLeft > animationFromLeft; // CapyTube\n"
     "            final float lead = CapyIndicator.ease(fraction * 1.3f);\n"
     "            final float trail = CapyIndicator.ease((fraction - 0.2f) / 0.8f);\n"
     "            left = animationFromLeft + (targetLeft - animationFromLeft) * (toRight ? trail : lead);\n"
     "            right = animationFromRight + (targetRight - animationFromRight) * (toRight ? lead : trail);\n"),
    # Turning on the launch alias that is already on restarted CapyTube on its first start after patching,
    # which then showed no startup animation.
    (EXT + "shared-youtube/library/src/main/java/app/morphe/extension/shared/patches/CustomBrandingPatch.java",
     "            pm.setComponentEnabledSetting(componentToEnable,\n"
     "                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED, 0);",
     "            final int state = pm.getComponentEnabledSetting(componentToEnable); // CapyTube\n"
     "            if (state != PackageManager.COMPONENT_ENABLED_STATE_ENABLED\n"
     "                    && !(state == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT && pm.getActivityInfo(\n"
     "                    componentToEnable, PackageManager.MATCH_DISABLED_COMPONENTS).enabled)) {\n"
     "                pm.setComponentEnabledSetting(componentToEnable,\n"
     "                        PackageManager.COMPONENT_ENABLED_STATE_ENABLED, 0);\n"
     "            }"),
    # Glass menus on Android 11: no blur effect there, so the menu blurs a picture of the app behind it
    # (overlay/.../glassmenus/CapyBackdrop.java) instead of the render node it blurs on Android 12+.
    (GLASS + "GlassMenusPatch.java",
     "        public boolean isAvailable() {\n            return Build.VERSION.SDK_INT >= Build.VERSION_CODES.S;",
     "        public boolean isAvailable() {\n            return Build.VERSION.SDK_INT >= Build.VERSION_CODES.R; // CapyTube"),
    (GLASS + "GlassMenusPatch.java",
     "return Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && SharedYouTubeSettings.GLASS_MENUS.get();",
     "return Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && SharedYouTubeSettings.GLASS_MENUS.get();"),
    (GLASS + "GlassMenusPatch.java",
     "                blur = BlurRegion.create(view);",
     "                blur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ? BlurRegion.create(view) : null;"),
    (GLASS + "AppBackdropDrawable.java",
     "        if (blurRadius > 0) {\n            node.setRenderEffect",
     "        if (blurRadius > 0 && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {\n            node.setRenderEffect"),
    (GLASS + "AppBackdropDrawable.java",
     "            app = null;\n            return;",
     "            app = null;\n            CapyBackdrop.release(menu);\n            return;"),
    (GLASS + "AppBackdropDrawable.java",
     "            app.getViewTreeObserver().addOnDrawListener(appDrawListener);\n",
     "            app.getViewTreeObserver().addOnDrawListener(appDrawListener);\n"
     "            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) CapyBackdrop.capture(menu, app, blurRadius);\n"),
    (GLASS + "AppBackdropDrawable.java",
     "        app.getLocationOnScreen(appLocation);\n",
     "        app.getLocationOnScreen(appLocation);\n"
     "        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) { // CapyTube: Android 11\n"
     "            final int saveCount = canvas.save();\n"
     "            canvas.clipRect(bounds);\n"
     "            CapyBackdrop.draw(canvas, menu, app, appLocation[0] - drawnLocation[0], appLocation[1] - drawnLocation[1]);\n"
     "            canvas.drawColor(Color.argb(windowDimAmount(), 0f, 0f, 0f));\n"
     "            canvas.restoreToCount(saveCount);\n"
     "            return;\n"
     "        }\n"),
]

# Larger blocks, replaced by pattern: (file, regex, replacement or function of the match).
def _capy_logo(_m) -> str:
    svg = (pathlib.Path(__file__).resolve().parents[2] / "docs/images/capytube.svg").read_text(encoding="utf-8")
    defs = re.sub(r"<clipPath.*?</clipPath>", "", re.search(r"<defs>.*?</defs>", svg, re.S).group(0), flags=re.S)
    s = ("<svg viewBox='24 28 60 57'>" + defs + "".join(re.findall(r"<path[^>]*/>", svg)[1:]) + "</svg>").replace('"', "'")
    s = re.sub(r"\b(g\d)\b", r"capy-\1", s)  # ids that cannot clash with the page
    chunks = [s[i:i + 110] for i in range(0, len(s), 110)]
    return 'static final String LOGO = "' + '"\n            + "'.join(chunks) + '";'


REGEX = [
    (ABOUT + "AboutDialogStyle.java", r'static final String LOGO = "<svg.*?</svg>";', _capy_logo),
]

GRADLE = [
    ('getOrElse("Morphe Patches")', 'getOrElse("CapyTube Patches")'),
    ('description = "Patches for Morphe"', 'description = "Patches for CapyTube"'),
    ('source = "git@github.com:MorpheApp/morphe-patches.git"', 'source = "git@github.com:CodeForFee/CapyTube.git"'),
    ('author = "MorpheApp"', 'author = "CapyTube"'),
    ('website = "https://morphe.software"', 'website = "https://github.com/CodeForFee/CapyTube"'),
]

# Nothing in the app may name the upstream project, so no string is kept as it is.
KEEP_STRINGS: set[str] = set()

TEXT_SUBS = [
    ("morphe.software/translate", "github.com/CodeForFee/CapyTube"),
    # The patched app is called CapyTube by default, not "YouTube CapyTube".
    ("YouTube Morphe", "CapyTube"), ("YouTube CapyTube", "CapyTube"),
    ("Morphe", "CapyTube"),
    # The sign-in app is Capycro-G.
    ("MicroG-RE", "Capycro-G"), ("MicroG RE", "Capycro-G"), ("MicroG", "Capycro-G"), ("microG", "Capycro-G"),
]


def fix_text(s: str) -> str:
    for old, new in TEXT_SUBS:
        s = s.replace(old, new)
    return s


def rebrand_xml(text: str) -> str:
    out, pos = [], 0
    # Only text nodes change: comments (copyright) and tags (names) are left as they are.
    for m in re.finditer(r'<string name="([^"]+)"[^>]*>.*?</string>|<item[^>]*>.*?</item>', text, re.S):
        out.append(text[pos:m.start()])
        el = m.group(0)
        if m.group(1) not in KEEP_STRINGS:
            el = re.sub(r">([^<]*)<", lambda t: ">" + fix_text(t.group(1)) + "<", el)
        out.append(el)
        pos = m.end()
    out.append(text[pos:])
    return "".join(out)


def rebrand_kotlin(text: str) -> str:
    # A user-facing literal has a space in it; identifiers, resource and class names never do.
    def lit(m):
        s = m.group(0)
        if " " not in s or "$EXTENSION" in s or "Lapp/" in s or "app.morphe" in s:
            return s
        return s.replace("Morphe", "CapyTube")

    lines = []
    for line in text.splitlines(keepends=True):
        stripped = line.lstrip()
        if stripped.startswith(("//", "*", "/*")):
            lines.append(line)
        else:
            lines.append(re.sub(r'"(?:[^"\\]|\\.)*"', lit, line))
    return "".join(lines)


def write_if_changed(path: pathlib.Path, new: str, old: str, changed: list):
    if new != old:
        path.write_text(new, encoding="utf-8", newline="")
        changed.append(path.relative_to(ROOT))


def main():
    changed, errors = [], []

    # CapyTube's own files, kept in overlay/ with the paths they have in patches/.
    overlay = pathlib.Path(__file__).resolve().parent / "overlay"
    for src in overlay.rglob("*"):
        if src.is_file():
            dst = ROOT / src.relative_to(overlay)
            dst.parent.mkdir(parents=True, exist_ok=True)
            new_text = src.read_text(encoding="utf-8")
            write_if_changed(dst, new_text, dst.read_text(encoding="utf-8") if dst.exists() else "", changed)

    for rel, old, new in CODE:
        p = SRC / rel
        t = p.read_bytes().decode("utf-8")
        if "\r\n" in t:  # checkouts on Windows may have CRLF
            old, new = old.replace("\n", "\r\n"), new.replace("\n", "\r\n")
        if new and new in t:  # applied already (also when `new` contains `old`)
            continue
        if old not in t:
            if new or old.strip().splitlines()[0] in t:
                errors.append(f"{rel}: {old!r} not found (upstream changed it?)")
        write_if_changed(p, t.replace(old, new), t, changed)

    for rel, pattern, repl in REGEX:
        p = SRC / rel
        t = p.read_bytes().decode("utf-8")
        nt, n = re.subn(pattern, repl, t, count=1, flags=re.S)
        if n == 0:
            errors.append(f"{rel}: pattern {pattern!r} not found")
        write_if_changed(p, nt, t, changed)

    g = ROOT / "patches/build.gradle.kts"
    t = g.read_text(encoding="utf-8")
    nt = t
    for old, new in GRADLE:
        if old not in nt and new not in nt:
            errors.append(f"build.gradle.kts: {old} not found")
        nt = nt.replace(old, new)
    write_if_changed(g, nt, t, changed)

    for p in (SRC / "resources/addresources").rglob("*.xml"):
        t = p.read_text(encoding="utf-8")
        write_if_changed(p, rebrand_xml(t), t, changed)

    for p in (SRC / "kotlin").rglob("*.kt"):
        t = p.read_text(encoding="utf-8")
        write_if_changed(p, rebrand_kotlin(t), t, changed)

    import make_icons, make_splash
    make_icons.main()
    make_splash.main()

    print(f"{len(changed)} files changed")
    for e in errors:
        print("ERROR:", e, file=sys.stderr)
    return 1 if errors else 0


if __name__ == "__main__":
    sys.exit(main())
