@file:OptIn(ExperimentalLayoutApi::class)

package com.projectzest.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import kotlin.math.roundToLong

/** The release form is shared by the Releases, Publish and Readiness screens (like the website's form). */
object Form {
    var name by mutableStateOf("")
    var info by mutableStateOf("")
    var url by mutableStateOf("")
    var log by mutableStateOf("")
    var sha by mutableStateOf("")
    var size by mutableStateOf("")
    // blocks of the Telegram post (they start with the same defaults the Worker uses)
    var owner by mutableStateOf(PostDefaults.OWNER)
    var notes by mutableStateOf(PostDefaults.NOTES)
    var bugs by mutableStateOf(PostDefaults.BUGS)
    var downloads by mutableStateOf(PostDefaults.DOWNLOADS)
    var credit by mutableStateOf(PostDefaults.CREDIT)
    var support by mutableStateOf(PostDefaults.SUPPORT)
    var editing by mutableStateOf<String?>(null)
    var notify by mutableStateOf(true)
    var waive by mutableStateOf(false)
    private var loaded = false
    private var pendingKey = ""
    private var pendingPayload = ""

    fun loadDraft() {
        if (loaded) return
        loaded = true
        try {
            val a = JSONArray(Store.str("zdraft", "[]"))
            if (a.length() >= 4) { name = a.optString(0); info = a.optString(1); url = a.optString(2); log = a.optString(3) }
            if (a.length() >= 9) { notes = a.optString(4); bugs = a.optString(5); downloads = a.optString(6); credit = a.optString(7); support = a.optString(8) }
            if (a.length() >= 10) owner = a.optString(9)
        } catch (e: Exception) { }
    }

    fun saveDraft() {
        if (editing != null) return
        val v = listOf(name, info, url, log, notes, bugs, downloads, credit, support, owner)
        if (listOf(name, info, url, log).any { it.isNotEmpty() }) { val a = JSONArray(); v.forEach { a.put(it) }; Store.put("zdraft", a.toString()) } else Store.remove("zdraft")
    }

    fun clearDraft() = Store.remove("zdraft")

    fun reset() {
        editing = null; name = ""; info = ""; url = ""; log = ""; sha = ""; size = ""; notify = true; waive = false
        owner = PostDefaults.OWNER; notes = PostDefaults.NOTES; bugs = PostDefaults.BUGS; downloads = PostDefaults.DOWNLOADS; credit = PostDefaults.CREDIT; support = PostDefaults.SUPPORT
    }

    fun edit(r: Release) {
        editing = r.id; name = r.name; info = r.info; url = r.url; log = r.changelog; sha = r.sha256
        owner = r.owner; notes = r.notes; bugs = r.bugs; downloads = r.downloads; credit = r.credit; support = r.support
        size = if (r.size > 0) (Math.round(r.size / 1e4) / 100.0).toString() else ""
    }

    fun body(legacy: Boolean = false): JSONObject = JSONObject()
        .put("name", name).put("info", info).put("url", url).put("changelog", log).put("sha256", sha)
        .put("size", ((size.toDoubleOrNull() ?: 0.0) * 1e6).roundToLong())
        .also { if (!legacy) it.put("owner", owner).put("notes", notes).put("bugs", bugs).put("downloads", downloads).put("credit", credit).put("support", support) }

    /** An older Worker (before the post blocks) rejects the five post fields with "unknown release field": then send the release without them. */
    suspend fun send(path: String, method: String, extra: Map<String, String> = emptyMap()): JSONObject =
        try { Admin.obj(path, method, body(), extra = extra) }
        catch (e: ApiError) {
            if (e.message?.startsWith("unknown release field") == true) Admin.obj(path, method, body(legacy = true), extra = extra) else throw e
        }

    /** A new release is posted with a key, so pressing Publish twice on a bad connection never makes two releases. */
    fun idemKey(): String {
        val p = body().toString()
        if (pendingKey.isEmpty() || pendingPayload != p) { pendingKey = UUID.randomUUID().toString(); pendingPayload = p }
        return pendingKey
    }
    fun doneKey() { pendingKey = ""; pendingPayload = "" }

    fun checks() = releaseChecks(name, info, url, log, sha, waive)
}

// ---------------------------------------------------------------- Home

