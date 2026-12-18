package com.projectzest.site

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID

val CHAT_COLORS = listOf("#ff7b7b", "#ffb85c", "#e8d44d", "#6ee7a0", "#4fd1e6", "#6aa3ff", "#b794ff", "#ff8ad4")
val CHAT_EMOJI = listOf("👍", "❤️", "😂", "😮", "😢", "🔥")
const val CHAT_RULES_VERSION = "1"
private const val MAX_IMG_CHARS = 78_000
private const val MAX_IMG_CACHE = 40   // decoded chat photos kept in memory; older ones are dropped and re-requested when scrolled back to

data class ChatReply(val id: Long, val nick: String, val text: String)

data class ChatLink(val url: String, val title: String, val desc: String, val site: String)

data class ChatPoll(val opts: List<String>, val votes: Map<Int, List<String>>)

data class ChatMember(
    val uid: String, val nick: String, val color: String, val admin: Boolean, val helper: Boolean,
    val online: Boolean, val count: Int, val bot: Boolean, val rank: String = "member",
)

data class RankEntry(val uid: String, val nick: String, val color: String, val rank: String)

val RANKS = listOf("admin", "mod", "member")

data class ChatMsg(
    val id: Long, val ts: Long, val uid: String, val nick: String, val color: String,
    val admin: Boolean, val helper: Boolean, val text: String, val edited: Boolean,
    val img: Int, val reply: ChatReply?, val reactions: Map<String, List<String>>, val poll: ChatPoll? = null, val rank: String? = null, val lp: ChatLink? = null,
)

data class ChatProfile(val bio: String, val hasAv: Boolean)

data class ChatUser(val uid: String, val nick: String, val color: String, val admin: Boolean)

/** A message for the user. Resolved with stringResource() in the UI so it follows the language picked in Settings. */
data class Notice(val resId: Int, val extra: String = "")

enum class ChatStatus { Idle, Connecting, Online, Reconnecting, Offline, Banned, Kicked }

private fun parseVotes(v: JSONObject?): Map<Int, List<String>> {
    val out = HashMap<Int, List<String>>()
    if (v == null) return out
    val keys = v.keys()
    while (keys.hasNext()) {
        val k = keys.next(); val i = k.toIntOrNull() ?: continue
        val a = v.optJSONArray(k) ?: continue
        val l = ArrayList<String>(); for (j in 0 until a.length()) l += a.optString(j)
        out[i] = l
    }
    return out
}

private fun parseMsg(o: JSONObject): ChatMsg {
    val pl = o.optJSONObject("poll")?.let { p ->
        val a = p.optJSONArray("opts"); val opts = ArrayList<String>()
        if (a != null) for (i in 0 until a.length()) opts += a.optString(i)
        ChatPoll(opts, parseVotes(p.optJSONObject("v")))
    }
    val lk = o.optJSONObject("lp")?.let { ChatLink(it.optString("u"), it.optString("title"), it.optString("desc"), it.optString("site")) }
    val rp = o.optJSONObject("reply")
    val rx = HashMap<String, List<String>>()
    o.optJSONObject("r")?.let { r ->
        val keys = r.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val a = r.optJSONArray(k) ?: continue
            val l = ArrayList<String>()
            for (i in 0 until a.length()) l += a.optString(i)
            if (l.isNotEmpty()) rx[k] = l
        }
    }
    return ChatMsg(
        id = o.optLong("id"), ts = o.optLong("ts"), uid = o.optString("uid"), nick = o.optString("nick"),
        color = o.optString("color").ifEmpty { "#5b8cff" },
        admin = o.optBoolean("admin"), helper = o.optBoolean("helper"),
        text = o.optString("text"), edited = o.optInt("edited") != 0,
        img = o.optInt("img"),
        reply = rp?.let { ChatReply(it.optLong("id"), it.optString("nick"), it.optString("text")) },
        reactions = rx, poll = pl, rank = o.optString("rank").ifEmpty { null }, lp = lk,
    )
}


/** Writes a message in the same shape the Worker sends, so [parseMsg] can read it back (offline cache). */
private fun msgToJson(m: ChatMsg): JSONObject {
    val o = JSONObject().put("id", m.id).put("ts", m.ts).put("uid", m.uid).put("nick", m.nick).put("color", m.color)
        .put("admin", m.admin).put("helper", m.helper).put("text", m.text).put("edited", if (m.edited) 1 else 0).put("img", m.img)
    m.rank?.let { o.put("rank", it) }
    m.lp?.let { o.put("lp", JSONObject().put("u", it.url).put("title", it.title).put("desc", it.desc).put("site", it.site)) }
    m.reply?.let { o.put("reply", JSONObject().put("id", it.id).put("nick", it.nick).put("text", it.text)) }
    if (m.reactions.isNotEmpty()) {
        val r = JSONObject(); m.reactions.forEach { (e, who) -> r.put(e, JSONArray(who)) }; o.put("r", r)
    }
    m.poll?.let { p ->
        val v = JSONObject(); p.votes.forEach { (i, who) -> v.put(i.toString(), JSONArray(who)) }
        o.put("poll", JSONObject().put("opts", JSONArray(p.opts)).put("v", v))
    }
    return o
}

private const val CACHE_MSGS = 60

private fun parsePerms(o: JSONObject?): Map<String, Boolean> {
    val m = HashMap<String, Boolean>()
    if (o != null) { val k = o.keys(); while (k.hasNext()) { val n = k.next(); m[n] = o.optBoolean(n) } }
    return m
}

private fun parseMsgs(a: JSONArray?): List<ChatMsg> {
    if (a == null) return emptyList()
    val out = ArrayList<ChatMsg>(a.length())
    for (i in 0 until a.length()) a.optJSONObject(i)?.let { out += parseMsg(it) }
    return out
}

class ChatViewModel(app: Application) : AndroidViewModel(app) {
    private val sp = Settings.get(app)

    // ---- identity (same keys idea as the website: one random id per install)
    var uid: String = sp.getString("zc_uid", null) ?: UUID.randomUUID().toString().also { sp.edit().putString("zc_uid", it).apply() }
        private set
    var nick by mutableStateOf(sp.getString("zc_nick", "") ?: "")
        private set
    var color by mutableStateOf(sp.getString("zc_color", null) ?: CHAT_COLORS.random().also { sp.edit().putString("zc_color", it).apply() })
        private set
    var rulesOk by mutableStateOf(sp.getString("zc_rules", "") == CHAT_RULES_VERSION)
        private set

