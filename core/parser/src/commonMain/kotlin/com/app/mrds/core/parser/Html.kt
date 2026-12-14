package com.app.mrds.core.parser

import com.fleeksoft.ksoup.Ksoup
import com.fleeksoft.ksoup.nodes.Document

internal const val PROMOTIONS = ".ad-item, .article-ads-btn, .article-download, " +
    ".horizontal-banner, .post-card-ads, a.tjtagmanager, [data-event=ad_click], " +
    "iframe, object, embed, ins.adsbygoogle, [data-ad-slot]"

internal fun cleanDocument(html: String, url: String): Document {
    val doc = Ksoup.parse(html, url)
    doc.select("article:has(.post-card-ads), $PROMOTIONS").remove()
    return doc
}

internal object UrlRules {
    private val post = Regex("""/archives/(\d+)(?:[/?#]|$)""")
    private val web = Regex("""https?://[^/@\s?#\\]+(?:[/?#][^\s\\]*)?""", RegexOption.IGNORE_CASE)

    fun extractPostId(href: String?): String? = href?.let { post.find(it)?.groupValues?.get(1) }

    fun absolute(href: String?, base: String): String? {
        val value = href?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        if (web.matches(value)) return value
        if (value.startsWith("//")) return (base.substringBefore(':') + ":" + value).takeIf(web::matches)
        if (':' in value.substringBefore('/') || '\\' in value) return null
        val link = Ksoup.parse("<a></a>", base).selectFirst("a") ?: return null
        return link.attr("href", value).absUrl("href").takeIf(web::matches)
    }
}
