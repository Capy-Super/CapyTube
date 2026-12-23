"""Turn the upstream manager into Capy Manager: run after every `git subtree pull`.

Upstream: https://github.com/MorpheApp/morphe-manager (branch main).

Idempotent. Changes what a user sees (names, colours, logos), where it looks for updates and
patches (this repository, signed with the CapyTube key), and drops the upstream push server.
Copyright headers, NOTICE and internal identifiers stay as GPLv3 section 7 and upstream merges need.
"""
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent  # capy-manager/
REPO = ROOT.parent
APP = ROOT / "app"
JAVA = "src/main/java/app/morphe/manager/"
CONST = JAVA + "util/Constants.kt"

VERSION = "2.0.3"

# Public half of the key the CapyTube patches are signed with (the private half is not in the repo).
PATCHES_PUBLIC_KEY = (REPO / "patches/morphe-signing.pub").read_text().strip()

# (file under app/, old, new). Checked: an edit whose old and new text are both gone is reported.
CODE = [
    # The patcher from Maven Central (the same build), not the registry that wants a login.
    ("../gradle/libs.versions.toml", 'morphe-patcher = { group = "app.morphe", name = "morphe-patcher"',
     'morphe-patcher = { group = "io.github.morpheapp", name = "morphe-patcher"'),
    ("build.gradle.kts", '    ignoreDependencies("app.morphe") { because("Morphe, listed as the manager itself") }\n',
     '    ignoreDependencies("app.morphe") { because("Morphe, listed as the manager itself") }\n'
     '    ignoreDependencies("io.github.morpheapp", "morphe-patcher") { because("GPL-3.0, the patcher, listed with the manager") }\n'),
    ("build.gradle.kts", 'applicationId = "app.morphe.manager"', 'applicationId = "app.capytube.manager"'),
    # The upstream push server is not ours: no Firebase, the update worker checks instead.
    ("build.gradle.kts", "    alias(libs.plugins.google.services)\n", ""),
    (JAVA + "notification/UpdateNotificationDelivery.kt",
     "        if (enabled && !hasGms) {", "        if (enabled) {"),
    (JAVA + "notification/UpdateNotificationDelivery.kt",
     "        val messaging = FirebaseMessaging.getInstance()\n",
     "        if (true) return // CapyTube has no push server.\n        val messaging = FirebaseMessaging.getInstance()\n"),

    # Where updates, patches and links come from: this repository.
    (CONST, 'MORPHE_GITHUB_ORG = "MorpheApp"', 'MORPHE_GITHUB_ORG = "Capy-Super"'),
    (CONST, 'MANAGER_REPO_URL = "$MORPHE_GITHUB_URL/morphe-manager"', 'MANAGER_REPO_URL = "$MORPHE_GITHUB_URL/CapyTube"'),
    (CONST, 'SOURCE_REPO_URL = "$MORPHE_GITHUB_URL/morphe-patches"', 'SOURCE_REPO_URL = "$MORPHE_GITHUB_URL/CapyTube"'),
    (CONST, 'SOURCE_NAME = "Morphe Patches"', 'SOURCE_NAME = "CapyTube Patches"'),
    (CONST, 'SOURCE_SIGNING_KEY = "g8Ys9leTu2yeixojeR35HrNkK6eOSLpA6nNIizRutqI="',
     f'SOURCE_SIGNING_KEY = "{PATCHES_PUBLIC_KEY}"'),
    (CONST, '$MORPHE_GITHUB_ORG/morphe-manager/refs/heads"', '$MORPHE_GITHUB_ORG/CapyTube/refs/heads"'),
    (CONST, '"$MANAGER_RAW_URL/main/app-release.json"', '"$MANAGER_RAW_URL/main/capy-manager/capytube/app-release.json"'),
    # One channel: the prerelease feed is the release feed. Its own text, as the rule above already
    # leaves the main path in the file and a rule whose new text is there counts as applied.
    # Capy Manager 2.0.0 and 2.0.1 still read refs/heads/dev/app-release.json: the release job keeps
    # that file on the dev branch.
    (CONST, 'MANAGER_PRERELEASE_JSON_URL = "$MANAGER_RAW_URL/dev/app-release.json"', 'MANAGER_PRERELEASE_JSON_URL = MANAGER_RELEASE_JSON_URL'),
    (CONST, 'BRANCH_DEV = "dev"', 'BRANCH_DEV = "main"'),
    (CONST, 'DEFAULT_BUNDLE_FILE = "patches-bundle.json"', 'DEFAULT_BUNDLE_FILE = "patches/capytube/patches-bundle.json"'),
    (CONST, 'MORPHE_WEBSITE_URL = "https://$MORPHE_WEBSITE_HOST"', 'MORPHE_WEBSITE_URL = "https://github.com/Capy-Super/CapyTube"'),
    # No upstream API: people, blocked sources and the API fallback all go nowhere.
    (CONST, 'MORPHE_API_URL = "https://api.$MORPHE_WEBSITE_HOST"', 'MORPHE_API_URL = "https://capytube.invalid"'),
    (CONST, 'MORPHE_USER_AGENT = "Morphe-Manager/', 'MORPHE_USER_AGENT = "Capy-Manager/'),
    # Simple mode fetches the APK itself (app/capytube/manager/ApkAutoDownloader.kt) where it would
    # otherwise ask the user to go and download it; the dialog stays as the way out if that fails.
    (JAVA + "ui/viewmodel/PatchFlow.kt",
     "        } else {\n            // Show dialog\n            dialogs.advanceTo(HomeDialog.ApkAvailability)\n        }\n",
     "        } else if (!expertMode && autoDownload(current)) {\n"
     "            // Downloaded and handed on to the run\n"
     "        } else {\n            // Show dialog\n            dialogs.advanceTo(HomeDialog.ApkAvailability)\n        }\n"),
    (JAVA + "ui/viewmodel/PatchFlow.kt",
     "    var processingApkSelection by mutableStateOf(false)\n        private set\n",
     "    var processingApkSelection by mutableStateOf(false)\n        private set\n\n"
     "    /** What the automatic download is doing, shown over the screen while it runs. */\n"
     "    var autoDownloadStatus by mutableStateOf<String?>(null)\n        private set\n\n"
     "    /** How far the automatic download is, null while it looks for the file. */\n"
     "    var autoDownloadProgress by mutableStateOf<Float?>(null)\n        private set\n\n"
     "    private val autoDownloader by lazy { ApkAutoDownloader(app) }\n\n"
     "    /** Downloads the APK the run asks for and hands it on; false if it could not. */\n"
     "    private suspend fun autoDownload(current: PatchFlowSession): Boolean {\n"
     "        val packageName = current.packageName ?: return false\n"
     "        val version = current.requestedVersion ?: return false\n"
     "        if (!autoDownloader.canDownload(packageName)) return false\n"
     "        processingApkSelection = true\n"
     "        val file = try {\n"
     "            autoDownloader.download(packageName, version) { text, progress -> autoDownloadStatus = text; autoDownloadProgress = progress }\n"
     "        } catch (e: Exception) {\n"
     "            Log.w(LOG_TAG, \"Automatic download of $packageName $version failed\", e)\n"
     "            null\n"
     "        } finally {\n"
     "            processingApkSelection = false\n"
     "            autoDownloadStatus = null\n            autoDownloadProgress = null\n"
     "        }\n"
     "        handleApkSelection(Uri.fromFile(file ?: return false))\n"
     "        return true\n"
     "    }\n"),
    (JAVA + "ui/viewmodel/PatchFlow.kt", "import android.net.Uri\n",
     "import android.net.Uri\nimport app.capytube.manager.ApkAutoDownloader\n"),
    (JAVA + "ui/screen/home/HomeDialogs.kt",
     "PulsingLogoWithCaption(caption = stringResource(R.string.processing_apk))",
     "val autoStatus = flow.autoDownloadStatus\n"
     "        if (autoStatus != null) app.capytube.manager.CapyRing(flow.autoDownloadProgress, autoStatus)\n"
     "        else PulsingLogoWithCaption(caption = stringResource(R.string.processing_apk))"),
    # The card that leads to the upstream community patches website stays away.
    (JAVA + "domain/manager/PreferencesManager.kt", 'booleanPreference("show_more_apps_card", true)',
     'booleanPreference("show_more_apps_card", false)'),
    # Two tabs: CapyTube and Settings. The source is fixed, so there is no Sources tab to visit.
    (JAVA + "ui/screen/shared/MainNavigation.kt", "    val items = MainPage.entries.map { target ->",
     "    val items = MainPage.entries.filter { it != MainPage.SOURCES }.map { target ->"),
    (JAVA + "ui/screen/shared/MainNavigation.kt", "            label = stringResource(target.titleRes),",
     '            label = if (target == MainPage.APPS) "CapyTube" else stringResource(target.titleRes),'),
    (JAVA + "ui/screen/shared/MainNavigation.kt", "                userScrollEnabled = swipeEnabled && !navigationCovered(),",
     "                userScrollEnabled = false, // the tabs turn the pages: no swiping onto the hidden one"),
    # No tour of buttons that are not there.
    (JAVA + "MainActivity.kt", "        homeAppButtonPrefs.setFilterMode(null)\n        showOnboarding = true\n",
     "        homeAppButtonPrefs.setFilterMode(null)\n        showOnboarding = false // Capy Manager has no tour\n"),
    # The patched app is installed right after patching, without a second tap.
    (JAVA + "domain/manager/PreferencesManager.kt", 'enumPreference("after_patching", AfterPatching.MANUAL)',
     'enumPreference("after_patching", AfterPatching.INSTALL)'),
    (JAVA + "network/api/ReleaseAPI.kt", "fetchChangelogFromRepo(managerConfig, branch, CHANGELOG_FILE)",
     'fetchChangelogFromRepo(managerConfig, branch, "capy-manager/capytube/CHANGELOG.md")'),
    (JAVA + "network/api/ReleaseAPI.kt", "fetchChangelogFromRepo(patchesConfig, branch, stopAfterFirstStable = stopAfterFirstStable)",
     'fetchChangelogFromRepo(patchesConfig, branch, "patches/capytube/CHANGELOG.md", stopAfterFirstStable = stopAfterFirstStable)'),
]