    // ---- live state
    var status by mutableStateOf(ChatStatus.Idle)
        private set
    var online by mutableStateOf(0)
        private set
    var myPid by mutableStateOf("")
        private set
    var hasMore by mutableStateOf(false)
        private set
    var loadingOlder by mutableStateOf(false)
        private set
    var pinned by mutableStateOf<ChatMsg?>(null)
        private set
    var lockUntil by mutableStateOf(0L)
        private set
    var mutedUntil by mutableStateOf(0L)
        private set
    var slowSecs by mutableStateOf(0)
        private set
    var notice by mutableStateOf<Notice?>(null)
    var mention by mutableStateOf(0)       // bumps when someone mentions/replies to me (UI plays a sound)
        private set
    var incoming by mutableStateOf(0)      // bumps on every new message from someone else
        private set
    var rank by mutableStateOf("member")   // owner | admin | mod | member
        private set
    var perms by mutableStateOf<Map<String, Boolean>>(emptyMap())
        private set
    val permKeys = mutableStateListOf<String>()
    val permCfg = mutableStateMapOf<String, Map<String, Boolean>>()
    val ranked = mutableStateListOf<RankEntry>()
    val isOwner: Boolean get() = rank == "owner"
    fun can(k: String): Boolean = perms[k] == true
    var hasPass by mutableStateOf(false)   // this identity has a password, so it can be restored after a reinstall
        private set
    var loginBusy by mutableStateOf(false)
        private set
    val translations = mutableStateMapOf<Long, String>()
    val reads = mutableStateMapOf<String, Long>()          // member id -> newest message that member has seen
    val gifs = mutableStateMapOf<Long, ByteArray>()        // raw bytes of GIF messages (animated on Android 9+)
    val voiceFiles = mutableStateMapOf<Long, String>()     // voice message id -> file in the cache folder
    var playingId by mutableStateOf(0L)
        private set
    var recording by mutableStateOf(false)
        private set
    var recSecs by mutableStateOf(0)
        private set
    val members = mutableStateListOf<ChatMember>()
    var memTotal by mutableStateOf(0)
        private set
    var memOnline by mutableStateOf(0)
        private set
    var memFound by mutableStateOf(0)
        private set
    var memQuery = ""
        private set
    private var loginReq: Pair<String, String>? = null
    val messages = mutableStateListOf<ChatMsg>()
    val typers = mutableStateMapOf<String, Pair<String, Long>>()
    val users = mutableStateListOf<ChatUser>()
    val found = mutableStateListOf<ChatMsg>()
    var searched by mutableStateOf(false)
        private set
    val images = mutableStateMapOf<Long, ImageBitmap>()
    val profiles = mutableStateMapOf<String, ChatProfile>()
    val avatars = mutableStateMapOf<String, ImageBitmap>()
    private val askedProfiles = HashSet<String>()

    // ---- v2: profile pages, posts, likes, blocking, solved marks, top boards, moderator panel
    val blocked = mutableStateListOf<String>()
    val solved = mutableStateListOf<Long>()
    val solvedRate = mutableStateMapOf<Long, Boolean>()
    var page by mutableStateOf<PPage?>(null)
        private set
    private var pageWanted = ""
    val postImages = mutableStateMapOf<Long, ImageBitmap>()
    val topWeek = mutableStateListOf<TopRow>()
    val topAll = mutableStateListOf<TopRow>()
    val sols = mutableStateListOf<SolRow>()
    val reports = mutableStateListOf<ReportRow>()
    val pendItems = mutableStateListOf<PendRow>()
    val modLog = mutableStateListOf<LogRow>()
    var reportN by mutableStateOf(0)
        private set
    var pendN by mutableStateOf(0)
        private set
    var approveOn by mutableStateOf(false)
        private set

    // ---- drafts: what you were typing survives leaving the chat or closing the app
    var draft: String = sp.getString("zc_draft", "") ?: ""
        private set
    fun saveDraft(text: String) { draft = text; sp.edit().putString("zc_draft", text).apply() }

    // ---- offline cache: the last messages are shown at once, before the socket is open
    private val cacheFile = File(app.filesDir, "chat_cache.json")
    private var cacheLoaded = false
    private fun loadCache() {
        if (cacheLoaded || messages.isNotEmpty()) return
        cacheLoaded = true
        try {
            if (!cacheFile.exists()) return
            val o = JSONObject(cacheFile.readText())
            if (o.optString("uid") != uid) return
            myPid = o.optString("pid")
            messages.addAll(parseMsgs(o.optJSONArray("msgs")))
        } catch (_: Exception) { }
    }
    private fun saveCache() {
        if (nick.isEmpty() || messages.isEmpty() || myPid.isEmpty()) return
        try {
            val a = JSONArray(); messages.takeLast(CACHE_MSGS).forEach { a.put(msgToJson(it)) }
            val s = JSONObject().put("uid", uid).put("pid", myPid).put("msgs", a).toString()
            viewModelScope.launch(Dispatchers.IO) { try { cacheFile.writeText(s) } catch (_: Exception) { } }
        } catch (_: Exception) { }
    }
    init { loadCache() }

    private val wantImgs = LinkedHashSet<Long>()
    private val askedImgs = HashSet<Long>()
    private val imgOrder = ArrayDeque<Long>()
    private var retry = 0
    private var wantOn = false
    private var reconnectJob: Job? = null
    private var lastTyping = 0L
    private var lastImgSent = 0L

    private val client = ChatClient(
        handleOpen = { post { onOpen() } },
        handleFrame = { f -> post { onFrame(f) } },
        handleClosed = { code -> post { onClosed(code) } },
    )

    private fun post(block: () -> Unit) { viewModelScope.launch(Dispatchers.Main.immediate) { block() } }

    // ------------------------------------------------------------ public actions
    fun acceptRules() { rulesOk = true; sp.edit().putString("zc_rules", CHAT_RULES_VERSION).apply() }

    fun setIdentity(newNick: String, newColor: String) {
        val n = newNick.trim().replace(Regex("\\s+"), " ").take(20)
        if (n.isEmpty()) return
        nick = n; color = newColor
        sp.edit().putString("zc_nick", n).putString("zc_color", newColor).apply()
        if (client.isOpen) sendJoin() else if (wantOn) connect()
    }

    /** Call when the chat screen is shown (after name + rules) and again on leave. */
    fun start() {
        wantOn = true
        if (nick.isNotEmpty() && status != ChatStatus.Online && status != ChatStatus.Connecting && status != ChatStatus.Banned && status != ChatStatus.Kicked) connect()
    }

