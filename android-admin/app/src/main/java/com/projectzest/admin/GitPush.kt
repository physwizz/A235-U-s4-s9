package com.projectzest.admin

import android.net.Uri
import android.util.Base64
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.Headers
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger

// GitPush: pick a zip and make a GitHub branch an exact copy of it, in one commit.
// Port of the web admin's GitPush tab (admin-gitpush.js). Everything runs on the phone and talks to api.github.com
// directly; the GitHub token is never stored and never sent to the Zest Worker.

class GhError(val status: Int, message: String) : Exception(message)

private class GhResp(val code: Int, val text: String, val headers: Headers)

/** Minimal GitHub REST client with the same retry / rate-limit rules as the web version. */
class GitHub(private val tok: String, private val onWait: (Int) -> Unit) {
    suspend fun call(method: String, path: String, body: JSONObject? = null, tries: Int = 0): JSONObject? {
        val rb = if (method == "GET") null else (body?.toString() ?: "").toRequestBody(Http.JSON)
        val req = Request.Builder().url("https://api.github.com$path")
            .header("Authorization", "Bearer $tok")
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .method(method, rb)
            .build()
        val r = withContext(Dispatchers.IO) {
            Http.client.newCall(req).execute().use { res -> GhResp(res.code, res.body?.string() ?: "", res.headers) }
        }
        if (r.code in 200..299) return if (r.code == 204 || r.text.isBlank()) null else JSONObject(r.text)

        val left = r.headers["x-ratelimit-remaining"]
        val retryAfter = r.headers["retry-after"]
        val limited = r.code == 429 || r.code >= 500 || (r.code == 403 && (retryAfter != null || left == "0"))
        if (limited && tries < 5) {
            val ra = (retryAfter?.toLongOrNull() ?: 0L) * 1000
            var wait = if (ra > 0) ra else 2000L shl tries
            val reset = r.headers["x-ratelimit-reset"]?.toLongOrNull() ?: 0L
            if (left == "0" && reset > 0) wait = maxOf(wait, reset * 1000 - System.currentTimeMillis() + 1000)
            val w = minOf(wait, 120_000L)
            onWait(((w + 999) / 1000).toInt())
            delay(w)
            return call(method, path, body, tries + 1)
        }
        var msg = "HTTP ${r.code}"
        try { msg = JSONObject(r.text).optString("message").ifEmpty { msg } } catch (e: Exception) { /* not json */ }
        throw GhError(r.code, "${r.code}: $msg")
    }
}

object GP {
    var status by mutableStateOf("")
    var kind by mutableStateOf("")          // "", "ok", "err"
    var progress by mutableStateOf<Float?>(null)
    var running by mutableStateOf(false)
    var link by mutableStateOf<String?>(null)

    private const val PAR = 8
    private const val MAX_ZIP = 120L * 1024 * 1024
    // own scope: the push keeps going when you switch to another tab
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private fun setStatus(t: String, k: String = "", p: Float? = null) { status = t; kind = k; progress = p }

    fun start(uri: Uri?, zipName: String, repoIn: String, tok: String, branchIn: String, folderIn: String, msgIn: String, strip: Boolean) {
        if (running) return
        link = null
        val rr = parseRepo(repoIn)
        if (rr.owner.isEmpty() || rr.name.isEmpty()) {
            setStatus(tr("اكتب الريبو بالشكل user/repo أو حط الرابط.", "Enter the repo as user/repo or paste its link."), "err"); return
        }
        if (tok.isBlank()) { setStatus(tr("حط توكن GitHub.", "Enter your GitHub token."), "err"); return }
        if (uri == null) { setStatus(tr("اختار ملف zip الأول.", "Pick a zip file first."), "err"); return }
        Store.put("zgp_repo", repoIn.trim())
        Store.put("zgp_branch", branchIn.trim())
        running = true
        scope.launch {
            try {
                push(uri, zipName, rr.owner, rr.name, tok.trim(), branchIn, folderIn, msgIn, strip)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                setStatus(tr("حصل خطأ: ", "Error: ") + errorText(e), "err")
            } finally {
                running = false
            }
        }
    }

    private suspend fun <T> pool(items: List<T>, fn: suspend (T) -> Unit) {
        coroutineScope {
            val sem = Semaphore(PAR)
            items.map { async { sem.withPermit { fn(it) } } }.awaitAll()
        }
    }

