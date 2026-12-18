package com.projectzest.downloader

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModelProvider

class MainActivity : FragmentActivity() {
    companion object {
        const val ACTION_RESUME_ALL = "com.projectzest.downloader.RESUME_ALL"
    }

    private lateinit var vm: MainViewModel
    /** جاي من الويدجت / Quick Settings / اختصار الأيقونة: ناخد اللينك من الحافظة أول ما النافذة تاخد الفوكس. */
    private var pendingQuick = false
    private val permLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        vm = ViewModelProvider(this)[MainViewModel::class.java]
        askPermissions()
        if (savedInstanceState == null) handleIntent(intent)
        setContent { ZestTheme(vm.themeMode, animated = vm.animatedBg) { SecureWindowEffect(vm.lockEnabled || vm.browserTabs.isPrivate); DownloaderApp(vm) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    override fun onStart() {
        super.onStart()
        vm.onForeground()
    }

    override fun onStop() {
        super.onStop()
        vm.onBackground()
        PlaybackHub.onAppBackground()
    }

    // أندرويد 10+ بيسمح بقراءة الحافظة بس والتطبيق في المقدمة
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) readClipboard()
    }

    private fun readClipboard() {
        val clip = getSystemService(android.content.ClipboardManager::class.java).primaryClip
        val text = clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()
        if (pendingQuick) {
            pendingQuick = false
            // التطبيق مقفول بـ PIN: منبدأش تحميل من ورا القفل، واللصق العادي (تحت) بيحط اللينك في الخانة بس
            if (!vm.locked) {
                if (!vm.quickFromClipboard(text)) android.widget.Toast.makeText(this, R.string.quick_no_link, android.widget.Toast.LENGTH_SHORT).show()
                return
            }
        }
        vm.onClipboard(text)
    }

    private fun handleIntent(i: Intent?) {
        if (i?.action == Intent.ACTION_SEND) vm.onSharedText(i.getStringExtra(Intent.EXTRA_TEXT))
        // زرار "استكمال الكل" في إشعار حد الوقت. مقفول بـ PIN: بيفتح التطبيق بس والمستخدم يكمّل بإيده
        if (i?.action == ACTION_RESUME_ALL && !vm.locked) Downloads.resumeAll()
        if (i?.action == QuickLogic.ACTION) {
            pendingQuick = true
            // لو التطبيق في المقدمة أصلًا الفوكس مش هيتغيّر، فنقرا الحافظة على طول
            if (hasWindowFocus()) readClipboard()
        }
    }

    private fun askPermissions() {
        val wanted = buildList {
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
            if (Build.VERSION.SDK_INT <= 28) add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }.filter { ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }
        if (wanted.isNotEmpty()) permLauncher.launch(wanted.toTypedArray())
    }
}
