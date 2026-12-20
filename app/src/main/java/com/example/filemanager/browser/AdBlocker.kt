package com.example.filemanager.browser

/** 轻量广告拦截：按广告域名后缀 + 常见广告路径匹配。 */
object AdBlocker {
    private val adHosts = listOf(
        "doubleclick.net", "googlesyndication.com", "googleadservices.com", "adservice.google.com",
        "ads.baidu.com", "cpro.baidustatic.com", "pos.baidu.com", "eclick.baidu.com", "hm.baidu.com",
        "ads.zhihu.com", "adservice.taobao.com", "atanx.alicdn.com", "g.alicdn.com/ad",
        "ads.tencent.com", "ads.qq.com", "v.gdt.qq.com", "mi.gdt.qq.com", "tom.gdt.qq.com",
        "advertising.com", "adcolony.com", "applovin.com", "unityads.unity3d.com",
        "pangle.io", "pangolin-sdk-toutiao.com", "ads.toutiao.com", "ad.ixigua.com",
        "cnzz.com", "umeng.com", "ad.xiaomi.com", "ad.mi.com", "ads.kuaishou.com",
        "ads.youtube.com", "ad.doubleclick.net", "ib.adnxs.com", "taboola.com", "outbrain.com"
    )

    private val adFragments = listOf(
        "/adserver", "/adservice", "/advert/", "/ads/", "/adv/", "/ad_img/", "/adimage",
        "/api/ad/", "/popup/ad", "/banner_ad", "/ad_banner", "/adclick", "/click_ad"
    )

    fun shouldBlock(url: String): Boolean {
        val lower = url.lowercase()
        if (lower.startsWith("data:") || lower.startsWith("blob:")) return false
        val host = try { java.net.URI(lower).host ?: "" } catch (_: Throwable) {
            lower.substringAfter("://").substringBefore("/").substringBefore("?")
        }
        if (host.isEmpty()) return false
        for (ad in adHosts) {
            if (host == ad || host.endsWith(".$ad")) return true
        }
        for (frag in adFragments) {
            if (lower.contains(frag)) return true
        }
        return false
    }
}
