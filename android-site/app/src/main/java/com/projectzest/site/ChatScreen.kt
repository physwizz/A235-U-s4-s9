package com.projectzest.site

import android.content.Context
import android.media.RingtoneManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.animation.core.Animatable
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.platform.LocalUriHandler
import android.content.Intent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import kotlin.math.roundToInt
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

internal fun parseColor(s: String, fallback: Color): Color =
    try { Color(android.graphics.Color.parseColor(s)) } catch (_: Exception) { fallback }

internal fun hhmm(ts: Long): String = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(ts))

private fun sameDay(a: Long, b: Long): Boolean {
    val x = Calendar.getInstance().apply { timeInMillis = a }
    val y = Calendar.getInstance().apply { timeInMillis = b }
    return x.get(Calendar.YEAR) == y.get(Calendar.YEAR) && x.get(Calendar.DAY_OF_YEAR) == y.get(Calendar.DAY_OF_YEAR)
}

private fun beep(ctx: Context) {
    try { RingtoneManager.getRingtone(ctx, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION))?.play() } catch (_: Exception) { }
}

// ============================================================================ entry
@Composable
fun ChatScreen(settings: Settings) {
    val vm: ChatViewModel = viewModel()
    val ctx = LocalContext.current
    val snack = remember { SnackbarHostState() }

    // notices (errors, "reported", ...) resolved here so they follow the chosen language
    val notice = vm.notice
    val scope = rememberCoroutineScope()
    LaunchedEffect(notice) {
        if (notice != null) {
            val base = ctx.getString(notice.resId)
            val text = if (notice.extra.isNotEmpty() && notice.extra.all { it.isDigit() } && notice.extra != "0") base + " " + hhmm(notice.extra.toLong()) else base
            vm.notice = null
            scope.launch { snack.showSnackbar(text) }
        }
    }
    LaunchedEffect(vm.incoming) { if (vm.incoming > 0 && settings.chatSound) beep(ctx) }

    Box(Modifier.fillMaxSize()) {
        when {
            !vm.rulesOk -> RulesStep(vm)
            vm.nick.isEmpty() -> NameStep(vm)
            else -> ChatRoom(vm)
        }
        SnackbarHost(snack, Modifier.align(Alignment.BottomCenter).padding(bottom = 80.dp))
    }
}

// ============================================================================ rules + name
@Composable
private fun RulesStep(vm: ChatViewModel) {
    Page {
        Kicker(stringResource(R.string.nav_chat))
        Title(stringResource(R.string.chat_rules))
        ZCard {
            listOf(R.string.chat_r1, R.string.chat_r2, R.string.chat_r3, R.string.chat_r4, R.string.chat_r5).forEachIndexed { i, r ->
                Row {
                    Text("${i + 1}.  ", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    Text(stringResource(r))
                }
            }
        }
        Button(onClick = { vm.acceptRules() }, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.chat_agree)) }
    }
}

@Composable
private fun NameStep(vm: ChatViewModel) {
    var login by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    var pass by rememberSaveable { mutableStateOf("") }
    var showPass by remember { mutableStateOf(false) }
    var color by rememberSaveable { mutableStateOf(vm.color) }
    Page {
        Title(stringResource(if (login) R.string.chat_login_title else R.string.chat_pick))
        Muted(stringResource(if (login) R.string.chat_login_sub else R.string.chat_pick_sub))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ZChip(selected = !login, onClick = { login = false }, label = { Text(stringResource(R.string.chat_new_here)) })
            ZChip(selected = login, onClick = { login = true }, label = { Text(stringResource(R.string.chat_have_account)) })
        }
        OutlinedTextField(
            value = name, onValueChange = { name = it.take(20) },
            label = { Text(stringResource(R.string.chat_name)) },
            singleLine = true, modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
        )
        if (login) {
            OutlinedTextField(
                value = pass, onValueChange = { pass = it.take(64) },
                label = { Text(stringResource(R.string.chat_password)) },
                singleLine = true, modifier = Modifier.fillMaxWidth(),
                visualTransformation = if (showPass) androidx.compose.ui.text.input.VisualTransformation.None else androidx.compose.ui.text.input.PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Password),
                trailingIcon = { IconButton(onClick = { showPass = !showPass }) { Icon(if (showPass) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, stringResource(R.string.a11y_pass)) } },
            )
            Button(onClick = { vm.login(name, pass) }, shape = RoundedCornerShape(16.dp), enabled = name.isNotBlank() && pass.isNotEmpty() && !vm.loginBusy, modifier = Modifier.fillMaxWidth()) {
                if (vm.loginBusy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp) else Text(stringResource(R.string.chat_login))
            }
        } else {
            ColorRow(color) { color = it }
            Button(onClick = { vm.setIdentity(name, color) }, shape = RoundedCornerShape(16.dp), enabled = name.isNotBlank(), modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.chat_join))
            }
        }
    }
}

@Composable
private fun ColorRow(selected: String, onPick: (String) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.horizontalScrollCompat()) {
        CHAT_COLORS.forEach { c ->
            val col = parseColor(c, MaterialTheme.colorScheme.primary)
            Box(Modifier.size(ZDim.Touch).clip(CircleShape).clickable { onPick(c) }.a11yButton(c), contentAlignment = Alignment.Center) {
                Box(
                    Modifier.size(34.dp).clip(CircleShape).background(col)
                        .border(if (c == selected) 3.dp else 0.dp, MaterialTheme.colorScheme.onSurface, CircleShape),
                )
            }
        }
    }
}

@Composable
private fun Modifier.horizontalScrollCompat(): Modifier = this.horizontalScroll(rememberScrollState())

