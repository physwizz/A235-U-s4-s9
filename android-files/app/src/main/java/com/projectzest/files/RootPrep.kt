package com.projectzest.files

import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipFile

/**
 * Tenth batch: root preparation.
 * 3 = device check (A/B, init_boot, kernel, Samsung, bootloader) + backup of the stock image + how to flash it.
 * 1 = patch a boot image with Magisk's own boot_patch.sh and magiskboot taken from an APK the USER gives
 *     (nothing of Magisk is bundled in Zile, so no GPL code is shipped).
 * Zile never flashes a partition. Flashing the first time is done from outside (fastboot / Odin).
 */
object RootPrep {
    private val NAME = Regex("""^[A-Za-z0-9_]{1,32}$""")

    val FACTS_SCRIPT: String = sh(
        """
echo "model=§(getprop ro.product.model)"
echo "brand=§(getprop ro.product.manufacturer)"
echo "release=§(getprop ro.build.version.release)"
echo "sdk=§(getprop ro.build.version.sdk)"
echo "patch=§(getprop ro.build.version.security_patch)"
echo "first_api=§(getprop ro.product.first_api_level)"
echo "abi=§(getprop ro.product.cpu.abilist)"
echo "ab=§(getprop ro.build.ab_update)"
echo "slot=§(getprop ro.boot.slot_suffix)"
echo "locked=§(getprop ro.boot.flash.locked)"
echo "vbstate=§(getprop ro.boot.verifiedbootstate)"
echo "warranty=§(getprop ro.boot.warranty_bit)"
echo "kernel=§(uname -r)"
""",
    )

    /** Needs root: the partition names and sizes. */
    val PARTS_SCRIPT: String = sh(
        """
BN=/dev/block/by-name
for d in /dev/block/by-name /dev/block/bootdevice/by-name; do [ -d "§d" ] && BN=§d && break; done
echo "dir=§BN"
for n in init_boot boot recovery vendor_boot vbmeta; do
  for s in "" _a _b; do
    p="§BN/§n§s"
    [ -e "§p" ] && echo "part=§n§s|§(blockdev --getsize64 "§p" 2>/dev/null)"
  done
done
""",
    )

    data class Facts(
        val model: String, val brand: String, val release: String, val sdk: Int, val secPatch: String,
        val firstApi: Int, val abis: List<String>, val ab: Boolean, val slot: String,
        val locked: String, val vbState: String, val warranty: String, val kernel: String,
        val parts: Map<String, Long>, val byName: String,
    ) {
        val samsung: Boolean get() = brand.equals("samsung", true)
    }

    fun parseFacts(facts: String, parts: String): Facts {
        val kv = RootEnv.parseKv(facts)
        val map = LinkedHashMap<String, Long>()
        var dir = ""
        for (raw in parts.lineSequence()) {
            val line = raw.trim()
            if (line.startsWith("dir=")) dir = line.removePrefix("dir=").trim()
            else if (line.startsWith("part=")) {
                val body = line.removePrefix("part=")
                val bar = body.indexOf('|')
                if (bar <= 0) continue
                val name = body.substring(0, bar).trim()
                if (!NAME.matches(name)) continue
                map[name] = body.substring(bar + 1).trim().toLongOrNull() ?: 0L
            }
        }
        val slot = kv["slot"] ?: ""
        return Facts(
            model = kv["model"] ?: "", brand = kv["brand"] ?: "", release = kv["release"] ?: "",
            sdk = kv["sdk"]?.toIntOrNull() ?: 0, secPatch = kv["patch"] ?: "",
            firstApi = kv["first_api"]?.toIntOrNull() ?: 0,
            abis = (kv["abi"] ?: "").split(',').map { it.trim() }.filter { it.isNotEmpty() },
            ab = kv["ab"] == "true" || slot.isNotEmpty(), slot = slot,
            locked = kv["locked"] ?: "", vbState = kv["vbstate"] ?: "", warranty = kv["warranty"] ?: "",
            kernel = kv["kernel"] ?: "", parts = map, byName = dir,
        )
    }