    fun stop() {
        if (recording) finishRecording(false)
        stopPlayback()
        saveCache()
        wantOn = false
        reconnectJob?.cancel()
        client.close()
        if (status != ChatStatus.Banned && status != ChatStatus.Kicked) status = ChatStatus.Idle
    }

    /** Log in with name + password: this install then speaks as the old identity (messages, profile, badges). */
    fun login(name: String, pass: String) {
        val n = name.trim().replace(Regex("\\s+"), " ").take(20)
        if (n.isEmpty() || pass.isEmpty()) return
        loginReq = n to pass; loginBusy = true; retry = 0; wantOn = true
        connect()
    }

    fun cancelLogin() { loginReq = null; loginBusy = false; if (nick.isEmpty()) { wantOn = false; client.close(); status = ChatStatus.Idle } }

    /** Sets (or changes, with [old]) the password of this identity. */
    fun setPassword(pass: String, old: String) {
        send(JSONObject().put("t", "reg").put("pass", pass).apply { if (old.isNotEmpty()) put("old", old) })
    }

    /** Leaves this identity on this device. A fresh id is made, so the next person (or you, via login) starts clean. */
    fun logout() {
        wantOn = false; reconnectJob?.cancel(); client.close()
        uid = UUID.randomUUID().toString()
        nick = ""
        sp.edit().putString("zc_uid", uid).remove("zc_nick").apply()
        try { cacheFile.delete() } catch (_: Exception) { }
        saveDraft("")
        messages.clear(); users.clear(); members.clear(); profiles.clear(); avatars.clear(); images.clear(); imgOrder.clear(); translations.clear()
        reads.clear(); gifs.clear(); voiceFiles.clear(); askedProfiles.clear(); myPid = ""; hasPass = false; rank = "member"; perms = emptyMap(); ranked.clear(); pinned = null; status = ChatStatus.Idle
        blocked.clear(); solved.clear(); solvedRate.clear(); page = null; pageWanted = ""; postImages.clear()
        reports.clear(); pendItems.clear(); modLog.clear(); reportN = 0; pendN = 0; approveOn = false
    }

    // ---- moderation (the server checks every one of these again)
    fun claimOwner(code: String) { if (code.isNotBlank()) send(JSONObject().put("t", "claim").put("code", code.trim())) }
    fun pin(id: Long) { send(JSONObject().put("t", "pin").put("id", id)) }
    fun unpin() { send(JSONObject().put("t", "unpin")) }
    fun deleteAny(id: Long) { send(JSONObject().put("t", "del").put("id", id)) }
    fun mute(uid: String, mins: Int) { send(JSONObject().put("t", "mute").put("uid", uid).put("mins", mins)) }
    fun kick(uid: String, mins: Int, purge: Boolean) { send(JSONObject().put("t", "kick").put("uid", uid).put("mins", mins).put("purge", purge)) }
    fun ban(uid: String) { send(JSONObject().put("t", "ban").put("uid", uid)) }
    fun lock(mins: Int) { send(JSONObject().put("t", "lock").put("mins", mins)) }
    fun slowMode(secs: Int) { send(JSONObject().put("t", "slow").put("secs", secs)) }
    fun loadRanks() { send(JSONObject().put("t", "ranks")) }
    fun setRank(uid: String, rank: String) { send(JSONObject().put("t", "setrank").put("uid", uid).put("rank", rank)) }
    fun setPerm(rank: String, key: String, on: Boolean) {
        val cur = permCfg[rank]?.toMutableMap() ?: mutableMapOf()
        cur[key] = on; permCfg[rank] = cur
        send(JSONObject().put("t", "setperms").put("rank", rank).put("perms", JSONObject().put(key, on)))
    }

    // ---- profile pages, posts, likes, blocking
    fun openPage(u: String) {
        if (u.isEmpty()) return
        if (page?.uid != u) { page = null; postImages.clear() }
        pageWanted = u
        client.send(JSONObject().put("t", "ppage").put("uid", u))
    }
    fun closePage() { pageWanted = ""; page = null; postImages.clear() }
    fun likePost(id: Long) { send(JSONObject().put("t", "like").put("id", id)) }
    fun archivePost(id: Long, on: Boolean) { send(JSONObject().put("t", "postarch").put("id", id).put("on", on)) }
    fun deletePost(id: Long) { send(JSONObject().put("t", "postdel").put("id", id)) }
    private var unamePending = false
    /** pinfo replaces the whole row, so the phone, birthday and privacy switches already on the server are sent back unchanged. */
    fun saveUsername(uname: String, pg: PPage) {
        unamePending = true
        send(JSONObject().put("t", "pinfo").put("uname", uname.trim()).put("phone", pg.phone).put("bday", pg.bday)
            .put("sp", pg.sp).put("sb", pg.sb).put("hs", pg.hideSeen))
    }
    fun block(uid: String, on: Boolean) { send(JSONObject().put("t", "block").put("uid", uid).put("on", on)) }
    fun addPost(uri: Uri, cap: String) {
        viewModelScope.launch {
            val data = withContext(Dispatchers.IO) { shrink(uri) }
            if (data == null) { notice = Notice(R.string.chat_bad_photo); return@launch }
            send(JSONObject().put("t", "post").put("img", data).put("cap", cap.trim().take(150)))
        }
    }

    // ---- solved marks, top boards, approved solutions
    fun toggleSolved(id: Long) { send(JSONObject().put("t", "solve").put("id", id)) }
    fun rateSolved(id: Long, ok: Boolean) { send(JSONObject().put("t", "srate").put("id", id).put("ok", ok)) }
    fun loadTop() { if (live()) client.send(JSONObject().put("t", "top")) }
    fun loadSols() { if (live()) client.send(JSONObject().put("t", "sols")) }
    fun addSolution(id: Long) { if (send(JSONObject().put("t", "soladd").put("id", id))) notice = Notice(R.string.chat_sol_saved) }
    fun delSolution(id: Long) { send(JSONObject().put("t", "soldel").put("id", id)) }

    // ---- moderator panel (the server checks the rank on every one of these)
    fun loadReports() { if (live()) client.send(JSONObject().put("t", "reports")) }
    fun dismissReport(mid: Long) { send(JSONObject().put("t", "rdel").put("mid", mid)) }
    fun loadPend() { if (live()) client.send(JSONObject().put("t", "pend")) }
    fun decidePend(id: Long, ok: Boolean) {
        if (!send(JSONObject().put("t", "pendok").put("id", id).put("ok", ok))) return
        pendItems.removeAll { it.id == id }; pendN = maxOf(0, pendN - 1)
    }
    fun loadModLog() { if (live()) client.send(JSONObject().put("t", "modlog")) }
    fun toggleApprove() { send(JSONObject().put("t", "approve")) }