// ============================================================================ room
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChatRoom(vm: ChatViewModel) {
    val ctx = LocalContext.current
    // connected only while the app is visible: no socket (and no battery use) in the background
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(owner) {
        vm.start()
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            if (e == androidx.lifecycle.Lifecycle.Event.ON_STOP) vm.stop()
            else if (e == androidx.lifecycle.Lifecycle.Event.ON_START) vm.start()
        }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs); vm.stop() }
    }

    var replyTo by remember { mutableStateOf<ChatMsg?>(null) }
    var editing by remember { mutableStateOf<ChatMsg?>(null) }
    var input by rememberSaveable { mutableStateOf(vm.draft) }
    var showSearch by remember { mutableStateOf(false) }
    var showUsers by remember { mutableStateOf(false) }
    var showProfile by remember { mutableStateOf(false) }
    var zoom by remember { mutableStateOf<Long?>(null) }
    var card by remember { mutableStateOf<String?>(null) }
    var showTools by remember { mutableStateOf(false) }
    var pageUid by remember { mutableStateOf<String?>(null) }
    var showPanel by remember { mutableStateOf(false) }
    var showTop by remember { mutableStateOf(false) }

    val listState = rememberLazyListState()
    val msgs = vm.messages
    var nearBottom by remember { mutableStateOf(true) }
    var didInitial by remember { mutableStateOf(false) }

    LaunchedEffect(listState) {
        snapshotFlow {
            val li = listState.layoutInfo
            (li.visibleItemsInfo.lastOrNull()?.index ?: 0) >= li.totalItemsCount - 3
        }.collect { nearBottom = it }
    }
    LaunchedEffect(msgs.size) {
        if (msgs.isEmpty()) { didInitial = false; return@LaunchedEffect }
        val mine = msgs.last().uid == vm.myPid
        if (!didInitial) { listState.scrollToItem(msgs.size); didInitial = true }
        else if (nearBottom || mine) listState.animateScrollToItem(msgs.size)
    }

    // "seen": tell the room the newest message on screen (the server throttles it, so wait a moment first)
    LaunchedEffect(msgs.lastOrNull()?.id, nearBottom, vm.status) {
        val last = msgs.lastOrNull()
        if (last != null && nearBottom && vm.status == ChatStatus.Online) { kotlinx.coroutines.delay(1700); vm.markSeen(last.id) }
    }

    // threads: how many loaded messages reply to each message
    var thread by remember { mutableStateOf<Long?>(null) }
    val replyCounts by remember { derivedStateOf { msgs.groupingBy { it.reply?.id ?: 0L }.eachCount() } }

    // voice messages: the microphone permission is asked the first time
    val micPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) vm.startRecording(replyTo?.id).also { replyTo = null } else vm.notice = Notice(R.string.chat_mic_denied)
    }
    val startRec: () -> Unit = {
        if (androidx.core.content.ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED) {
            vm.startRecording(replyTo?.id); replyTo = null
        } else micPerm.launch(android.Manifest.permission.RECORD_AUDIO)
    }

    // the draft is kept (debounced) while typing a new message; editing an old one never overwrites it
    LaunchedEffect(input, editing) {
        if (editing == null) { kotlinx.coroutines.delay(400); vm.saveDraft(input) }
    }

    // saving a photo: Android 9 and older need the storage permission first
    var pendingSave by remember { mutableStateOf<Long?>(null) }
    val storagePerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        val id = pendingSave; pendingSave = null
        if (id != null) { if (ok) vm.saveImage(id) else vm.notice = Notice(R.string.chat_save_fail) }
    }
    val savePhoto: (Long) -> Unit = { id ->
        if (android.os.Build.VERSION.SDK_INT < 29 &&
            androidx.core.content.ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.WRITE_EXTERNAL_STORAGE) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) { pendingSave = id; storagePerm.launch(android.Manifest.permission.WRITE_EXTERNAL_STORAGE) }
        else vm.saveImage(id)
    }

    val canSend = vm.status == ChatStatus.Online && vm.lockUntil <= System.currentTimeMillis()
    val photo = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) { vm.sendPhoto(uri, "", replyTo?.id); replyTo = null }
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        // ---- status row
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            val on = vm.status == ChatStatus.Online
            Box(Modifier.size(9.dp).clip(CircleShape).background(if (on) Color(0xFF22C55E) else MaterialTheme.colorScheme.outline))
            Spacer(Modifier.width(8.dp))
            val label = when (vm.status) {
                ChatStatus.Online -> stringResource(R.string.chat_online_n, vm.online)
                ChatStatus.Connecting -> stringResource(R.string.chat_connecting)
                ChatStatus.Reconnecting -> stringResource(R.string.chat_reconnecting)
                ChatStatus.Banned -> stringResource(R.string.chat_banned)
                ChatStatus.Kicked -> stringResource(R.string.chat_kicked)
                else -> stringResource(R.string.chat_offline)
            }
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (vm.status == ChatStatus.Offline || vm.status == ChatStatus.Idle) TextButton(onClick = { vm.retryNow() }) { Text(stringResource(R.string.try_again)) }
            IconButton(onClick = { vm.clearSearch(); showSearch = true }) { Icon(Icons.Filled.Search, stringResource(R.string.chat_search)) }
            IconButton(onClick = { vm.loadMembers("", false); showUsers = true }) { Icon(Icons.Filled.Group, stringResource(R.string.chat_whos_online)) }
            if (vm.rank != "member") IconButton(onClick = { showTools = true }) {
                BadgedBox(badge = { val n = vm.reportN + vm.pendN; if (n > 0) Badge { Text(if (n > 99) "99+" else n.toString()) } }) {
                    Icon(Icons.Filled.Shield, stringResource(R.string.chat_tools))
                }
            }
            IconButton(onClick = { showProfile = true }) { Icon(Icons.Filled.AccountCircle, stringResource(R.string.chat_my_profile)) }
        }

        // ---- nudge: no password yet, so this identity is lost if the app is reinstalled
        var nudgeHidden by rememberSaveable { mutableStateOf(false) }
        if (vm.status == ChatStatus.Online && !vm.hasPass && !nudgeHidden) {
            Surface(color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.16f), modifier = Modifier.fillMaxWidth().clickable { showProfile = true }) {
                Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Lock, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.chat_nudge), Modifier.weight(1f), fontSize = 12.sp)
                    IconButton(onClick = { nudgeHidden = true }) { Icon(Icons.Filled.Close, stringResource(R.string.close), Modifier.size(16.dp)) }
                }
            }
        }

        // ---- pinned message
        vm.pinned?.let { p ->
            Surface(color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f), modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.PushPin, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.chat_pinned), fontSize = 11.sp, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                        Text(p.text, maxLines = 2, overflow = TextOverflow.Ellipsis, fontSize = 13.sp)
                    }
                }
            }
        }

        // ---- messages
        Box(Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(
                state = listState, modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                item(key = "older") {
                    if (vm.hasMore) {
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            if (vm.loadingOlder) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                            else TextButton(onClick = { vm.loadOlder() }) { Text(stringResource(R.string.show_more)) }
                        }
                    } else Spacer(Modifier.height(1.dp))
                }
                itemsIndexed(msgs, key = { _, m -> m.id }) { i, m ->
                    val prev = msgs.getOrNull(i - 1)
                    if (prev == null || !sameDay(prev.ts, m.ts)) DayHeader(m.ts)
                    val mine = m.uid == vm.myPid
                    MessageBubble(
                        m = m, mine = mine, showName = !mine && (prev == null || prev.uid != m.uid || !sameDay(prev.ts, m.ts)),
                        showAvatar = prev == null || prev.uid != m.uid || !sameDay(prev.ts, m.ts),
                        vm = vm,
                        onReply = { replyTo = m; editing = null },
                        onEdit = { editing = m; replyTo = null; input = m.text },
                        onZoom = { zoom = m.id },
                        onSave = savePhoto,
                        replies = replyCounts[m.id] ?: 0,
                        onThread = { thread = m.id },
                        onProfile = { vm.who(m.uid); card = m.uid },
                    )
                }
            }
            JumpButton(visible = !nearBottom, listState = listState, count = msgs.size, modifier = Modifier.align(Alignment.BottomCenter).padding(8.dp))
        }

        // ---- typing
        val names = vm.typers.values.map { it.first }.distinct()
        if (names.isNotEmpty()) {
            Text(
                names.take(3).joinToString(", ") + " " + stringResource(R.string.chat_typing),
                Modifier.padding(horizontal = 14.dp), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // ---- reply / edit banner
        (replyTo ?: editing)?.let { target ->
            Surface(color = MaterialTheme.colorScheme.surfaceVariant) {
                Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (editing != null) stringResource(R.string.chat_editing) else target.nick,
                            fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary,
                        )
                        Text(target.text, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 13.sp)
                    }
                    IconButton(onClick = { if (editing != null) input = ""; replyTo = null; editing = null }) {
                        Icon(Icons.Filled.Close, stringResource(R.string.chat_cancel_reply))
                    }
                }
            }
        }

        // ---- @mention suggestions: typing @ shows who is online
        val mentionRe = remember { Regex("(?:^|\\s)@([^@\\n]{0,20})$") }
        val mentionQ = if (editing == null) mentionRe.find(input)?.groupValues?.get(1) else null
        LaunchedEffect(mentionQ != null) { if (mentionQ != null) vm.askUsers() }
        if (mentionQ != null) {
            val q = mentionQ.trim().lowercase()
            val sugg = vm.users.filter { it.uid != vm.myPid && (q.isEmpty() || it.nick.lowercase().contains(q)) }
                .sortedBy { !it.nick.lowercase().startsWith(q) }.take(8)
            if (sugg.isNotEmpty()) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                sugg.forEach { u ->
                    Surface(
                        onClick = { val at = input.lastIndexOf('@'); if (at >= 0) input = (input.substring(0, at) + "@" + u.nick + " ").take(500) },
                        shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                    ) { Text("@" + u.nick, Modifier.padding(horizontal = 12.dp, vertical = 6.dp), fontSize = 13.sp, color = parseColor(u.color, MaterialTheme.colorScheme.primary)) }
                }
            }
        }

        // ---- input
        if (vm.recording) RecordingBar(vm) else Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.Bottom) {
            IconButton(onClick = { photo.launch("image/*") }, enabled = canSend && editing == null) {
                Icon(Icons.Filled.AddPhotoAlternate, stringResource(R.string.chat_choose_photo))
            }
            OutlinedTextField(
                value = input,
                onValueChange = { input = it.take(500); if (it.isNotEmpty()) vm.typing() },
                modifier = Modifier.weight(1f),
                enabled = canSend,
                placeholder = { Text(stringResource(if (vm.lockUntil > System.currentTimeMillis()) R.string.chat_locked else R.string.chat_message)) },
                maxLines = 4,
                shape = RoundedCornerShape(22.dp),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
            if (input.isBlank() && editing == null) IconButton(onClick = startRec, enabled = canSend) {
                Icon(Icons.Filled.Mic, stringResource(R.string.chat_mic), tint = MaterialTheme.colorScheme.primary)
            } else IconButton(
                onClick = {
                    val e = editing
                    if (e != null) { if (input.trim() != e.text) vm.edit(e.id, input) }
                    else vm.sendText(input, replyTo?.id)
                    input = ""; replyTo = null; editing = null
                },
                enabled = canSend && input.isNotBlank(),
            ) { Icon(Icons.AutoMirrored.Filled.Send, stringResource(R.string.send), tint = MaterialTheme.colorScheme.primary) }
        }
    }

    if (showSearch) SearchDialog(vm) { showSearch = false }
    thread?.let { id -> ThreadDialog(vm, id, canSend) { thread = null } }
    if (showUsers) UsersDialog(vm, onPick = { card = it; showUsers = false }, onTop = { showUsers = false; showTop = true }) { showUsers = false }
    if (showTools) ToolsDialog(vm, onPanel = { showTools = false; showPanel = true }) { showTools = false }
    card?.let { c -> ProfileCard(vm, c, onPage = { card = null; pageUid = c }) { card = null } }
    if (showProfile) ProfileDialog(vm, onPage = { showProfile = false; pageUid = vm.myPid }) { showProfile = false }
    if (showPanel) ModPanelDialog(vm) { showPanel = false }
    if (showTop) TopDialog(vm) { showTop = false }
    pageUid?.let { u -> ProfilePageDialog(vm, u, onEditProfile = { pageUid = null; showProfile = true }) { pageUid = null } }
    zoom?.let { id ->
        val bmp = vm.images[id]
        if (bmp != null) Dialog(onDismissRequest = { zoom = null }) {
            Box {
                Image(bmp, null, Modifier.fillMaxWidth().clickable { zoom = null }, contentScale = ContentScale.Fit)
                FilledTonalIconButton(onClick = { savePhoto(id) }, modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)) {
                    Icon(Icons.Filled.Download, stringResource(R.string.chat_save_photo))
                }
            }
        } else zoom = null
    }
}

