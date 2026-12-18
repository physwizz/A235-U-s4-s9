package com.projectzest.downloader

import android.webkit.CookieManager
import android.webkit.WebView
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature

/**
 * سياسة الوضع الخاص (منطق صافي عشان يتختبر).
 *
 * CookieManager وWebStorage في أندرويد على مستوى التطبيق كله، فالطريقة القديمة (مسح الكوكيز عند الخروج) كانت بتمسح
 * تسجيلات الدخول العادية كمان، والتاب الخاص كان بيشوف كوكيز التابات العادية. الحل الصح هو بروفايل WebView منفصل
 * (androidx.webkit multi-profile). لو الجهاز مش بيدعمه بنعزل بالتعطيل: من غير كوكيز ولا تخزين مواقع طول ما الوضع الخاص شغّال،
 * ومن غير ما نمسح أي حاجة من الوضع العادي.
 */
object PrivateModeLogic {
    const val PROFILE_NAME = "zest_private"

    enum class Isolation { PROFILE, NO_STORAGE }

    fun isolation(multiProfileSupported: Boolean) = if (multiProfileSupported) Isolation.PROFILE else Isolation.NO_STORAGE

    /** null = الوضع العادي (كل حاجة شغّالة). */
    fun cookiesEnabled(i: Isolation?) = i != Isolation.NO_STORAGE
    fun domStorageEnabled(i: Isolation?) = i != Isolation.NO_STORAGE

    /** بنمسح بيانات الجلسة الخاصة بس لو ليها بروفايل لوحدها. مع العزل بالتعطيل مفيش حاجة اتخزّنت، وممنوع نمس بيانات الوضع العادي. */
    fun wipeOnExit(i: Isolation?) = i == Isolation.PROFILE

    /** هل نبعت كوكيز الصفحة (Cookie header) مع تحميل بيتبدأ من المتصفح؟ ممنوع في الخاص مع العزل بالتعطيل (الكوكيز المخزّنة عادية). */
    fun forwardCookies(private: Boolean, i: Isolation?) = !private || i == Isolation.PROFILE
}

object PrivateWeb {
    private fun multiProfile(): Boolean = try {
        WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)
    } catch (_: Throwable) { false }

    /** نوع العزل المتاح على الجهاز ده. */
    fun isolation(): PrivateModeLogic.Isolation = PrivateModeLogic.isolation(multiProfile())

    /**
     * بتتنادي أول حاجة بعد إنشاء الـ WebView وقبل أي تحميل أو إعدادات. الوضع العادي: مفيش حاجة (البروفايل الافتراضي).
     * الخاص: بنربطه بالبروفايل المنفصل، ولو فشل لأي سبب بنرجع للعزل بالتعطيل. بترجّع العزل المستخدم (أو null للعادي).
     */
    fun attach(web: WebView, private: Boolean): PrivateModeLogic.Isolation? {
        if (!private) return null
        if (!multiProfile()) return PrivateModeLogic.Isolation.NO_STORAGE
        return try {
            WebViewCompat.setProfile(web, PrivateModeLogic.PROFILE_NAME)
            PrivateModeLogic.Isolation.PROFILE
        } catch (_: Throwable) {
            PrivateModeLogic.Isolation.NO_STORAGE
        }
    }

    private fun profileCookies(): CookieManager? = try {
        ProfileStore.getInstance().getOrCreateProfile(PrivateModeLogic.PROFILE_NAME).cookieManager
    } catch (_: Throwable) { null }

    /** مدير الكوكيز بتاع الـ WebView ده (للإعدادات): بروفايل خاص، أو العام، أو null لو الكوكيز مقفولة. */
    fun cookieManagerFor(i: PrivateModeLogic.Isolation?): CookieManager? = when (i) {
        null -> CookieManager.getInstance()
        PrivateModeLogic.Isolation.PROFILE -> profileCookies()
        PrivateModeLogic.Isolation.NO_STORAGE -> null
    }

    /** هيدر Cookie اللي بيتبعت مع تحميل من المتصفح، من نفس بروفايل الصفحة (مش من الوضع العادي وإحنا في الخاص). */
    fun cookieHeader(private: Boolean, url: String): String? {
        val i = if (private) isolation() else null
        if (!PrivateModeLogic.forwardCookies(private, i)) return null
        return cookieManagerFor(i)?.getCookie(url)?.takeIf { it.isNotBlank() }
    }

    /** مسح بيانات الجلسة الخاصة عند الخروج. بيمس البروفايل الخاص بس، وفي العزل بالتعطيل مبيعملش حاجة. */
    fun wipe() {
        if (!PrivateModeLogic.wipeOnExit(isolation())) return
        runCatching {
            profileCookies()?.let { it.removeAllCookies(null); it.flush() }
            ProfileStore.getInstance().getOrCreateProfile(PrivateModeLogic.PROFILE_NAME).webStorage.deleteAllData()
        }
    }

    /** نص الشرح في حوار الوضع الخاص حسب العزل المتاح. */
    fun infoRes(): Int = when (isolation()) {
        PrivateModeLogic.Isolation.PROFILE -> R.string.private_info
        PrivateModeLogic.Isolation.NO_STORAGE -> R.string.private_info_basic
    }
}
