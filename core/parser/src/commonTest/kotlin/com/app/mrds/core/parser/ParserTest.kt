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
    fun directoryAndPublishedOriginsMatchLivePortalAndAddressGuideMarkup() {
        val ybml = """
            <div class="post-content" itemprop="articleBody">
              <blockquote class="article-address">
                <p class="article-address-row"><span>国内访问</span><a href="https://mrdsc3.com"><span>https://mrdsc3.com</span></a></p>
              </blockquote>
              <div class="directory-address-guide">
                <p>每日大赛最新网址: <a href="https://mrdsc3.com">https://mrdsc3.com</a></p>
                <p>每日大赛备用网址: <a href="https://mrds114.com">https://mrds114.com</a></p>
                <p>每日大赛永久地址:（需要VPN）<a href="https://mrds.com">https://mrds.com</a></p>
                <p>每日大赛官方推特:<a href="https://x.com/mrds66_com1">https://x.com/mrds66_com1</a></p>
              </div>
            </div>
        """
        assertEquals(listOf("https://mrdsc3.com", "https://mrds114.com", "https://mrds.com"),
            PageParsers.publishedOrigins(ybml, "https://mrds.com/ybml.html"))

        val portal = """
            <div class="links">
              <a href="https://belt.vrbzbfpem.cc/" target="_blank" rel="nofollow noopener">线路一：belt.vrbzbfpem.cc</a>
              <a href="https://block.vrbzbfpem.cc/">线路二：block.vrbzbfpem.cc</a>
              <a href="https://award.vyopvhrwl.cc/" target="_blank">备用线路一：award.vyopvhrwl.cc</a>
              <a href="https://evil.example/">线路三：belt.vrbzbfpem.cc</a>
              <a href="https://self-spoof.example/">线路四：evil.example</a>
              <a href="https://ad.example/">广告推广：https://ad.example</a>
              <a href="mailto:mrds.club@gmail.com">mrds.club@gmail.com</a>
            </div>
        """
        assertEquals(
            listOf(
                PageParsers.Line("https://belt.vrbzbfpem.cc", false),
                PageParsers.Line("https://block.vrbzbfpem.cc", false),
                PageParsers.Line("https://award.vyopvhrwl.cc", true),
            ),
            PageParsers.directoryLines(portal, "https://www.ncsqpnlqm.cc/"),
        )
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
    fun resolvesLoaderUrlAttributesForDetailImagesAndCardCovers() {
        val detailHtml = """
            <article><div class="post-content" itemprop="articleBody">
              <p>正文<img src="/usr/plugins/tbxw/zw.png" data-xuid="1" z-image-loader-url="https://pic.utukdp.cn/a.jpeg" alt="图1"></p>
              <p><img src="/usr/plugins/tbxw/zw.png" data-xuid="2" x-image-loader-url="https://pic.utukdp.cn/eager.jpg" z-image-loader-url="https://pic.utukdp.cn/lazy.jpg"></p>
            </div></article>
        """
        val images = DetailParser.parse(detailHtml, url).blocks.filterIsInstance<ContentBlock.Image>()
        assertEquals(listOf("https://pic.utukdp.cn/a.jpeg", "https://pic.utukdp.cn/eager.jpg"), images.map { it.url })
        assertTrue(DetailParser.parse(detailHtml, url).blocks.none { it is ContentBlock.Missing })

        val listHtml = """
            <article><meta itemprop="url mainEntityOfPage" content="/archives/4/" /><div class="post-card">
              <div class="blog-background" z-bg-loader-url="https://pic.utukdp.cn/cover1.jpeg"></div>
              <div class="post-card-mask"><h2 class="post-card-title">标题一</h2></div>
            </div></article>
            <article><meta itemprop="url mainEntityOfPage" content="/archives/5/" /><div class="post-card">
              <div class="blog-background" x-bg-loader-url="https://pic.utukdp.cn/cover2.jpg" z-bg-loader-url="https://pic.utukdp.cn/bg-lazy.jpg"></div>
              <meta itemprop="image" content="https://pic.utukdp.cn/meta.jpg">
              <h2 class="post-card-title">标题二</h2>
            </div></article>
        """
        assertEquals(listOf("https://pic.utukdp.cn/cover1.jpeg", "https://pic.utukdp.cn/cover2.jpg"),
            ListParser.parse(listHtml, url).items.map { it.cover })
    }

    @Test
    fun stripsBodyChromeMergesInlineTextAndPreservesStructureKinds() {
        val html = """
            <article><div class="post-content" itemprop="articleBody">
              <blockquote class="article-address"><h2>每日大赛最新地址</h2><p>最新地址 推荐浏览器</p></blockquote>
              <h2 class="article-content-heading">正文内容</h2>
              <p>前文<strong>加粗词</strong><em>斜体</em>后文<br>第二行</p>
              <blockquote><p>引用内容</p></blockquote>
              <ul><li>第一条规则</li><li>第二条 • 自带符号</li></ul>
              <p><a href="/archives/123/">👉点我跳转</a></p>
              <div class="article-share-actions"><a href="https://www.addtoany.com/share"> </a><button>复制链接，分享好友</button></div>
              <div class="a2a_kit"><p>复制成功，打开微信</p></div>
              <div class="post-near"><a href="/archives/122/">上一篇</a></div>
              <div class="tags"><a href="/tag/反差/">反差</a></div>
              <nav class="article-tag-list"><a href="/tag/反差/">反差</a><a href="/tag/校园/">校园</a></nav>
              <p class="article-app-link"><a href="https://app.example/">下载每日大赛APP</a></p>
              <section class="article-hot"><h2>热门大赛</h2><p>发现更多热门内容</p></section>
            </div></article>
        """
        val post = DetailParser.parse(html, url)
        assertEquals(
            listOf(
                ContentBlock.Text("前文加粗词斜体后文\n第二行", "p"),
                ContentBlock.Text("引用内容", "blockquote"),
                ContentBlock.Text("第一条规则", "li"),
                ContentBlock.Text("第二条 • 自带符号", "li"),
                ContentBlock.Hyperlink("👉点我跳转", "https://sample.invalid/archives/123/"),
            ),
            post.blocks,
        )
        assertEquals(listOf("反差", "校园"), post.tags.map { it.text })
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