/** "Jump to latest" chip that sits above the input when the list is scrolled up. */
@Composable
private fun JumpButton(visible: Boolean, listState: androidx.compose.foundation.lazy.LazyListState, count: Int, modifier: Modifier = Modifier) {
    if (!visible) return
    val scope = rememberCoroutineScope()
    Box(modifier) {
        AssistChip(
            onClick = { scope.launch { listState.animateScrollToItem(count) } },
            label = { Text(stringResource(R.string.chat_jump)) },
            leadingIcon = { Icon(Icons.Filled.KeyboardArrowDown, null, Modifier.size(18.dp)) },
        )
    }
}

@Composable
private fun DayHeader(ts: Long) {
    val now = System.currentTimeMillis()
    val text = when {
        sameDay(ts, now) -> stringResource(R.string.today)
        sameDay(ts, now - 86_400_000L) -> stringResource(R.string.yesterday)
        else -> DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(ts))
    }
    Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
        Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.surfaceVariant) {
            Text(text, Modifier.padding(horizontal = 12.dp, vertical = 3.dp), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

// ============================================================================ message bubble
private val URL_RE = Regex("""https?://[^\s<>"']+""")

private fun linkified(text: String, color: Color) = buildAnnotatedString {
    var last = 0
    for (m in URL_RE.findAll(text)) {
        append(text.substring(last, m.range.first))
        withLink(LinkAnnotation.Url(m.value, TextLinkStyles(SpanStyle(color = color, textDecoration = TextDecoration.Underline)))) { append(m.value) }
        last = m.range.last + 1
    }
    append(text.substring(last))
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
private fun MessageBubble(
    m: ChatMsg, mine: Boolean, showName: Boolean, showAvatar: Boolean, vm: ChatViewModel,
    onReply: () -> Unit, onEdit: () -> Unit, onZoom: () -> Unit, onSave: (Long) -> Unit, replies: Int, onThread: () -> Unit, onProfile: () -> Unit,
) {
    val ctx = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf("") }   // "" | "delete" | "report"
    val primary = MaterialTheme.colorScheme.primary
    val bubble = if (mine) primary.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surfaceVariant
    val editable = mine && System.currentTimeMillis() - m.ts < 120_000L

    if (m.img == 1) LaunchedEffect(m.id) { vm.requestImage(m.id) }

    // swipe the message to the right to reply to it
    val swipe = remember { Animatable(0f) }
    val swipeScope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val dens = LocalDensity.current
    val swipeMax = with(dens) { 90.dp.toPx() }
    val swipeAt = with(dens) { 64.dp.toPx() }
    var buzzed by remember { mutableStateOf(false) }
    Box(
        Modifier.fillMaxWidth().draggable(
            orientation = Orientation.Horizontal,
            state = rememberDraggableState { d ->
                val v = (swipe.value + d).coerceIn(0f, swipeMax)
                swipeScope.launch { swipe.snapTo(v) }
                if (v >= swipeAt && !buzzed) { buzzed = true; haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
                else if (v < swipeAt) buzzed = false
            },
            onDragStopped = {
                if (swipe.value >= swipeAt) onReply()
                buzzed = false
                swipeScope.launch { swipe.animateTo(0f) }
            },
        ),
    ) {
    Icon(
        Icons.AutoMirrored.Filled.Reply, stringResource(R.string.chat_swipe_reply),
        Modifier.align(Alignment.CenterStart).padding(start = 8.dp).size(22.dp).graphicsLayer { alpha = (swipe.value / swipeAt).coerceIn(0f, 1f) },
        tint = primary,
    )
    Row(Modifier.fillMaxWidth().offset { IntOffset(swipe.value.roundToInt(), 0) }, horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start, verticalAlignment = Alignment.Top) {
        if (!mine) {
            if (showName) Box(Modifier.clickable { onProfile() }) { ChatAvatar(vm.avatars[m.uid], m.nick, parseColor(m.color, primary), 32) } else Spacer(Modifier.width(32.dp))
            Spacer(Modifier.width(6.dp))
        }
        Box {
            Surface(
                shape = RoundedCornerShape(16.dp), color = bubble,
                modifier = Modifier.widthIn(max = 320.dp).combinedClickable(
                    onClick = { },
                    onLongClick = { menu = true },
                    onDoubleClick = { vm.react(m.id, "❤️") },
                ),
            ) {
                Column(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    if (showName) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(m.nick, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = parseColor(m.color, primary))
                            val badge = when (m.rank) { "owner" -> "OWNER"; "admin" -> "ADMIN"; "mod" -> "MOD"; else -> if (m.admin) "ADMIN" else null }
                            if (badge != null) { Spacer(Modifier.width(6.dp)); Pill(badge) }
                            else if (m.helper) { Spacer(Modifier.width(6.dp)); Pill("🛡️") }
                        }
                    }
                    m.reply?.let { r ->
                        Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.background.copy(alpha = 0.5f)) {
                            Column(Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
                                Text(r.nick, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = primary)
                                Text(r.text, maxLines = 2, overflow = TextOverflow.Ellipsis, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    if (m.img == 1) {
                        val bmp = vm.images[m.id]
                        if (bmp != null) {
                            val gif = vm.gifs[m.id]
                            if (gif != null && android.os.Build.VERSION.SDK_INT >= 28) GifView(gif, Modifier.heightIn(max = 280.dp).widthIn(max = 260.dp).clip(RoundedCornerShape(10.dp)).clickable { onZoom() })
                            else Image(bmp, null, Modifier.heightIn(max = 280.dp).clip(RoundedCornerShape(10.dp)).clickable { onZoom() }, contentScale = ContentScale.Fit)
                        } else {
                            Box(Modifier.size(120.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp) }
                        }
                    }
                    val hide = m.img != 0 && (m.text == "📷" || m.text == "🎤")
                    if (m.img == 2) VoiceRow(m, vm)
                    if (!hide) Text(linkified(m.text, primary), style = MaterialTheme.typography.bodyMedium)
                    m.lp?.let { LinkCard(it) }
                    vm.translations[m.id]?.let { tr ->
                        Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.background.copy(alpha = 0.5f)) {
                            Text("🌐 " + tr, Modifier.padding(horizontal = 8.dp, vertical = 4.dp), fontSize = 13.sp)
                        }
                    }
                    m.poll?.let { pl ->
                        val total = pl.votes.values.sumOf { it.size }
                        val mineIdx = pl.votes.entries.firstOrNull { vm.myPid in it.value }?.key
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            pl.opts.forEachIndexed { i, o ->
                                val n = pl.votes[i]?.size ?: 0
                                Surface(
                                    onClick = { vm.vote(m.id, i) }, shape = RoundedCornerShape(10.dp),
                                    color = if (mineIdx == i) primary.copy(alpha = 0.35f) else MaterialTheme.colorScheme.background.copy(alpha = 0.5f),
                                ) {
                                    Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text(o, Modifier.weight(1f), fontSize = 13.sp)
                                        Text(if (total > 0) "$n · ${n * 100 / total}%" else "0", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                    if (vm.solved.contains(m.id)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("✅ " + stringResource(R.string.chat_solved), fontSize = 12.sp, color = Color(0xFF22C55E), fontWeight = FontWeight.SemiBold)
                            val rate = vm.solvedRate[m.id]
                            if (mine && rate == null) {
                                Text(stringResource(R.string.chat_solved_ask), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("👍", Modifier.clickable { vm.rateSolved(m.id, true) }.padding(4.dp))
                                Text("👎", Modifier.clickable { vm.rateSolved(m.id, false) }.padding(4.dp))
                            } else if (rate != null) Text(if (rate) "👍" else "👎", fontSize = 12.sp)
                        }
                    }
                    if (replies > 0) {
                        Surface(onClick = onThread, shape = RoundedCornerShape(50), color = primary.copy(alpha = 0.16f)) {
                            Text("💬 " + stringResource(R.string.chat_replies_n, replies), Modifier.padding(horizontal = 8.dp, vertical = 2.dp), fontSize = 12.sp, color = primary)
                        }
                    }
                    if (m.reactions.isNotEmpty()) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            m.reactions.forEach { (e, who) ->
                                val me = who.contains(vm.myPid)
                                Surface(
                                    onClick = { vm.react(m.id, e) },
                                    shape = RoundedCornerShape(50),
                                    color = if (me) primary.copy(alpha = 0.3f) else MaterialTheme.colorScheme.background.copy(alpha = 0.5f),
                                ) { Text("$e ${who.size}", Modifier.padding(horizontal = 8.dp, vertical = 2.dp), fontSize = 12.sp) }
                            }
                        }
                    }
                    Row(Modifier.align(Alignment.End), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (mine) { val n = vm.seenBy(m); if (n > 0) Text("👁 $n", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        if (m.edited) Text(stringResource(R.string.chat_edited), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(hhmm(m.ts), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                Row(Modifier.padding(horizontal = 8.dp)) {
                    CHAT_EMOJI.forEach { e ->
                        TextButton(onClick = { menu = false; vm.react(m.id, e) }, contentPadding = PaddingValues(6.dp), modifier = Modifier.defaultMinSize(minWidth = 1.dp)) { Text(e, fontSize = 20.sp) }
                    }
                }
                DropdownMenuItem(text = { Text(stringResource(R.string.chat_reply)) }, onClick = { menu = false; onReply() })
                if (replies > 0) DropdownMenuItem(text = { Text(stringResource(R.string.chat_thread_open)) }, onClick = { menu = false; onThread() })
                if (m.text.isNotBlank() && m.text != "📷" && m.text != "🎤") DropdownMenuItem(
                    text = { Text(stringResource(R.string.chat_share)) },
                    onClick = {
                        menu = false
                        val send = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, m.nick + ": " + m.text) }
                        ctx.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    },
                )
                if (m.img == 1 && vm.images[m.id] != null) DropdownMenuItem(text = { Text(stringResource(R.string.chat_save_photo)) }, onClick = { menu = false; onSave(m.id) })
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.chat_copy)) },
                    onClick = { menu = false; ctx.copyText("message", m.text) },
                )
                if (m.text.isNotBlank() && m.text != "📷" && m.text != "🎤") {
                    val ar = ctx.resources.configuration.locales[0].language == "ar"
                    DropdownMenuItem(text = { Text(stringResource(R.string.chat_translate)) }, onClick = { menu = false; vm.translate(m.id, if (ar) "ar" else "en") })
                }
                if (editable && m.img == 0) DropdownMenuItem(text = { Text(stringResource(R.string.chat_edit)) }, onClick = { menu = false; onEdit() })
                if (editable) DropdownMenuItem(text = { Text(stringResource(R.string.chat_delete_own)) }, onClick = { menu = false; confirm = "delete" })
                if (!mine) DropdownMenuItem(text = { Text(stringResource(R.string.chat_report)) }, onClick = { menu = false; confirm = "report" })
                if (vm.rank != "member" || mine) DropdownMenuItem(
                    text = { Text(stringResource(if (vm.solved.contains(m.id)) R.string.chat_unsolve else R.string.chat_solve)) },
                    onClick = { menu = false; vm.toggleSolved(m.id) },
                )
                if (vm.rank != "member" && m.reply != null) DropdownMenuItem(text = { Text(stringResource(R.string.chat_sol_save)) }, onClick = { menu = false; vm.addSolution(m.id) })
                val lower = !mine && m.rank != "owner" && (m.rank != "admin" || vm.isOwner)
                if (vm.can("pin")) DropdownMenuItem(text = { Text(stringResource(R.string.chat_mod_pin)) }, onClick = { menu = false; vm.pin(m.id) })
                if (vm.can("del") && !mine && lower) DropdownMenuItem(text = { Text(stringResource(R.string.chat_mod_delete)) }, onClick = { menu = false; vm.deleteAny(m.id) })
                if (vm.can("mute") && lower) DropdownMenuItem(text = { Text(stringResource(R.string.chat_mod_mute)) }, onClick = { menu = false; confirm = "mute" })
                if (vm.can("kick") && lower) DropdownMenuItem(text = { Text(stringResource(R.string.chat_mod_kick)) }, onClick = { menu = false; confirm = "kick" })
                if (vm.can("ban") && lower) DropdownMenuItem(text = { Text(stringResource(R.string.chat_mod_ban)) }, onClick = { menu = false; confirm = "ban" })
                if (vm.isOwner && !mine && m.rank != "owner") DropdownMenuItem(text = { Text(stringResource(R.string.chat_mod_rank)) }, onClick = { menu = false; confirm = "rank" })
            }
        }
        if (mine) {
            Spacer(Modifier.width(6.dp))
            if (showAvatar) Box(Modifier.clickable { onProfile() }) { ChatAvatar(vm.avatars[m.uid], m.nick, parseColor(m.color, primary), 32) } else Spacer(Modifier.width(32.dp))
        }
    }
    }

    if (confirm == "mute" || confirm == "kick") {
        var purge by remember { mutableStateOf(true) }
        val kick = confirm == "kick"
        AlertDialog(
            onDismissRequest = { confirm = "" },
            title = { Text((if (kick) stringResource(R.string.chat_mod_kick) else stringResource(R.string.chat_mod_mute)) + " · " + m.nick) },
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
                        TextButton(onClick = { if (kick) vm.kick(m.uid, mins, purge) else vm.mute(m.uid, mins); confirm = "" }) { Text(l) }
                    }
                }
            },
            dismissButton = { TextButton(onClick = { confirm = "" }) { Text(stringResource(R.string.cancel)) } },
        )
    } else if (confirm == "ban") {
        AlertDialog(
            onDismissRequest = { confirm = "" },
            text = { Text(stringResource(R.string.chat_mod_ban_confirm, m.nick)) },
            confirmButton = { TextButton(onClick = { vm.ban(m.uid); confirm = "" }) { Text(stringResource(R.string.chat_mod_ban), color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { confirm = "" }) { Text(stringResource(R.string.cancel)) } },
        )
    } else if (confirm == "rank") {
        AlertDialog(
            onDismissRequest = { confirm = "" },
            title = { Text(stringResource(R.string.chat_mod_rank) + " · " + m.nick) },
            text = {
                Column {
                    RANKS.forEach { r ->
                        TextButton(onClick = { vm.setRank(m.uid, r); confirm = "" }) { Text(rankLabel(r) + if ((m.rank ?: "member") == r) "  ✓" else "") }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { confirm = "" }) { Text(stringResource(R.string.close)) } },
        )
    } else if (confirm.isNotEmpty()) {
        val del = confirm == "delete"
        AlertDialog(
            onDismissRequest = { confirm = "" },
            text = { Text(stringResource(if (del) R.string.chat_delete_confirm else R.string.chat_report_confirm)) },
            confirmButton = {
                TextButton(onClick = { if (del) vm.deleteOwn(m.id) else vm.report(m.id); confirm = "" }) {
                    Text(stringResource(if (del) R.string.chat_delete_own else R.string.chat_report))
                }
            },
            dismissButton = { TextButton(onClick = { confirm = "" }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

// ============================================================================ dialogs

// ============================================================================ voice, gif, link card, thread
@Composable
private fun RecordingBar(vm: ChatViewModel) {
    Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(Color(0xFFEF4444)))
        Spacer(Modifier.width(10.dp))
        Text(stringResource(R.string.chat_recording) + "  %d:%02d".format(vm.recSecs / 60, vm.recSecs % 60), Modifier.weight(1f))
        IconButton(onClick = { vm.finishRecording(false) }) { Icon(Icons.Filled.Close, stringResource(R.string.chat_rec_cancel)) }
        FilledIconButton(onClick = { vm.finishRecording(true) }) { Icon(Icons.AutoMirrored.Filled.Send, stringResource(R.string.chat_rec_send)) }
    }
}

@Composable
private fun VoiceRow(m: ChatMsg, vm: ChatViewModel) {
    val playing = vm.playingId == m.id
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilledTonalIconButton(onClick = { vm.togglePlay(m.id) }) {
            Icon(if (playing) Icons.Filled.Stop else Icons.Filled.PlayArrow, stringResource(if (playing) R.string.chat_pause else R.string.chat_play))
        }
        Text("🎤", fontSize = 18.sp)
    }
}

@androidx.annotation.RequiresApi(28)
@Composable
private fun GifView(bytes: ByteArray, modifier: Modifier) {
    val drawable = remember(bytes) {
        try { android.graphics.ImageDecoder.decodeDrawable(android.graphics.ImageDecoder.createSource(java.nio.ByteBuffer.wrap(bytes))) } catch (_: Exception) { null }
    }
    if (drawable == null) return
    AndroidView(
        factory = { c -> android.widget.ImageView(c).apply { adjustViewBounds = true; scaleType = android.widget.ImageView.ScaleType.FIT_CENTER } },
        update = { iv ->
            if (iv.drawable !== drawable) { iv.setImageDrawable(drawable); (drawable as? android.graphics.drawable.AnimatedImageDrawable)?.start() }
        },
        modifier = modifier,
    )
}

@Composable
private fun LinkCard(l: ChatLink) {
    val uri = LocalUriHandler.current
    Surface(
        onClick = { try { uri.openUri(l.url) } catch (_: Exception) { } },
        shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.background.copy(alpha = 0.5f),
    ) {
        Column(Modifier.fillMaxWidth().padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (l.site.isNotBlank()) Text(l.site, fontSize = 11.sp, color = MaterialTheme.colorScheme.primary)
            if (l.title.isNotBlank()) Text(l.title, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (l.desc.isNotBlank()) Text(l.desc, fontSize = 12.sp, maxLines = 3, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** A message with the replies to it that are already loaded, plus a box to answer inside the thread. */
@Composable
private fun ThreadDialog(vm: ChatViewModel, rootId: Long, canSend: Boolean, onClose: () -> Unit) {
    val root = vm.messages.firstOrNull { it.id == rootId }
    val replies = vm.messages.filter { it.reply?.id == rootId }
    var text by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.chat_thread_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (root != null) Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)) {
                        Column(Modifier.fillMaxWidth().padding(8.dp)) {
                            Text("${root.nick} · ${hhmm(root.ts)}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = parseColor(root.color, MaterialTheme.colorScheme.primary))
                            Text(if (root.img != 0 && root.text.isBlank()) "📷" else root.text, fontSize = 13.sp)
                        }
                    }
                    replies.forEach { m ->
                        Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                            Column(Modifier.fillMaxWidth().padding(8.dp)) {
                                Text("${m.nick} · ${hhmm(m.ts)}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = parseColor(m.color, MaterialTheme.colorScheme.primary))
                                Text(if (m.img != 0 && m.text.isBlank()) "📷" else m.text, fontSize = 13.sp)
                            }
                        }
                    }
                }
                Muted(stringResource(R.string.chat_thread_hint))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(text, { text = it.take(500) }, Modifier.weight(1f), enabled = canSend, maxLines = 3, placeholder = { Text(stringResource(R.string.chat_message)) })
                    IconButton(onClick = { vm.sendText(text, rootId); text = "" }, enabled = canSend && text.isNotBlank()) {
                        Icon(Icons.AutoMirrored.Filled.Send, stringResource(R.string.send), tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.close)) } },
    )
}
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SearchDialog(vm: ChatViewModel, onClose: () -> Unit) {
    var q by remember { mutableStateOf("") }
    var sender by remember { mutableStateOf("") }
    var type by remember { mutableStateOf(0) }   // 0 all, 1 photos, 2 links
    var span by remember { mutableStateOf(0) }   // 0 any, 1 24h, 2 7d, 3 30d
    val filtering = sender.isNotBlank() || type != 0 || span != 0
    val localOnly = q.isBlank() && filtering
    val now = System.currentTimeMillis()
    val since = when (span) { 1 -> now - 86_400_000L; 2 -> now - 7 * 86_400_000L; 3 -> now - 30 * 86_400_000L; else -> 0L }
    // server results (or, with no text, the messages already loaded) narrowed by sender / type / date
    val source: List<ChatMsg> = if (localOnly) vm.messages.toList().asReversed() else vm.found.toList()
    val shown = source.filter { m ->
        (sender.isBlank() || m.nick.contains(sender.trim(), ignoreCase = true)) &&
            (type != 1 || m.img == 1) && (type != 2 || URL_RE.containsMatchIn(m.text)) &&
            (since == 0L || m.ts >= since)
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.chat_search)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(q, { q = it.take(40) }, Modifier.weight(1f), singleLine = true)
                    IconButton(onClick = { vm.search(q) }, enabled = q.isNotBlank()) { Icon(Icons.Filled.Search, stringResource(R.string.chat_search_btn)) }
                }
                OutlinedTextField(sender, { sender = it.take(20) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(stringResource(R.string.flt_sender)) })
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ZChip(selected = type == 0, onClick = { type = 0 }, label = { Text(stringResource(R.string.flt_all)) })
                    ZChip(selected = type == 1, onClick = { type = 1 }, label = { Text(stringResource(R.string.flt_photos)) })
                    ZChip(selected = type == 2, onClick = { type = 2 }, label = { Text(stringResource(R.string.flt_links)) })
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ZChip(selected = span == 0, onClick = { span = 0 }, label = { Text(stringResource(R.string.flt_any_time)) })
                    ZChip(selected = span == 1, onClick = { span = 1 }, label = { Text(stringResource(R.string.flt_24h)) })
                    ZChip(selected = span == 2, onClick = { span = 2 }, label = { Text(stringResource(R.string.flt_7d)) })
                    ZChip(selected = span == 3, onClick = { span = 3 }, label = { Text(stringResource(R.string.flt_30d)) })
                }
                if (localOnly) Muted(stringResource(R.string.flt_local_hint))
                Column(Modifier.heightIn(max = 280.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if ((vm.searched || localOnly) && shown.isEmpty()) Muted(stringResource(R.string.chat_no_results))
                    shown.forEach { m ->
                        Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                            Column(Modifier.fillMaxWidth().padding(8.dp)) {
                                Text("${m.nick} · ${DateFormat.getDateInstance(DateFormat.SHORT).format(Date(m.ts))} ${hhmm(m.ts)}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = parseColor(m.color, MaterialTheme.colorScheme.primary))
                                Text(if (m.img == 1 && (m.text == "📷" || m.text.isBlank())) "📷" else m.text, fontSize = 13.sp)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.close)) } },
    )
}

@Composable
private fun UsersDialog(vm: ChatViewModel, onPick: (String) -> Unit, onTop: () -> Unit, onClose: () -> Unit) {
    var q by remember { mutableStateOf("") }
    LaunchedEffect(q) { kotlinx.coroutines.delay(350); if (q.trim() != vm.memQuery) vm.loadMembers(q, false) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.chat_members) + " · " + stringResource(R.string.chat_online_n, vm.memOnline) + " / " + vm.memTotal) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(q, { q = it.take(20) }, Modifier.fillMaxWidth(), singleLine = true, placeholder = { Text(stringResource(R.string.chat_search_members)) }, leadingIcon = { Icon(Icons.Filled.Search, null) })
                Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    vm.members.forEach { u ->
                        Row(Modifier.fillMaxWidth().clickable { vm.who(u.uid); onPick(u.uid) }.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box {
                                ChatAvatar(vm.avatars[u.uid], u.nick, parseColor(u.color, MaterialTheme.colorScheme.primary), 34)
                                if (u.online) Box(Modifier.size(10.dp).align(Alignment.BottomEnd).clip(CircleShape).background(Color(0xFF22C55E)))
                            }
                            Spacer(Modifier.width(10.dp))
                            Text(u.nick + if (u.uid == vm.myPid) " (${stringResource(R.string.chat_you)})" else "", maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                            if (u.rank == "owner") { Spacer(Modifier.width(6.dp)); Pill("OWNER") }
                            else if (u.rank == "admin" || u.admin) { Spacer(Modifier.width(6.dp)); Pill("ADMIN") }
                            else if (u.rank == "mod") { Spacer(Modifier.width(6.dp)); Pill("MOD") }
                            else if (u.helper) { Spacer(Modifier.width(6.dp)); Pill("🛡️") }
                            else if (u.bot) { Spacer(Modifier.width(6.dp)); Pill("BOT") }
                        }
                    }
                    if (vm.members.size < vm.memFound) TextButton(onClick = { vm.loadMembers(q, true) }) { Text(stringResource(R.string.show_more)) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.close)) } },
        dismissButton = { TextButton(onClick = onTop) { Text("🏆 " + stringResource(R.string.chat_top)) } },
    )
}

