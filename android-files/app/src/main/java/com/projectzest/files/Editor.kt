@file:OptIn(ExperimentalMaterial3Api::class)

package com.projectzest.files

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FormatListNumbered
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

// ---------------------------------------------------------------- syntax colouring

private enum class Lang { XML, JSON, CONF, NONE }

/** Files above this size are shown without colours, so typing stays smooth. */
private const val HIGHLIGHT_LIMIT = 100_000

private fun langOf(name: String, firstCh: Char?): Lang {
    val ext = name.substringAfterLast('.', "").lowercase()
    return when {
        ext in setOf("xml", "html", "te") || (ext.isEmpty() && firstCh == '<') -> Lang.XML
        ext == "json" -> Lang.JSON
        ext in setOf("sh", "prop", "properties", "conf", "cfg", "ini", "rc", "yml", "yaml", "list", "pro", "gradle", "py") -> Lang.CONF
        else -> Lang.NONE
    }
}

private class Palette(dark: Boolean) {
    val comment = SpanStyle(color = if (dark) Color(0xFF8B949E) else Color(0xFF6B7280))
    val string = SpanStyle(color = if (dark) Color(0xFF7EE787) else Color(0xFF15803D))
    val key = SpanStyle(color = if (dark) Color(0xFF79C0FF) else Color(0xFF1D4ED8))
    val number = SpanStyle(color = if (dark) Color(0xFFFFA657) else Color(0xFFB45309))
    val keyword = SpanStyle(color = if (dark) Color(0xFFD2A8FF) else Color(0xFF7E22CE))
}

private val XML_RE = Regex("""(<!--[\s\S]*?-->)|(</?[A-Za-z_?!][\w:.\-]*|/?\?>|/?>)|("[^"\n]*"|'[^'\n]*')|([\w:.\-]+)(?=\s*=)""")
private val JSON_RE = Regex("""("(?:\\.|[^"\\\n])*")(\s*:)?|(-?\d+(?:\.\d+)?(?:[eE][+-]?\d+)?)|\b(true|false|null)\b""")
private val CONF_RE = Regex(
    """(#.*)|("(?:\\.|[^"\\\n])*"|'[^'\n]*')|^(\s*[\w.\-\[\]]+)(?==)|\b(if|then|else|elif|fi|for|while|do|done|case|esac|function|exit|return|export)\b""",
    RegexOption.MULTILINE,
)

private fun highlight(text: String, lang: Lang, p: Palette): AnnotatedString = buildAnnotatedString {
    append(text)
    fun span(st: SpanStyle, r: IntRange) = addStyle(st, r.first, r.last + 1)
    when (lang) {
        Lang.XML -> XML_RE.findAll(text).forEach { m ->
            val g = m.groups
            when {
                g[1] != null -> span(p.comment, g[1]!!.range)
                g[2] != null -> span(p.keyword, g[2]!!.range)
                g[3] != null -> span(p.string, g[3]!!.range)
                g[4] != null -> span(p.key, g[4]!!.range)
            }
        }
        Lang.JSON -> JSON_RE.findAll(text).forEach { m ->
            val g = m.groups
            when {
                g[1] != null -> span(if (g[2] != null) p.key else p.string, g[1]!!.range)
                g[3] != null -> span(p.number, g[3]!!.range)
                g[4] != null -> span(p.keyword, g[4]!!.range)
            }
        }
        Lang.CONF -> CONF_RE.findAll(text).forEach { m ->
            val g = m.groups
            when {
                g[1] != null -> span(p.comment, g[1]!!.range)
                g[2] != null -> span(p.string, g[2]!!.range)
                g[3] != null -> span(p.key, g[3]!!.range)
                g[4] != null -> span(p.keyword, g[4]!!.range)
            }
        }
        Lang.NONE -> Unit
    }
}

/** Colours only; the text and every offset stay the same, so the cursor and selection are not affected. */
private class Highlighter(private val lang: Lang, private val palette: Palette) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText =
        TransformedText(highlight(text.text, lang, palette), OffsetMapping.Identity)
}

private val CHARSETS = listOf("UTF-8", "UTF-16", "ISO-8859-1", "windows-1252", "windows-1256")

/**
 * Text editor. Saving goes through [FilesViewModel.requestSave], so the diff is always shown first.
 * The text state is keyed on path + charset, so a save (which replaces [ed] with the new text) does not reset the cursor.
 */