    fun collect(root: Boolean): Facts {
        val r = if (root) Shell.runAll(FACTS_SCRIPT to false, PARTS_SCRIPT to true) else listOf(Shell.run(FACTS_SCRIPT, false))
        return parseFacts(r[0].out, if (root) r[1].out else "")
    }

    // ---- kernel
    class Kernel(val major: Int, val minor: Int, val tag: String) {
        val gki: Boolean get() = tag.isNotEmpty() && (major > 5 || (major == 5 && minor >= 10))
    }

    private val KVER = Regex("""^(\d+)\.(\d+)\.(\d+)(.*)$""")
    private val KTAG = Regex("""-(android\d+)-""")

    fun kernel(uname: String): Kernel? {
        val m = KVER.find(uname.trim()) ?: return null
        val tag = KTAG.find(m.groupValues[4])?.groupValues?.get(1) ?: ""
        return Kernel(m.groupValues[1].toIntOrNull() ?: 0, m.groupValues[2].toIntOrNull() ?: 0, tag)
    }

    // ---- which partition holds the ramdisk
    class Target(val name: String, val sure: Boolean)

    fun target(f: Facts): Target {
        if (f.parts.keys.any { it == "init_boot" || it.startsWith("init_boot_") }) return Target("init_boot", true)
        if (f.parts.isNotEmpty()) return Target("boot", true)
        return if (f.firstApi >= 33) Target("init_boot", false) else Target("boot", false)
    }

    /** Block device of [part] for the slot that runs now, or null when the root listing has nothing for it. */
    fun devicePath(f: Facts, part: String): String? {
        val name = if (f.slot.isNotEmpty() && f.parts.containsKey(part + f.slot)) part + f.slot
        else if (f.parts.containsKey(part)) part
        else return null
        return (f.byName.ifEmpty { "/dev/block/by-name" }) + "/" + name
    }

    fun partSize(f: Facts, part: String): Long = f.parts[part + f.slot] ?: f.parts[part] ?: 0L

    // ---- advice
    fun advise(f: Facts): List<RootEnv.Issue> {
        val t = target(f)
        val k = kernel(f.kernel)
        val items = ArrayList<RootEnv.Issue>()
        fun add(l: RootEnv.Level, title: String, fix: String) { items.add(RootEnv.Issue(l, title, fix)) }
        when {
            f.locked == "1" || f.vbState.equals("green", true) -> add(RootEnv.Level.HIGH,
                tr("Bootloader is locked", "الـ bootloader مقفول"),
                tr("A patched image will not boot. Unlock it first (OEM unlocking in Developer options). This erases all data.", "الصورة المعدّلة مش هتشتغل. افتحه الأول (OEM unlocking في خيارات المطور). ده بيمسح كل البيانات."))
            f.locked == "0" || f.vbState.equals("orange", true) -> add(RootEnv.Level.INFO,
                tr("Bootloader is unlocked", "الـ bootloader مفتوح"), tr("A patched image can be flashed.", "تقدر تفلاش صورة معدّلة."))
            else -> add(RootEnv.Level.WARN,
                tr("Bootloader state is unknown", "حالة الـ bootloader مش معروفة"),
                tr("Check it in Developer options (OEM unlocking) before you flash.", "اتأكد منها في خيارات المطور قبل الفلاش."))
        }
        add(RootEnv.Level.INFO,
            tr("Patch ${t.name}.img", "عدّل ${t.name}.img"),
            if (t.name == "init_boot") tr("The ramdisk lives in init_boot${if (t.sure) "" else " (guessed from the first Android version; open this screen with root mode to confirm)"}. Do not patch boot.img.", "الـ ramdisk في init_boot${if (t.sure) "" else " (تخمين من أول إصدار أندرويد؛ افتح الشاشة بوضع الروت للتأكيد)"}. متعدّلش boot.img.")
            else tr("This device keeps its ramdisk in boot.", "الجهاز ده ramdisk بتاعه في boot."))
        if (f.ab) add(RootEnv.Level.INFO,
            tr("A/B device, running slot ${f.slot.removePrefix("_").ifEmpty { "?" }}", "جهاز A/B، السلوت الشغال ${f.slot.removePrefix("_").ifEmpty { "?" }}"),
            tr("Use the image of the slot that runs now and flash it to that slot.", "استخدم صورة السلوت الشغال دلوقتي وافلاشها عليه."))
        if (k != null) {
            if (k.gki) add(RootEnv.Level.INFO,
                tr("GKI kernel ${k.major}.${k.minor} (${k.tag})", "نواة GKI ${k.major}.${k.minor} (${k.tag})"),
                tr("Magisk works. KernelSU (LKM mode) and APatch are possible too, but Zile builds the Magisk image only.", "Magisk شغال. KernelSU (وضع LKM) وAPatch ممكنين كمان، بس Zile بيعمل صورة Magisk بس."))
            else add(RootEnv.Level.INFO,
                tr("Kernel ${k.major}.${k.minor}, not GKI", "نواة ${k.major}.${k.minor}، مش GKI"),
                tr("Magisk works on any kernel. KernelSU / APatch usually need a kernel built or patched for your phone.", "Magisk بيشتغل على أي نواة. KernelSU / APatch غالبًا محتاجين نواة متعمله لجهازك."))
        }
        if (f.samsung) {
            add(RootEnv.Level.INFO,
                tr("Samsung: flash with Odin", "سامسونج: الفلاش بـ Odin"),
                tr("There is no fastboot. Zile writes a .tar for the AP slot of Odin. Unlocking the bootloader wipes data and trips Knox for good.", "مفيش fastboot. Zile بيعمل ملف .tar لخانة AP في Odin. فتح الـ bootloader بيمسح البيانات وبيكسر Knox نهائيًا."))
            if (f.warranty == "1") add(RootEnv.Level.INFO, tr("Knox warranty bit is already tripped", "Knox اتكسر قبل كده"), tr("Nothing more to lose there.", "مفيش حاجة تانية تتخسر."))
        }
        return items
    }