@Composable
private fun ProfileCard(vm: ChatViewModel, uid: String, onPage: () -> Unit, onClose: () -> Unit) {
    val m = vm.members.firstOrNull { it.uid == uid }
    val nick = m?.nick ?: vm.messages.lastOrNull { it.uid == uid }?.nick ?: "?"
    val color = parseColor(m?.color ?: vm.messages.lastOrNull { it.uid == uid }?.color ?: "#5b8cff", MaterialTheme.colorScheme.primary)
    val bio = vm.profiles[uid]?.bio.orEmpty()
    var modOpen by remember { mutableStateOf(false) }
    if (modOpen) MemberActionsDialog(vm, uid, nick) { modOpen = false; onClose() }
    AlertDialog(
        onDismissRequest = onClose,
        text = {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ChatAvatar(vm.avatars[uid], nick, color, 88)
                Text(nick, fontWeight = FontWeight.Bold, fontSize = 20.sp, color = color)
                if (bio.isNotBlank()) Text(bio) else Muted(stringResource(R.string.chat_no_bio))
                if (m != null && m.count > 0) Muted(stringResource(R.string.chat_msgs_n, m.count))
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onPage) { Text(stringResource(R.string.chat_page_open)) }
                if (canModerate(vm, uid)) TextButton(onClick = { modOpen = true }) { Text("🛡 " + stringResource(R.string.chat_tools)) }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.close)) } },
    )
}

