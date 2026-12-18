package com.projectzest.log

import android.content.Context
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * إنقاذ الـ bootloop: Magisk/KernelSU/APatch module صغير بيسجّل logcat وdmesg من أول الإقلاع
 * في /data/local/tmp/zestlog_boot/boot.N (0 = الإقلاع الحالي، 1 = اللي قبله، لحد 3).
 * لما الإقلاع يكمّل بيكتب ملف completed، فأي إقلاع من غيره = إقلاع فشل (bootloop أو تعليق).
 * كل الدوال بتستخدم su، فاندهها من Dispatchers.IO.
 */
object BootLog {
    const val ID = "zestlog_bootlog"
    const val DIR = "/data/local/tmp/zestlog_boot"
    private const val MOD = "/data/adb/modules/$ID"

    private val moduleProp = """
        id=$ID
        name=Zest Log Boot Logger
        version=v1
        versionCode=1
        author=ZestLog
        description=Records logcat + dmesg from early boot to $DIR (last 3 boots) to debug bootloops.
    """.trimIndent() + "\n"

    // تدوير الإقلاعات وتشغيل المسجّل في الخلفية (post-fs-data بيعطّل الإقلاع لو استنى)
    private val postFsData = """
        #!/system/bin/sh
        MODDIR=${'$'}{0%/*}
        D=$DIR
        mkdir -p ${'$'}D
        rm -rf ${'$'}D/boot.3
        for i in 2 1 0; do [ -d ${'$'}D/boot.${'$'}i ] && mv ${'$'}D/boot.${'$'}i ${'$'}D/boot.${'$'}((i+1)); done
        mkdir -p ${'$'}D/boot.0
        date > ${'$'}D/boot.0/started
        (sh ${'$'}MODDIR/logger.sh ${'$'}D/boot.0 </dev/null >/dev/null 2>&1 &)
    """.trimIndent() + "\n"

    private val logger = """
        #!/system/bin/sh
        B=${'$'}1
        # dmesg: من أول الكيرنل وبعدين متابعة. لو -w مش مدعوم بناخد لقطة كل 10 ثواني
        dmesg -w > ${'$'}B/dmesg.txt 2>/dev/null &
        DP=${'$'}!
        sleep 1
        DW=1; kill -0 ${'$'}DP 2>/dev/null || DW=0
        # logd ممكن يكون لسه ما اشتغلش
        n=0; until logcat -g >/dev/null 2>&1 || [ ${'$'}n -ge 60 ]; do sleep 1; n=${'$'}((n+1)); done
        logcat -b all -v threadtime -f ${'$'}B/logcat.txt -r 4096 -n 3 &
        LP=${'$'}!
        # لحد ما الإقلاع يكمّل (أقصى 15 دقيقة)، وبعدها دقيقتين كمان لكراشات أول الاستخدام
        n=0
        until [ "${'$'}(getprop sys.boot_completed)" = "1" ] || [ ${'$'}n -ge 900 ]; do
          [ ${'$'}DW = 0 ] && dmesg > ${'$'}B/dmesg.txt 2>/dev/null
          sleep 10; n=${'$'}((n+10))
        done
        if [ "${'$'}(getprop sys.boot_completed)" = "1" ]; then date > ${'$'}B/completed; sleep 120; fi
        [ ${'$'}DW = 0 ] && dmesg > ${'$'}B/dmesg.txt 2>/dev/null
        kill ${'$'}LP ${'$'}DP 2>/dev/null
    """.trimIndent() + "\n"

    private val uninstall = "#!/system/bin/sh\nrm -rf $DIR\n"

    // المثبّت القياسي لـ Magisk (KernelSU وAPatch بيتجاهلوه ويستخدموا مثبّتهم)
    private val updateBinary = """
        #!/sbin/sh
        umask 022
        ui_print() { echo "${'$'}1"; }
        OUTFD=${'$'}2
        ZIPFILE=${'$'}3
        mount /data 2>/dev/null
        [ -f /data/adb/magisk/util_functions.sh ] || { ui_print "Magisk 20.4+ required"; exit 1; }
        . /data/adb/magisk/util_functions.sh
        install_module
        exit 0
    """.trimIndent() + "\n"

    /** بيبني الـ zip في cache التطبيق. */
    fun buildZip(ctx: Context): File {
        val f = File(ctx.cacheDir, "$ID.zip")
        ZipOutputStream(f.outputStream()).use { z ->
            fun put(name: String, text: String) {
                z.putNextEntry(ZipEntry(name))
                z.write(text.toByteArray(Charsets.UTF_8))
                z.closeEntry()
            }
            put("module.prop", moduleProp)
            put("post-fs-data.sh", postFsData)
            put("logger.sh", logger)
            put("uninstall.sh", uninstall)
            put("META-INF/com/google/android/update-binary", updateBinary)
            put("META-INF/com/google/android/updater-script", "#MAGISK\n")
        }
        f.setReadable(true, false)
        return f
    }

