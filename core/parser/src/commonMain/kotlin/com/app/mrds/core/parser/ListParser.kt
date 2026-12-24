package com.app.mrds.core.parser

import com.fleeksoft.ksoup.nodes.Element

/** 列表页解析（首页/分类/搜索/标签/作者 共用一个卡片结构） */
object ListParser {

    private fun clean(s: String?): String = (s ?: "").replace(Regex("\\s+"), " ").trim()

    fun parse(html: String, pageUrl: String): ListResult {
        val doc = cleanDocument(html, pageUrl)
        val items = ArrayList<PostSummary>()

        for (el in doc.select("article")) {
            if (el.selectFirst(".post-card") == null) continue

            val href = el.selectFirst("meta[itemprop=\"url mainEntityOfPage\"]")?.attr("content")
                ?: el.selectFirst("a[href*=/archives/]")?.attr("href")
            val id = UrlRules.extractPostId(href) ?: continue

            // 标题：clone 后删掉 .wrap 角标
            var title = ""
            val titleEl = el.selectFirst(".post-card-title")
            if (titleEl != null) {
                val c = titleEl.clone()
                for (w in c.select(".wrap")) w.remove()
                title = clean(c.text())
            }
            if (title.isEmpty()) {
                title = clean(el.selectFirst("a[href*=/archives/]")?.attr("title"))
                if (title.isEmpty()) title = clean(el.selectFirst(".post-card img")?.attr("alt"))
            }

            // 站内宣传横幅常伪装为无标题且信息栏完全空白的归档卡片，予以过滤。
            val infoEl = el.selectFirst(".post-card-info")
            if (titleEl == null && title.isEmpty() && infoEl != null && clean(infoEl.text()).isEmpty()) {
                continue
            }

            // 作者
            var author = clean(el.selectFirst(".post-card-info span[itemprop=author]")?.text())
                .replace(Regex("[•·]\\s*$"), "")
                .ifBlank { null }
            if (author == null) {
                author = clean(el.selectFirst("[itemprop=author] meta[itemprop=name]")?.attr("content"))
                    .ifBlank { null }
            }

            // 日期
            val date = el.selectFirst("span[itemprop=datePublished]")?.attr("content")
                ?: el.selectFirst("meta[itemprop=dateModified]")?.attr("content")

            // 分类：post-card-info 最后一个纯文本 span
            var categories: List<String> = emptyList()
            val spans = el.select(".post-card-info > span")
            if (spans.size > 0) {
                val last = clean(spans[spans.size - 1].text())
                if (last.isNotEmpty() && !last.contains("•")) {
                    categories = last.split(Regex("[,，、]")).map { it.trim() }.filter { it.isNotEmpty() }
                }
            }

            // 封面：优先卡片内联脚本 loadBannerDirect('URL')，其次背景懒加载属性、meta[itemprop=image]、卡片 img
            val scriptText = el.select("script").joinToString(" ") { it.data() }
            val banner = Regex("""loadBannerDirect\(\s*['"]([^'"]+)['"]""").find(scriptText)
            val bg = el.selectFirst(".blog-background[x-bg-loader-url], .blog-background[z-bg-loader-url]")
                ?: el.selectFirst("[x-bg-loader-url], [z-bg-loader-url]")
            val cardImg = el.selectFirst(".post-card img")
            val coverCandidates = listOf(
                banner?.groupValues?.get(1),
                bg?.let { it.attr("x-bg-loader-url").ifBlank { it.attr("z-bg-loader-url") } },
                el.selectFirst("meta[itemprop=image]")?.attr("content"),
                el.selectFirst("meta[itemprop=thumbnailUrl]")?.attr("content"),
                cardImg?.let { it.attr("x-image-loader-url").ifBlank { it.attr("z-image-loader-url") }.ifBlank { it.attr("src") } },
            )
            val cover = coverCandidates.firstNotNullOfOrNull { UrlRules.absolute(it, pageUrl) }

            val hot = Regex("HOT|热搜", RegexOption.IGNORE_CASE)
                .containsMatchIn(clean(el.selectFirst(".post-card-title .wraps")?.text()))

            items.add(
                PostSummary(
                    id = id,
                    url = UrlRules.absolute("/archives/$id/", pageUrl) ?: continue,
                    title = title,
                    author = author,
                    publishedAt = date,
                    categories = categories,
                    cover = cover,
                    hot = hot,
                )
            )
        }

        return ListResult(items.distinctBy { it.id }, parsePagination(doc.selectFirst("ul.page-navigator"), pageUrl))
    }

    private fun parsePagination(nav: Element?, pageUrl: String): Pagination {
        if (nav == null) return Pagination(null, null, null)
        var current: Int? = null
        val activeTxt = clean(nav.selectFirst("li.active a")?.text())
        current = activeTxt.toIntOrNull()

        var total: Int? = null
        val nums = ArrayList<Int>()
        for (a in nav.select("li a")) {
            clean(a.text()).toIntOrNull()?.let { if (it > 0) nums.add(it) }
        }
        if (nums.isNotEmpty()) total = nums.max()

        var nextHref = nav.selectFirst("li.next a")?.attr("href")
        if (nextHref.isNullOrBlank()) {
            for (a in nav.select("li a")) {
                if (Regex("下一页|next", RegexOption.IGNORE_CASE).containsMatchIn(clean(a.text()))) {
                    nextHref = a.attr("href"); break
                }
            }
        }
        return Pagination(current, total, UrlRules.absolute(nextHref, pageUrl))
    }
}
