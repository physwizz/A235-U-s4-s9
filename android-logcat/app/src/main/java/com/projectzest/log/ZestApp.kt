package com.projectzest.log

import android.app.Application
import android.content.Context

/** بيضبط لغة التطبيق من الإعدادات قبل ما أي شاشة أو خدمة تشتغل. */
class ZestApp : Application() {
    override fun onCreate() {
        super.onCreate()
        val m = getSharedPreferences("prefs", Context.MODE_PRIVATE).getInt("lang", Lang.AUTO)
        Lang.apply(m, java.util.Locale.getDefault().language)
        LogFont.load(this)
    }
}