    fun translate(id: Long, to: String) { send(JSONObject().put("t", "tr").put("id", id).put("to", to)) }
    fun vote(id: Long, i: Int) { send(JSONObject().put("t", "vote").put("id", id).put("i", i)) }
    fun who(u: String) { if (live()) client.send(JSONObject().put("t", "who").put("uid", u)) }

    /** Member list (admins, then online, then the rest), 20 per page. [more] appends the next page. */
    fun loadMembers(q: String, more: Boolean) {
        if (!live()) return
        if (!more) { memQuery = q.trim(); members.clear() }
        client.send(JSONObject().put("t", "members").put("offset", if (more) members.size else 0).put("q", memQuery))
    }

    fun retryNow() { retry = 0; if (status == ChatStatus.Banned) return; connect() }

    private fun connect() {
        reconnectJob?.cancel()
        status = if (retry == 0) ChatStatus.Connecting else ChatStatus.Reconnecting
        client.connect()
    }

    private fun live(): Boolean = status == ChatStatus.Online && client.isOpen

    private fun send(o: JSONObject): Boolean {
        if (!client.send(o)) { notice = Notice(R.string.chat_not_connected); return false }
        return true
    }

    private fun sendJoin() {
        client.send(JSONObject().put("t", "join").put("uid", uid).put("nick", nick).put("color", color))
    }

    fun sendText(text: String, replyTo: Long?) {
        val t = text.trim().take(500)
        if (t.isEmpty()) return
        send(JSONObject().put("t", "msg").put("text", t).apply { if (replyTo != null) put("reply", replyTo) })
    }

    fun edit(id: Long, text: String) {
        val t = text.trim().take(500)
        if (t.isEmpty()) return
        send(JSONObject().put("t", "edit").put("id", id).put("text", t))
    }

    fun deleteOwn(id: Long) { send(JSONObject().put("t", "delown").put("id", id)) }
    fun react(id: Long, e: String) { send(JSONObject().put("t", "react").put("id", id).put("e", e)) }
    fun report(id: Long) { send(JSONObject().put("t", "report").put("id", id)) }
    fun unpinHint() { pinned = null }

    private var lastSeenSent = 0L
    private var lastSeenAt = 0L
    /** Tells the room the newest message on screen; sent at most every 1.5 s and only when it moved forward. */
    fun markSeen(mid: Long) {
        val now = System.currentTimeMillis()
        if (!live() || mid <= lastSeenSent || now - lastSeenAt < 1600) return
        lastSeenSent = mid; lastSeenAt = now
        client.send(JSONObject().put("t", "seen").put("mid", mid))
    }
    fun seenBy(m: ChatMsg): Int = reads.count { (u, mid) -> u != myPid && u != m.uid && mid >= m.id }

    fun typing() {
        val now = System.currentTimeMillis()
        if (live() && now - lastTyping > 2000) { lastTyping = now; client.send(JSONObject().put("t", "typing")) }
    }

    fun loadOlder() {
        if (loadingOlder || !hasMore || messages.isEmpty() || !live()) return
        loadingOlder = true
        client.send(JSONObject().put("t", "older").put("before", messages.first().id))
    }

    fun search(q: String) {
        val s = q.trim()
        if (s.isEmpty() || !live()) return
        searched = false; found.clear()
        client.send(JSONObject().put("t", "search").put("q", s))
    }
    fun clearSearch() { found.clear(); searched = false }

    fun askUsers() { if (live()) client.send(JSONObject().put("t", "users")) }

    fun requestImage(id: Long) {
        if (images.containsKey(id) || !askedImgs.add(id)) return
        wantImgs += id
        flushImgs()
    }

    private fun flushImgs() {
        if (!live() || wantImgs.isEmpty()) return
        val ids = wantImgs.take(12)
        wantImgs.removeAll(ids.toSet())
        val a = JSONArray(); ids.forEach { a.put(it) }
        client.send(JSONObject().put("t", "imgs").put("ids", a))
        if (wantImgs.isNotEmpty()) viewModelScope.launch { delay(700); flushImgs() }
    }

    /** Shrinks the picked photo until it fits the server limit, then sends it as a message. */
    fun sendPhoto(uri: Uri, caption: String, replyTo: Long?) {
        if (System.currentTimeMillis() - lastImgSent < 10_000) { notice = Notice(R.string.chat_post_slow); return }
        viewModelScope.launch {
            val cr = getApplication<Application>().contentResolver
            val isGif = cr.getType(uri) == "image/gif"
            // a GIF is sent untouched (re-encoding would drop the animation), so it has to fit the size limit as it is
            val data = withContext(Dispatchers.IO) {
                if (isGif) try { cr.openInputStream(uri)?.use { "data:image/gif;base64," + Base64.encodeToString(it.readBytes(), Base64.NO_WRAP) } } catch (_: Exception) { null }
                else shrink(uri)
            }
            if (data == null) { notice = Notice(R.string.chat_bad_photo); return@launch }
            if (isGif && data.length > MAX_IMG_CHARS) { notice = Notice(R.string.chat_gif_big); return@launch }
            lastImgSent = System.currentTimeMillis()
            send(JSONObject().put("t", "msg").put("img", data).put("text", caption.trim().take(500)).apply { if (replyTo != null) put("reply", replyTo) })
        }
    }



    // ------------------------------------------------------------ voice messages
    private var recorder: android.media.MediaRecorder? = null
    private var recFile: File? = null
    private var recJob: Job? = null
    private var player: android.media.MediaPlayer? = null
    private var pendingPlay = 0L
    private var recReply: Long? = null

