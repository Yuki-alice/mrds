package com.app.mrds.core.parser

import com.fleeksoft.ksoup.nodes.Element

/** 归档页 / 分类导航 / 静态页 */
object PageParsers {
    data class Line(val origin: String, val backup: Boolean)

    private val originRegex = Regex("""https://[a-z0-9.-]+\.[a-z]{2,}""")
    private val plainLineLabel = Regex("""^(线路|备用线路)\s*[A-Za-z0-9一二三四五六七八九十]+\s*[:：]\s*(.+)$""")
    private val publishedLabel = Regex("""^每日大赛(?:最新网址|备用网址|永久地址)\s*[:：]\s*(?:（[^）]*）\s*)?(?:https://)?([A-Za-z0-9.-]+\.[A-Za-z]{2,})/?$""")

    /** A loading page has exactly one self-targeted link. Never evaluate its inline script. */
    fun loadingTarget(html: String, pageUrl: String): String? {
        val doc = cleanDocument(html, pageUrl)
        val link = doc.select("body a[href]").singleOrNull() ?: return null
        if (link.attr("target") != "_self" || !link.text().startsWith("加载中")) return null
        return link.attr("href")
    }

    fun directoryLines(html: String, pageUrl: String): List<Line> {
        val doc = cleanDocument(html, pageUrl)
        val structured = doc.select("a[data-line][data-group][data-base][href]").mapNotNull { a ->
            val group = a.attr("data-group")
            val origin = a.attr("data-base").trimEnd('/')
            if (group !in setOf("primary", "backup") || origin != a.attr("href").trimEnd('/') ||
                !originRegex.matches(origin)
            ) return@mapNotNull null
            Line(origin, group == "backup")
        }
        // Navigation portals also publish plain links like <a href="https://x.domain/">线路一：x.domain</a>.
        // Require the label's host to match the href origin so spoofed labels or ad links never qualify.
        val labelled = doc.select("a[href]").mapNotNull { a ->
            val match = plainLineLabel.matchEntire(clean(a.text())) ?: return@mapNotNull null
            val labelHost = match.groupValues[2].trim().removePrefix("https://").trimEnd('/').lowercase()
            val origin = a.attr("href").trim().trimEnd('/')
            if (!originRegex.matches(origin) || labelHost != origin.removePrefix("https://").lowercase()) {
                return@mapNotNull null
            }
            Line(origin, match.groupValues[1] == "备用线路")
        }
        return (structured + labelled).distinctBy { it.origin }.sortedBy { it.backup }
    }

    private fun clean(s: String?): String = (s ?: "").replace(Regex("\\s+"), " ").trim()

    /** Candidate addresses only. The network layer must separately trust each origin. */
    fun publishedOrigins(html: String, pageUrl: String): List<String> {
        val doc = cleanDocument(html, pageUrl)
        return doc.select(".post-content p").mapNotNull { paragraph ->
            val host = publishedLabel.matchEntire(clean(paragraph.text()))?.groupValues?.get(1)
            host?.lowercase()?.let { "https://$it" }
        }.distinct()
    }

