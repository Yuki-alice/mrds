package com.app.mrds.core.media

/** Known media CDN origins retained for fixture defaults and saved URLs; production loaders also allow rotating public HTTPS CDNs. */
internal object ArticleMediaOrigins {
    val images = setOf("https://pic.ljsjlr.cn", "https://pic.utukdp.cn", "https://pic.tukqxb.cn")
    val playlistHosts = setOf("hls.wobiuy.cn", "hls.ohjzmm.cn")
    val videoHosts = playlistHosts + setOf("ts.zhixunkeji.xyz", "tx-vv.doudou520.online", "mts.hhjd.mobi")
    val videos: Set<String> = videoHosts.mapTo(mutableSetOf()) { "https://$it" }
}