@Composable
fun EditorScreen(vm: FilesViewModel, ed: EditState, snackbar: SnackbarHostState) {
    var tf by remember(ed.path, ed.charset) { mutableStateOf(TextFieldValue(ed.text)) }
    var askDiscard by remember { mutableStateOf(false) }
    var gotoOpen by remember { mutableStateOf(false) }
    var pendingCharset by remember { mutableStateOf<String?>(null) }
    var xmlIssues by remember { mutableStateOf<List<String>?>(null) }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val vScroll = rememberScrollState()
    val hScroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    var moreMenu by remember { mutableStateOf(false) }
    var findOpen by remember { mutableStateOf(false) }
    var findText by remember { mutableStateOf("") }
    var replText by remember { mutableStateOf("") }
    var matchCase by remember { mutableStateOf(false) }
    var cur by remember { mutableStateOf(0) }

    val dirty = tf.text != ed.text
    // first non-blank character, found without copying the text on every keystroke
    val firstCh = tf.text.firstOrNull { !it.isWhitespace() }
    val looksJson = ed.name.endsWith(".json", ignoreCase = true) || firstCh == '{' || firstCh == '['

    val isXml = ed.name.endsWith(".xml", ignoreCase = true) || firstCh == '<'

    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val lang = remember(ed.name, firstCh) { langOf(ed.name, firstCh) }
    val highlighter = remember(lang, dark) { Highlighter(lang, Palette(dark)) }

    // start offsets of every match (capped), recomputed only while the find bar is open
    val matches = remember(tf.text, findText, matchCase, findOpen) {
        val out = ArrayList<Int>()
        if (findOpen && findText.isNotEmpty()) {
            var i = tf.text.indexOf(findText, 0, ignoreCase = !matchCase)
            while (i >= 0 && out.size < 5000) {
                out.add(i)
                i = tf.text.indexOf(findText, i + findText.length, ignoreCase = !matchCase)
            }
        }
        out
    }

    val leave = { if (dirty) askDiscard = true else vm.closeEditor() }
    BackHandler { leave() }

    fun formatJson() {
        val out = Viewers.formatJson(tf.text)
        when {
            out == null -> vm.message = tr("This is not valid JSON", "ده مش JSON سليم")
            out == tf.text -> vm.message = tr("Already formatted", "متنسّق بالفعل")
            else -> tf = TextFieldValue(out, TextRange(0))
        }
    }

    fun scrollToOffset(off: Int) {
        val l = layout ?: return
        if (l.lineCount == 0) return
        val y = l.getLineTop(l.getLineForOffset(off.coerceIn(0, l.layoutInput.text.length)).coerceIn(0, l.lineCount - 1)).toInt()
        scope.launch { vScroll.scrollTo(y) }
    }

    /** Puts the cursor at the start of [line] (1-based, clamped) and scrolls it to the top of the view. */
    fun goToLine(line: Int) {
        val text = tf.text
        val total = text.count { it == '\n' } + 1
        val target = line.coerceIn(1, total)
        var off = 0
        var n = 1
        while (n < target) {
            val nl = text.indexOf('\n', off)
            if (nl < 0) break
            off = nl + 1
            n++
        }
        tf = tf.copy(selection = TextRange(off))
        scrollToOffset(off)
    }

    fun selectMatch(i: Int) {
        if (matches.isEmpty()) return
        val k = ((i % matches.size) + matches.size) % matches.size
        cur = k
        tf = tf.copy(selection = TextRange(matches[k], matches[k] + findText.length))
        scrollToOffset(matches[k])
    }

    fun replaceCurrent() {
        if (matches.isEmpty()) return
        val k = cur.coerceIn(0, matches.lastIndex)
        val at = matches[k]
        val t = tf.text.substring(0, at) + replText + tf.text.substring(at + findText.length)
        tf = TextFieldValue(t, TextRange(at + replText.length))
        scrollToOffset(at)
    }

    fun replaceAll() {
        if (matches.isEmpty()) return
        val n = matches.size
        tf = TextFieldValue(tf.text.replace(findText, replText, ignoreCase = !matchCase), TextRange(0))
        vm.message = tr("Replaced $n", "اتبدّل $n")
    }

    fun changeCharset(cs: String) {
        if (cs == ed.charset) return
        if (dirty) pendingCharset = cs else vm.openEditor(FileItem(ed.name, ed.path, false, 0, 0), cs)
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text(if (dirty) "${ed.name} *" else ed.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { IconButton(onClick = { leave() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) } },
                actions = {
                    IconButton(onClick = { findOpen = !findOpen }) { Icon(Icons.Rounded.Search, stringResource(R.string.find)) }
                    IconButton(enabled = dirty, onClick = { vm.requestSave(tf.text) }) { Icon(Icons.Rounded.Save, stringResource(R.string.save)) }
                    Box {
                        IconButton(onClick = { moreMenu = true }) { Icon(Icons.Rounded.MoreVert, tr("More", "المزيد")) }
                        DropdownMenu(expanded = moreMenu, onDismissRequest = { moreMenu = false }) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.goto_line)) },
                                leadingIcon = { Icon(Icons.Rounded.FormatListNumbered, null) },
                                onClick = { moreMenu = false; gotoOpen = true },
                            )
                            if (isXml) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.check_xml)) },
                                    leadingIcon = { Icon(Icons.Rounded.CheckCircle, null) },
                                    onClick = { moreMenu = false; xmlIssues = Viewers.checkXml(tf.text) },
                                )
                            }
                            if (looksJson) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.format_json)) },
                                    leadingIcon = { Icon(Icons.Rounded.Code, null) },
                                    onClick = { moreMenu = false; formatJson() },
                                )
                            }
                            HorizontalDivider()
                            Text(
                                stringResource(R.string.encoding),
                                Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            CHARSETS.forEach { cs ->
                                DropdownMenuItem(
                                    text = { Text(if (cs == ed.charset) "$cs  \u2713" else cs) },
                                    onClick = { moreMenu = false; changeCharset(cs) },
                                )
                            }
                        }
                    }
                },
            )
        },
    ) { pad ->
        Column(Modifier.padding(pad).imePadding().fillMaxSize()) {
            if (findOpen) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = findText,
                            onValueChange = { findText = it; cur = 0 },
                            singleLine = true,
                            placeholder = { Text(stringResource(R.string.find)) },
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            if (findText.isEmpty()) "" else if (matches.isEmpty()) "0" else "${cur.coerceIn(0, matches.lastIndex) + 1}/${matches.size}",
                            Modifier.padding(horizontal = 8.dp),
                            style = MaterialTheme.typography.labelMedium,
                        )
                        IconButton(enabled = matches.isNotEmpty(), onClick = { selectMatch(cur - 1) }) { Icon(Icons.Rounded.KeyboardArrowUp, tr("Previous match", "النتيجة السابقة")) }
                        IconButton(enabled = matches.isNotEmpty(), onClick = { selectMatch(cur + 1) }) { Icon(Icons.Rounded.KeyboardArrowDown, tr("Next match", "النتيجة التالية")) }
                        IconButton(onClick = { findOpen = false }) { Icon(Icons.Rounded.Close, stringResource(R.string.close)) }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = replText,
                            onValueChange = { replText = it },
                            singleLine = true,
                            placeholder = { Text(stringResource(R.string.replace)) },
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(enabled = matches.isNotEmpty(), onClick = { replaceCurrent() }) { Text(stringResource(R.string.replace)) }
                        TextButton(enabled = matches.isNotEmpty(), onClick = { replaceAll() }) { Text(stringResource(R.string.replace_all)) }
                    }
                    FilterChip(
                        selected = matchCase,
                        onClick = { matchCase = !matchCase; cur = 0 },
                        label = { Text(tr("Match case", "حساس لحالة الأحرف")) },
                    )
                }
                HorizontalDivider()
            }
            BasicTextField(
                value = tf,
                onValueChange = { tf = it },
                onTextLayout = { layout = it },
                textStyle = TextStyle(
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                visualTransformation = if (lang == Lang.NONE || tf.text.length > HIGHLIGHT_LIMIT) VisualTransformation.None else highlighter,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(vScroll)
                    .horizontalScroll(hScroll)
                    .padding(8.dp),
            )
        }
    }

    if (gotoOpen) {
        val total = remember(tf.text) { tf.text.count { it == '\n' } + 1 }
        var input by remember { mutableStateOf("") }
        val go = { input.toIntOrNull()?.let { goToLine(it); gotoOpen = false } ?: Unit }
        AlertDialog(
            onDismissRequest = { gotoOpen = false },
            title = { Text(tr("Go to line", "انتقال لسطر")) },
            text = {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it.filter(Char::isDigit).take(9) },
                    singleLine = true,
                    label = { Text("1 - $total") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
            },
            confirmButton = { TextButton(enabled = input.isNotEmpty(), onClick = { go() }) { Text(tr("Go", "اذهب")) } },
            dismissButton = { TextButton(onClick = { gotoOpen = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }

    pendingCharset?.let { cs ->
        AlertDialog(
            onDismissRequest = { pendingCharset = null },
            title = { Text(tr("Reload as $cs?", "إعادة التحميل بترميز $cs؟")) },
            text = { Text(tr("Your unsaved changes will be lost.", "التعديلات اللي ما اتحفظتش هتضيع.")) },
            confirmButton = {
                TextButton(onClick = { pendingCharset = null; vm.openEditor(FileItem(ed.name, ed.path, false, 0, 0), cs) }) { Text(tr("Reload", "إعادة تحميل")) }
            },
            dismissButton = { TextButton(onClick = { pendingCharset = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }

    xmlIssues?.let { issues ->
        AlertDialog(
            onDismissRequest = { xmlIssues = null },
            title = { Text(tr("XML check", "فحص XML")) },
            text = {
                if (issues.isEmpty()) {
                    Text(tr("No problems found.", "مفيش مشاكل."))
                } else {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        Text(tr("${issues.size} problem(s):", "${issues.size} مشكلة:"), color = MaterialTheme.colorScheme.error)
                        Spacer(Modifier.height(8.dp))
                        issues.forEach { Text(it, Modifier.fillMaxWidth().padding(vertical = 2.dp), fontFamily = FontFamily.Monospace, fontSize = 12.sp) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { xmlIssues = null }) { Text(stringResource(R.string.ok)) } },
        )
    }

    if (askDiscard) {
        AlertDialog(
            onDismissRequest = { askDiscard = false },
            title = { Text(tr("Discard changes?", "تتجاهل التعديلات؟")) },
            text = { Text(tr("You have unsaved changes in ${ed.name}.", "فيه تعديلات في ${ed.name} ما اتحفظتش.")) },
            confirmButton = {
                TextButton(onClick = { askDiscard = false; vm.closeEditor() }) { Text(tr("Discard", "تجاهل")) }
            },
            dismissButton = { TextButton(onClick = { askDiscard = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}