    fun parseArchives(html: String, pageUrl: String): ArchivesResult {
        val doc = cleanDocument(html, pageUrl)
        val groups = ArrayList<ArchiveGroup>()
        var total = 0
        for (g in doc.select(".archives")) {
            val month = g.attr("data-date").ifBlank {
                Regex("\\d{4}-\\d{2}").find(g.selectFirst("h2")?.text() ?: "")?.value ?: ""
            }.ifBlank { null }
            val label = clean(g.selectFirst("h2")?.text())
            val items = ArrayList<ArchiveItem>()
            for (a in g.select(".brick a[href]")) {
                val href = a.attr("href")
                val id = UrlRules.extractPostId(href) ?: continue
                val date = clean(a.selectFirst(".time")?.text()).ifBlank { null }
                val clone = a.clone()
                for (t in clone.select(".time")) t.remove()
                val title = clean(clone.text())
                items.add(ArchiveItem(id, UrlRules.absolute(href, pageUrl) ?: continue, date, title))
            }
            total += items.size
            if (items.isNotEmpty()) groups.add(ArchiveGroup(month, label, items))
        }

        var pagination = Pagination(null, null, null)
        val nav = doc.selectFirst("ul.page-navigator")
        if (nav != null) {
            val nums = nav.select("li a").mapNotNull { clean(it.text()).toIntOrNull() }.filter { it > 0 }
            var nextHref = nav.selectFirst("li.next a")?.attr("href")
            if (nextHref.isNullOrBlank()) {
                for (a in nav.select("li a")) {
                    if (Regex("下一页|next", RegexOption.IGNORE_CASE).containsMatchIn(clean(a.text()))) {
                        nextHref = a.attr("href"); break
                    }
                }
            }
            val cur = Regex("/archives/page/(\\d+)/").find(pageUrl)?.groupValues?.get(1)?.toIntOrNull()
            pagination = Pagination(cur ?: 1, if (nums.isNotEmpty()) nums.max() else null, UrlRules.absolute(nextHref, pageUrl))
        }
        return ArchivesResult(groups, total, pagination)
    }

    fun parseCategories(html: String): List<Category> {
        val doc = cleanDocument(html, "https://mrds.com/")
        val map = LinkedHashMap<String, String>()
        for (a in doc.select("a[href*=/category/]")) {
            val href = a.attr("href")
            val slug = Regex("/category/([^/]+)/").find(href)?.groupValues?.get(1) ?: continue
            val name = clean(a.text())
            if (name.isNotEmpty() && !map.containsKey(slug)) map[slug] = name
        }
        return map.map { Category(it.key, it.value) }
    }

    private val STATIC_CONTAINERS = listOf(
        ".post-content[itemprop=articleBody]", ".ai-tech-container", ".content", "#index", ".container .row", "main", "body"
    )

    fun parseStaticPage(html: String, url: String): StaticPage {
        val doc = cleanDocument(html, url)
        val title = clean(doc.selectFirst("h1")?.text())
            .ifBlank { clean(doc.selectFirst("meta[property=og:title]")?.attr("content")) }
            .ifBlank { clean(doc.selectFirst("title")?.text()?.replace(Regex("\\s*[-|｜].*$"), "")) }

        var mainEl: Element? = null
        for (sel in STATIC_CONTAINERS) {
            val c = doc.selectFirst(sel)
            if (c != null && clean(c.text()).length > 40) { mainEl = c; break }
        }
        if (mainEl == null) mainEl = doc.body()

        val c = mainEl.clone()
        for (e in c.select("script, style, noscript, .horizontal-banner, a.tjtagmanager, [data-event=ad_click]")) e.remove()

        val images = ArrayList<String>()
        for (img in c.select("img")) {
            val src = listOf(img.attr("x-image-loader-url"), img.attr("z-image-loader-url"), img.attr("data-src"), img.attr("src"))
                .firstOrNull { it.isNotBlank() }.orEmpty()
            UrlRules.absolute(src, url)?.let { images.add(it) }
        }

        val links = ArrayList<Link>()
        val seen = HashSet<String>()
        for (a in c.select("a[href]")) {
            val u = UrlRules.absolute(a.attr("href"), url) ?: continue
            if (seen.add(u)) links.add(Link(clean(a.text()), u))
        }

        val downloads = ArrayList<Link>()
        for (el in mainEl.select("[data-src]")) {
            val h = el.attr("data-src")
            if (h.isNotBlank()) downloads.add(Link(clean(el.text()), UrlRules.absolute(h, url) ?: continue))
        }
        for (a in mainEl.select("a[href]")) {
            if (a.attr("href").endsWith(".apk")) downloads.add(Link(clean(a.text()), UrlRules.absolute(a.attr("href"), url) ?: continue))
        }

        val blocks = ArrayList<String>()
        for (e in c.select("p, h1, h2, h3, h4, li")) {
            val t = clean(e.text())
            if (t.isNotEmpty()) blocks.add(t)
        }

        return StaticPage(title, url, images, links, downloads, blocks.joinToString("\n"))
    }
}