@Composable
internal fun ChatAvatar(bmp: androidx.compose.ui.graphics.ImageBitmap?, nick: String, bg: Color, size: Int) {
    Box(Modifier.size(size.dp).clip(CircleShape).background(bg), contentAlignment = Alignment.Center) {
        if (bmp != null) Image(bmp, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Text(nick.take(1).uppercase(), color = Color(0xFF0B1220), fontWeight = FontWeight.Bold, fontSize = (size * 0.45f).sp)
    }
}

@Composable
private fun ProfileDialog(vm: ChatViewModel, onPage: () -> Unit, onClose: () -> Unit) {
    val ctx = LocalContext.current
    var name by remember { mutableStateOf(vm.nick) }
    var color by remember { mutableStateOf(vm.color) }
    var bio by remember { mutableStateOf(vm.profiles[vm.myPid]?.bio.orEmpty()) }
    var newAv by remember { mutableStateOf<android.net.Uri?>(null) }
    var removeAv by remember { mutableStateOf(false) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri -> if (uri != null) { newAv = uri; removeAv = false } }
    val preview = remember(newAv) {
        newAv?.let { u ->
            try {
                ctx.contentResolver.openInputStream(u)?.use { android.graphics.BitmapFactory.decodeStream(it, null, android.graphics.BitmapFactory.Options().apply { inSampleSize = 4 }) }?.asImageBitmap()
            } catch (_: Exception) { null }
        }
    }
    var oldPass by remember { mutableStateOf("") }
    var newPass by remember { mutableStateOf("") }
    var askLogout by remember { mutableStateOf(false) }
    val shown = when { removeAv -> null; preview != null -> preview; else -> vm.avatars[vm.myPid] }
    if (askLogout) AlertDialog(
        onDismissRequest = { askLogout = false },
        text = { Text(stringResource(if (vm.hasPass) R.string.chat_logout_confirm else R.string.chat_logout_warn)) },
        confirmButton = { TextButton(onClick = { askLogout = false; vm.logout(); onClose() }) { Text(stringResource(R.string.chat_logout), color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(onClick = { askLogout = false }) { Text(stringResource(R.string.cancel)) } },
    )
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.chat_my_profile)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    ChatAvatar(shown, name.ifBlank { "?" }, parseColor(color, MaterialTheme.colorScheme.primary), 72)
                    Column {
                        OutlinedButton(onClick = { pick.launch("image/*") }) { Text(stringResource(R.string.chat_change_photo)) }
                        if (shown != null) TextButton(onClick = { removeAv = true; newAv = null }) { Text(stringResource(R.string.chat_remove_photo)) }
                    }
                }
                OutlinedTextField(name, { name = it.take(20) }, label = { Text(stringResource(R.string.chat_your_name)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(bio, { bio = it.take(120) }, label = { Text(stringResource(R.string.chat_bio)) }, modifier = Modifier.fillMaxWidth())
                Text(stringResource(R.string.chat_color), fontWeight = FontWeight.SemiBold)
                ColorRow(color) { color = it }
                HorizontalDivider()
                Text(stringResource(R.string.chat_account), fontWeight = FontWeight.SemiBold)
                Muted(stringResource(if (vm.hasPass) R.string.chat_account_has else R.string.chat_account_none))
                if (vm.hasPass) OutlinedTextField(
                    oldPass, { oldPass = it.take(64) }, label = { Text(stringResource(R.string.chat_old_password)) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                )
                OutlinedTextField(
                    newPass, { newPass = it.take(64) }, label = { Text(stringResource(if (vm.hasPass) R.string.chat_new_password else R.string.chat_password)) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                )
                OutlinedButton(onClick = { vm.setPassword(newPass, oldPass); newPass = ""; oldPass = "" }, enabled = newPass.length >= 6, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.chat_set_password))
                }
                if (vm.hasPass && !vm.isOwner) {
                    var code by remember { mutableStateOf("") }
                    OutlinedTextField(code, { code = it.take(100) }, label = { Text(stringResource(R.string.chat_owner_code)) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                        visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation())
                    OutlinedButton(onClick = { vm.claimOwner(code); code = "" }, enabled = code.isNotBlank(), modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.chat_become_owner)) }
                }
                TextButton(onClick = { askLogout = true }) { Text(stringResource(R.string.chat_logout), color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(onClick = { vm.saveProfile(name, color, bio, newAv, removeAv); onClose() }, enabled = name.isNotBlank()) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { Row { TextButton(onClick = onPage) { Text(stringResource(R.string.chat_page_my)) }; TextButton(onClick = onClose) { Text(stringResource(R.string.cancel)) } } },
    )
}

@Composable
internal fun rankLabel(r: String): String = stringResource(when (r) {
    "owner" -> R.string.rank_owner; "admin" -> R.string.rank_admin; "mod" -> R.string.rank_mod; else -> R.string.rank_member
})

@Composable
private fun permLabel(k: String): String = stringResource(when (k) {
    "del" -> R.string.perm_del; "mute" -> R.string.perm_mute; "kick" -> R.string.perm_kick; "ban" -> R.string.perm_ban
    "pin" -> R.string.perm_pin; "lock" -> R.string.perm_lock; "slow" -> R.string.perm_slow; "reports" -> R.string.perm_reports
    "send" -> R.string.perm_send; "img" -> R.string.perm_img; "links" -> R.string.perm_links; else -> R.string.perm_react
})

/** Chat tools for staff: lock, slow mode, unpin, and (owner) ranks + permissions. */
@Composable
private fun ToolsDialog(vm: ChatViewModel, onPanel: () -> Unit, onClose: () -> Unit) {
    LaunchedEffect(Unit) { if (vm.isOwner) vm.loadRanks() }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.chat_tools) + " · " + rankLabel(vm.rank)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(onClick = onPanel, modifier = Modifier.fillMaxWidth()) {
                    val n = vm.reportN + vm.pendN
                    Text("🛡 " + stringResource(R.string.chat_panel) + if (n > 0) " ($n)" else "")
                }
                if (vm.can("lock")) {
                    Text(stringResource(R.string.perm_lock), fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = { vm.lock(10) }) { Text("10m") }
                        OutlinedButton(onClick = { vm.lock(60) }) { Text("1h") }
                        OutlinedButton(onClick = { vm.lock(0) }) { Text(stringResource(R.string.chat_unlock)) }
                    }
                }
                if (vm.can("slow")) {
                    Text(stringResource(R.string.perm_slow), fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = { vm.slowMode(5) }) { Text("5s") }
                        OutlinedButton(onClick = { vm.slowMode(30) }) { Text("30s") }
                        OutlinedButton(onClick = { vm.slowMode(0) }) { Text(stringResource(R.string.chat_off)) }
                    }
                }
                if (vm.can("pin")) OutlinedButton(onClick = { vm.unpin() }) { Text(stringResource(R.string.chat_unpin)) }
                if (vm.isOwner) {
                    HorizontalDivider()
                    Text(stringResource(R.string.chat_ranked), fontWeight = FontWeight.SemiBold)
                    if (vm.ranked.isEmpty()) Muted(stringResource(R.string.chat_none_yet))
                    vm.ranked.forEach { e ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(e.nick.ifEmpty { "?" } + " · " + rankLabel(e.rank), Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            TextButton(onClick = { vm.setRank(e.uid, "member") }) { Text(stringResource(R.string.chat_demote)) }
                        }
                    }
                    Muted(stringResource(R.string.chat_promote_hint))
                    RANKS.forEach { r ->
                        HorizontalDivider()
                        Text(rankLabel(r), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        vm.permKeys.forEach { k ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(permLabel(k), Modifier.weight(1f), fontSize = 14.sp)
                                Switch(vm.permCfg[r]?.get(k) == true, { vm.setPerm(r, k, it) })
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.close)) } },
    )
}
