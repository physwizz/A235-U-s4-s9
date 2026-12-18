package com.projectzest.downloader

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.lifecycle.ViewModelProvider

/** نافذة صغيرة فوق التطبيق اللي شارك اللينك: اختار النوع والجودة ونزّل من غير ما تفتح Zest. */
class ShareActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val text = intent?.getStringExtra(Intent.EXTRA_TEXT)
        val link = LinkLogic.extractUrl(text)
        NetWarm.dns(link)
        val vm = ViewModelProvider(this)[MainViewModel::class.java]
        // القفل، والتحميل الفوري، وقوايم التشغيل واللينكات الكتير ليهم شاشة التطبيق الكاملة
        val needsApp = link == null || vm.lockEnabled || vm.quickShare || LinkLogic.extractUrls(text).size > 1 ||
            "/playlist?" in link || "/sets/" in link || ("list=" in link && "v=" !in link) || SubscriptionLogic.isChannel(link)
        if (needsApp) return openApp(text)
        if (savedInstanceState == null) vm.onSharedText(text)
        setContent { ZestTheme(vm.themeMode, backdrop = false) { ShareSheet(vm, onClose = { finish() }, onOpenApp = { openApp(text) }) } }
    }

    private fun openApp(text: String?) {
        startActivity(
            Intent(this, MainActivity::class.java).setAction(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT, text).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        )
        finish()
    }
}