    /** Starts recording (the screen has already asked for the microphone permission). Stops by itself at 25 s. */
    fun startRecording(replyTo: Long?) {
        if (recording || !live()) return
        if (System.currentTimeMillis() - lastImgSent < 10_000) { notice = Notice(R.string.chat_post_slow); return }
        stopPlayback()
        val app = getApplication<Application>()
        val f = File(app.cacheDir, "zest_rec.m4a")
        try {
            @Suppress("DEPRECATION")
            val r = if (android.os.Build.VERSION.SDK_INT >= 31) android.media.MediaRecorder(app) else android.media.MediaRecorder()
            r.setAudioSource(android.media.MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(android.media.MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(android.media.MediaRecorder.AudioEncoder.AAC)
            r.setAudioChannels(1); r.setAudioSamplingRate(16_000); r.setAudioEncodingBitRate(16_000)
            r.setMaxDuration(25_000)
            r.setOutputFile(f.absolutePath)
            r.setOnInfoListener { _, what, _ -> if (what == android.media.MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED) post { finishRecording(true) } }
            r.prepare(); r.start()
            recorder = r; recFile = f; recReply = replyTo
            recording = true; recSecs = 0
            recJob = viewModelScope.launch { while (true) { delay(1000); recSecs++ } }
        } catch (_: Exception) {
            try { recorder?.release() } catch (_: Exception) { }
            recorder = null; recording = false
            notice = Notice(R.string.chat_voice_fail)
        }
    }

    /** Ends the recording; [send] false throws it away. */
    fun finishRecording(doSend: Boolean) {
        val r = recorder ?: return
        recJob?.cancel(); recJob = null
        recorder = null; recording = false
        var ok = true
        try { r.stop() } catch (_: Exception) { ok = false }   // too short: stop() throws
        try { r.release() } catch (_: Exception) { }
        val f = recFile; recFile = null
        if (!doSend || !ok || f == null) { f?.delete(); if (doSend && !ok) notice = Notice(R.string.chat_voice_fail); return }
        val reply = recReply; recReply = null
        viewModelScope.launch {
            val data = withContext(Dispatchers.IO) {
                try { "data:audio/mp4;base64," + Base64.encodeToString(f.readBytes(), Base64.NO_WRAP) } catch (_: Exception) { null } finally { f.delete() }
            }
            if (data == null) { notice = Notice(R.string.chat_voice_fail); return@launch }
            if (data.length > MAX_IMG_CHARS) { notice = Notice(R.string.chat_voice_big); return@launch }
            lastImgSent = System.currentTimeMillis()
            send(JSONObject().put("t", "msg").put("aud", data).put("text", "🎤").apply { if (reply != null) put("reply", reply) })
        }
    }

    private fun saveVoice(id: Long, dataUrl: String) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val bytes = Base64.decode(dataUrl.substringAfter("base64,"), Base64.DEFAULT)
                val f = File(getApplication<Application>().cacheDir, "zv_$id.m4a")
                f.writeBytes(bytes)
                withContext(Dispatchers.Main) {
                    voiceFiles[id] = f.absolutePath
                    if (pendingPlay == id) { pendingPlay = 0L; startPlayback(id) }
                }
            } catch (_: Exception) { }
        }
    }

    /** Play / stop a voice message; the audio is downloaded the first time it is played. */
    fun togglePlay(id: Long) {
        if (playingId == id) { stopPlayback(); return }
        if (voiceFiles.containsKey(id)) startPlayback(id)
        else if (live()) {
            pendingPlay = id
            client.send(JSONObject().put("t", "imgs").put("ids", JSONArray().put(id)))
        } else notice = Notice(R.string.chat_not_connected)
    }

    private fun startPlayback(id: Long) {
        val path = voiceFiles[id] ?: return
        stopPlayback()
        try {
            val p = android.media.MediaPlayer()
            p.setDataSource(path)
            p.setOnCompletionListener { stopPlayback() }
            p.setOnErrorListener { _, _, _ -> stopPlayback(); true }
            p.prepare(); p.start()
            player = p; playingId = id
        } catch (_: Exception) { stopPlayback(); notice = Notice(R.string.chat_voice_fail) }
    }

    fun stopPlayback() {
        try { player?.release() } catch (_: Exception) { }
        player = null; playingId = 0L; pendingPlay = 0L
    }

    /** Saves a photo that is on screen to the phone's gallery (Pictures/ProjectZest). */
    fun saveImage(id: Long) {
        val bmp = images[id]?.asAndroidBitmap()
        if (bmp == null) { notice = Notice(R.string.chat_save_fail); return }
        val app = getApplication<Application>()
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                try {
                    val name = "zest_$id.jpg"
                    if (android.os.Build.VERSION.SDK_INT >= 29) {
                        val cv = android.content.ContentValues().apply {
                            put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, name)
                            put(android.provider.MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                            put(android.provider.MediaStore.Images.Media.RELATIVE_PATH, "Pictures/ProjectZest")
                            put(android.provider.MediaStore.Images.Media.IS_PENDING, 1)
                        }
                        val uri = app.contentResolver.insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv) ?: return@withContext false
                        app.contentResolver.openOutputStream(uri)?.use { bmp.compress(Bitmap.CompressFormat.JPEG, 92, it) } ?: return@withContext false
                        cv.clear(); cv.put(android.provider.MediaStore.Images.Media.IS_PENDING, 0)
                        app.contentResolver.update(uri, cv, null, null)
                        true
                    } else {
                        @Suppress("DEPRECATION")
                        val dir = File(android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_PICTURES), "ProjectZest")
                        dir.mkdirs()
                        val f = File(dir, name)
                        f.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 92, it) }
                        android.media.MediaScannerConnection.scanFile(app, arrayOf(f.absolutePath), arrayOf("image/jpeg"), null)
                        true
                    }
                } catch (_: Exception) { false }
            }
            notice = Notice(if (ok) R.string.chat_saved else R.string.chat_save_fail)
        }
    }

    private fun shrink(uri: Uri): String? {
        val cr = getApplication<Application>().contentResolver
        try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 1600) sample *= 2
            val src = cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) } ?: return null
            for ((max, q) in listOf(720 to 80, 640 to 72, 560 to 65, 480 to 60, 360 to 55)) {
                val k = minOf(1f, max.toFloat() / maxOf(src.width, src.height))
                val w = maxOf(1, Math.round(src.width * k)); val h = maxOf(1, Math.round(src.height * k))
                val scaled = if (k < 1f) Bitmap.createScaledBitmap(src, w, h, true) else src
                // JPEG has no alpha: paint on white so transparent PNGs do not turn black
                val flat = Bitmap.createBitmap(scaled.width, scaled.height, Bitmap.Config.ARGB_8888)
                val c = android.graphics.Canvas(flat); c.drawColor(android.graphics.Color.WHITE); c.drawBitmap(scaled, 0f, 0f, null)
                val bos = ByteArrayOutputStream()
                flat.compress(Bitmap.CompressFormat.JPEG, q, bos)
                val out = "data:image/jpeg;base64," + Base64.encodeToString(bos.toByteArray(), Base64.NO_WRAP)
                if (out.length <= MAX_IMG_CHARS) return out
            }
        } catch (_: Exception) { }
        return null
    }

    // ------------------------------------------------------------ socket events
    private fun onOpen() {
        retry = 0
        val l = loginReq
        if (l != null) client.send(JSONObject().put("t", "login").put("uid", uid).put("nick", l.first).put("pass", l.second))
        else sendJoin()
    }

    private fun onClosed(code: Int) {
        if (status == ChatStatus.Banned || status == ChatStatus.Kicked) return
        if (!wantOn) { status = ChatStatus.Idle; return }
        retry++
        status = ChatStatus.Reconnecting
        val wait = minOf(30_000L, 1000L * (1L shl minOf(retry, 5)))
        reconnectJob?.cancel()
        reconnectJob = viewModelScope.launch {
            delay(wait)
            if (wantOn) connect()
        }
    }

    private fun onFrame(d: JSONObject) {
        when (d.optString("t")) {
            "login" -> {
                val l = loginReq
                loginBusy = false
                if (d.optBoolean("ok") && l != null) {
                    loginReq = null
                    val n = d.optString("nick").ifEmpty { l.first }
                    val c = d.optString("color").ifEmpty { color }
                    nick = n; color = c
                    sp.edit().putString("zc_nick", n).putString("zc_color", c).apply()
                    sendJoin()
                } else {
                    loginReq = null; wantOn = false; client.close(); status = ChatStatus.Idle
                    notice = Notice(if (d.optString("e") == "locked") R.string.chat_login_locked else R.string.chat_login_bad)
                }
            }
            "reg" -> {
                if (d.optBoolean("ok")) { hasPass = true; notice = Notice(R.string.chat_pass_saved) }
                else notice = Notice(when (d.optString("e")) {
                    "weak_pass" -> R.string.chat_pass_weak
                    "bad_old" -> R.string.chat_pass_old_bad
                    "nick_taken" -> R.string.chat_nick_taken
                    else -> R.string.chat_slow
                })
            }
            "role" -> { rank = d.optString("rank").ifEmpty { "member" }; perms = parsePerms(d.optJSONObject("perms")) }
            "claim" -> {
                if (d.optBoolean("ok")) notice = Notice(R.string.chat_owner_ok)
                else notice = Notice(when (d.optString("e")) {
                    "need_pass" -> R.string.chat_claim_need_pass
                    "locked" -> R.string.chat_login_locked
                    "disabled" -> R.string.chat_claim_disabled
                    else -> R.string.chat_claim_bad
                })
            }
            "ranks" -> {
                permKeys.clear(); d.optJSONArray("keys")?.let { a -> for (i in 0 until a.length()) permKeys += a.optString(i) }
                d.optJSONObject("cfg")?.let { c -> for (r in RANKS) permCfg[r] = parsePerms(c.optJSONObject(r)) }
                ranked.clear()
                d.optJSONArray("list")?.let { a -> for (i in 0 until a.length()) a.optJSONObject(i)?.let { ranked += RankEntry(it.optString("uid"), it.optString("nick"), it.optString("color"), it.optString("rank")) } }
            }
            "tr" -> translations[d.optLong("id")] = d.optString("text")
            "poll" -> {
                val id = d.optLong("id"); val i = messages.indexOfFirst { it.id == id }
                if (i >= 0) messages[i].poll?.let { messages[i] = messages[i].copy(poll = it.copy(votes = parseVotes(d.optJSONObject("v")))) }
            }
            "members" -> {
                val a = d.optJSONArray("list")
                if (d.optInt("offset") == 0) members.clear()
                memTotal = d.optInt("total"); memOnline = d.optInt("online"); memFound = d.optInt("found")
                val ids = ArrayList<String>()
                if (a != null) for (k in 0 until a.length()) a.optJSONObject(k)?.let {
                    val u = it.optString("uid")
                    if (members.none { x -> x.uid == u }) members += ChatMember(u, it.optString("nick"), it.optString("color"), it.optBoolean("admin"), it.optBoolean("helper"), it.optBoolean("online"), it.optInt("count"), it.optBoolean("bot"), it.optString("rank").ifEmpty { "member" })
                    if (it.optBoolean("hasav") && u !in avatars) ids += u
                }
                if (ids.isNotEmpty()) client.send(JSONObject().put("t", "whos").put("uids", JSONArray(ids)))
            }
            "profs" -> { val a = d.optJSONArray("list"); if (a != null) for (k in 0 until a.length()) a.optJSONObject(k)?.let { putProfile(it) } }
            "hist" -> {
                hasPass = d.optBoolean("acct")
                rank = d.optString("rank").ifEmpty { "member" }; perms = parsePerms(d.optJSONObject("perms"))
                putProfiles(d.optJSONObject("profiles"))
                myPid = d.optJSONObject("me")?.optString("uid").orEmpty()
                messages.clear(); messages.addAll(parseMsgs(d.optJSONArray("msgs")))
                hasMore = d.optBoolean("more")
                pinned = d.optJSONObject("pin")?.let { parseMsg(it) }
                lockUntil = d.optLong("lock")
                askedImgs.clear(); wantImgs.clear()
                reads.clear(); lastSeenSent = 0L
                d.optJSONArray("reads")?.let { a -> for (i in 0 until a.length()) a.optJSONObject(i)?.let { reads[it.optString("uid")] = it.optLong("mid") } }
                status = ChatStatus.Online
                retry = 0
                approveOn = d.optBoolean("approve")
                if (can("reports")) client.send(JSONObject().put("t", "reports"))
                // cached messages keep their composables, so their photos are asked for again here
                messages.filter { it.img == 1 }.takeLast(20).forEach { requestImage(it.id) }
                saveCache()
            }
            "msg" -> d.optJSONObject("m")?.let { o ->
                val m = parseMsg(o)
                if (messages.none { it.id == m.id }) messages.add(m)
                while (messages.size > 800) messages.removeAt(0)
                typers.remove(m.uid)
                if (m.uid !in profiles && askedProfiles.add(m.uid)) send(JSONObject().put("t", "who").put("uid", m.uid))
                if (m.uid != myPid) incoming++
            }
            "prof" -> d.optJSONObject("p")?.let { putProfile(it) }
            "seen" -> { val u = d.optString("uid"); val mid = d.optLong("mid"); if (u.isNotEmpty() && mid > (reads[u] ?: 0L)) reads[u] = mid }
            "lp" -> {
                val id = d.optLong("id"); val i = messages.indexOfFirst { it.id == id }
                val o = d.optJSONObject("lp")
                if (i >= 0 && o != null) messages[i] = messages[i].copy(lp = ChatLink(o.optString("u"), o.optString("title"), o.optString("desc"), o.optString("site")))
            }
            "older" -> {
                putProfiles(d.optJSONObject("profiles"))
                val older = parseMsgs(d.optJSONArray("msgs"))
                val have = messages.map { it.id }.toHashSet()
                messages.addAll(0, older.filter { it.id !in have })
                hasMore = d.optBoolean("more")
                loadingOlder = false
            }
            "edit" -> {
                val id = d.optLong("id")
                val i = messages.indexOfFirst { it.id == id }
                if (i >= 0) messages[i] = messages[i].copy(text = d.optString("text"), edited = true)
            }
            "del" -> { val id = d.optLong("id"); messages.removeAll { it.id == id } }
            "purge" -> { val u = d.optString("uid"); messages.removeAll { it.uid == u } }
            "react" -> {
                val id = d.optLong("id")
                val i = messages.indexOfFirst { it.id == id }
                if (i >= 0) {
                    val rx = HashMap<String, List<String>>()
                    d.optJSONObject("r")?.let { r ->
                        val keys = r.keys()
                        while (keys.hasNext()) {
                            val k = keys.next(); val a = r.optJSONArray(k) ?: continue
                            val l = ArrayList<String>(); for (j in 0 until a.length()) l += a.optString(j)
                            if (l.isNotEmpty()) rx[k] = l
                        }
                    }
                    messages[i] = messages[i].copy(reactions = rx)
                }
            }
            "online" -> online = d.optInt("n")
            "typing" -> {
                val u = d.optString("uid")
                if (u != myPid) {
                    typers[u] = d.optString("nick") to System.currentTimeMillis()
                    viewModelScope.launch { delay(3500); typers[u]?.let { if (System.currentTimeMillis() - it.second >= 3400) typers.remove(u) } }
                }
            }
            "users" -> {
                users.clear()
                val a = d.optJSONArray("list")
                if (a != null) for (i in 0 until a.length()) a.optJSONObject(i)?.let {
                    users += ChatUser(it.optString("uid"), it.optString("nick"), it.optString("color"), it.optBoolean("admin"))
                }
            }
            "found" -> { found.clear(); found.addAll(parseMsgs(d.optJSONArray("msgs"))); searched = true }
            "img" -> decodeImage(d.optLong("id"), d.optString("img"))
            "pin" -> pinned = d.optJSONObject("p")?.let { parseMsg(it) }
            "lock" -> {
                lockUntil = d.optLong("until")
                if (lockUntil > 0) notice = Notice(R.string.chat_locked)
            }
            "muted" -> { mutedUntil = d.optLong("until"); if (mutedUntil > 0) notice = Notice(R.string.chat_muted_until, mutedUntil.toString()) }
            "slow" -> slowSecs = d.optInt("secs")
            "mention" -> mention++
            "reported" -> notice = Notice(R.string.chat_reported)
            "kicked" -> {
                status = ChatStatus.Kicked
                client.close()
                val until = d.optLong("until")
                if (until > 0) viewModelScope.launch {
                    delay(maxOf(1000L, until - System.currentTimeMillis()) + 500)
                    if (wantOn) { status = ChatStatus.Idle; retry = 0; connect() }
                }
            }
            "banned" -> { status = ChatStatus.Banned; loginBusy = false; loginReq = null; client.close() }
            "blocks" -> { blocked.clear(); d.optJSONArray("list")?.let { a -> for (i in 0 until a.length()) blocked += a.optString(i) } }
            "solved" -> {
                if (d.has("list")) {
                    solved.clear(); solvedRate.clear()
                    d.optJSONArray("list")?.let { a -> for (i in 0 until a.length()) solved += a.optLong(i) }
                    d.optJSONObject("rated")?.let { r -> val k = r.keys(); while (k.hasNext()) { val n = k.next(); n.toLongOrNull()?.let { id -> solvedRate[id] = r.optInt(n) == 1 } } }
                } else {
                    val id = d.optLong("id")
                    if (d.optBoolean("on")) { if (!solved.contains(id)) solved += id } else { solved.remove(id); solvedRate.remove(id) }
                }
            }
            "srated" -> solvedRate[d.optLong("id")] = d.optBoolean("ok")
            "ppage" -> {
                val pg = parsePage(d)
                if (pg.uid.isNotEmpty() && pg.uid == pageWanted) {
                    page = pg
                    if (!pg.na) d.optJSONObject("p")?.let { putProfile(it) }
                    for (po in pg.posts) {
                        if (postImages.containsKey(po.id) || po.img.isEmpty()) continue
                        viewModelScope.launch(Dispatchers.Default) {
                            val bmp = decodeDataImage(po.img) ?: return@launch
                            withContext(Dispatchers.Main) { if (pageWanted == pg.uid) postImages[po.id] = bmp }
                        }
                    }
                }
            }
            "top" -> {
                topAll.clear(); topWeek.clear()
                d.optJSONArray("list")?.let { a -> for (i in 0 until a.length()) a.optJSONObject(i)?.let { topAll += TopRow(it.optString("nick"), it.optInt("count")) } }
                d.optJSONArray("week")?.let { a -> for (i in 0 until a.length()) a.optJSONObject(i)?.let { topWeek += TopRow(it.optString("nick"), it.optInt("n")) } }
            }
            "sols" -> {
                sols.clear()
                d.optJSONArray("list")?.let { a -> for (i in 0 until a.length()) a.optJSONObject(i)?.let { sols += SolRow(it.optLong("id"), it.optLong("ts"), it.optString("q"), it.optString("a"), it.optString("nick")) } }
            }
            "reports" -> {
                reportN = d.optInt("n")
                d.optJSONArray("list")?.let { a ->
                    reports.clear()
                    for (i in 0 until a.length()) a.optJSONObject(i)?.let { reports += ReportRow(it.optLong("mid"), it.optInt("c"), it.optLong("ts"), it.optString("nick"), it.optString("text")) }
                }
            }
            "modlog" -> {
                modLog.clear()
                d.optJSONArray("list")?.let { a -> for (i in 0 until a.length()) a.optJSONObject(i)?.let { modLog += LogRow(it.optLong("ts"), it.optString("act"), it.optString("target"), it.optString("info")) } }
            }
            "pendn" -> pendN += d.optInt("n", 1)
            "pendlist" -> { pendItems.clear(); pendN = d.optInt("n") }
            "penditem" -> pendItems += PendRow(d.optLong("id"), d.optString("kind"), d.optString("nick"), d.optString("text"), d.optString("media"), d.optBoolean("voice"))
            "approve" -> approveOn = d.optBoolean("on")
            "held" -> notice = Notice(R.string.chat_held)
            "pisaved" -> {
                unamePending = false; notice = Notice(R.string.chat_uname_saved)
                if (pageWanted.isNotEmpty()) client.send(JSONObject().put("t", "ppage").put("uid", pageWanted))
            }
            "err" -> onError(d)
        }
    }

    private fun onError(d: JSONObject) {
        val e0 = d.optString("e")
        if (unamePending && (e0 == "bad_uname" || e0 == "uname_taken" || e0 == "impersonate" || e0 == "reserved" || e0 == "bad_phone" || e0 == "bad_bday")) {
            unamePending = false
            notice = Notice(when (e0) { "uname_taken" -> R.string.chat_uname_taken; "bad_uname" -> R.string.chat_uname_bad; else -> R.string.chat_reserved })
            return
        }
        val res = when (d.optString("e")) {
            "bad_name" -> R.string.chat_bad_name
            "reserved", "impersonate" -> R.string.chat_reserved
            "slow", "slowmode" -> R.string.chat_slow
            "locked" -> { lockUntil = d.optLong("until"); R.string.chat_locked }
            "muted" -> { mutedUntil = d.optLong("until"); R.string.chat_muted_until }
            "nick_taken" -> R.string.chat_nick_taken
            "tr_fail", "tr_slow" -> R.string.chat_tr_fail
            "filtered" -> R.string.chat_filtered
            "nolinks" -> R.string.chat_nolinks
            "too_late" -> R.string.chat_too_late
            "post_slow" -> R.string.chat_post_slow
            "noperm" -> R.string.chat_noperm
            "bad_post", "bad_photo" -> R.string.chat_bad_photo
            "post_full" -> R.string.chat_post_full
            "block_full" -> R.string.chat_block_full
            else -> return
        }
        val e = d.optString("e")
        if (e == "reserved" || e == "impersonate" || e == "bad_name") {
            // the name was refused: ask for another one
            nick = ""; sp.edit().remove("zc_nick").apply()
            client.close(); status = ChatStatus.Idle
        }
        notice = Notice(res, if (e == "muted") d.optLong("until").toString() else "")
    }

    private fun putProfiles(o: JSONObject?) {
        if (o == null) return
        val it = o.keys()
        while (it.hasNext()) o.optJSONObject(it.next())?.let { p -> putProfile(p) }
    }

    private fun putProfile(p: JSONObject) {
        val uid = p.optString("uid"); if (uid.isEmpty()) return
        val av = p.optString("av")
        profiles[uid] = ChatProfile(p.optString("bio"), av.isNotEmpty())
        if (av.isEmpty()) { avatars.remove(uid); return }
        viewModelScope.launch(Dispatchers.Default) {
            try {
                val bytes = Base64.decode(av.substringAfter("base64,"), Base64.DEFAULT)
                val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@launch
                withContext(Dispatchers.Main) { avatars[uid] = bmp.asImageBitmap() }
            } catch (_: Exception) { }
        }
    }

    /** Saves name, colour, bio and (optionally) a new profile photo. [removeAv] clears the photo. */
    fun saveProfile(newNick: String, newColor: String, bio: String, avUri: Uri?, removeAv: Boolean) {
        val n = newNick.trim().replace(Regex("\\s+"), " ").take(20)
        if (n.isEmpty()) return
        viewModelScope.launch {
            var av: String? = null
            if (avUri != null) {
                av = withContext(Dispatchers.IO) { shrinkAvatar(avUri) }
                if (av == null) { notice = Notice(R.string.chat_bad_photo); return@launch }
            } else if (removeAv) av = ""
            nick = n; color = newColor
            sp.edit().putString("zc_nick", n).putString("zc_color", newColor).apply()
            val o = JSONObject().put("t", "profile").put("nick", n).put("color", newColor).put("bio", bio.trim().take(120))
            if (av != null) o.put("av", av)
            if (!send(o) && wantOn) connect()
        }
    }

    /** Square-crops the picked photo and compresses it until it fits the server's profile-photo limit. */
    private fun shrinkAvatar(uri: Uri): String? {
        val cr = getApplication<Application>().contentResolver
        try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var sample = 1
            while (minOf(bounds.outWidth, bounds.outHeight) / sample > 600) sample *= 2
            val src = cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) } ?: return null
            val side = minOf(src.width, src.height)
            val square = Bitmap.createBitmap(src, (src.width - side) / 2, (src.height - side) / 2, side, side)
            for ((px, q) in listOf(160 to 75, 128 to 70, 112 to 62, 96 to 55, 80 to 50, 64 to 45)) {
                val scaled = Bitmap.createScaledBitmap(square, px, px, true)
                val flat = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
                val c = android.graphics.Canvas(flat); c.drawColor(android.graphics.Color.WHITE); c.drawBitmap(scaled, 0f, 0f, null)
                val bos = ByteArrayOutputStream()
                flat.compress(Bitmap.CompressFormat.JPEG, q, bos)
                val out = "data:image/jpeg;base64," + Base64.encodeToString(bos.toByteArray(), Base64.NO_WRAP)
                if (out.length <= 13_500) return out
            }
        } catch (_: Exception) { }
        return null
    }

    private fun putImage(id: Long, bmp: ImageBitmap) {
        images[id] = bmp
        imgOrder.remove(id); imgOrder.addLast(id)
        while (imgOrder.size > MAX_IMG_CACHE) {
            val old = imgOrder.removeFirst()
            images.remove(old); askedImgs.remove(old)
        }
    }

    private fun decodeImage(id: Long, dataUrl: String) {
        if (dataUrl.isEmpty()) return
        if (dataUrl.startsWith("data:audio")) { saveVoice(id, dataUrl); return }
        if (dataUrl.startsWith("data:image/gif")) {
            try { gifs[id] = Base64.decode(dataUrl.substringAfter("base64,"), Base64.DEFAULT) } catch (_: Exception) { }
        }
        viewModelScope.launch(Dispatchers.Default) {
            try {
                val bytes = Base64.decode(dataUrl.substringAfter("base64,"), Base64.DEFAULT)
                val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@launch
                withContext(Dispatchers.Main) { putImage(id, bmp.asImageBitmap()) }
            } catch (_: Exception) { }
        }
    }

    override fun onCleared() { if (recording) finishRecording(false); stopPlayback(); wantOn = false; client.close() }
}