    fun flashSteps(f: Facts, part: String, img: String, tar: String?): List<String> {
        val steps = ArrayList<String>()
        if (f.samsung) {
            steps.add(tr("The bootloader must be unlocked, or Download mode refuses the file.", "الـ bootloader لازم يكون مفتوح، وإلا وضع Download هيرفض الملف."))
            steps.add(tr("Power off, then enter Download mode (usually Volume Up + Volume Down while plugging USB; depends on the model).", "اقفل الجهاز وادخل وضع Download (غالبًا Volume Up + Volume Down وانت بتوصل USB؛ بيختلف حسب الموديل)."))
            steps.add(tr("On a PC open Odin, put ${tar ?: img} in the AP slot and press Start.", "على الكمبيوتر افتح Odin، حط ${tar ?: img} في خانة AP واضغط Start."))
        } else {
            val p = part + (if (f.ab) f.slot else "")
            steps.add("adb reboot bootloader")
            steps.add("fastboot flash $p $img")
            steps.add("fastboot reboot")
            steps.add(tr("Only if it will not boot: flash vbmeta from your stock firmware with fastboot --disable-verity --disable-verification flash vbmeta vbmeta.img", "لو مبيقومش بس: افلاش vbmeta من الفيرموير الأصلي بـ fastboot --disable-verity --disable-verification flash vbmeta vbmeta.img"))
        }
        steps.add(tr("After the first boot install the Magisk APK you used, so superuser prompts show up.", "بعد أول إقلاع ثبّت ملف Magisk APK اللي استخدمته، عشان تظهر طلبات الروت."))
        steps.add(tr("To go back: flash your backup of $part the same way.", "للرجوع: افلاش النسخة الاحتياطية من $part بنفس الطريقة."))
        return steps
    }

