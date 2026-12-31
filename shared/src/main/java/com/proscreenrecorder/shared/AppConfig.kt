package com.proscreenrecorder.shared

import org.json.JSONArray
import org.json.JSONObject

/*
 * What the admin app can change in the installed app without a new APK. It is data only: names,
 * texts, colours and web links. Everything read from it is length-limited and checked.
 */

const val CONFIG_PATH = "remote/config.json"
const val CONFIG_MAX_BYTES = 200_000

/** Colours are "#RRGGBB". */
data class ThemeSpec(
    val id: String,
    val name: String,
    val lightBack: String = "#EDECE8",
    val lightCard: String = "#F1F0EC",
    val lightText: String = "#151515",
    val darkBack: String = "#161618",
    val darkCard: String = "#1C1C1F",
    val darkText: String = "#F2F2F2",
    val accent: String = "#0A6FE0",
    val light1: String = "#00C8FF",
    val light2: String = "#4A6CF7",
    val motion: String = "TRAVEL",
    val speed: Double = 1.0,
    val corner: Int = 24,
    val depth: Int = 6,
    val pattern: String = "NONE",
)

data class LinkSpec(val title: String, val url: String, val onHome: Boolean = false)

data class CardText(val title: String = "", val subtitle: String = "")

data class Notice(val id: Long, val title: String, val text: String)

