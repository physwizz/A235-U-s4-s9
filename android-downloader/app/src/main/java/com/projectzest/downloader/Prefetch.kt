package com.projectzest.downloader

import android.content.Context
import android.net.ConnectivityManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** تحليل الرابط قبل ما المستخدم يطلبه (من المتصفّح أو الحافظة). النتيجة بتتحفظ في InfoCache. */
object Prefetch {
    private val lock = Mutex() // واحد بس في المرة

    suspend fun run(context: Context, link: String?) {
        val u = LinkLogic.extractUrl(link) ?: return
        if (!context.getSharedPreferences("app", 0).getBoolean("prefetch", true) || !PrefetchLogic.eligible(u)) return
        NetWarm.dns(u) // بالتوازي مع فتح عملية yt-dlp، قبل ما ندخل على القفل
        lock.withLock {
            val net = context.getSystemService(ConnectivityManager::class.java)
            // Wi-Fi بس (إلا لو المستخدم سمح بالداتا)، ومنشتغلش غير لو فيه خانة متزامنة فاضية
            val sp = context.getSharedPreferences("app", 0)
            val mobileOk = sp.getBoolean("prefetchMobile", true)
            if (net.isActiveNetworkMetered && !mobileOk) return
            val parallel = sp.getInt("parallel", ParallelLogic.DEFAULT)
            if (!PrefetchLogic.hasFreeSlot(Downloads.items.value.map { it.status }, parallel)) return
            try {
                Engine.probe(u)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // الفشل هنا ساكت: المستخدم هيشوف الخطأ لو طلب الرابط بنفسه
            }
        }
    }

    /**
     * تحليل مقدّم للعناصر الجاية في الطابور وإحنا بننزّل اللي قبلها، فلما يجي دورها تبدأ من التحليل المحفوظ.
     * على Wi-Fi بس (إلا لو المستخدم سمح بالداتا). عنصر واحد في المرة، ولو فشل بنسكت.
     */
    suspend fun lookAhead(context: Context, urls: List<String>) {
        val sp = context.getSharedPreferences("app", 0)
        if (!sp.getBoolean("prefetch", true)) return
        val net = context.getSystemService(ConnectivityManager::class.java)
        if (net.isActiveNetworkMetered && !sp.getBoolean("prefetchMobile", true)) return
        for (link in PrefetchLogic.lookAhead(urls)) {
            lock.withLock {
                try {
                    Engine.probe(link)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                }
            }
        }
    }
}