    /** Warnings about the image that is about to be patched. */
    fun checkImage(info: BootImg.Info, f: Facts?, length: Long): List<RootEnv.Issue> {
        val items = ArrayList<RootEnv.Issue>()
        fun add(l: RootEnv.Level, t: String, x: String) { items.add(RootEnv.Issue(l, t, x)) }
        val t = f?.let { target(it) }
        if (info.ramdiskSize == 0L) {
            if (t != null && t.name == "init_boot") add(RootEnv.Level.HIGH,
                tr("This image has no ramdisk", "الصورة دي مفيهاش ramdisk"),
                tr("It looks like boot.img of an init_boot device. Patch init_boot.img instead.", "شكلها boot.img لجهاز بـ init_boot. عدّل init_boot.img بداله."))
            else add(RootEnv.Level.WARN,
                tr("This image has no ramdisk", "الصورة دي مفيهاش ramdisk"),
                tr("On an A-only system-as-root phone Magisk goes into the recovery image: use recovery.img with Recovery mode on, and start the phone through recovery.", "على جهاز A-only system-as-root بيتزرع Magisk في صورة الـ recovery: استخدم recovery.img مع تشغيل Recovery mode، وشغّل الجهاز من الـ recovery."))
        } else if (info.kernelSize == 0L && t != null && t.name == "boot") add(RootEnv.Level.WARN,
            tr("This looks like init_boot.img", "دي شكلها init_boot.img"),
            tr("This device keeps its ramdisk in boot. Check you picked the right file.", "الجهاز ده ramdisk بتاعه في boot. اتأكد من الملف."))
        if (f != null) {
            val dev = f.secPatch.take(7)
            if (info.osPatch.isNotEmpty() && dev.length == 7 && info.osPatch != dev) add(RootEnv.Level.WARN,
                tr("Image patch level ${info.osPatch}, phone ${dev}", "مستوى الأمان في الصورة ${info.osPatch}، الجهاز ${dev}"),
                tr("An image from another firmware can bootloop. Use the image of the firmware you run (your own backup is always right).", "صورة من فيرموير تاني ممكن تعمل bootloop. استخدم صورة الفيرموير اللي شغال (النسخة الاحتياطية بتاعتك دايمًا صح)."))
            val a = info.osVersion.substringBefore('.').toIntOrNull()
            val b = f.release.substringBefore('.').toIntOrNull()
            if (a != null && b != null && a != 0 && a != b) add(RootEnv.Level.WARN,
                tr("Image is Android $a, phone is Android $b", "الصورة أندرويد $a والجهاز أندرويد $b"),
                tr("Use the image from the same Android version.", "استخدم صورة من نفس إصدار أندرويد."))
            val size = partSize(f, t?.name ?: "boot")
            if (size > 0 && length > size) add(RootEnv.Level.HIGH,
                tr("Image is bigger than the partition", "الصورة أكبر من القسم"), tr("It would not fit. Do not flash it.", "مش هتتسع. متفلاشهاش."))
        }
        return items
    }

    fun report(f: Facts, items: List<RootEnv.Issue>, steps: List<String>): String = buildString {
        appendLine("${f.brand} ${f.model}  Android ${f.release} (SDK ${f.sdk})  patch ${f.secPatch}")
        appendLine("kernel ${f.kernel}  A/B ${f.ab}  slot ${f.slot}  abi ${f.abis.joinToString(",")}")
        appendLine("bootloader locked=${f.locked} vb=${f.vbState}")
        if (f.parts.isNotEmpty()) appendLine("partitions: " + f.parts.entries.joinToString(", ") { "${it.key}=${it.value}" })
        items.forEach { appendLine("[${it.level}] ${it.title}: ${it.fix}") }
        steps.forEachIndexed { i, s -> appendLine("${i + 1}. $s") }
    }

    // ---- files
    fun hex(b: ByteArray): String = b.joinToString("") { "%02x".format(it.toInt() and 0xFF) }

    fun copyWithHash(src: File, dst: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        FileInputStream(src).use { i ->
            FileOutputStream(dst).use { o ->
                val buf = ByteArray(1 shl 16)
                while (true) {
                    val n = i.read(buf)
                    if (n < 0) break
                    md.update(buf, 0, n)
                    o.write(buf, 0, n)
                }
            }
        }
        return hex(md.digest())
    }

    fun fileSafe(s: String): String = s.filter { it.isLetterOrDigit() || it in "-_." }.take(40).ifEmpty { "x" }