data class AppConfig(
    val themes: List<ThemeSpec> = emptyList(),
    /** Theme for people who have not picked one themselves; empty means the built-in one. */
    val defaultTheme: String = "",
    val appTitle: String = "",
    val tagline: String = "",
    val banner: String = "",
    val bannerLink: String = "",
    val record: CardText = CardText(),
    val audio: CardText = CardText(),
    val videos: CardText = CardText(),
    val links: List<LinkSpec> = emptyList(),
    val notice: Notice? = null,
    /** Replaces the built-in "what's new" text of [whatsNewVersion]. */
    val whatsNewVersion: String = "",
    val whatsNew: String = "",
    /** False offers phones only releases marked stable. */
    val includeTest: Boolean = true,
    /** The owner's own wording for app texts, by their English original. */
    val texts: Map<String, String> = emptyMap(),
) {
    fun toJson(): String = JSONObject()
        .put("themes", JSONArray(themes.map { t ->
            JSONObject().put("id", t.id).put("name", t.name)
                .put("lightBack", t.lightBack).put("lightCard", t.lightCard).put("lightText", t.lightText)
                .put("darkBack", t.darkBack).put("darkCard", t.darkCard).put("darkText", t.darkText)
                .put("accent", t.accent).put("light1", t.light1).put("light2", t.light2)
                .put("motion", t.motion).put("speed", t.speed).put("corner", t.corner)
                .put("depth", t.depth).put("pattern", t.pattern)
        }))
        .put("defaultTheme", defaultTheme).put("appTitle", appTitle).put("tagline", tagline)
        .put("banner", banner).put("bannerLink", bannerLink)
        .put("record", card(record)).put("audio", card(audio)).put("videos", card(videos))
        .put("links", JSONArray(links.map { JSONObject().put("title", it.title).put("url", it.url).put("onHome", it.onHome) }))
        .put("notice", notice?.let { JSONObject().put("id", it.id).put("title", it.title).put("text", it.text) })
        .put("whatsNewVersion", whatsNewVersion).put("whatsNew", whatsNew).put("includeTest", includeTest)
        .put("texts", JSONObject().also { o -> texts.forEach { (k, v) -> o.put(k, v) } })
        .toString(2)

    private fun card(c: CardText) = JSONObject().put("title", c.title).put("subtitle", c.subtitle)

    companion object {
        private val COLOUR = Regex("#[0-9A-Fa-f]{6}")

        /** Only ordinary secure web addresses are ever opened. */
        fun safeUrl(url: String): String = url.trim().takeIf {
            it.length <= 500 && it.startsWith("https://") && it.length > 8 && it.none { c -> c.isWhitespace() }
        }.orEmpty()

        fun parse(text: String): AppConfig? = runCatching {
            require(text.length <= CONFIG_MAX_BYTES)
            val o = JSONObject(text)
            fun JSONObject.text(key: String, max: Int) = optString(key, "").take(max)
            fun objects(key: String, max: Int): List<JSONObject> {
                val a = o.optJSONArray(key) ?: return emptyList()
                return (0 until minOf(a.length(), max)).mapNotNull { a.optJSONObject(it) }
            }
            fun card(key: String): CardText {
                val c = o.optJSONObject(key) ?: return CardText()
                return CardText(c.text("title", 30), c.text("subtitle", 60))
            }
            val plain = ThemeSpec("", "")
            val themes = objects("themes", 30).mapNotNull { t ->
                fun colour(key: String, fallback: String) = t.optString(key).takeIf { COLOUR.matches(it) } ?: fallback
                val id = t.text("id", 40)
                if (!id.startsWith("custom-")) return@mapNotNull null
                ThemeSpec(
                    id, t.text("name", 24).ifBlank { "My theme" },
                    colour("lightBack", plain.lightBack), colour("lightCard", plain.lightCard), colour("lightText", plain.lightText),
                    colour("darkBack", plain.darkBack), colour("darkCard", plain.darkCard), colour("darkText", plain.darkText),
                    colour("accent", plain.accent), colour("light1", plain.light1), colour("light2", plain.light2),
                    t.text("motion", 12), t.optDouble("speed", 1.0).takeIf { it.isFinite() }?.coerceIn(0.2, 4.0) ?: 1.0,
                    t.optInt("corner", 24).coerceIn(0, 36), t.optInt("depth", 6).coerceIn(0, 10), t.text("pattern", 12),
                )
            }
            val notice = o.optJSONObject("notice")?.let {
                Notice(it.optLong("id"), it.text("title", 60), it.text("text", 1500)).takeIf { n -> n.id > 0 && n.text.isNotBlank() }
            }
            AppConfig(
                themes, o.text("defaultTheme", 40), o.text("appTitle", 24), o.text("tagline", 40),
                o.text("banner", 160), safeUrl(o.optString("bannerLink")),
                card("record"), card("audio"), card("videos"),
                objects("links", 20).mapNotNull { l ->
                    val url = safeUrl(l.optString("url"))
                    val title = l.text("title", 30)
                    if (url.isEmpty() || title.isBlank()) null else LinkSpec(title, url, l.optBoolean("onHome"))
                },
                notice, o.text("whatsNewVersion", 30), o.text("whatsNew", 1500), o.optBoolean("includeTest", true),
                texts(o.optJSONObject("texts")),
            )
        }.getOrNull()

        private fun texts(o: JSONObject?): Map<String, String> {
            if (o == null) return emptyMap()
            return o.keys().asSequence()
                .filter { it.isNotEmpty() && it.length <= 600 }
                .map { it to o.optString(it).take(600) }
                .filter { it.second.isNotBlank() }
                .take(400).toMap()
        }

        /** The changes from [old] to [new], in Hindi written with English letters, one per line. */
        fun changes(old: AppConfig, new: AppConfig): List<String> = buildList {
            val before = old.themes.associateBy { it.id }
            val after = new.themes.associateBy { it.id }
            new.themes.forEach {
                if (it.id !in before) add("Naya theme aaya hai: ${it.name}")
                else if (before[it.id] != it) add("Theme \"${it.name}\" ko update kiya gaya hai")
            }
            old.themes.filter { it.id !in after }.forEach { add("Theme \"${it.name}\" hata diya gaya hai") }
            if (old.defaultTheme != new.defaultTheme) add("App ka default theme badal gaya hai")
            if (old.appTitle != new.appTitle || old.tagline != new.tagline) add("Home screen ka naam/heading badla hai")
            if (old.banner != new.banner || old.bannerLink != new.bannerLink) {
                add(if (new.banner.isBlank()) "Home se message hata diya gaya hai" else "Home par naya message: ${new.banner}")
            }
            if (old.record != new.record || old.audio != new.audio || old.videos != new.videos) add("Home ke cards ka text badla hai")
            val oldLinks = old.links.map { it.title to it.url }.toSet()
            val newLinks = new.links.map { it.title to it.url }.toSet()
            new.links.filter { (it.title to it.url) !in oldLinks }.forEach { add("Naya link juda hai: ${it.title}") }
            old.links.filter { (it.title to it.url) !in newLinks }.forEach { add("Link hata diya gaya hai: ${it.title}") }
            new.texts.filter { old.texts[it.key] != it.value }.forEach {
                add("Text badla: \"${it.key.take(40)}\" → \"${it.value.take(40)}\"")
            }
            old.texts.keys.filter { it !in new.texts }.forEach { add("Text wapas original: \"${it.take(40)}\"") }
            if (old.whatsNew != new.whatsNew) add("\"Naya kya hai\" wala text badla hai")
            if (old.includeTest != new.includeTest) {
                add(if (new.includeTest) "Ab har naya version update mein aayega" else "Ab sirf stable version update mein aayenge")
            }
        }
    }
}