    private suspend fun push(
        uri: Uri, zipName: String, owner: String, name: String, tok: String,
        branchIn: String, folderIn: String, msgIn: String, strip: Boolean,
    ) {
        val gh = GitHub(tok) { s -> setStatus(tr("GitHub طلب نستنى شوية… ($s ثانية)", "GitHub asked us to wait… ($s s)")) }
        val repoPath = "/repos/${gpEnc(owner)}/${gpEnc(name)}"

        setStatus(tr("بيتأكد من $owner/$name…", "Checking $owner/$name…"))
        val info = gh.call("GET", repoPath) ?: throw GpError("bad_resp")
        val perms = info.optJSONObject("permissions")
        if (perms != null && !perms.optBoolean("push")) throw GpError("no_push")
        val defBranch = info.optString("default_branch")
        val br = branchIn.trim().ifEmpty { defBranch.ifEmpty { "main" } }

        setStatus(tr("بيقرا الأرشيف…", "Reading the archive…"))
        if (Io.size(uri) > MAX_ZIP) throw GpError("too_big")
        val zipBytes = withContext(Dispatchers.IO) { Io.readBytes(uri) }
        val files = selectFiles(listZip(zipBytes), strip, folderIn)

        val ok = withContext(Dispatchers.Main) {
            askConfirm(
                tr(
                    "هيتمسح كل محتوى الفرع \"$br\" في $owner/$name ويتحط مكانه ${files.size} ملف من $zipName. أكمل؟",
                    "Everything on branch \"$br\" of $owner/$name will be removed and replaced with ${files.size} files from $zipName. Continue?",
                ),
            )
        }
        if (!ok) { setStatus(tr("اتلغى.", "Cancelled.")); return }

        // find (or create) the branch
        var head = ""
        var seeded = false
        try {
            head = gh.call("GET", "$repoPath/git/ref/heads/${gpEnc(br)}")?.optJSONObject("object")?.optString("sha") ?: ""
        } catch (e: GhError) {
            if (e.status != 404 && e.status != 409) throw e
        }
        if (head.isEmpty()) {
            var base = ""
            try {
                base = gh.call("GET", "$repoPath/git/ref/heads/${gpEnc(defBranch)}")?.optJSONObject("object")?.optString("sha") ?: ""
            } catch (e: GhError) { /* empty repo */ }
            if (base.isNotEmpty()) {
                gh.call("POST", "$repoPath/git/refs", JSONObject().put("ref", "refs/heads/$br").put("sha", base))
                head = base
            } else {
                setStatus(tr("الريبو فاضي — بيعمل أول كوميت…", "The repo is empty, creating the first commit…"))
                val c = gh.call("PUT", "$repoPath/contents/.gitkeep", JSONObject().put("message", "Initial commit").put("content", "").put("branch", br))
                head = c?.optJSONObject("commit")?.optString("sha") ?: ""
                seeded = true
            }
        }
        if (head.isEmpty()) throw GpError("bad_resp")

        setStatus(tr("بيقارن بالموجود في الريبو…", "Comparing with what is in the repo…"), "", 0f)
        val headCommit = gh.call("GET", "$repoPath/git/commits/$head") ?: throw GpError("bad_resp")
        val headTree = headCommit.optJSONObject("tree")?.optString("sha") ?: ""
        val existing = HashMap<String, ExistingBlob>()
        val known = HashSet<String>()
        try {
            val arr = gh.call("GET", "$repoPath/git/trees/$headTree?recursive=1")?.optJSONArray("tree")
            if (arr != null) for (i in 0 until arr.length()) {
                val n = arr.getJSONObject(i)
                if (n.optString("type") == "blob") {
                    existing[n.optString("path")] = ExistingBlob(n.optString("sha"), n.optString("mode"))
                    known.add(n.optString("sha"))
                }
            }
        } catch (e: GhError) { /* dedupe is only an optimisation */ }
        if (seeded) existing.clear()

        // hash every file (only small text files are kept in memory; binaries are read again when uploaded)
        val done = AtomicInteger(0)
        pool(files) { f ->
            val bytes = readEntry(zipBytes, f.entry)
            f.sha = gitSha(bytes)
            f.text = asText(bytes)
            val n = done.incrementAndGet()
            if (n % 25 == 0 || n == files.size) setStatus(tr("بيجهز الملفات… $n/${files.size}", "Preparing files… $n/${files.size}"), "", n.toFloat() / files.size)
        }
        val plan = planMirror(files, existing, known)

        val upTotal = plan.upload.size
        val up = AtomicInteger(0)
        pool(plan.upload) { f ->
            val bytes = readEntry(zipBytes, f.entry)
            val blob = gh.call("POST", "$repoPath/git/blobs", JSONObject().put("content", Base64.encodeToString(bytes, Base64.NO_WRAP)).put("encoding", "base64"))
            val sha = blob?.optString("sha") ?: ""
            if (sha.isEmpty()) throw GpError("bad_resp")
            synchronized(plan.tree) { plan.tree.add(TreeEntry(f.path, f.mode, sha = sha)) }
            val n = up.incrementAndGet()
            setStatus(
                tr("بيرفع الصور والملفات الثنائية… $n/$upTotal — متقفلش التطبيق", "Uploading images and binary files… $n/$upTotal — keep the app open"),
                "", n.toFloat() / upTotal,
            )
        }

        setStatus(tr("بيعمل الكوميت…", "Creating the commit…"), "", 1f)
        var treeSha = ""
        for (part in chunkTree(plan.tree)) {
            val arr = JSONArray()
            part.forEach { arr.put(it.toJson()) }
            val body = JSONObject().put("tree", arr)
            if (treeSha.isNotEmpty()) body.put("base_tree", treeSha)
            treeSha = gh.call("POST", "$repoPath/git/trees", body)?.optString("sha") ?: ""
            if (treeSha.isEmpty()) throw GpError("bad_resp")
        }
        if (treeSha == headTree) {
            setStatus(tr("مفيش تغيير: الفرع مطابق للأرشيف بالفعل (${files.size} ملف).", "No changes: the branch already matches the archive (${files.size} files)."), "ok")
            return
        }

        val commit = gh.call(
            "POST", "$repoPath/git/commits",
            JSONObject().put("message", msgIn.trim().ifEmpty { "Upload $zipName" }).put("tree", treeSha).put("parents", JSONArray().put(head)),
        )
        val commitSha = commit?.optString("sha") ?: ""
        if (commitSha.isEmpty()) throw GpError("bad_resp")
        gh.call("PATCH", "$repoPath/git/refs/heads/${gpEnc(br)}", JSONObject().put("sha", commitSha).put("force", false))

        val changed = files.size - plan.unchanged
        setStatus(
            tr("تم ✓ $changed ملف اتحدّث", "Done ✓ $changed files updated") +
                (if (plan.unchanged > 0) tr(" · ${plan.unchanged} زي ما هو", " · ${plan.unchanged} unchanged") else "") +
                (if (plan.removed > 0) tr(" · ${plan.removed} اتمسح", " · ${plan.removed} removed") else "") +
                " — $owner/$name ($br)",
            "ok",
        )
        link = info.optString("html_url") + "/commit/" + commitSha
    }