    fun stamp(ms: Long = System.currentTimeMillis()): String = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date(ms))

    fun backupName(f: Facts, part: String, stamp: String) = "backup-${fileSafe(f.model)}-${fileSafe(part)}-$stamp.img"

    fun patchedName(magiskVer: String, stamp: String) = "magisk_patched-${fileSafe(magiskVer)}_$stamp"

    fun tail(s: String, n: Int): String = s.lines().takeLast(n).joinToString("\n")

    private inline fun <T> guard(block: () -> T): Result<T> = try {
        Result.success(block())
    } catch (e: IllegalArgumentException) {
        Result.failure<T>(e)
    } catch (e: Exception) {
        Result.failure<T>(IllegalArgumentException(e.message ?: "error"))
    }

    class Fetched(val sha256: String, val size: Long, val deviceSha: String?)

    /** Copies a file, or reads a partition as root, into [dst] and returns its SHA-256. A partition copy is compared with `sha256sum` of the partition. */
    fun fetch(src: String, dst: File, root: Boolean, cacheDir: File): Fetched {
        dst.parentFile?.mkdirs()
        val f = File(src)
        if (f.isFile && f.canRead()) return Fetched(copyWithHash(f, dst), dst.length(), null)
        if (!root) throw IllegalArgumentException(tr("Cannot read $src (a partition needs root mode)", "مقدرتش أقرا $src (القسم محتاج وضع الروت)"))
        val tmp = File(cacheDir, "zile-fetch-${System.nanoTime()}.img")
        try {
            val r = Shell.run("dd if=${Shell.q(src)} of=${Shell.q(tmp.path)} bs=1048576 2>&1 && chmod 666 ${Shell.q(tmp.path)}", true)
            if (!r.ok || !tmp.isFile || tmp.length() == 0L) throw IllegalArgumentException(tr("Cannot read $src as root", "مقدرتش أقرا $src بالروت"))
            val dev = Shell.run("sha256sum ${Shell.q(src)}", true).out.trim().substringBefore(' ').lowercase(Locale.ROOT)
            val sha = copyWithHash(tmp, dst)
            if (dev.length == 64 && dev != sha) {
                dst.delete()
                throw IllegalArgumentException(tr("The copy does not match the partition (read error). Nothing was kept.", "النسخة مش مطابقة للقسم (خطأ قراءة). مفيش حاجة اتحفظت."))
            }
            return Fetched(sha, dst.length(), dev.takeIf { it.length == 64 })
        } finally {
            tmp.delete()
        }
    }

    fun backup(src: String, dest: File, root: Boolean, cacheDir: File): Result<Fetched> = guard { fetch(src, dest, root, cacheDir) }

    // ---- single-file tar for Odin
    fun tarHeader(name: String, size: Long, mtime: Long): ByteArray {
        val h = ByteArray(512)
        fun put(off: Int, s: String) { val b = s.toByteArray(Charsets.US_ASCII); System.arraycopy(b, 0, h, off, b.size) }
        put(0, name)
        put(100, "0000644\u0000")
        put(108, "0000000\u0000")
        put(116, "0000000\u0000")
        put(124, size.toString(8).padStart(11, '0') + "\u0000")
        put(136, mtime.toString(8).padStart(11, '0') + "\u0000")
        for (i in 148 until 156) h[i] = ' '.code.toByte()
        h[156] = '0'.code.toByte()
        put(257, "ustar\u0000")
        put(263, "00")
        var sum = 0
        for (b in h) sum += b.toInt() and 0xFF
        put(148, sum.toString(8).padStart(6, '0') + "\u0000 ")
        return h
    }

    fun writeTar(src: File, entryName: String, dst: File) {
        require(entryName.length in 1..99)
        val size = src.length()
        FileOutputStream(dst).use { o ->
            o.write(tarHeader(entryName, size, System.currentTimeMillis() / 1000))
            FileInputStream(src).use { it.copyTo(o) }
            o.write(ByteArray(((512 - (size % 512)) % 512).toInt()))
            o.write(ByteArray(1024))
        }
    }
}

// ============================================================================ 1: patch a boot image with the user's Magisk APK
object MagiskPatch {
    val REQUIRED = listOf("magiskboot", "magiskinit", "boot_patch.sh", "util_functions.sh")
    private val NAME_OK = Regex("""^[A-Za-z0-9_.\-]{1,64}$""")
    const val WORK = "/data/local/tmp/zile-patch"
    private val SIBLING = mapOf("arm64-v8a" to "armeabi-v7a", "x86_64" to "x86")

    /** zip entry -> file name in the work folder (what Magisk Manager does: lib/<abi>/libX.so -> X, assets/X -> X). */
    class Plan(val abi: String, val files: Map<String, String>)