@Composable
fun HomeScreen(go: (String) -> Unit) {
    val act = rememberRunner()
    var sugCount by remember { mutableStateOf<Int?>(null) }
    var refs by remember { mutableStateOf<List<Pair<String, Int>>>(emptyList()) }
    var updated by remember { mutableStateOf(0L) }

    val load: () -> Unit = {
        act {
            Shared.reload()
            updated = System.currentTimeMillis()
            sugCount = try { Admin.arr("admin/suggestions").length() } catch (e: ApiError) { if (e.code == "cancelled") throw e; null }
            refs = try {
                val s = Admin.obj("admin/dl-refs").optJSONObject("totals")
                val out = ArrayList<Pair<String, Int>>()
                if (s != null) { val it = s.keys(); while (it.hasNext()) { val k = it.next(); out += k to s.optInt(k) } }
                out.filter { it.second > 0 }.sortedByDescending { it.second }
            } catch (e: Exception) { emptyList() }
        }
    }
    LaunchedEffect(Unit) { if (Admin.loggedIn) load() }

    val rels = Shared.releases
    val total = rels.sumOf { it.dl.toLong() }
    val max = (rels.maxOfOrNull { it.dl } ?: 0).coerceAtLeast(1)
    val top = rels.maxByOrNull { it.dl }

    Page {
        Card2(tr("مركز التحكم", "Command Center")) {
            Muted(if (updated > 0) tr("آخر تحديث: ${fmtTime(updated)}", "Last updated: ${fmtTime(updated)}") else tr("جارٍ تحميل مؤشرات الموقع…", "Loading site metrics…"))
            TileGrid {
                Tile(tr("الإصدارات", "Releases"), fmtNum(rels.size), tr("إجمالي الإصدارات المنشورة", "Published releases"), modifier = Modifier.weight(1f))
                Tile(tr("التحميلات", "Downloads"), fmtNum(total), tr("إجمالي التحميلات المسجلة", "Recorded total downloads"), modifier = Modifier.weight(1f))
                Tile(tr("المشتركون", "Subscribers"), fmtNum(Shared.subs), tr("اشتراكات الإشعارات", "Notification subscribers"), modifier = Modifier.weight(1f))
                Tile(tr("الاقتراحات", "Suggestions"), sugCount?.let { fmtNum(it) } ?: "—", tr("اقتراحات واردة", "Incoming suggestions"), modifier = Modifier.weight(1f))
            }
            Muted(tr("تليجرام: ", "Telegram: ") + if (Shared.tg) tr("شغال ✅", "connected ✅") else tr("مش متوصل", "not connected"))
            Buttons {
                Btn("↻ " + tr("تحديث", "Refresh"), load, enabled = !act.busy)
                Btn("📦 " + tr("إصدار جديد", "New release"), { go("releases") })
                Btn("📣 " + tr("نشر", "Publish"), { go("publish") })
                Btn("💡 " + tr("الاقتراحات", "Suggestions"), { go("sugs") })
            }
        }
        Card2(tr("التحميلات", "Downloads")) {
            if (top != null) Text(tr("الأكثر تحميلًا: ${top.name}", "Most downloaded: ${top.name}"), fontWeight = FontWeight.SemiBold)
            if (rels.isEmpty()) Empty(tr("مفيش إصدارات لسه.", "No releases yet."))
            rels.forEach { r ->
                val pct = if (total > 0) Math.round(r.dl * 100.0 / total) else 0L
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(r.name, Modifier.weight(1f), maxLines = 1)
                        Text("${fmtNum(r.dl)} · $pct%", fontWeight = FontWeight.Bold)
                    }
                    Bar(r.dl.toFloat() / max)
                }
            }
            if (refs.isNotEmpty()) Muted("📊 " + refs.joinToString(" · ") { "${it.first} ${it.second}" })
        }
    }
}

// ---------------------------------------------------------------- Releases