    private fun errorText(e: Throwable): String = when {
        e is GhError && e.status == 401 -> tr("التوكن غلط أو منتهي.", "The token is wrong or expired.")
        e is GhError && e.status == 404 -> tr("الريبو مش موجود، أو التوكن معندوش صلاحية عليه (Contents: Read and write).", "The repo was not found, or the token has no access to it (Contents: Read and write).")
        e is GhError && e.status == 409 -> tr("الفرع اتغير أثناء الرفع. جرّب تاني.", "The branch changed while uploading. Try again.")
        e is GhError -> e.message ?: "HTTP ${e.status}"
        e is GpError -> gpText(e)
        e is IOException -> tr("تعذر الاتصال بـ api.github.com. اتأكد من النت وجرّب تاني.", "Could not reach api.github.com. Check your connection and try again.")
        e is OutOfMemoryError -> tr("الأرشيف كبير على ذاكرة الجهاز. جرّب أرشيف أصغر.", "The archive is too big for this device's memory. Try a smaller one.")
        else -> e.message ?: tr("خطأ غير معروف", "Unknown error")
    }

    private fun gpText(e: GpError): String = when (e.code) {
        "bad_zip" -> tr("الملف مش zip سليم.", "This is not a valid zip file.")
        "bad_zip64" -> tr("أرشيف ZIP64 تالف أو كبير زيادة.", "The ZIP64 archive is damaged or too large.")
        "bad_index" -> tr("فهرس الأرشيف تالف.", "The archive index is damaged.")
        "bad_entry" -> tr("بيانات ${e.arg} تالفة.", "The data of ${e.arg} is damaged.")
        "encrypted" -> tr("الملف ${e.arg} مشفّر بباسورد.", "The file ${e.arg} is password protected.")
        "method" -> tr("الملف ${e.arg} مضغوط بطريقة مش مدعومة.", "The file ${e.arg} uses an unsupported compression method.")
        "empty" -> tr("الأرشيف فاضي.", "The archive is empty.")
        "no_push" -> tr("التوكن ده معندوش صلاحية كتابة على الريبو.", "This token has no write access to the repo.")
        "too_big" -> tr("الأرشيف أكبر من 120MB. قسّمه أو شيل الملفات الكبيرة.", "The archive is over 120 MB. Split it or remove the big files.")
        "bad_resp" -> tr("رد غير متوقع من GitHub. جرّب تاني.", "Unexpected answer from GitHub. Try again.")
        else -> e.message ?: e.code
    }
}

