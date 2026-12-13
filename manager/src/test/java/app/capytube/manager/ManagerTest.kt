package app.capytube.manager

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ManagerTest {
    @Test fun `versions compare by number`() {
        assertTrue(Manager.isNewer("0.10.0", "0.9.3"))
        assertTrue(Manager.isNewer("1.0", "0.9.9"))
        assertTrue(Manager.isNewer("7.6.1.2", "7.6.1.1"))
        assertFalse(Manager.isNewer("0.2.0", "0.2.0"))
        assertFalse(Manager.isNewer("0.2.0-beta", "0.2.0"))
    }

    @Test fun `each app finds its own tags in a shared repository`() {
        val releases = Json.parseToJsonElement(
            """[
              {"tag_name":"manager-v1.1.0","draft":false,"prerelease":false,"body":"m","published_at":"2026-12-14T01:00:00Z",
               "assets":[{"name":"CapyManager.apk","browser_download_url":"https://x/m.apk","size":10,"digest":"sha256:ab"}]},
              {"tag_name":"v0.5.0","draft":true,"prerelease":false,"assets":[]},
              {"tag_name":"v0.4.1","draft":false,"prerelease":true,"assets":[]},
              {"tag_name":"v0.4.0","draft":false,"prerelease":false,"body":"t","published_at":"2026-12-13T01:00:00Z",
               "assets":[{"name":"notes.txt"},{"name":"CapyTube.apk","browser_download_url":"https://x/t.apk","size":20}]}
            ]""",
        )
        val tube = Manager.pick(releases, "v")!!
        assertEquals("0.4.0", tube.version)
        assertEquals("https://x/t.apk", tube.url)
        assertNull(tube.sha256)
        assertEquals("2026-12-13", tube.date)
        val manager = Manager.pick(releases, "manager-v")!!
        assertEquals("1.1.0", manager.version)
        assertEquals("ab", manager.sha256)
        assertNull(Manager.pick(Json.parseToJsonElement("[]"), "v"))
    }
}
