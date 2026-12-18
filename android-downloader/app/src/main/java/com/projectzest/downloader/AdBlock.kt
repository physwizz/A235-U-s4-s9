package com.projectzest.downloader

import java.net.URI

/** حاجز إعلانات بسيط للمتصفّح المدمج: قايمة دومينات إعلانية/تتبّع (بدون أي اعتماد على أندرويد عشان يتختبر). */
object AdBlockLogic {
    /** أي دومين بينتهي بواحد من دول (أو يساويه) بيتمنع. */
    private val domains = setOf(
        // شبكات إعلانات عامة
        "doubleclick.net", "googlesyndication.com", "googleadservices.com", "adservice.google.com",
        "adnxs.com", "taboola.com", "outbrain.com", "mgid.com", "revcontent.com", "adcash.com",
        "bidvertiser.com", "a-ads.com", "adsterra.com", "ad-maven.com", "admaven.com",
        // إعلانات بوب-أب / إعادة توجيه (منتشرة في مواقع الفيديو)
        "popads.net", "popcash.net", "propellerads.com", "clickadu.com", "hilltopads.net",
        "onclickads.net", "tsyndicate.com", "realsrv.com", "magsrv.com", "yllix.com",
        "exoclick.com", "exosrv.com", "juicyads.com", "trafficjunky.com", "trafficfactory.com",
        "ero-advertising.com", "adspyglass.com", "plugrush.com", "clickaine.com",
        // اللي ظهر في سجل المستخدم
        "yua5.com", "talofer.com",
        // تتبّع
        "scorecardresearch.com", "adsrvr.org", "criteo.com", "moatads.com",
    )

    /** بادئات هوست بتدل على سيرفر إعلانات. */
    /** مواقع المراهنات والإعلانات التابعة: أي هوست فيه الكلمات دي بيتعامل كإعلان. */
    private val keywords = listOf("1xlite", "1xbet", "melbet", "betwinner", "linebet", "mostbet")

    private val prefixes = listOf("ads.", "adserver.", "adservice.", "pagead.", "banner.", "popunder.")

    fun hostOf(url: String?): String? {
        if (url == null) return null
        return try { URI(url).host?.lowercase() } catch (_: Exception) { null }
    }

    fun isAdHost(host: String?): Boolean {
        val h = host?.lowercase()?.trimEnd('.') ?: return false
        if (prefixes.any { h.startsWith(it) } || keywords.any { it in h }) return true
        return domains.any { h == it || h.endsWith(".$it") }
    }

    fun isAdUrl(url: String?): Boolean = isAdHost(hostOf(url))

    /**
     * هل نمنع الطلب ده؟
     * - أي ملف فرعي (سكريبت/صورة/iframe) من دومين إعلاني: يتمنع دايمًا.
     * - فتح صفحة كاملة: يتمنع بس لو مفيش ضغطة من المستخدم (تحويل تلقائي/بوب-أب)،
     *   عشان لو المستخدم داس على لينك بنفسه يفتح عادي.
     */
    fun shouldBlock(url: String?, isMainFrame: Boolean, hasGesture: Boolean): Boolean {
        if (!isAdUrl(url)) return false
        return !isMainFrame || !hasGesture
    }
}