    /** مثبّت؟ (أو مستني ريستارت عشان يتثبت). */
    fun installed(): Boolean =
        Root.run("{ [ -d $MOD ] && [ ! -f $MOD/remove ]; } || [ -d /data/adb/modules_update/$ID ] && echo YES", 100)
            ?.contains("YES") == true

    /**
     * بيثبّت بـ magisk أو ksud أو apd. نسخة من الـ zip بتتحط في Download عشان لو حبيت تفلاشها يدوي.
     * بيرجّع رسالة للمستخدم.
     */
    fun install(ctx: Context): String {
        val zip = try { buildZip(ctx) } catch (e: Exception) { return tr("مقدرتش أجهّز الـ module: ${e.message}", "Couldn't prepare the module: ${e.message}") }
        val z = Root.quote(zip.absolutePath)
        val sh = """
            Z=$z
            cp ${'$'}Z /sdcard/Download/$ID.zip 2>/dev/null
            if command -v magisk >/dev/null 2>&1; then magisk --install-module ${'$'}Z
            elif [ -x /data/adb/ksud ]; then /data/adb/ksud module install ${'$'}Z
            elif [ -x /data/adb/apd ]; then /data/adb/apd module install ${'$'}Z
            else echo NOMANAGER; fi
            [ -d /data/adb/modules_update/$ID ] || [ -d $MOD ] && echo INSTALLED
        """.trimIndent()
        val out = Root.run(sh, 20_000, 120_000) ?: return tr("مفيش su.", "No su.")
        return when {
            "INSTALLED" in out -> tr("✓ اتثبّت مسجّل الإقلاع. اعمل ريستارت عشان يشتغل. اللوجات هتتحفظ في $DIR.", "✓ Boot logger installed. Restart to start it. Logs will be saved in $DIR.")
            "NOMANAGER" in out -> tr("مالقيتش Magisk ولا KernelSU ولا APatch. الـ module اتحفظ في Download/$ID.zip: فلاشه يدوي.", "Couldn't find Magisk, KernelSU or APatch. The module was saved to Download/$ID.zip: flash it manually.")
            else -> tr("التثبيت فشل. الـ module في Download/$ID.zip لو حبيت تفلاشه يدوي.\n", "Installation failed. The module is in Download/$ID.zip if you want to flash it manually.\n") + out.takeLast(300)
        }
    }

    fun uninstall(): String {
        val out = Root.run("[ -d $MOD ] && touch $MOD/remove; rm -rf /data/adb/modules_update/$ID; echo OK", 100)
        return if (out?.contains("OK") == true) tr("مسجّل الإقلاع هيتشال بعد الريستارت (واللوجات اللي اتسجلت هتتمسح).", "The boot logger will be removed after a restart (and the logs already recorded will be deleted).")
        else tr("مقدرتش أشيله (مفيش su).", "Couldn't remove it (no su).")
    }

    /** إقلاع فات: رقمه وإذا كان كمّل ولا لأ. */
    class Boot(val n: Int, val completed: Boolean, val started: String)

    fun boots(): List<Boot> {
        val sh = "for i in 1 2 3; do B=$DIR/boot.\$i; [ -d \$B ] || continue; " +
            "c=0; [ -f \$B/completed ] && c=1; echo \"\$i|\$c|\$(cat \$B/started 2>/dev/null)\"; done"
        val out = Root.run(sh, 10_000) ?: return emptyList()
        return out.lineSequence().mapNotNull { l ->
            val p = l.split('|', limit = 3)
            val n = p.getOrNull(0)?.trim()?.toIntOrNull() ?: return@mapNotNull null
            Boot(n, p.getOrNull(1)?.trim() == "1", p.getOrNull(2)?.trim().orEmpty())
        }.toList()
    }

    /** أحدث إقلاع فشل، ولو مفيش: الإقلاع اللي فات على طول. */
    fun pick(bs: List<Boot>): Boot? = bs.filter { !it.completed }.minByOrNull { it.n } ?: bs.minByOrNull { it.n }

    /** dmesg وبعده logcat (الملفات المتدوّرة الأقدم الأول). */
    fun read(b: Boot): String? {
        val d = "$DIR/boot.${b.n}"
        val sh = "echo '=== dmesg (boot.${b.n})'; cat $d/dmesg.txt 2>/dev/null; echo; " +
            "echo '=== logcat (boot.${b.n})'; for f in \$(ls -r $d/logcat.txt.* 2>/dev/null) $d/logcat.txt; do cat \$f 2>/dev/null; done"
        return Root.run(sh)
    }
}