private fun fmtSize(n: Long): String =
    if (n < 1048576) String.format(Locale.US, "%.1f KB", n / 1024.0) else String.format(Locale.US, "%.2f MB", n / 1048576.0)

@Composable
fun GitPushScreen() {
    val uriHandler = LocalUriHandler.current
    var repo by remember { mutableStateOf(Store.str("zgp_repo")) }
    var branch by remember { mutableStateOf(Store.str("zgp_branch")) }
    var token by remember { mutableStateOf("") }   // never saved
    var folder by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var strip by remember { mutableStateOf(true) }
    var more by remember { mutableStateOf(false) }
    var uri by remember { mutableStateOf<Uri?>(null) }
    var zipName by remember { mutableStateOf("") }
    var zipSize by remember { mutableStateOf(0L) }

    Page {
        Card2(tr("GitPush — رفع zip على GitHub", "GitPush — upload a zip to GitHub")) {
            Muted(tr(
                "بيفك الأرشيف على الموبايل ويخلي الفرع نسخة منه في كوميت واحد. التوكن مش بيتحفظ ولا بيتبعت لأي سيرفر غير GitHub.",
                "Unpacks the archive on your phone and makes the branch a copy of it in one commit. The token is not saved and is only sent to GitHub.",
            ))
            Field(tr("الريبو (user/repo أو الرابط)", "Repo (user/repo or link)"), repo, { repo = it }, ltr = true, placeholder = "dayrdead-dev/Project-Zest", enabled = !GP.running)
            Field(tr("توكن GitHub (Contents: Read and write)", "GitHub token (Contents: Read and write)"), token, { token = it.trim() }, password = true, enabled = !GP.running)
            Btn(
                "📦 " + if (uri == null) tr("اختار ملف zip", "Choose a zip file") else zipName,
                {
                    Io.pick(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")) { u ->
                        if (u != null) { uri = u; zipName = Io.name(u); zipSize = Io.size(u) }
                    }
                },
                BK.Outline, enabled = !GP.running, modifier = Modifier.fillMaxWidth(),
            )
            if (uri != null) Muted(fmtSize(zipSize))
            Btn((if (more) "▾ " else "▸ ") + tr("إعدادات إضافية", "More options"), { more = !more }, BK.Outline, modifier = Modifier.fillMaxWidth())
            if (more) {
                Field(tr("الفرع (فاضي = الافتراضي)", "Branch (empty = default)"), branch, { branch = it }, ltr = true, enabled = !GP.running)
                Field(tr("فولدر جوه الريبو (فاضي = الجذر)", "Folder inside the repo (empty = root)"), folder, { folder = it }, ltr = true, enabled = !GP.running)
                Field(tr("رسالة الكوميت", "Commit message"), message, { message = it }, placeholder = "Upload archive", enabled = !GP.running)
                CheckRow(tr("شيل الفولدر الرئيسي لو الأرشيف كله جواه", "Remove the top-level folder if everything is inside it"), strip) { strip = it }
            }
            Text(
                "⚠️ " + tr(
                    "أي ملف في الفرع مش موجود في الـ zip هيتمسح. الفرع هيبقى نسخة من الأرشيف بالظبط (والتاريخ القديم بيفضل في الكوميتات).",
                    "Any file on the branch that is not in the zip will be deleted. The branch becomes an exact copy of the archive (older history stays in the commits).",
                ),
                color = WarnColor, style = MaterialTheme.typography.bodySmall,
            )
            Btn(
                tr("امسح الفرع وارفع الـ zip", "Replace the branch and upload"),
                { GP.start(uri, zipName, repo, token, branch, folder, message, strip) },
                BK.Danger, enabled = !GP.running, modifier = Modifier.fillMaxWidth(),
            )
            GP.progress?.let { Bar(it) }
            if (GP.running && GP.progress == null) Loading()
            if (GP.status.isNotEmpty()) {
                Text(
                    GP.status, fontWeight = if (GP.kind.isEmpty()) FontWeight.Normal else FontWeight.SemiBold,
                    color = when (GP.kind) {
                        "ok" -> OkColor
                        "err" -> MaterialTheme.colorScheme.error
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            GP.link?.let { l -> Btn(tr("افتح الكوميت ←", "Open the commit →"), { uriHandler.openUri(l) }, BK.Tonal) }
        }
    }
}
