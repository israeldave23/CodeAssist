package dev.ide.core.agent

import dev.ide.platform.ServiceKey
import dev.ide.ui.backend.RouterProfile
import kotlinx.serialization.json.*
import java.net.URI
import java.util.UUID

/** The Android host supplies a separate Keystore-backed store, never a project or plain preference. */
val ROUTER_VAULT = ServiceKey<RouterVault>("dga.routerVault")

internal class SavedRouter(val profile: RouterProfile, val key: String)

class RouterVault(private val read: () -> String?, private val write: (String?) -> Unit) {
    // A second IDE window or a failed write can leave this session behind the store on disk.
    // Refuse to overwrite another revision or malformed data with a partially loaded list.
    private var revision = read()
    private var unreadable = false
    @Volatile private var saved: List<SavedRouter> = load()

    private fun load(): List<SavedRouter> {
        val raw = revision ?: return emptyList()
        return runCatching {
            Json.parseToJsonElement(raw).jsonArray.map { item ->
                fun value(k: String) = item.jsonObject.getValue(k).jsonPrimitive.content
                val key = value("key")
                SavedRouter(RouterProfile(value("id"), value("name"), endpoint(value("url")), value("model"), key.isNotEmpty()), key)
            }
        }.getOrElse {
            unreadable = true
            emptyList()
        }
    }

    internal fun list() = saved.map { it.profile }
    internal fun route(id: String?) = saved.firstOrNull { it.profile.id == id }

    private fun store(newList: List<SavedRouter>) {
        val raw = if (newList.isEmpty()) null else buildJsonArray {
            for (r in newList) addJsonObject {
                put("id", r.profile.id)
                put("name", r.profile.name)
                put("url", r.profile.url)
                put("model", r.profile.model)
                put("key", r.key)
            }
        }.toString()
        check(!unreadable) { "Saved profiles could not be read. Restart the IDE and check storage before retrying." }
        check(read() == revision) { "Profiles changed outside this session. Restart the IDE to reload them." }
        write(raw)
        check(read() == raw) { "Could not save the profile. Check the device keystore and retry." }
        revision = raw
        saved = newList
    }

    internal fun credentials(p: RouterProfile, key: String?): SavedRouter {
        val url = endpoint(p.url)
        val old = route(p.id)
        require(p.id.isEmpty() || old != null) { "This profile was removed. Reopen the list." }
        require(key != null || old == null || old.key.isEmpty() || old.profile.url == url) {
            "The address changed. Enter a key for this server or choose no key."
        }
        val value = (key ?: old?.key.orEmpty()).trim()
        require(value.length <= 4096 && value.all { it.code in 33..126 }) { "Check the key for spaces or invalid characters." }
        return SavedRouter(p.copy(url = url, hasKey = value.isNotEmpty()), value)
    }

    @Synchronized
    internal fun save(p: RouterProfile, key: String?): String {
        val r = credentials(p, key)
        val id = p.id.ifBlank { UUID.randomUUID().toString() }
        val profile = r.profile.copy(id = id, name = p.name.trim(), model = p.model.trim())
        require(profile.name.length in 1..48 && profile.name.none { it.isISOControl() }) { "Give this profile a name of up to 48 characters." }
        require(validModel(profile.model)) { "Select a model or type its exact ID." }
        val rest = saved.filterNot { it.profile.id == id }
        require(rest.size < 20) { "Remove a profile before adding more than 20." }
        require(rest.none { it.profile.name.equals(profile.name, true) }) { "That profile name is in use." }
        store(listOf(SavedRouter(profile, r.key)) + rest)
        return id
    }

    @Synchronized
    internal fun delete(id: String) = store(saved.filterNot { it.profile.id == id })

    internal companion object {
        fun validModel(id: String) = id.length in 1..200 && id.none { it.isISOControl() || it.isWhitespace() }
        fun endpoint(raw: String): String {
            val value = raw.trim().trimEnd('/')
            val uri = runCatching { URI(value) }.getOrNull()
            require(uri != null && value.length in 1..512 && !uri.host.isNullOrBlank() &&
                uri.rawUserInfo == null && uri.rawQuery == null && uri.rawFragment == null &&
                (uri.port == -1 || uri.port in 1..65535) && uri.normalize() == uri &&
                uri.rawPath.split('/').none { it == ".." || it == "." } &&
                !uri.rawPath.contains('%') && !value.contains('\\')) {
                "Enter a server URL without credentials, query or fragment."
            }
            val local = uri.host.lowercase() in setOf("localhost", "127.0.0.1", "[::1]", "10.0.2.2")
            require(uri.scheme == "https" || (uri.scheme == "http" && local)) {
                "Use HTTPS for a remote server. HTTP is allowed on this phone or the emulator host."
            }
            val base = value.removeSuffix("/chat/completions").removeSuffix("/models").removeSuffix("/v1").trimEnd('/')
            require(!base.equals("https://api.openai.com", true)) { "Use the OpenAI provider for this endpoint." }
            return "$base/v1"
        }
    }
}