# Larger blocks, by pattern: (file under app/, regex, replacement).
REGEX = [
    # Home is the CapyTube card and the wordmark: no app list, sorting, search or file picking.
    (JAVA + "ui/screen/home/HomeSectionsLayout.kt", r"        header = \{\s*HomeHeader\(.*?\n            \)\n        \},",
     "        header = { app.capytube.manager.CapyHeader() },"),
    (JAVA + "ui/screen/home/HomeSectionsLayout.kt", r"\) \{ insets ->\s*MainAppsSection\(.*?\n        \)\n    \}\n\}",
     ") { insets ->\n        app.capytube.manager.CapyHome(apps.visible + apps.hidden, appActions.onAppClick, appActions.onUpdateApp, insets)\n    }\n}"),
]

TEXT_SUBS = [
    ("Morphe Patches", "CapyTube Patches"), ("Morphe patches", "CapyTube patches"),
    ("Morphe source", "CapyTube source"), ("Morphe Manager", "Capy Manager"),
    ("morphe.software", "github.com/Capy-Super/CapyTube"),
    ("MicroG-RE", "Capycro-G"), ("MicroG RE", "Capycro-G"),
    ("Morphe", "Capy Manager"),
]


def fix_text(s: str) -> str:
    for old, new in TEXT_SUBS:
        s = s.replace(old, new)
    return s


