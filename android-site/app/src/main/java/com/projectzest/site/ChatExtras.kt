package com.projectzest.site

import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import org.json.JSONObject
import java.text.DateFormat
import java.util.Date

// ============================================================================ data

data class PPost(val id: Long, val ts: Long, val img: String, val cap: String, val arch: Boolean, val likes: Int, val liked: Boolean)

data class PPage(
    val uid: String, val nick: String, val color: String, val bio: String, val joined: Long, val count: Int, val admin: Boolean,
    val na: Boolean, val uname: String, val phone: String, val bday: String, val online: Boolean, val seen: Long, val hs: Boolean,
    val posts: List<PPost>, val sp: Boolean = false, val sb: Boolean = false, val hideSeen: Boolean = false,
)

data class ReportRow(val mid: Long, val count: Int, val ts: Long, val nick: String, val text: String)
data class PendRow(val id: Long, val kind: String, val nick: String, val text: String, val media: String, val voice: Boolean)
data class LogRow(val ts: Long, val act: String, val target: String, val info: String)
data class TopRow(val nick: String, val n: Int)
data class SolRow(val id: Long, val ts: Long, val q: String, val a: String, val nick: String)

internal fun parsePage(d: JSONObject): PPage {
    val p = d.optJSONObject("p") ?: JSONObject()
    val info = d.optJSONObject("info") ?: JSONObject()
    val posts = ArrayList<PPost>()
    d.optJSONArray("posts")?.let { a ->
        for (i in 0 until a.length()) a.optJSONObject(i)?.let {
            posts += PPost(it.optLong("id"), it.optLong("ts"), it.optString("img"), it.optString("cap"), it.optBoolean("arch"), it.optInt("likes"), it.optBoolean("liked"))
        }
    }
    return PPage(
        uid = d.optString("uid"), nick = p.optString("nick"), color = p.optString("color").ifEmpty { "#5b8cff" }, bio = p.optString("bio"),
        joined = p.optLong("joined"), count = p.optInt("count"), admin = p.optBoolean("admin"), na = d.optBoolean("na"),
        uname = info.optString("uname"), phone = info.optString("phone"), bday = info.optString("bday"),
        online = d.optBoolean("online"), seen = d.optLong("seen"), hs = d.optBoolean("hs"), posts = posts,
        sp = info.optBoolean("sp"), sb = info.optBoolean("sb"), hideSeen = info.optBoolean("hs"),
    )
}

internal fun decodeDataImage(url: String): ImageBitmap? = try {
    val b = Base64.decode(url.substringAfter("base64,"), Base64.DEFAULT)
    BitmapFactory.decodeByteArray(b, 0, b.size)?.asImageBitmap()
} catch (_: Exception) { null }

private fun dmy(ts: Long): String = DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(ts))
private fun dmyHm(ts: Long): String = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(ts))

private fun nickOf(vm: ChatViewModel, uid: String): String =
    vm.members.firstOrNull { it.uid == uid }?.nick ?: vm.messages.lastOrNull { it.uid == uid }?.nick ?: uid.take(6)

// ============================================================================ profile page + posts + likes + block