    fun plan(entries: List<String>, abis: List<String>): Plan? {
        val set = entries.toSet()
        val abi = abis.firstOrNull { set.contains("lib/$it/libmagiskboot.so") } ?: return null
        val files = LinkedHashMap<String, String>()
        for (e in entries) {
            val out = when {
                e.startsWith("lib/$abi/lib") && e.endsWith(".so") -> e.removePrefix("lib/$abi/lib").removeSuffix(".so")
                e.startsWith("assets/") && e.count { it == '/' } == 1 && (e.endsWith(".sh") || e == "assets/stub.apk") -> e.removePrefix("assets/")
                else -> continue
            }
            if (NAME_OK.matches(out)) files[e] = out
        }
        // 64-bit phones: older Magisk keeps magisk32 in the 32-bit folder
        val sib = SIBLING[abi]
        if (sib != null && set.contains("lib/$sib/libmagisk32.so") && !files.containsValue("magisk32")) files["lib/$sib/libmagisk32.so"] = "magisk32"
        return Plan(abi, files)
    }

    fun missing(p: Plan): List<String> {
        val have = p.files.values.toSet()
        val m = REQUIRED.filter { it !in have }.toMutableList()
        if (listOf("magisk", "magisk64", "magisk32").none { it in have }) m.add("magisk")
        return m
    }

    fun extract(apk: File, plan: Plan, dir: File) {
        dir.deleteRecursively()
        dir.mkdirs()
        ZipFile(apk).use { z ->
            for ((entry, name) in plan.files) {
                val ze = z.getEntry(entry) ?: continue
                if (ze.size > 64L * 1024 * 1024) continue
                z.getInputStream(ze).use { i -> FileOutputStream(File(dir, name)).use { o -> i.copyTo(o) } }
            }
        }
    }

    class Options(val keepVerity: Boolean, val keepEncrypt: Boolean, val patchVbmeta: Boolean, val recovery: Boolean)

    class Patched(val img: File, val tar: File?, val sha256: String, val size: Long, val log: String)

    private fun starts(d: ByteArray, vararg m: Int) = d.size >= m.size && m.indices.all { (d[it].toInt() and 0xFF) == m[it] }

    /** Reads the first 4 KB of [f] and checks it is a plain Android boot image. Samsung AP files hold .lz4 images: those have to be unpacked first. */
    fun checkHead(f: File) {
        val head = ByteArray(4096)
        FileInputStream(f).use { it.read(head) }
        if (starts(head, 0x04, 0x22, 0x4d, 0x18) || starts(head, 0x02, 0x21, 0x4c, 0x18))
            throw IllegalArgumentException(tr("This file is lz4 compressed (Samsung AP packages hold boot.img.lz4). Unpack it first with lz4 -d on a PC.", "الملف مضغوط lz4 (حزم AP بتاعة سامسونج فيها boot.img.lz4). فُكّه الأول بـ lz4 -d على كمبيوتر."))
        BootImg.parse(head)
    }

    fun prepare(stock: String, apk: File, abis: List<String>, dir: File, root: Boolean, cacheDir: File) {
        if (!apk.isFile) throw IllegalArgumentException(tr("Magisk APK not found: ${apk.path}", "ملف Magisk APK مش موجود: ${apk.path}"))
        val names = ZipFile(apk).use { z -> z.entries().toList().map { it.name } }
        val p = plan(names, abis) ?: throw IllegalArgumentException(tr("This APK has no libmagiskboot.so for your CPU. Use the official Magisk APK.", "الـ APK ده مفيهوش libmagiskboot.so لمعالجك. استخدم Magisk APK الرسمي."))
        val miss = missing(p)
        if (miss.isNotEmpty()) throw IllegalArgumentException(tr("Missing in the APK: ${miss.joinToString()}", "ناقص في الـ APK: ${miss.joinToString()}"))
        extract(apk, p, dir)
        val img = File(dir, "stock.img")
        RootPrep.fetch(stock, img, root, cacheDir)
        checkHead(img)
    }

