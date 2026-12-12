package app.capytube.data.local

import app.capytube.data.innertube.get
import app.capytube.data.innertube.list
import app.capytube.data.innertube.text
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Everything the user built up in the app, as one readable file. No account or token in it. */
class Backup(private val dao: LocalDao, private val settings: Settings) {
    @Serializable
    private class Content(
        val app: String = APP,
        val followed: List<Followed> = emptyList(),
        val history: List<Watched> = emptyList(),
        val saved: List<Saved> = emptyList(),
        val blocked: List<Blocked> = emptyList(),
        val channels: List<ChannelPrefs> = emptyList(),
        val switches: Map<String, Boolean> = emptyMap(),
    )

    suspend fun export(): String = json.encodeToString(
        Content(
            followed = dao.followed().first(), history = dao.history().first(), saved = dao.allSaved(), blocked = dao.blocked().first(),
            channels = dao.allPrefs(), switches = settings.switches.value.mapKeys { it.key.key },
        ),
    )

    /** Adds to what is there. Takes our own file or a NewPipe subscriptions file; returns the number of channels. */
    suspend fun import(text: String): Int {
        val root = json.parseToJsonElement(text)
        if (root["app"].text != APP) {
            val channels = newPipe(text)
            require(channels.isNotEmpty()) { "Not a backup" }
            dao.followAll(channels)
            return channels.size
        }
        val content = json.decodeFromString<Content>(text)
        dao.followAll(content.followed)
        dao.saveAllWatched(content.history)
        dao.saveAll(content.saved)
        dao.blockAll(content.blocked)
        dao.setAllPrefs(content.channels)
        Switch.entries.forEach { s -> content.switches[s.key]?.let { settings.set(s, it) } }
        return content.followed.size
    }

    companion object {
        private const val APP = "capytube"
        private val json = Json { ignoreUnknownKeys = true; prettyPrint = true; encodeDefaults = true }

        fun newPipe(text: String): List<Followed> = json.parseToJsonElement(text)["subscriptions"].list
            .filter { it["service_id"].text == "0" }
            .mapNotNull { s -> s["url"].text?.let { Followed(it, s["name"].text ?: it, null) } }
    }
}
