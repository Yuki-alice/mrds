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
    private val whitespace = Regex("\\s+")
    private val horizontalSpace = Regex("[ \\t\\r ]+")
    private val spacesAroundNewline = Regex(" *\n+ *")

    /** Non-editorial chrome rendered inside .post-content around or after the article body. */
    private const val BODY_CHROME = ".article-address, .article-share-actions, .a2a_kit, .bling, .post-near, " +
        "nav.article-tag-list, .article-app-link, section.article-hot, #article-hot"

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
        val tags = body.select(".tags a[href*=/tag/], .article-tag-list a[href*=/tag/]").mapNotNull {
            val text = it.text().trim()
            val url = UrlRules.absolute(it.attr("href"), pageUrl) ?: return@mapNotNull null
            if (text.isEmpty()) null else Link(text, url)
        }.distinctBy { it.url }
        val noise = body.select("$PROMOTIONS, script, style, noscript, .tags, .content-tabs, img[id*=article-ads], $BODY_CHROME")
        val removed = noise.size
        noise.remove()
        // Match the site's address notice, boilerplate body label and SEO table without discarding editorial quotes/tables.
        val extras = body.select("blockquote, table, p, strong, h2.article-content-heading").filter { el ->
            val text = el.text().trim()
            when (el.tagName()) {
                "blockquote" -> text.contains("最新地址") && text.contains("推荐浏览器")
                "table" -> el.select("a[href*=/category/]").size >= 2
                "h2" -> el.hasClass("article-content-heading") && text == "正文内容"
                else -> text.startsWith("关键词：#") || text.startsWith("关键词:#") ||
                    text in setOf("热门大赛", "热门标签", "热门推荐")
            }
        }
        extras.forEach { it.remove() }
        val blocks = buildList {
            for (child in body.childNodes()) appendNode(child, pageUrl, "p", 0)
        }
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

    private fun MutableList<ContentBlock>.appendNode(node: Node, base: String, inheritedKind: String, depth: Int) {
        require(depth < 128) { "Excessive HTML nesting" }
        if (node is TextNode) {
            val text = cleanInline(node.text())
            if (text.isNotEmpty()) add(ContentBlock.Text(text, inheritedKind))
            return
        }
        if (node !is Element) return
        val tag = node.tagName().lowercase()
        when {
            isMedia(node) -> appendMedia(node, base)
            tag == "p" -> appendInlineFlow(node, base, if (inheritedKind in setOf("blockquote", "li")) inheritedKind else "p", depth + 1)
            tag == "blockquote" -> appendInlineFlow(node, base, "blockquote", depth + 1)
            tag == "li" -> appendInlineFlow(node, base, "li", depth + 1)
            tag in HEADING_TAGS -> appendInlineFlow(node, base, tag, depth + 1)
            tag == "a" -> {
                val label = cleanInline(node.text())
                val target = UrlRules.absolute(node.attr("href"), base)
                when {
                    node.selectFirst("img, video, .dplayer") != null ->
                        node.childNodes().forEach { appendNode(it, base, inheritedKind, depth + 1) }
                    target != null && label.isNotEmpty() && isActionableLink(target) ->
                        add(ContentBlock.Hyperlink(label, target))
                    label.isNotEmpty() -> add(ContentBlock.Text(label, inheritedKind))
                }
            }
            tag == "br" || tag == "hr" -> Unit
            else -> {
                val childKind = if (inheritedKind == "blockquote") "blockquote" else "p"
                node.childNodes().forEach { appendNode(it, base, childKind, depth + 1) }
            }
        }
    }

    /** Merges inline formatting siblings into one text run while preserving media and link order. */
    private fun MutableList<ContentBlock>.appendInlineFlow(el: Element, base: String, kind: String, depth: Int) {
        require(depth < 128) { "Excessive HTML nesting" }
        val buf = StringBuilder()
        fun flush() {
            val text = cleanInline(buf.toString())
            buf.clear()
            if (text.isNotEmpty()) add(ContentBlock.Text(text, kind))
        }

        lateinit var consume: (Element) -> Unit
        consume = { parent ->
            for (child in parent.childNodes()) {
                when {
                    child is TextNode -> buf.append(child.text().replace('\u00A0', ' ').replace(whitespace, " "))
                    child !is Element -> Unit
                    child.tagName().lowercase() == "br" -> buf.append('\n')
                    isMedia(child) -> {
                        flush()
                        appendMedia(child, base)
                    }
                    child.tagName().lowercase() == "a" -> {
                        val label = cleanInline(child.text())
                        val target = UrlRules.absolute(child.attr("href"), base)
                        when {
                            child.selectFirst("img, video, .dplayer") != null -> {
                                flush()
                                child.childNodes().forEach { appendNode(it, base, kind, depth + 1) }
                            }
                            target != null && label.isNotEmpty() && isActionableLink(target) -> {
                                flush()
                                add(ContentBlock.Hyperlink(label, target))
                            }
                            else -> buf.append(label)
                        }
                    }
                    child.isBlock() -> {
                        flush()
                        appendNode(child, base, kind, depth + 1)
                    }
                    else -> consume(child)
                }
            }
        }
        consume(el)
        flush()
    }

    private fun MutableList<ContentBlock>.appendMedia(el: Element, base: String) {
        val tag = el.tagName().lowercase()
        when {
            el.hasClass("dplayer") || tag == "video" -> add(video(el, base))
            tag == "img" -> {
                val url = imageUrl(el, base)
                if (url != null) {
                    add(ContentBlock.Image(url, el.attr("alt").trim()))
                } else if (!el.attr("src").contains("banner.png", true)) {
                    add(ContentBlock.Missing("image"))
                }
            }
        }
    }

    private fun isMedia(el: Element): Boolean =
        el.hasClass("dplayer") || el.tagName().lowercase() in setOf("img", "video")

    private fun isActionableLink(url: String): Boolean =
        !url.startsWith("mailto:", ignoreCase = true) && !url.contains("/cdn-cgi/l/email-protection")

    private fun cleanInline(raw: String): String {
        val horizontal = raw.replace('\u00A0', ' ').replace(horizontalSpace, " ")
        return spacesAroundNewline.replace(horizontal) { match ->
            if (match.value.count { it == '\n' } > 1) "\n\n" else "\n"
        }.trim()
    }

    private val HEADING_TAGS = setOf("h1", "h2", "h3", "h4", "h5", "h6")

    private fun imageUrl(img: Element, base: String): String? {
        val candidates = listOf(
            img.attr("x-image-loader-url"), img.attr("z-image-loader-url"),
            img.attr("data-src"), img.attr("data-original"),
        ) + img.attributes().filter { it.key.startsWith("data-") }.map { it.value } + img.attr("src")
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