def rebrand_xml(text: str) -> str:
    def element(m):
        return re.sub(r">([^<]*)<", lambda t: ">" + fix_text(t.group(1)) + "<", m.group(0))
    return re.sub(r"<string [^>]*>.*?</string>|<item[^>]*>.*?</item>|<plurals.*?</plurals>", element, text, flags=re.S)


def rebrand_kotlin(text: str) -> str:
    def lit(m):
        s = m.group(0)
        if " " not in s or "app.morphe" in s or "${" in s and "Morphe" not in s:
            return s
        return fix_text(s)
    out = []
    for line in text.splitlines(keepends=True):
        if line.lstrip().startswith(("//", "*", "/*")):
            out.append(line)
        else:
            out.append(re.sub(r'"(?:[^"\\]|\\.)*"', lit, line))
    return "".join(out)


def main():
    changed, errors = [], []

    def write(p, new, old):
        if new != old:
            p.write_bytes(new.encode("utf-8"))
            changed.append(p)

    for rel, old, new in CODE:
        p = APP / rel
        t = p.read_bytes().decode("utf-8")
        if "\r\n" in t:
            old, new = old.replace("\n", "\r\n"), new.replace("\n", "\r\n")
        if new and new in t:
            continue
        if old not in t:
            if new or old.strip().splitlines()[0] in t:
                errors.append(f"{rel}: {old!r} not found (upstream changed it?)")
            continue
        write(p, t.replace(old, new), t)

    for rel, pattern, repl in REGEX:
        p = APP / rel
        t = p.read_bytes().decode("utf-8").replace("\r\n", "\n")
        nt, n = re.subn(pattern, repl, t, count=1, flags=re.S)
        if n == 0 and repl not in t:
            errors.append(f"{rel}: pattern {pattern!r} not found")
        write(p, nt, p.read_bytes().decode("utf-8"))

    for p in APP.glob("src/*/res/**/*.xml"):
        if p.parent.name.startswith("values"):
            t = p.read_bytes().decode("utf-8")
            write(p, rebrand_xml(t), t)
    for p in (APP / "src/main/java").rglob("*.kt"):
        t = p.read_bytes().decode("utf-8")
        write(p, rebrand_kotlin(t), t)

    # Capy Manager's own version: past the 1.x of the first Capy Manager, so that one updates to it.
    props = APP / "gradle.properties"
    t = props.read_text(encoding="utf-8")
    write(props, re.sub(r"(?m)^version = .*$", f"version = {VERSION}", t), t)

    gs = APP / "google-services.json"  # the upstream Firebase project
    if gs.exists():
        gs.unlink()

    sys.path.insert(0, str(pathlib.Path(__file__).parent))
    import make_art
    make_art.main()

    print(f"{len(changed)} files changed")
    for e in errors:
        print("ERROR:", e, file=sys.stderr)
    return 1 if errors else 0


if __name__ == "__main__":
    sys.exit(main())