@Composable
fun ProfilePageDialog(vm: ChatViewModel, uid: String, onEditProfile: () -> Unit, onClose: () -> Unit) {
    var timedOut by remember(uid) { mutableStateOf(false) }
    LaunchedEffect(uid) { vm.openPage(uid); kotlinx.coroutines.delay(7000); timedOut = true }
    DisposableEffect(uid) { onDispose { vm.closePage() } }

    val pg = vm.page?.takeIf { it.uid == uid }
    val mine = uid == vm.myPid
    val staffDel = vm.rank == "owner" || vm.rank == "admin"
    var viewPost by remember { mutableStateOf<Long?>(null) }
    var addUri by remember { mutableStateOf<Uri?>(null) }
    var delId by remember { mutableStateOf<Long?>(null) }
    var unameDlg by remember { mutableStateOf(false) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { if (it != null) addUri = it }
    val primary = MaterialTheme.colorScheme.primary

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().statusBarsPadding()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.close)) }
                    Text(stringResource(R.string.chat_page_title), fontWeight = FontWeight.Bold, fontSize = 18.sp)
                }
                when {
                    pg == null -> Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                        if (timedOut) Muted(stringResource(R.string.chat_page_na)) else CircularProgressIndicator()
                    }
                    pg.na -> Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) { Muted(stringResource(R.string.chat_page_na)) }
                    else -> Column(
                        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val col = parseColor(pg.color, primary)
                        ChatAvatar(vm.avatars[uid], pg.nick, col, 96)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(pg.nick, fontWeight = FontWeight.Bold, fontSize = 22.sp, color = col)
                            if (pg.admin) { Spacer(Modifier.width(8.dp)); Pill("ADMIN") }
                        }
                        if (pg.uname.isNotBlank()) Muted("@" + pg.uname)
                        if (mine) TextButton(onClick = { unameDlg = true }) { Text(stringResource(if (pg.uname.isBlank()) R.string.chat_uname_set else R.string.chat_uname_change)) }
                        if (pg.online) Text("🟢 " + stringResource(R.string.chat_page_online), fontSize = 13.sp, color = Color(0xFF22C55E))
                        else if (!pg.hs && pg.seen > 0) Muted(stringResource(R.string.chat_page_seen, dmyHm(pg.seen)))
                        if (pg.bio.isNotBlank()) Text(pg.bio) else Muted(stringResource(R.string.chat_no_bio))
                        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            if (pg.joined > 0) Muted(stringResource(R.string.chat_page_joined, dmy(pg.joined)))
                            if (pg.count > 0) Muted(stringResource(R.string.chat_msgs_n, pg.count))
                        }
                        if (pg.phone.isNotBlank()) Muted(stringResource(R.string.chat_page_phone, pg.phone))
                        if (pg.bday.isNotBlank()) Muted(stringResource(R.string.chat_page_bday, pg.bday))

                        if (mine) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = onEditProfile) { Text(stringResource(R.string.chat_page_edit)) }
                                Button(onClick = { pick.launch("image/*") }, enabled = pg.posts.size < 9) {
                                    Icon(Icons.Filled.AddPhotoAlternate, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
                                    Text(stringResource(R.string.chat_post_add))
                                }
                            }
                        } else {
                            val isBlocked = vm.blocked.contains(uid)
                            OutlinedButton(onClick = { vm.block(uid, !isBlocked) }) {
                                Text(stringResource(if (isBlocked) R.string.chat_unblock else R.string.chat_block), color = if (isBlocked) primary else MaterialTheme.colorScheme.error)
                            }
                            if (!isBlocked) Muted(stringResource(R.string.chat_block_hint))
                        }

                        HorizontalDivider(Modifier.padding(vertical = 4.dp))
                        if (pg.posts.isEmpty()) Muted(stringResource(R.string.chat_posts_none))
                        pg.posts.chunked(3).forEach { row ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                row.forEach { p ->
                                    val bmp = vm.postImages[p.id]
                                    Box(
                                        Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(8.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant).clickable { viewPost = p.id },
                                    ) {
                                        if (bmp != null) Image(bmp, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                                        Surface(Modifier.align(Alignment.BottomStart).padding(4.dp), shape = RoundedCornerShape(50), color = Color.Black.copy(alpha = 0.55f)) {
                                            Text("❤ ${p.likes}", Modifier.padding(horizontal = 6.dp, vertical = 1.dp), fontSize = 11.sp, color = Color.White)
                                        }
                                        if (p.arch) Text("📦", Modifier.align(Alignment.TopEnd).padding(4.dp))
                                    }
                                }
                                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }

                        if (mine && vm.blocked.isNotEmpty()) {
                            HorizontalDivider(Modifier.padding(vertical = 4.dp))
                            Text(stringResource(R.string.chat_blocked_list), fontWeight = FontWeight.SemiBold, modifier = Modifier.align(Alignment.Start))
                            vm.blocked.toList().forEach { b ->
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Text(nickOf(vm, b), Modifier.weight(1f))
                                    TextButton(onClick = { vm.block(b, false) }) { Text(stringResource(R.string.chat_unblock)) }
                                }
                            }
                        }
                        Spacer(Modifier.height(24.dp))
                    }
                }
            }
        }
    }

    // one post, big: like, archive, delete
    val vp = viewPost?.let { id -> pg?.posts?.firstOrNull { it.id == id } }
    if (vp != null) Dialog(onDismissRequest = { viewPost = null }) {
        Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                vm.postImages[vp.id]?.let { Image(it, null, Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Fit) }
                if (vp.cap.isNotBlank()) Text(vp.cap)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { vm.likePost(vp.id) }) { Text((if (vp.liked) "❤️ " else "🤍 ") + vp.likes) }
                    Spacer(Modifier.weight(1f))
                    Muted(dmyHm(vp.ts))
                }
                if (mine) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = { vm.archivePost(vp.id, !vp.arch) }) { Text(stringResource(if (vp.arch) R.string.chat_post_unarchive else R.string.chat_post_archive)) }
                    OutlinedButton(onClick = { delId = vp.id }) { Text(stringResource(R.string.chat_post_delete), color = MaterialTheme.colorScheme.error) }
                } else if (staffDel) OutlinedButton(onClick = { delId = vp.id }) { Text(stringResource(R.string.chat_post_delete), color = MaterialTheme.colorScheme.error) }
            }
        }
    }

    delId?.let { id ->
        AlertDialog(
            onDismissRequest = { delId = null },
            text = { Text(stringResource(R.string.chat_post_delete_confirm)) },
            confirmButton = { TextButton(onClick = { vm.deletePost(id); delId = null; viewPost = null }) { Text(stringResource(R.string.chat_post_delete), color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { delId = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }

    if (unameDlg && pg != null) {
        var u by remember { mutableStateOf(pg.uname) }
        AlertDialog(
            onDismissRequest = { unameDlg = false },
            title = { Text(stringResource(R.string.chat_uname_change)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(u, { u = it.filter { c -> c.isLetterOrDigit() && c.code < 128 || c == '_' }.take(20) }, Modifier.fillMaxWidth(), singleLine = true, prefix = { Text("@") })
                    Muted(stringResource(R.string.chat_uname_hint))
                }
            },
            confirmButton = { TextButton(onClick = { vm.saveUsername(u, pg); unameDlg = false }, enabled = u.length >= 3) { Text(stringResource(R.string.save)) } },
            dismissButton = { TextButton(onClick = { unameDlg = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }

    addUri?.let { uri ->
        var cap by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { addUri = null },
            title = { Text(stringResource(R.string.chat_post_add)) },
            text = { OutlinedTextField(cap, { cap = it.take(150) }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.chat_post_caption)) }) },
            confirmButton = { TextButton(onClick = { vm.addPost(uri, cap); addUri = null }) { Text(stringResource(R.string.chat_post_publish)) } },
            dismissButton = { TextButton(onClick = { addUri = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

// ============================================================================ top solvers, top members, approved solutions

@Composable
fun TopDialog(vm: ChatViewModel, onClose: () -> Unit) {
    var tab by remember { mutableStateOf(0) }
    LaunchedEffect(tab) { if (tab == 2) vm.loadSols() else vm.loadTop() }
    val medals = listOf("🥇", "🥈", "🥉")
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("🏆 " + stringResource(R.string.chat_top)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(R.string.chat_top_solvers, R.string.chat_top_members, R.string.chat_top_solutions).forEachIndexed { i, r ->
                        FilterChip(selected = tab == i, onClick = { tab = i }, label = { Text(stringResource(r)) })
                    }
                }
                Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    when (tab) {
                        0, 1 -> {
                            val list = if (tab == 0) vm.topWeek else vm.topAll
                            if (list.isEmpty()) Muted(stringResource(R.string.chat_top_none))
                            list.forEachIndexed { i, r ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text((medals.getOrNull(i) ?: "${i + 1}.") + " " + r.nick, Modifier.weight(1f))
                                    Muted(stringResource(if (tab == 0) R.string.chat_top_solves_n else R.string.chat_msgs_n, r.n))
                                }
                            }
                        }
                        else -> {
                            if (vm.sols.isEmpty()) Muted(stringResource(R.string.chat_top_none))
                            vm.sols.forEach { s ->
                                Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                                    Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        if (s.q.isNotBlank()) {
                                            Text(stringResource(R.string.chat_sol_question), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                            Text(s.q, fontSize = 13.sp)
                                        }
                                        Text(stringResource(R.string.chat_sol_answer) + " · " + s.nick, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF22C55E))
                                        Text(s.a, fontSize = 13.sp)
                                        if (vm.rank != "member") TextButton(onClick = { vm.delSolution(s.id) }, modifier = Modifier.align(Alignment.End)) {
                                            Text(stringResource(R.string.chat_mod_delete), color = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.close)) } },
    )
}

// ============================================================================ moderator panel: reports, waiting items, action log

@Composable
fun ModPanelDialog(vm: ChatViewModel, onClose: () -> Unit) {
    val tabs = buildList { if (vm.can("reports")) add("reports"); add("pend"); if (vm.rank == "owner" || vm.rank == "admin") add("log") }
    var tab by remember { mutableStateOf(tabs.first()) }
    LaunchedEffect(tab) { when (tab) { "reports" -> vm.loadReports(); "pend" -> vm.loadPend(); else -> vm.loadModLog() } }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("🛡 " + stringResource(R.string.chat_panel)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    tabs.forEach { t ->
                        val label = when (t) {
                            "reports" -> stringResource(R.string.chat_panel_reports) + if (vm.reportN > 0) " (${vm.reportN})" else ""
                            "pend" -> stringResource(R.string.chat_panel_pending) + if (vm.pendN > 0) " (${vm.pendN})" else ""
                            else -> stringResource(R.string.chat_panel_log)
                        }
                        FilterChip(selected = tab == t, onClick = { tab = t }, label = { Text(label) })
                    }
                }
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    when (tab) {
                        "reports" -> {
                            if (vm.reports.isEmpty()) Muted(stringResource(R.string.chat_panel_none))
                            vm.reports.forEach { r ->
                                Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                                    Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(r.nick, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                            Pill(stringResource(R.string.chat_report_times, r.count))
                                        }
                                        Text(r.text, fontSize = 13.sp, maxLines = 4, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                                        Muted(dmyHm(r.ts))
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            OutlinedButton(onClick = { vm.dismissReport(r.mid) }) { Text(stringResource(R.string.chat_report_dismiss)) }
                                            if (vm.can("del")) OutlinedButton(onClick = { vm.deleteAny(r.mid); vm.dismissReport(r.mid) }) {
                                                Text(stringResource(R.string.chat_mod_delete), color = MaterialTheme.colorScheme.error)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        "pend" -> {
                            if (vm.rank == "owner" || vm.rank == "admin") Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(stringResource(R.string.chat_approve_toggle), Modifier.weight(1f), fontSize = 14.sp)
                                Switch(vm.approveOn, { vm.toggleApprove() })
                            }
                            if (vm.pendItems.isEmpty()) Muted(stringResource(R.string.chat_panel_none))
                            vm.pendItems.forEach { p ->
                                Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                                    Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(p.nick, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                            if (p.kind == "post") Pill(stringResource(R.string.chat_pend_post))
                                        }
                                        if (p.text.isNotBlank()) Text(p.text, fontSize = 13.sp)
                                        if (p.voice) Text(stringResource(R.string.chat_pend_voice), fontSize = 13.sp)
                                        else if (p.media.startsWith("data:image")) {
                                            val bmp = remember(p.id) { decodeDataImage(p.media) }
                                            if (bmp != null) Image(bmp, null, Modifier.fillMaxWidth().heightIn(max = 220.dp).clip(RoundedCornerShape(8.dp)), contentScale = ContentScale.Fit)
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Button(onClick = { vm.decidePend(p.id, true) }) { Text(stringResource(R.string.chat_pend_ok)) }
                                            OutlinedButton(onClick = { vm.decidePend(p.id, false) }) { Text(stringResource(R.string.chat_pend_no), color = MaterialTheme.colorScheme.error) }
                                        }
                                    }
                                }
                            }
                        }
                        else -> {
                            if (vm.modLog.isEmpty()) Muted(stringResource(R.string.chat_panel_none))
                            vm.modLog.forEach { l ->
                                val who = if (l.target.length >= 8) nickOf(vm, l.target) else l.target
                                Column {
                                    Text(l.act + if (who.isNotBlank()) " · $who" else "", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                    Muted((if (l.info.isNotBlank()) l.info + " · " else "") + dmyHm(l.ts))
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.close)) } },
    )
}

// ============================================================================ moderation straight from the member list

/** Mute / kick / ban / rank for a member, without needing one of their messages. The server checks every action again. */
@Composable
fun MemberActionsDialog(vm: ChatViewModel, uid: String, nick: String, onClose: () -> Unit) {
    val target = vm.members.firstOrNull { it.uid == uid }
    val rank = target?.rank ?: vm.messages.lastOrNull { it.uid == uid }?.rank ?: "member"
    val lower = uid != vm.myPid && rank != "owner" && (rank != "admin" || vm.isOwner)
    var step by remember { mutableStateOf("") }   // "" | mute | kick | ban | rank
    var purge by remember { mutableStateOf(true) }

    when (step) {
        "mute", "kick" -> {
            val kick = step == "kick"
            AlertDialog(
                onDismissRequest = onClose,
                title = { Text(stringResource(if (kick) R.string.chat_mod_kick else R.string.chat_mod_mute) + " · " + nick) },
                text = {
                    Column {
                        if (kick) Row(Modifier.fillMaxWidth().clickable { purge = !purge }, verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(purge, { purge = it }); Text(stringResource(R.string.chat_mod_purge))
                        }
                        Muted(stringResource(R.string.chat_mod_duration))
                    }
                },
                confirmButton = {
                    Row {
                        listOf(10 to "10m", 60 to "1h", 1440 to "1d").forEach { (mins, l) ->
                            TextButton(onClick = { if (kick) vm.kick(uid, mins, purge) else vm.mute(uid, mins); onClose() }) { Text(l) }
                        }
                    }
                },
                dismissButton = { TextButton(onClick = { step = "" }) { Text(stringResource(R.string.cancel)) } },
            )
        }
        "ban" -> AlertDialog(
            onDismissRequest = onClose,
            text = { Text(stringResource(R.string.chat_mod_ban_confirm, nick)) },
            confirmButton = { TextButton(onClick = { vm.ban(uid); onClose() }) { Text(stringResource(R.string.chat_mod_ban), color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { step = "" }) { Text(stringResource(R.string.cancel)) } },
        )
        "rank" -> AlertDialog(
            onDismissRequest = onClose,
            title = { Text(stringResource(R.string.chat_mod_rank) + " · " + nick) },
            text = {
                Column {
                    RANKS.forEach { r ->
                        TextButton(onClick = { vm.setRank(uid, r); onClose() }) { Text(rankLabel(r) + if (rank == r) "  ✓" else "") }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { step = "" }) { Text(stringResource(R.string.close)) } },
        )
        else -> AlertDialog(
            onDismissRequest = onClose,
            title = { Text("🛡 " + nick) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (vm.can("mute") && lower) TextButton(onClick = { step = "mute" }) { Text(stringResource(R.string.chat_mod_mute)) }
                    if (vm.can("kick") && lower) TextButton(onClick = { step = "kick" }) { Text(stringResource(R.string.chat_mod_kick)) }
                    if (vm.can("ban") && lower) TextButton(onClick = { step = "ban" }) { Text(stringResource(R.string.chat_mod_ban), color = MaterialTheme.colorScheme.error) }
                    if (vm.isOwner && uid != vm.myPid && rank != "owner") TextButton(onClick = { step = "rank" }) { Text(stringResource(R.string.chat_mod_rank)) }
                }
            },
            confirmButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.close)) } },
        )
    }
}

/** True when the signed-in staff member has at least one action for this member. */
fun canModerate(vm: ChatViewModel, uid: String): Boolean {
    if (vm.rank == "member" || uid == vm.myPid) return false
    val rank = vm.members.firstOrNull { it.uid == uid }?.rank ?: vm.messages.lastOrNull { it.uid == uid }?.rank ?: "member"
    if (rank == "owner") return false
    val lower = rank != "admin" || vm.isOwner
    return (lower && (vm.can("mute") || vm.can("kick") || vm.can("ban"))) || vm.isOwner
}
