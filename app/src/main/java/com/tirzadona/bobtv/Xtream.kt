package com.tirzadona.bobtv

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class Session(
    val server: String, val user: String, val pass: String,
    val mode: String = "xtream", val m3uUrls: String = ""
)

enum class Kind { LIVE, MOVIE, SERIES }

data class Category(val id: String, val name: String)

data class Item(
    val id: String,
    val name: String,
    val icon: String,
    val sub: String,
    val kind: Kind,
    val container: String = ""
    , val url: String = ""
)

data class Episode(
    val id: String,
    val title: String,
    val season: String,
    val number: String,
    val container: String
)

data class EpgItem(val title: String, val start: String, val end: String, val desc: String)

class XtreamException(message: String) : Exception(message)

object SessionStore {
    private const val PREFS = "bobtv_session"

    fun save(ctx: Context, s: Session) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString("server", s.server)
            .putString("user", s.user)
            .putString("pass", s.pass)
            .putString("mode", s.mode)
            .putString("m3uUrls", s.m3uUrls)
            .apply()
    }

    fun load(ctx: Context): Session? {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val mode = p.getString("mode", "xtream") ?: "xtream"
        val m3uUrls = p.getString("m3uUrls", "") ?: ""
        if (mode == "m3u") {
            if (m3uUrls.isBlank()) return null
            return Session("", "", "", "m3u", m3uUrls)
        }
        val server = p.getString("server", null) ?: return null
        val user = p.getString("user", null) ?: return null
        val pass = p.getString("pass", null) ?: return null
        if (server.isBlank() || user.isBlank()) return null
        return Session(server, user, pass, "xtream", "")
    }

    fun clear(ctx: Context) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
    }
}

fun normalizeServer(raw: String): String {
    var s = raw.trim()
    if (s.isEmpty()) return s
    if (!s.startsWith("http://", ignoreCase = true) && !s.startsWith("https://", ignoreCase = true)) {
        s = "http://$s"
    }
    val cut = s.indexOf("/player_api.php")
    if (cut >= 0) s = s.substring(0, cut)
    val cutLive = s.indexOf("/live/")
    if (cutLive >= 0) s = s.substring(0, cutLive)
    while (s.endsWith("/")) s = s.dropLast(1)
    return s
}

object Xtream {
    private fun enc(v: String): String = URLEncoder.encode(v, "UTF-8")

    fun apiUrl(s: Session, action: String?, params: Map<String, String> = emptyMap()): String {
        val sb = StringBuilder()
        sb.append(s.server).append("/player_api.php?username=").append(enc(s.user))
            .append("&password=").append(enc(s.pass))
        if (action != null) sb.append("&action=").append(enc(action))
        for ((k, v) in params) {
            sb.append("&").append(enc(k)).append("=").append(enc(v))
        }
        return sb.toString()
    }

