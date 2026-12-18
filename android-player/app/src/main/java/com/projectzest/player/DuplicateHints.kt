package com.projectzest.player

/**
 * سطر تمييز للأغاني اللي ليها نفس العنوان والفنان: اسم الألبوم لو بيفرق بينها كلها،
 * وإلا اسم الملف. الأغاني اللي مش متكررة مش بترجع.
 */
fun duplicateHints(tracks: List<Track>): Map<Long, String> = duplicateHintsOf(
    tracks.map { HintInput(it.id, it.title, it.artist, it.album, it.path) },
)

/** نسخة pure (من غير Uri) عشان تتختبر على الـ JVM. */
data class HintInput(val id: Long, val title: String, val artist: String, val album: String, val path: String)

fun duplicateHintsOf(items: List<HintInput>): Map<Long, String> {
    val out = HashMap<Long, String>()
    items.groupBy { it.title.trim().lowercase() to it.artist.trim().lowercase() }.values
        .filter { it.size > 1 }
        .forEach { group ->
            val byAlbum = group.all { it.album.isNotBlank() } && group.map { it.album }.distinct().size == group.size
            group.forEach {
                val hint = if (byAlbum) it.album else it.path.substringAfterLast('/').substringBeforeLast('.')
                if (hint.isNotBlank()) out[it.id] = hint
            }
        }
    return out
}
