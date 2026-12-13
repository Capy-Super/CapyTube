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

    @Test fun `each app finds its own file in the one release`() {
        val release = Json.parseToJsonElement(
            """{"tag_name":"v0.4.0","body":"notes","published_at":"2026-12-14T01:00:00Z","assets":[
              {"name":"CapyTube-0.4.0.apk","browser_download_url":"https://x/t.apk","size":20,"digest":"sha256:ab"},
              {"name":"CapyManager-1.0.0.apk","browser_download_url":"https://x/m.apk","size":10},
              {"name":"Capycro-G-7.6.1.1.apk","browser_download_url":"https://x/g.apk","size":30},
              {"name":"CapyTube-0.4.0.apk.sha256","browser_download_url":"https://x/s"}
            ]}""",
        )
        val tube = Manager.pick(release, Capy.Tube.file)!!
        assertEquals("0.4.0", tube.version)
        assertEquals("https://x/t.apk", tube.url)
        assertEquals("ab", tube.sha256)
        assertEquals("2026-12-14", tube.date)
        assertEquals("notes", tube.notes)
        assertEquals("1.0.0", Manager.pick(release, Capy.Manager.file)!!.version)
        val cro = Manager.pick(release, Capy.Cro.file)!!
        assertEquals("7.6.1.1", cro.version)
        assertNull(cro.sha256)
        assertNull(Manager.pick(Json.parseToJsonElement("{}"), Capy.Tube.file))
    }
}