    fun getText(url: String): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15000
            readTimeout = 60000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android TV) BOB-TV/1.0")
            setRequestProperty("Accept", "application/json, text/plain, */*")
        }
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        if (stream == null) throw XtreamException("Servidor respondeu HTTP $code")
        val text = stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        conn.disconnect()
        if (code !in 200..299) throw XtreamException("Servidor respondeu HTTP $code")
        return text
    }

    fun validate(s: Session): Boolean {
        val text = getText(apiUrl(s, null))
        val trimmed = text.trim()
        if (!trimmed.startsWith("{")) throw XtreamException("Resposta inesperada do servidor")
        val obj = JSONObject(trimmed)
        val info = obj.optJSONObject("user_info")
            ?: throw XtreamException("Login recusado pelo servidor")
        val auth = info.optInt("auth", -1)
        if (auth == 1) return true
        val msg = info.optString("message", "")
        throw XtreamException(if (msg.isNotBlank()) msg else "Usuário ou senha não conferem")
    }

    fun categories(s: Session, kind: Kind): List<Category> {
        val action = when (kind) {
            Kind.LIVE -> "get_live_categories"
            Kind.MOVIE -> "get_vod_categories"
            Kind.SERIES -> "get_series_categories"
        }
        val arr = JSONArray(getText(apiUrl(s, action)))
        val out = ArrayList<Category>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optString("category_id")
            val name = o.optString("category_name")
            if (id.isNotBlank() && name.isNotBlank()) out.add(Category(id, name))
        }
        return out
    }

    fun items(s: Session, kind: Kind, categoryId: String): List<Item> {
        val action = when (kind) {
            Kind.LIVE -> "get_live_streams"
            Kind.MOVIE -> "get_vod_streams"
            Kind.SERIES -> "get_series"
        }
        val params = if (categoryId.isNotBlank()) mapOf("category_id" to categoryId) else emptyMap()
        val arr = JSONArray(getText(apiUrl(s, action, params)))
        val out = ArrayList<Item>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val name = o.optString("name").ifBlank { o.optString("title") }
            if (name.isBlank()) continue
            when (kind) {
                Kind.LIVE -> {
                    val id = o.optString("stream_id")
                    if (id.isBlank() || id == "0") continue
                    out.add(Item(id, name, o.optString("stream_icon"), "", kind))
                }
                Kind.MOVIE -> {
                    val id = o.optString("stream_id")
                    if (id.isBlank() || id == "0") continue
                    val rating = o.optString("rating", o.optString("ratingKey", ""))
                    val year = o.optString("year", o.optString("releasedate", "")).take(4)
                    val sub = listOf(year, if (rating.isNotBlank()) "★ $rating" else "").filter { it.isNotBlank() }.joinToString(" • ")
                    out.add(Item(id, name, o.optString("stream_icon").ifBlank { o.optString("cover") }, sub, kind, o.optString("container_extension", "mp4")))
                }
                Kind.SERIES -> {
                    val id = o.optString("series_id").ifBlank { o.optString("stream_id") }
                    if (id.isBlank() || id == "0") continue
                    val rating = o.optString("rating", "")
                    val sub = listOf(o.optString("genre", ""), if (rating.isNotBlank()) "★ $rating" else "").filter { it.isNotBlank() }.joinToString(" • ")
                    out.add(Item(id, name, o.optString("cover").ifBlank { o.optString("stream_icon") }, sub, kind))
                }
            }
        }
        return out
    }

    fun episodes(s: Session, seriesId: String): List<Episode> {
        val obj = JSONObject(getText(apiUrl(s, "get_series_info", mapOf("series_id" to seriesId))))
        val epsObj = obj.optJSONObject("episodes") ?: return emptyList()
        val out = ArrayList<Episode>()
        val seasonKeys = epsObj.keys().asSequence().toList()
            .sortedBy { it.toIntOrNull() ?: Int.MAX_VALUE }
        for (season in seasonKeys) {
            val arr: JSONArray = epsObj.optJSONArray(season) ?: continue
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optString("id")
                if (id.isBlank() || id == "0") continue
                val num = o.optString("episode_num", (i + 1).toString())
                val title = o.optString("title").ifBlank { "Episódio $num" }
                out.add(Episode(id, title, season, num, o.optString("container_extension", "mp4")))
            }
        }
        return out
    }

    private fun safeExt(ext: String): String {
        val e = ext.lowercase().filter { it.isLetterOrDigit() }
        return if (e.isBlank()) "mp4" else e.take(4)
    }

    fun liveUrl(s: Session, item: Item): String =
        "${s.server}/live/${enc(s.user)}/${enc(s.pass)}/${item.id}.m3u8"

    fun movieUrl(s: Session, item: Item): String =
        "${s.server}/movie/${enc(s.user)}/${enc(s.pass)}/${item.id}.${safeExt(item.container)}"

    fun seriesEpisodeUrl(s: Session, ep: Episode): String =
        "${s.server}/series/${enc(s.user)}/${enc(s.pass)}/${ep.id}.${safeExt(ep.container)}"

    fun epgNowNext(s: Session, streamId: String): List<EpgItem> {
        val obj = JSONObject(getText(apiUrl(s, "get_short_epg", mapOf("stream_id" to streamId, "limit" to "4"))))
        val arr = obj.optJSONArray("epg_listings") ?: return emptyList()
        val out = ArrayList<EpgItem>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            out.add(EpgItem(o.optString("title"), o.optString("start"), o.optString("end"), o.optString("description")))
        }
        return out
    }
}

