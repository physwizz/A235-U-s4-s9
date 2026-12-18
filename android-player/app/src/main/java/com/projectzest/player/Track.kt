package com.projectzest.player

import android.content.ContentResolver
import android.content.ContentUris
import android.net.Uri
import android.provider.MediaStore
import kotlinx.coroutines.flow.MutableStateFlow

data class Track(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: Long,
    val durationMs: Long,
    val uri: Uri,
    val folder: String = "",
    /** تاريخ الإضافة (ثواني، من MediaStore.DATE_ADDED). */
    val addedAt: Long = 0,
    /** المسار الكامل (للـ M3U وتثبيت القوائم لو الـ id اتغيّر). */
    val path: String = "",
    /** رقم التراك من MediaStore.TRACK (الديسك×1000 + التراك، مثلًا 2003 = ديسك 2 تراك 3). 0 = مش معروف. */
    val trackNo: Int = 0,
    /** ALBUM_ARTIST من الـ tags (أندرويد 11+ بس). فاضي لو مش موجود. بيجمّع ألبومات "Various Artists". */
    val albumArtist: String = "",
    /** سنة الإصدار من MediaStore.YEAR. 0 = مش معروفة. */
    val year: Int = 0,
    /** مفتاح تجميع الألبوم (شوف [albumKeyOf]). الافتراضي = الـ albumId. */
    val albumKey: String = "id:$albumId",
)

fun Track.m3u() = M3uTrack(id, path, title, artist, durationMs)

enum class RepeatMode { OFF, ALL, ONE }

data class PlayerUi(
    val library: List<Track> = emptyList(),
    val queue: List<Track> = emptyList(),
    val index: Int = -1,
    val playing: Boolean = false,
    /** مدة الأغنية الحالية من الـ player نفسه (0 = لسه مش معروفة، استخدم track.durationMs). */
    val durationMs: Long = 0,
    val shuffle: Boolean = false,
    val repeat: RepeatMode = RepeatMode.OFF,
    val speed: Float = 1f,
    val skipSilence: Boolean = false,
    /** نطاق تكرار A-B الحالي. */
    val ab: AbRange = AbRange(),
) {
    val current: Track? get() = queue.getOrNull(index)
}

/** حالة المشغّل للواجهة. بتتحدّث من [Playback] اللي بيسمع على ExoPlayer اللي جوّه الخدمة. */
object PlayerBus {
    val state = MutableStateFlow(PlayerUi())

    /** مكان التشغيل الحالي. منفصل عن [state] عشان تحديثه كل نص ثانية ما يعملش recomposition للشاشة كلها. */
    val position = MutableStateFlow(0L)
    fun update(f: PlayerUi.() -> PlayerUi) { state.value = state.value.f() }
}

/** 83000 -> "1:23" */
fun formatTime(ms: Long): String {
    val s = (ms.coerceAtLeast(0) / 1000)
    return "%d:%02d".format(s / 60, s % 60)
}

@Suppress("DEPRECATION")
fun loadTracks(
    cr: ContentResolver,
    unknownTitle: String = "Unknown",
    unknownArtist: String = "Unknown artist",
    unknownAlbum: String = "Unknown album",
    minDurationMs: Long = 30_000,
    excluded: Set<String> = emptySet(),
    allAudio: Boolean = false,
): List<Track> {
    val out = ArrayList<Track>()
    val proj = arrayOf(
        MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST,
        MediaStore.Audio.Media.DURATION, MediaStore.Audio.Media.ALBUM, MediaStore.Audio.Media.ALBUM_ID,
        MediaStore.Audio.Media.DATA, MediaStore.Audio.Media.DATE_ADDED, MediaStore.Audio.Media.TRACK,
        MediaStore.Audio.Media.YEAR,
    ) + if (android.os.Build.VERSION.SDK_INT >= 30) arrayOf(MediaStore.Audio.Media.ALBUM_ARTIST) else emptyArray<String>()
    val hasAlbumArtist = proj.size > 10
    val sel = audioSelection(allAudio, minDurationMs)
    cr.query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, proj, sel, null, "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC")?.use { c ->
        while (c.moveToNext()) {
            val id = c.getLong(0)
            val artist = c.getString(2)?.takeIf { it != "<unknown>" } ?: unknownArtist
            val rawAlbum = c.getString(4)?.takeIf { it.isNotBlank() }
            val album = rawAlbum ?: unknownAlbum
            val albumArtist = if (hasAlbumArtist) c.getString(10)?.takeIf { it.isNotBlank() && it != "<unknown>" }.orEmpty() else ""
            val path = c.getString(6).orEmpty()
            val folder = folderOf(path)
            if (isExcluded(folder, excluded)) continue
            out += Track(
                id, plainStyled(c.getString(1) ?: unknownTitle), plainStyled(artist), plainStyled(album), c.getLong(5), c.getLong(3),
                ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id),
                folder, c.getLong(7), path, c.getInt(8).coerceAtLeast(0),
                albumArtist = plainStyled(albumArtist), year = c.getInt(9).coerceAtLeast(0),
                albumKey = albumKeyOf(c.getLong(5), rawAlbum.orEmpty(), albumArtist),
            )
        }
    }
    return out
}
