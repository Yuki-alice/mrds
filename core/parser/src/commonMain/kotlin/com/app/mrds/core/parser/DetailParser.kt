package com.app.mrds.core.parser

import com.fleeksoft.ksoup.Ksoup
import com.fleeksoft.ksoup.nodes.Element
import com.fleeksoft.ksoup.nodes.Node
import com.fleeksoft.ksoup.nodes.TextNode
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

object DetailParser {
    private val picture = Regex("""\.(?:jpe?g|png|gif|webp|avif)(?:[?#]|$)""", RegexOption.IGNORE_CASE)
    private val placeholder = Regex("""(?:^|/)(?:zw|banner)\.png(?:[?#]|$)""", RegexOption.IGNORE_CASE)

    fun parse(html: String, pageUrl: String): PostDetail {
        val doc = Ksoup.parse(html, pageUrl)
        val body = requireNotNull(doc.selectFirst(".post-content[itemprop=articleBody]")) {
            "Missing article body"
        }
        val id = requireNotNull(
            UrlRules.extractPostId(doc.selectFirst("meta[itemprop=\"url mainEntityOfPage\"]")?.attr("content"))
                ?: UrlRules.extractPostId(pageUrl)
        ) { "Missing article identity" }
        val author = doc.selectFirst(".post-meta a[href*=/author/]")
        val tags = body.select(".tags a[href*=/tag/]").mapNotNull {
            Link(it.text(), UrlRules.absolute(it.attr("href"), pageUrl) ?: return@mapNotNull null)
        }
        val noise = body.select("$PROMOTIONS, script, style, noscript, .tags, .content-tabs, img[id*=article-ads]")
        val removed = noise.size
        noise.remove()
        // Match the site's address notice and SEO table without discarding editorial quotes/tables.
        val extras = body.select("blockquote, table, p, strong").filter { el ->
            val text = el.text().trim()
            when (el.tagName()) {
                "blockquote" -> text.contains("最新地址") && text.contains("推荐浏览器")
                "table" -> el.select("a[href*=/category/]").size >= 2
                else -> text.startsWith("关键词：#") || text.startsWith("关键词:#") ||
                    text in setOf("热门大赛", "热门标签", "热门推荐")
            }
        }
        extras.forEach { it.remove() }
        val blocks = buildList { appendNodes(body, pageUrl, "p", 0) }
        require(blocks.isNotEmpty()) { "No readable article blocks" }
        return PostDetail(
            id = id,
            title = doc.selectFirst("h1.post-title, h1[itemprop=\"name headline\"]")?.text()
                ?: doc.selectFirst("title")?.text().orEmpty(),
            author = doc.selectFirst("article [itemprop=author] meta[itemprop=name]")?.attr("content")
                ?: author?.text(),
            authorId = author?.attr("href")?.substringAfter("/author/")?.substringBefore('/'),
            publishedAt = doc.selectFirst("meta[itemprop=datePublished]")?.attr("content"),
            categories = doc.select(".post-meta a[href*=/category/]").map {
                Category(it.attr("href").substringAfter("/category/").substringBefore('/'), it.text())
            }.distinctBy { it.slug },
            tags = tags,
            blocks = blocks,
            filteredNodes = removed + extras.size,
        )
    }

    private fun MutableList<ContentBlock>.appendNodes(node: Node, base: String, kind: String, depth: Int) {
        require(depth < 128) { "Excessive HTML nesting" }
        if (node is TextNode) {
            val text = node.text()
            if (text.isNotBlank()) add(ContentBlock.Text(text, kind))
            return
        }
        if (node !is Element) return
        val tag = node.tagName()
        when {
            node.hasClass("dplayer") || tag == "video" -> add(video(node, base))
            tag == "img" -> {
                val url = imageUrl(node, base)
                if (url != null) {
                    add(ContentBlock.Image(url, node.attr("alt")))
                } else if (!node.attr("src").contains("banner.png", true)) {
                    add(ContentBlock.Missing("image"))
                }
            }
            tag == "a" && node.selectFirst("img, video, .dplayer") == null -> {
                val target = UrlRules.absolute(node.attr("href"), base)
                if (target != null) {
                    add(ContentBlock.Hyperlink(node.text(), target))
                } else if (node.text().isNotBlank()) {
                    add(ContentBlock.Text(node.text(), kind))
                }
            }
            else -> {
                val next = if (node.isBlock()) tag else kind
                node.childNodes().forEach { appendNodes(it, base, next, depth + 1) }
            }
        }
    }

    private fun imageUrl(img: Element, base: String): String? {
        val candidates = listOf(img.attr("data-src"), img.attr("data-original")) +
            img.attributes().filter { it.key.startsWith("data-") }.map { it.value } + img.attr("src")
        return candidates.firstNotNullOfOrNull { value ->
            if (picture.containsMatchIn(value) && !placeholder.containsMatchIn(value)) {
                UrlRules.absolute(value, base)
            } else null
        }
    }

    private fun video(el: Element, base: String): ContentBlock {
        val config = el.attr("data-config").takeIf { it.isNotBlank() }?.let {
            try {
                Json.parseToJsonElement(it) as? JsonObject
            } catch (_: SerializationException) {
                null
            }
        }
        val sources = buildList {
            fun source(codec: String, value: String?) {
                val url = UrlRules.absolute(value, base) ?: return
                val path = url.substringBefore('?').substringBefore('#').lowercase()
                val format = when {
                    path.endsWith(".m3u8") -> "hls"
                    path.endsWith(".mp4") -> "mp4"
                    else -> return
                }
                add(VideoSource(codec, format, url))
            }
            source("h264", (config?.get("video") as? JsonObject)?.field("url"))
            source("h265", (config?.get("video_h265") as? JsonObject)?.field("url"))
            source("auto", el.attr("src"))
            el.select("source[src]").forEach { source("auto", it.attr("src")) }
        }
        if (sources.isEmpty()) return ContentBlock.Missing("video")
        return ContentBlock.Video(el.attr("data-video_id").ifBlank { null }, sources.distinctBy { it.url })
    }
}
