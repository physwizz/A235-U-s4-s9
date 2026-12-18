package com.projectzest.log.cli

import com.projectzest.log.*
import java.io.File
import java.io.FileDescriptor
import java.io.FileOutputStream
import java.io.PrintStream
import java.util.zip.GZIPInputStream
import kotlin.system.exitProcess

private fun usage(): Nothing {
    System.err.println(
        if (Lang.ar) """استخدام: zest-log [خيارات] ملف...
  --format text|md|html|json|sarif|junit   (الافتراضي text)
  --mapping mapping.txt        فك أسماء R8
  --fail-on crash|hang|any|never   كود خروج 1 لو لقى مشاكل بالمستوى ده (الافتراضي crash)
  --redact                     شيل الأسرار من المخرجات
  --lang ar|en                 لغة المخرجات (الافتراضي ar)
  --out ملف                    اكتب المخرجات في ملف بدل الشاشة
الملفات ممكن تكون .gz أو bugreport.zip. اقرا من stdin بـ -""" else """Usage: zest-log [options] file...
  --format text|md|html|json|sarif|junit   (default text)
  --mapping mapping.txt        deobfuscate R8 names
  --fail-on crash|hang|any|never   exit code 1 if issues at this level are found (default crash)
  --redact                     strip secrets from the output
  --lang ar|en                 output language (default ar)
  --out file                   write the output to a file instead of the screen
Files may be .gz or bugreport.zip. Read from stdin with -""")
    exitProcess(2)
}

private fun readFile(p: String): String {
    val raw: ByteArray = if (p == "-") System.`in`.readBytes() else File(p).readBytes()
    val gz = raw.size > 2 && raw[0] == 0x1f.toByte() && raw[1] == 0x8b.toByte()
    val zip = raw.size > 4 && raw[0] == 'P'.code.toByte() && raw[1] == 'K'.code.toByte()
    if (zip) return com.projectzest.log.Bugreport.readZip(raw.inputStream())
        ?: run { System.err.println("الـ zip ده مش bugreport (مفيش bugreport-*.txt جواه)"); exitProcess(2) }
    return (if (gz) GZIPInputStream(raw.inputStream()).readBytes() else raw).toString(Charsets.UTF_8)
}

private fun jsonStr(s: String) = buildString {
    append('"')
    for (c in s) when {
        c == '"' -> append("\\\""); c == '\\' -> append("\\\\"); c == '\n' -> append("\\n")
        c == '\r' -> append("\\r"); c == '\t' -> append("\\t"); c < ' ' -> append("\\u%04x".format(c.code))
        else -> append(c)
    }
    append('"')
}

private fun json(fs: List<Finding>) = fs.joinToString(",\n", "[\n", "\n]") { f ->
    "  {\"kind\":${jsonStr(f.kind)},\"title\":${jsonStr(f.title)},\"message\":${jsonStr(f.message)}," +
        "\"why\":${jsonStr(f.why)},\"fix\":${jsonStr(f.fix)},\"frame\":${f.frame?.let { jsonStr(it) } ?: "null"}," +
        "\"count\":${f.count},\"severity\":${f.severity},\"group\":${jsonStr(f.group)},\"pkg\":${jsonStr(f.pkg)}}"
}

fun main(args: Array<String>) {
    System.setOut(PrintStream(FileOutputStream(FileDescriptor.out), true, "UTF-8"))   // العربي يتطبع صح أياً كان locale
    var format = "text"; var mapping: String? = null; var failOn = "crash"; var out: String? = null; var redact = false
    val files = ArrayList<String>()
    var i = 0
    while (i < args.size) {
        when (val a = args[i]) {
            "--format" -> format = args.getOrNull(++i) ?: usage()
            "--mapping" -> mapping = args.getOrNull(++i) ?: usage()
            "--fail-on" -> failOn = args.getOrNull(++i) ?: usage()
            "--out" -> out = args.getOrNull(++i) ?: usage()
            "--redact" -> redact = true
            "--lang" -> Lang.ar = (args.getOrNull(++i) ?: usage()).lowercase() != "en"
            "-h", "--help" -> usage()
            else -> if (a.startsWith("--")) usage() else files += a
        }
        i++
    }
    if (files.isEmpty()) usage()
    val retrace = mapping?.let { Retrace(File(it).readText()) }
    val text = files.joinToString("\n") { readFile(it) }
    val fs = Correlate.apply(Analyzer.analyze(text, retrace)).sortedWith(compareBy({ it.severity }, { it.index }))

    var body = when (format) {
        "json" -> json(fs)
        "sarif" -> Exports.sarif(fs, files.firstOrNull()?.takeIf { it != "-" }?.let { File(it).name } ?: "log.txt")
        "junit" -> Exports.junit(fs)
        "md" -> fs.joinToString("\n\n---\n\n") { it.markdown() }.ifBlank { "ما لقيتش مشاكل." }
        "html" -> Report.html(fs, "${files.size} ملف")
        else -> fs.joinToString("\n\n") { it.summary() }.ifBlank { "ما لقيتش مشاكل." }
    }
    if (redact) body = Redact.apply(body)
    if (out != null) File(out).writeText(body) else println(body)

    val limit = when (failOn) { "crash" -> SEV_CRASH; "hang" -> SEV_HANG; "any" -> SEV_PERF; else -> -1 }
    exitProcess(if (fs.any { it.severity <= limit }) 1 else 0)
}