    fun patchScript(srcDir: File, out: File, o: Options): String {
        val w = Shell.q(WORK)
        return sh(
            """
rm -rf $w && mkdir -p $w || exit 11
cp -r ${Shell.q(srcDir.path)}/. $w/ || exit 12
chmod -R 755 $w
cd $w || exit 13
KEEPVERITY=${o.keepVerity} KEEPFORCEENCRYPT=${o.keepEncrypt} PATCHVBMETAFLAG=${o.patchVbmeta} RECOVERYMODE=${o.recovery} sh ./boot_patch.sh ./stock.img 2>&1
rc=§?
if [ -s ./new-boot.img ]; then
  cp -f ./new-boot.img ${Shell.q(out.path)} && chmod 666 ${Shell.q(out.path)} && echo "ZILE_OK rc=§rc"
else
  echo "ZILE_FAIL rc=§rc"
fi
cd / && rm -rf $w
""",
        )
    }

    fun patch(
        stock: String, apk: File, abis: List<String>, o: Options, magiskVer: String, partName: String, samsung: Boolean,
        outDir: File, cacheDir: File, root: Boolean,
    ): Result<Patched> = runCatching {
        if (!root) throw IllegalArgumentException(tr("Running magiskboot needs root mode: Android 10+ does not let an app run files from its own folder. Use Export kit and run it from a PC with adb.", "تشغيل magiskboot محتاج وضع الروت: أندرويد 10+ مبيسمحش لتطبيق يشغّل ملفات من فولدره. استخدم تصدير الحزمة وشغّلها من كمبيوتر بـ adb."))
        val work = File(cacheDir, "zile-patch-src")
        val outTmp = File(cacheDir, "zile-patch-out.img")
        try {
            prepare(stock, apk, abis, work, true, cacheDir)
            outTmp.delete()
            val r = Shell.run(patchScript(work, outTmp, o), true)
            val log = (r.out + r.err).trim()
            if (!log.contains("ZILE_OK") || !outTmp.isFile || outTmp.length() == 0L)
                throw IllegalArgumentException(tr("Magisk's patch script failed:\n", "سكربت التعديل بتاع Magisk فشل:\n") + RootPrep.tail(log, 25))
            checkHead(outTmp)
            outDir.mkdirs()
            val name = RootPrep.patchedName(magiskVer, RootPrep.stamp())
            val img = File(outDir, "$name.img")
            val sha = RootPrep.copyWithHash(outTmp, img)
            val tar = if (samsung) File(outDir, "$name.tar").also { RootPrep.writeTar(img, "$partName.img", it) } else null
            Patched(img, tar, sha, img.length(), RootPrep.tail(log, 25))
        } finally {
            outTmp.delete()
            work.deleteRecursively()
        }
    }.recoverCatching { e -> throw (e as? IllegalArgumentException ?: IllegalArgumentException(e.message ?: "error")) }

    fun kitReadme(o: Options): String = """
Zile patch kit (made from the Magisk APK you gave and your stock image)

Run this on a PC with adb, from the folder that CONTAINS this kit folder (USB debugging on):

  adb shell rm -rf $WORK
  adb push <this kit folder> $WORK
  adb shell "cd $WORK && chmod 755 * && KEEPVERITY=${o.keepVerity} KEEPFORCEENCRYPT=${o.keepEncrypt} PATCHVBMETAFLAG=${o.patchVbmeta} RECOVERYMODE=${o.recovery} sh ./boot_patch.sh ./stock.img"
  adb pull $WORK/new-boot.img magisk_patched.img
  adb shell rm -rf $WORK

Then flash magisk_patched.img with fastboot (or, on Samsung, put it in a .tar as boot.img / init_boot.img for the AP slot of Odin).
Keep the backup of your stock image so you can go back.
""".trimIndent()

    fun kit(stock: String, apk: File, abis: List<String>, o: Options, outDir: File, root: Boolean, cacheDir: File): Result<File> = runCatching {
        val dir = File(outDir, "kit-${RootPrep.stamp()}")
        prepare(stock, apk, abis, dir, root, cacheDir)
        File(dir, "README.txt").writeText(kitReadme(o))
        dir
    }.recoverCatching { e -> throw (e as? IllegalArgumentException ?: IllegalArgumentException(e.message ?: "error")) }
}
