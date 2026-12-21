package com.app.mrds.core.media

/** Media CDNs rotate independently of page mirrors. Keep previous origins for saved URLs. */
internal object ArticleMediaOrigins {
    val images = setOf("https://pic.utukdp.cn", "https://pic.tukqxb.cn")
    val playlistHosts = setOf("hls.wobiuy.cn", "hls.ohjzmm.cn")
    val videoHosts = playlistHosts + setOf("ts.zhixunkeji.xyz", "tx-vv.doudou520.online", "mts.hhjd.mobi")
    val videos: Set<String> = videoHosts.mapTo(mutableSetOf()) { "https://$it" }
}
