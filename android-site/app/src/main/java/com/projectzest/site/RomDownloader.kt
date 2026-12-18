package com.projectzest.site

import java.io.InputStream
import java.security.MessageDigest

/** Lower-case hex SHA-256 of everything [input] gives (read to the end, not closed). */
fun sha256Hex(input: InputStream): String {
    val md = MessageDigest.getInstance("SHA-256")
    val buf = ByteArray(64 * 1024)
    while (true) {
        val n = input.read(buf)
        if (n < 0) break
        md.update(buf, 0, n)
    }
    return md.digest().joinToString("") { b -> String.format("%02x", b.toInt() and 0xff) }
}

/** A safe file name for the download: the build's own file name when it has one, letters / digits / . _ - only. */
fun romFileName(rom: Rom): String {
    val raw = rom.file.ifBlank { rom.url.substringBefore('?').substringAfterLast('/') }.ifBlank { rom.name }
    val safe = raw.replace(Regex("[^A-Za-z0-9._-]"), "_").trim('_', '.').take(120)
    return if (safe.isEmpty()) "ProjectZest.zip" else safe
}