// ---- favoritos (guardados no aparelho, por tipo de conteúdo) ----
object FavoritesStore {
    private const val PREFS = "bobtv_favs"

    private fun key(kind: Kind) = "fav_" + kind.name.lowercase()

    fun load(ctx: Context, kind: Kind): List<Item> {
        val raw = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(key(kind), "") ?: ""
        if (raw.isBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            val out = ArrayList<Item>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                out.add(
                    Item(
                        o.optString("id"), o.optString("name"), o.optString("icon"),
                        o.optString("sub"), kind, o.optString("container"), o.optString("url")
                    )
                )
            }
            out
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun save(ctx: Context, kind: Kind, list: List<Item>) {
        val arr = JSONArray()
        for (it in list) {
            arr.put(
                JSONObject()
                    .put("id", it.id).put("name", it.name).put("icon", it.icon)
                    .put("sub", it.sub).put("container", it.container).put("url", it.url)
            )
        }
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(key(kind), arr.toString()).apply()
    }

    fun isFav(ctx: Context, item: Item): Boolean {
        val keyId = item.id.ifBlank { item.url }
        return load(ctx, item.kind).any { itemEl -> itemEl.id.ifBlank { itemEl.url } == keyId }
    }

    fun toggle(ctx: Context, item: Item): Boolean {
        val list = load(ctx, item.kind).toMutableList()
        val keyId = item.id.ifBlank { item.url }
        val idx = list.indexOfFirst { itemEl -> itemEl.id.ifBlank { itemEl.url } == keyId }
        val added: Boolean
        if (idx >= 0) {
            list.removeAt(idx); added = false
        } else {
            list.add(0, item); added = true
        }
        save(ctx, item.kind, list)
        return added
    }
}

// ---- playlists M3U (URL ou arquivo do próprio usuário) ----
data class M3uEntry(val name: String, val url: String, val group: String, val logo: String, val tvgId: String)

object M3uParser {
    fun parse(text: String): List<M3uEntry> {
        val out = ArrayList<M3uEntry>()
        var name = ""
        var group = "Geral"
        var logo = ""
        var tvgId = ""
        fun attr(line: String, key: String): String {
            val m = Regex(Regex.escape(key) + "=\"([^\"]*)\"")
            return m.find(line)?.groupValues?.getOrNull(1) ?: ""
        }
        for (raw in text.lineSequence()) {
            val line = raw.trim()
            if (line.isEmpty()) continue
            if (line.startsWith("#EXTINF")) {
                val comma = line.lastIndexOf(',')
                name = if (comma >= 0) line.substring(comma + 1).trim() else "Sem nome"
                group = attr(line, "group-title").ifBlank { "Geral" }
                logo = attr(line, "tvg-logo")
                tvgId = attr(line, "tvg-id")
            } else if (!line.startsWith("#") && (line.startsWith("http://") || line.startsWith("https://"))) {
                out.add(M3uEntry(name.ifBlank { "Sem nome" }, line, group, logo, tvgId))
                name = ""
            }
        }
        return out
    }
}

// ---- continuar assistindo (último vídeo parado no aparelho) ----
object ContinueStore {
    private const val PREFS = "bobtv_continue"

    fun save(ctx: Context, title: String, url: String, posMs: Long, durMs: Long) {
        if (url.isBlank() || title.isBlank()) return
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("title", title)
            .putString("url", url)
            .putLong("pos", posMs)
            .putLong("dur", durMs)
            .apply()
    }

    fun load(ctx: Context): Item? {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val t = p.getString("title", "") ?: ""
        val u = p.getString("url", "") ?: ""
        if (t.isBlank() || u.isBlank()) return null
        val pos = p.getLong("pos", 0L)
        val dur = p.getLong("dur", 0L)
        val pct = if (dur > 0) ((pos * 100) / dur).toInt() else 0
        val sub = if (pos > 0 && pct in 1..99) "parou em $pct%" else ""
        return Item(u, t, "", sub, Kind.LIVE, "", u)
    }

    fun pos(ctx: Context): Long =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong("pos", 0L)

    fun clear(ctx: Context) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
    }
}
