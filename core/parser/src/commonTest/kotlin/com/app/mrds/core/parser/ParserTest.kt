package com.app.mrds.core.parser

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class ParserTest {
    private val url = "https://sample.invalid/archives/4/"

    @Test
    fun addressPublicationExcludesAdsAndUnlabelledLinks() {
        val html = """
            <div class="post-content">
              <p>每日大赛最新网址: first.example</p>
              <p>每日大赛备用网址：<a href="/">https://second.example/</a></p>
              <p>每日大赛官方频道: other.example</p>
              <p>每日大赛备用网址：first.example@other.example</p>
              <p data-event="ad_click">每日大赛最新网址: ad.example</p>
            </div>
        """
        assertEquals(listOf("https://first.example", "https://second.example"), PageParsers.publishedOrigins(html, url))
    }

    @Test
    fun directoryUsesOnlyMatchingLineLinksAndKnownJumpPages() {
        val loading = """<a href="https://portal.example/" target="_self">加载中...</a>"""
        assertEquals("https://portal.example/", PageParsers.loadingTarget(loading, url))
        assertEquals(null, PageParsers.loadingTarget(loading + loading, url))
        assertEquals(null, PageParsers.loadingTarget(loading.replace("加载中", "下载"), url))
        val lines = """
            <a data-line="2" data-group="backup" data-base="https://b.example" href="https://b.example/"></a>
            <a data-line="1" data-group="primary" data-base="https://a.example/" href="https://a.example"></a>
            <a data-line="2" data-group="backup" data-base="https://b.example" href="https://b.example"></a>
            <a data-line="3" data-group="primary" data-base="https://c.example" href="https://other.example"></a>
            <a data-line="4" data-group="ad" data-base="https://d.example" href="https://d.example"></a>
            <a data-line="5" data-group="backup" data-base="http://e.example" href="http://e.example"></a>
        """
        assertEquals(listOf(PageParsers.Line("https://a.example", false), PageParsers.Line("https://b.example", true)),
            PageParsers.directoryLines(lines, url))
    }

    @Test
    fun filtersBeforeCollectingMediaAndPreservesOrder() {
        val html = """
            <article><div class="post-content" itemprop="articleBody">
              <div class="article-ads-btn"><img src="/ad.jpg"><div class="dplayer"></div></div>
              <blockquote>quote</blockquote><p>before<img src="/zw.png" data-rand="/x.jpg?a=1&amp;b=2">after</p>
              <div class="dplayer" data-config='{bad'></div>
              <a data-event="ad_click"><img src="/sell.png"></a>
              <video src="/demo.mp4"></video><img src="/x.jpg?a=1&amp;b=2">
              <table><tr><td>data</td></tr></table><a href="javascript:alert(1)">label</a>
            </div></article>
        """
        val blocks = DetailParser.parse(html, url).blocks
        assertEquals(listOf("quote", "before", "after", "data", "label"),
            blocks.filterIsInstance<ContentBlock.Text>().map { it.value.trim() })
        assertEquals("https://sample.invalid/x.jpg?a=1&b=2", (blocks[2] as ContentBlock.Image).url)
        assertEquals(ContentBlock.Missing("video"), blocks[4])
        assertEquals("mp4", (blocks[5] as ContentBlock.Video).sources.single().type)
        assertEquals(blocks[2], blocks[6])
        assertTrue(blocks.none { it is ContentBlock.Hyperlink })
    }

    @Test
    fun filtersSponsoredCardsEvenWhenTheyHaveValidPostLinks() {
        val html = """
            <article><div class="post-card"><a href="/archives/1/">first</a></div></article>
            <article class="ad-item"><div class="post-card"><a href="/archives/2/">second</a></div></article>
            <article><div class="post-card post-card-ads"><a href="/archives/3/">third</a></div></article>
            <article>
              <a href="/archives/193721/">
                <div class="post-card">
                  <div class="post-card-mask"><div class="post-card-container"><div class="post-card-info"></div></div></div>
                </div>
              </a>
            </article>
        """
        assertEquals(listOf("1"), ListParser.parse(html, url).items.map { it.id })
        assertFailsWith<IllegalArgumentException> { DetailParser.parse("<html>not a post</html>", url) }
    }
}