@Composable
fun ReleasesScreen() {
    val act = rememberRunner()
    var q by remember { mutableStateOf("") }
    var compareId by remember { mutableStateOf("") }
    var copyIdx by remember { mutableStateOf("") }
    var trash by remember { mutableStateOf<List<Pair<String, String>>?>(null) }

    LaunchedEffect(Unit) {
        Form.loadDraft()
        if (!Shared.loaded && Admin.loggedIn) try { Shared.reload() } catch (e: Exception) { sayErr(e) }
    }

    val rels = Shared.releases
    val editing = Form.editing

    fun save() = act {
        // a new release must pass the local readiness checks first
        if (editing == null) {
            val failed = Form.checks().filter { !it.pass }
            if (failed.isNotEmpty()) {
                say(tr("لا يمكن المتابعة: أكمل فحوصات جاهزية الإصدار الأول.", "Cannot continue: complete the release readiness checks first."), true)
            } else if (askConfirm(tr("اجتازت البيانات الفحوصات المحلية. تتابع النشر؟", "Local checks passed. Continue publishing?"))) {
                val made = Form.send("admin/releases", "POST", mapOf("Idempotency-Key" to Form.idemKey()))
                Form.doneKey()
                say(tr("اتنشر ✅", "Published ✅"))
                val notify = Form.notify
                Form.clearDraft(); Form.reset()
                Shared.reload()
                if (notify) pushAll(made.optString("id").ifEmpty { null })
            }
        } else {
            Form.send("admin/releases/$editing", "PUT")
            say(tr("اتحفظ ✅", "Saved ✅"))
            Form.reset(); Shared.reload()
        }
    }

    Page {
        Card2(if (editing == null) tr("إصدار جديد", "New release") else tr("تعديل: ${Form.name}", "Edit: ${Form.name}")) {
            Field(tr("اسم الإصدار", "Release name"), Form.name, { Form.name = it; Form.saveDraft() })
            Field(tr("وصف قصير (Base / الأجهزة)", "Short summary (base / devices)"), Form.info, { Form.info = it; Form.saveDraft() })
            Field(tr("رابط التحميل (https)", "Download link (https)"), Form.url, { Form.url = it; Form.saveDraft() }, ltr = true)
            Field(tr("الحجم بالـ MB (اختياري)", "Size in MB (optional)"), Form.size, { Form.size = it }, number = true)
            Field("SHA-256", Form.sha, { Form.sha = it.trim() }, ltr = true)
            Field(tr("سجل التغييرات", "Changelog"), Form.log, { Form.log = it; Form.saveDraft() }, multiline = true)
            Muted(tr("بوست تيليجرام: كل خانة بتظهر في البوست. سطر لكل نقطة. سيب الخانة فاضية لو مش عايزها.", "Telegram post: each box shows in the post. One line per point. Leave a box empty to leave it out."))
            Field("Owner  (Name | https://…  or [Name](https://…) or Name @username)", Form.owner, { Form.owner = it; Form.saveDraft() }, ltr = true, maxLen = 200)
            Field("Notes", Form.notes, { Form.notes = it; Form.saveDraft() }, multiline = true, maxLen = 1000)
            Field("Bugs", Form.bugs, { Form.bugs = it; Form.saveDraft() }, multiline = true, maxLen = 1000)
            Field("Downloads  (Label | https://…  or {link})", Form.downloads, { Form.downloads = it; Form.saveDraft() }, ltr = true, multiline = true, maxLen = 600)
            Field("Credit", Form.credit, { Form.credit = it; Form.saveDraft() }, multiline = true, maxLen = 400)
            Field(tr("روابط الدعم (Label | https://…) سطر لكل رابط", "Support links (Label | https://…), one per line"), Form.support, { Form.support = it; Form.saveDraft() }, ltr = true, multiline = true, maxLen = 800)
            if (editing == null) CheckRow(tr("ابعت إشعار لكل المشتركين بعد النشر", "Notify all subscribers after publishing"), Form.notify) { Form.notify = it }
            Buttons {
                Btn(if (editing == null) "🚀 " + tr("نشر", "Publish") else "💾 " + tr("حفظ التعديل", "Save changes"), { save() }, BK.Primary, enabled = !act.busy)
                if (editing != null) Btn("✖ " + tr("إلغاء", "Cancel"), { Form.reset() })
            }
        }

        // release readiness center (checks, preview and comparison with an older release)
        val checks = Form.checks()
        val okN = checks.count { it.pass }
        Card2(tr("مركز تجهيز الإصدار", "Release readiness center")) {
            Muted(tr("راجع بيانات الإصدار قبل نشره. الفحوصات محلية ومش بتنشر ولا بتغيّر حاجة.", "Review the release before publishing. These checks run locally and change nothing."))
            Text(tr("جاهزية الإصدار: $okN من ${checks.size}", "Release readiness: $okN of ${checks.size}"), fontWeight = FontWeight.Bold, color = if (okN == checks.size) OkColor else WarnColor)
            checks.forEach { Text((if (it.pass) "✓ " else "○ ") + it.label) }
            CheckRow(tr("أؤكد إني بأجّل إضافة SHA-256 للإصدار ده", "I explicitly defer adding a SHA-256 checksum for this release"), Form.waive) { Form.waive = it }
            Mono(listOf(Form.name.ifEmpty { tr("اسم الإصدار", "Release name") }, Form.info, Form.url, if (Form.log.isNotEmpty()) "\n" + tr("سجل التغييرات", "Changelog") + "\n" + Form.log else "").filter { it.isNotEmpty() }.joinToString("\n"))
            Dropdown(listOf("" to tr("— قارن مع إصدار سابق —", "— Compare with a previous release —")) + rels.map { it.id to it.name }, compareId, { compareId = it })
            val old = rels.firstOrNull { it.id == compareId }
            if (old != null) {
                val rows = listOf(
                    Triple(tr("الاسم", "Name"), old.name, Form.name), Triple(tr("الوصف", "Summary"), old.info, Form.info),
                    Triple(tr("رابط التحميل", "Download URL"), old.url, Form.url), Triple(tr("سجل التغييرات", "Changelog"), old.changelog, Form.log),
                ).filter { it.second != it.third }
                if (rows.isEmpty()) Muted(tr("لا توجد اختلافات في الحقول المعروضة.", "No differences in the displayed fields."))
                rows.forEach { (k, a, b) -> StateRow(k, tr("السابق: ", "Previous: ") + a.ifEmpty { "—" } + "\n" + tr("الحالي: ", "Current: ") + b.ifEmpty { "—" }, "warn") }
            }
        }

        Card2(tr("استخدام إصدار قديم", "Copy an old release")) {
            Muted(tr("انسخ بيانات إصدار قديم للفورم كإصدار جديد.", "Copy an old release into the form as a new one."))
            Dropdown(rels.map { it.id to it.name }, copyIdx, { copyIdx = it }, tr("اختر إصدارًا", "Pick a release"))
            Btn("📄 " + tr("انسخ للفورم", "Copy to form"), {
                val r = rels.firstOrNull { it.id == copyIdx }
                if (r == null) say(tr("اختار إصدار الأول", "Pick a release first"), true)
                else act {
                    if (Form.name.isEmpty() || askConfirm(tr("هيتمسح اللي مكتوب في الفورم. تكمل؟", "This replaces what is in the form. Continue?"))) {
                        Form.reset(); Form.name = r.name; Form.info = r.info; Form.url = r.url; Form.log = r.changelog
                        Form.owner = r.owner; Form.notes = r.notes; Form.bugs = r.bugs; Form.downloads = r.downloads; Form.credit = r.credit; Form.support = r.support; Form.saveDraft()
                        say(tr("اتنسخ كإصدار جديد. عدّل واضغط نشر.", "Copied as a new release. Edit it and press Publish."))
                    }
                }
            })
        }

        Card2(tr("الإصدارات المنشورة", "Published releases")) {
            Field(tr("بحث في الإصدارات", "Search releases"), q, { q = it })
            val shown = rels.filter { q.isBlank() || (it.name + " " + it.info).lowercase().contains(q.trim().lowercase()) }
            if (shown.isEmpty()) Empty(tr("مفيش إصدارات.", "No releases."))
            Capped(shown) { r ->
                StateRow(r.name, listOf(r.info, "⬇ ${fmtNum(r.dl)}", fmtDate(r.date)).filter { it.isNotEmpty() }.joinToString(" • ")) {
                    Column {
                        Btn(tr("تعديل", "Edit"), { Form.edit(r); say(tr("اتحمّل في الفورم فوق", "Loaded into the form above")) })
                        Btn(tr("حذف", "Delete"), {
                            act {
                                val typed = askPrompt(tr("اكتب اسم الإصدار للتأكيد: ${r.name}", "Type the release name to confirm: ${r.name}"))
                                if (typed != r.name) say(tr("اتلغى الحذف", "Delete cancelled"))
                                else if (askConfirm(tr("تحذف \"${r.name}\"؟", "Delete \"${r.name}\"?"))) {
                                    Admin.call("admin/releases/${r.id}", "DELETE")
                                    say(tr("اتحذف (بيفضل في السلة 30 يوم)", "Deleted (kept in the trash for 30 days)"))
                                    Shared.reload()
                                }
                            }
                        }, BK.Danger)
                    }
                }
            }
        }

        Card2(tr("سلة المحذوفات", "Trash")) {
            Muted(tr("الإصدارات المحذوفة بتتحفظ 30 يوم ويمكن استرجاعها.", "Deleted releases are kept for 30 days and can be restored."))
            Btn("🗑️ " + tr("اعرض المحذوفات", "Show trash"), { act { trash = Admin.arr("admin/trash").objects().map { it.optString("id") to it.optString("name") } } })
            val t = trash
            if (t != null && t.isEmpty()) Empty(tr("السلة فاضية.", "The trash is empty."))
            t?.forEach { (id, name) ->
                StateRow(name) {
                    Btn("↩️ " + tr("استرجاع", "Restore"), {
                        act {
                            Admin.call("admin/trash/$id", "POST")
                            say(tr("اتسترجع ✅", "Restored ✅"))
                            trash = null
                            Shared.reload()
                        }
                    })
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Publish

private val PUBLISH_ERRS = mapOf(
    "اسم القناة مش محفوظ" to ("اسم القناة مش محفوظ" to "The channel name is not saved"),
    "TG_TOKEN ناقص" to ("TG_TOKEN ناقص" to "TG_TOKEN is missing"),
    "الرسالة فاضية" to ("الرسالة فاضية" to "The message is empty"),
)

private fun loadDests(): List<PostDest> = try {
    val a = JSONArray(Store.str("zdests", "[]"))
    (0 until a.length()).map { val o = a.getJSONObject(it); PostDest(o.getString("name"), o.getString("chat"), o.optLong("thread", 0)) }
} catch (e: Exception) { emptyList() }

private fun saveDests(l: List<PostDest>) {
    val a = JSONArray()
    l.forEach { a.put(JSONObject().put("name", it.name).put("chat", it.chat).put("thread", it.thread)) }
    Store.put("zdests", a.toString())
}

@Composable
fun PublishScreen() {
    val act = rememberRunner()
    val copy = rememberCopier()
    var text by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var preview by remember { mutableStateOf("") }
    // the post fields: you type the content, the headings are fixed
    var fOwner by remember { mutableStateOf("") }
    var fDevice by remember { mutableStateOf("") }
    var fVersion by remember { mutableStateOf("") }
    var fBase by remember { mutableStateOf("") }
    var fLog by remember { mutableStateOf("") }
    var fNotes by remember { mutableStateOf("") }
    var fBugs by remember { mutableStateOf("") }
    var fDl by remember { mutableStateOf("") }
    var fCredit by remember { mutableStateOf("") }
    var fSupport by remember { mutableStateOf("") }
    // where to publish: "" = the channel saved in the site settings, otherwise one of the saved destinations
    var dests by remember { mutableStateOf(loadDests()) }
    var destKey by remember { mutableStateOf(Store.str("zdest_sel", "")) }
    var adding by remember { mutableStateOf(false) }
    var dName by remember { mutableStateOf("") }
    var dChat by remember { mutableStateOf("") }
    var dThread by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        Form.loadDraft()
    }
    val destOpts = listOf("" to tr("القناة الافتراضية (من الإعدادات)", "Default channel (from settings)")) + dests.map { it.name to it.name }
    val dest = dests.firstOrNull { it.name == destKey }

    Page {
        Card2(tr("إشعار آخر إصدار", "Push the latest release")) {
            Muted(tr("بيبعت إشعار لكل المشتركين.", "Sends a notification to every subscriber."))
            Btn("🔔 " + tr("ابعت إشعار الإصدار", "Send release push"), {
                act { if (askConfirm(tr("تبعت إشعار لكل المشتركين؟", "Send a notification to all subscribers?"))) pushAll() }
            }, enabled = !act.busy)
        }

        Card2(tr("نشر في قناة تليجرام", "Post to the Telegram channel")) {
            Muted(tr("صورة الغلاف بتتضاف أوتوماتيك. اكتب المحتوى وسيب اللي مش عايزه فاضي.", "The cover image is added automatically. Type the content and leave out what you don't need."))
            Dropdown(destOpts, if (dest == null) "" else destKey, { destKey = it; Store.put("zdest_sel", it) }, tr("النشر في", "Publish to"))
            if (dest != null) Muted((if (dest.thread > 0) tr("توبيك رقم ", "Topic #") + dest.thread + " • " else "") + dest.chat)
            Buttons {
                Btn("➕ " + tr("وجهة جديدة", "New destination"), { adding = !adding }, BK.Outline)
                if (dest != null) Btn("🗑️ " + tr("حذف الوجهة", "Delete destination"), {
                    dests = dests.filter { it.name != dest.name }; saveDests(dests); destKey = ""; Store.put("zdest_sel", "")
                }, BK.Outline)
            }
            if (adding) {
                Muted(tr("للقناة: @اسم_القناة أو الـ ID. للجروب اللي فيه توبيكات حط الـ ID بتاع الجروب (-100…) ورقم التوبيك.", "Channel: @name or its ID. For a group with topics, use the group ID (-100…) and the topic number."))
                Field(tr("اسم الوجهة", "Destination name"), dName, { dName = it })
                Field(tr("ID أو @اسم القناة", "Chat ID or @channel"), dChat, { dChat = it.trim() }, ltr = true)
                Field(tr("رقم التوبيك (اختياري)", "Topic number (optional)"), dThread, { dThread = it.filter(Char::isDigit) }, ltr = true)
                Btn("💾 " + tr("حفظ الوجهة", "Save destination"), {
                    val ok = Regex("^(@[A-Za-z0-9_]{4,64}|-?\\d{5,20})$").matches(dChat)
                    if (dName.isBlank() || !ok) say(tr("اكتب اسم وID أو @قناة صحيح", "Enter a name and a valid chat ID or @channel"), true)
                    else if (dests.any { it.name == dName.trim() }) say(tr("الاسم ده مستخدم", "That name is already used"), true)
                    else {
                        dests = dests + PostDest(dName.trim(), dChat, dThread.toLongOrNull() ?: 0)
                        saveDests(dests); destKey = dName.trim(); Store.put("zdest_sel", destKey)
                        dName = ""; dChat = ""; dThread = ""; adding = false
                    }
                })
            }
            Field("👤 Owner:-", fOwner, { fOwner = it })
            Field("📱 Device Support:-", fDevice, { fDevice = it })
            Field("🎩 Version:-", fVersion, { fVersion = it })
            Field("⚙️ Base:-", fBase, { fBase = it })
            Field("💣 Changelog:", fLog, { fLog = it }, multiline = true)
            Field("📃 Notes:", fNotes, { fNotes = it }, multiline = true)
            Field("🐞 Bugs:", fBugs, { fBugs = it }, multiline = true)
            Field("🐳 Downloads:", fDl, { fDl = it }, multiline = true, ltr = true)
            Field("Credit:", fCredit, { fCredit = it }, multiline = true)
            Field("Don't forget to support us:", fSupport, { fSupport = it }, multiline = true)
            Buttons {
                Btn("🧹 " + tr("مسح الحقول", "Clear fields"), {
                    fOwner = ""; fDevice = ""; fVersion = ""; fBase = ""; fLog = ""; fNotes = ""; fBugs = ""; fDl = ""; fCredit = ""; fSupport = ""; text = ""
                })
                Btn("📝 " + tr("جهّز المنشور", "Prepare post"), {
                    text = buildChannelPost(fOwner, fDevice, fVersion, fBase, fLog, fNotes, fBugs, fDl, fCredit, fSupport)
                    say(tr("راجع النص وعدّله ثم انشر.", "Review and edit the text, then publish."))
                })
            }
            Field(tr("نص الرسالة", "Message text"), text, { text = it }, multiline = true)
            Btn("📣 " + tr("انشر في القناة", "Publish to channel"), {
                act {
                    if (text.isBlank()) say(tr("جهّز المنشور الأول", "Prepare the post first"), true)
                    else if (askConfirm(tr("تنشر في ", "Publish to ") + (dest?.name ?: tr("القناة الافتراضية", "the default channel")) + "؟")) {
                        val body = JSONObject().put("text", text).put("image", Cfg.SITE + "/post-cover.jpg")
                        if (dest != null) { body.put("chat", dest.chat); if (dest.thread > 0) body.put("thread", dest.thread) }
                        val r = Admin.obj("admin/publish", "POST", body)
                        if (r.optBoolean("ok")) say(tr("اتنشر ✅", "Published ✅"))
                        else {
                            val e = r.optString("error")
                            val m = PUBLISH_ERRS[e]
                            say(tr("فشل النشر: ", "Publish failed: ") + (if (m != null) tr(m.first, m.second) else e.ifEmpty { tr("سبب غير معروف", "unknown reason") }), true)
                        }
                    }
                }
            }, BK.Primary, enabled = !act.busy)
        }

        Card2(tr("إشعار مخصص", "Custom announcement")) {
            Field(tr("نص الإشعار (80 حرف)", "Notification text (80 chars)"), note, { note = it }, maxLen = 80)
            Btn("🔔 " + tr("ابعت", "Send"), {
                act {
                    if (note.isNotBlank() && askConfirm(tr("تبعت الإشعار لكل المشتركين؟", "Send this to every subscriber?"))) {
                        Admin.call("admin/announce", "POST", JSONObject().put("text", note))
                        pushAll(topic = "news")
                        note = ""
                    }
                }
            }, enabled = !act.busy && note.isNotBlank())
        }

        Card2(tr("معاينة سريعة للمنشور", "Quick post preview")) {
            Muted(tr("بيعرض اللي مكتوب في فورم الإصدار.", "Shows what is typed in the release form."))
            Buttons {
                Btn("👁️ " + tr("معاينة", "Preview"), {
                    if (Form.name.isBlank()) say(tr("اكتب اسم الإصدار في الفورم الأول", "Type the release name in the form first"))
                    else preview = listOf(
                        "🚀 ${Form.name.trim()}", Form.info.trim(),
                        if (Form.log.isNotBlank()) "\n📝 " + tr("الجديد", "What's new") + "\n" + Form.log.trim() else "",
                        if (Form.url.isNotBlank()) "\n⬇️ " + tr("التحميل", "Download") + "\n" + Form.url.trim() else "",
                    ).filter { it.isNotEmpty() }.joinToString("\n")
                })
                Btn("📋 " + tr("نسخ", "Copy"), { if (preview.isNotEmpty()) copy(preview) })
            }
            if (preview.isNotEmpty()) Mono(preview, Modifier.fillMaxWidth())
        }
    }
}

// ---------------------------------------------------------------- Suggestions

class Sug(val key: String, val name: String, val date: Long, val text: String)

@Composable
fun SuggestionsScreen() {
    val act = rememberRunner()
    var list by remember { mutableStateOf<List<Sug>>(emptyList()) }
    var q by remember { mutableStateOf("") }
    var loaded by remember { mutableStateOf(false) }

    fun load() = act {
        list = Admin.arr("admin/suggestions").objects().map { Sug(it.optString("key"), it.optString("name"), jsDate(it.opt("date")), it.optString("text")) }
        loaded = true
    }
    LaunchedEffect(Unit) { if (Admin.loggedIn) load() }

    fun export() {
        val rows = listOf(csvLine("name", "date", "text")) + list.map { csvLine(it.name, isoOf(it.date), it.text) }
        Io.save("suggestions-${dayStamp()}.csv", "\uFEFF" + rows.joinToString("\r\n"))
    }

    Page {
        Card2(tr("الاقتراحات الواردة", "Incoming suggestions")) {
            Field(tr("بحث في الاقتراحات", "Search suggestions"), q, { q = it })
            Buttons {
                Btn("↻ " + tr("تحديث", "Refresh"), { load() }, enabled = !act.busy)
                Btn("📑 " + tr("تصدير CSV", "Export CSV"), { export() })
            }
            val s = q.trim().lowercase()
            val shown = list.filter { s.isEmpty() || (it.name + " " + it.text).lowercase().contains(s) }
            if (loaded && shown.isEmpty()) Empty(tr("مفيش اقتراحات.", "No suggestions."))
            Capped(shown) { x ->
                StateRow(x.text, (x.name.ifEmpty { tr("بدون اسم", "No name") }) + " • " + fmtTime(x.date)) {
                    Btn(tr("حذف", "Delete"), {
                        act {
                            Admin.call("admin/suggestions/" + java.net.URLEncoder.encode(x.key, "UTF-8").replace("+", "%20"), "DELETE")
                            load()
                        }
                    }, BK.Danger)
                }
            }
        }
        Card2(tr("تصدير", "Export")) {
            Btn("📑 " + tr("الاقتراحات CSV", "Suggestions CSV"), { export() })
        }
    }
}

// ---------------------------------------------------------------- Community projects

class Project(val id: String, val title: String, val description: String, val url: String, val image: String, val author: String, val tag: String)

@Composable
fun ProjectsScreen() {
    val act = rememberRunner()
    var list by remember { mutableStateOf<List<Project>>(emptyList()) }
    var editing by remember { mutableStateOf<String?>(null) }
    var title by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var image by remember { mutableStateOf("") }
    var author by remember { mutableStateOf("") }
    var tag by remember { mutableStateOf("") }

    fun reset() { editing = null; title = ""; desc = ""; url = ""; image = ""; author = ""; tag = "" }
    fun load() = act {
        list = (Admin.obj("admin/projects").optJSONArray("projects") ?: JSONArray()).objects().map {
            Project(it.optString("id"), it.optString("title"), it.optString("description"), it.optString("url"), it.optString("image"), it.optString("author"), it.optString("tag"))
        }
    }
    LaunchedEffect(Unit) { if (Admin.loggedIn) load() }

    Page {
        Card2(if (editing == null) tr("مشروع جديد", "New project") else tr("تعديل المشروع", "Edit project")) {
            Field(tr("اسم المشروع", "Project name"), title, { title = it }, maxLen = 80)
            Field(tr("وصف قصير", "Short description"), desc, { desc = it }, multiline = true, maxLen = 600)
            Field(tr("رابط المشروع (https)", "Project link (https)"), url, { url = it }, ltr = true)
            Field(tr("رابط صورة الغلاف (اختياري)", "Cover image link (optional)"), image, { image = it }, ltr = true)
            Field(tr("اسم صاحب المشروع (اختياري)", "Author (optional)"), author, { author = it }, maxLen = 60)
            Field(tr("التصنيف (اختياري)", "Tag (optional)"), tag, { tag = it }, maxLen = 30, placeholder = "Kernel / Theme / Tool")
            Buttons {
                Btn("💾 " + if (editing == null) tr("نشر المشروع", "Publish project") else tr("حفظ التعديل", "Save changes"), {
                    act {
                        if (title.isBlank()) say(tr("اكتب اسم المشروع", "Enter the project name"), true)
                        else if (!url.trim().startsWith("https://", ignoreCase = true)) say(tr("الرابط لازم يبدأ بـ https://", "The link must start with https://"), true)
                        else {
                            val b = JSONObject().put("title", title).put("description", desc).put("url", url).put("image", image).put("author", author).put("tag", tag)
                            if (editing != null) Admin.call("admin/projects/$editing", "PUT", b) else Admin.call("admin/projects", "POST", b)
                            say(tr("اتحفظ ✅", "Saved ✅"))
                            reset()
                            load()
                        }
                    }
                }, BK.Primary, enabled = !act.busy)
                if (editing != null) Btn("✖ " + tr("إلغاء التعديل", "Cancel edit"), { reset() })
            }
        }
        Card2(tr("مشاريع المجتمع", "Community projects")) {
            if (list.isEmpty()) Empty(tr("لسه مفيش مشاريع. ضيف أول مشروع من فوق.", "No projects yet. Add the first one above."))
            list.forEach { p ->
                StateRow(p.title, listOf(p.tag, p.author).filter { it.isNotEmpty() }.joinToString(" · ").ifEmpty { p.url }) {
                    Column {
                        Btn("✏️ " + tr("تعديل", "Edit"), { editing = p.id; title = p.title; desc = p.description; url = p.url; image = p.image; author = p.author; tag = p.tag })
                        Btn("🗑️ " + tr("حذف", "Delete"), {
                            act {
                                if (askConfirm(tr("تحذف المشروع \"${p.title}\"؟", "Delete project \"${p.title}\"?"))) {
                                    Admin.call("admin/projects/${p.id}", "DELETE")
                                    if (editing == p.id) reset()
                                    load()
                                }
                            }
                        }, BK.Danger)
                    }
                }
            }
        }
    }
}
