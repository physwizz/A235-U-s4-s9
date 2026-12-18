package com.projectzest.player

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import java.io.File
import java.nio.ByteOrder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * موجة حقيقية للأغنية: بنفك التشفير بـ MediaExtractor + MediaCodec وبنجمّع الصوت في [WAVE_BARS] عمود ([PeakAccumulator]).
 * النتيجة بتتخزّن في كاش ذاكرة (آخر 24 أغنية) وكاش على القرص (cacheDir/waves، 160 بايت لكل أغنية)، فالفك مرة واحدة بس.
 * أي فشل (صيغة مش مدعومة، ملف بايظ...) بيرجّع null والواجهة بترجع للموجة الشكلية.
 */
object WaveformExtractor {
    private const val DECODE_DELAY_MS = 1_500L

    private val mem = object : LinkedHashMap<String, ByteArray>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ByteArray>?) = size > 24
    }

    /** null = مش مدعومة/فشلت. بتتلغي بأمان لو الـ coroutine اتلغت (المستخدم غيّر الأغنية). */
    suspend fun load(ctx: Context, id: Long, uri: Uri, durationMs: Long): ByteArray? = withContext(Dispatchers.IO) {
        if (!waveformSupported(durationMs)) return@withContext null
        val cacheable = id >= 0
        val key = waveCacheKey(id, durationMs)
        if (cacheable) {
            synchronized(mem) { mem[key] }?.let { return@withContext it }
            val f = File(File(ctx.cacheDir, "waves"), "$key.bin")
            if (f.length() == WAVE_BARS.toLong()) {
                val b = try { f.readBytes() } catch (e: Exception) { null }
                if (b != null) { synchronized(mem) { mem[key] = b }; return@withContext b }
            }
        }
        // فك التشفير تقيل: مبنعملوش في موفّر البطارية، وبنستنى لحظة (لو المستخدم عدّى الأغنية بسرعة الـ coroutine بتتلغي من غير ما نفك حاجة)
        val pm = ctx.getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager
        if (pm?.isPowerSaveMode == true) return@withContext null
        delay(DECODE_DELAY_MS)
        val prio = android.os.Process.getThreadPriority(android.os.Process.myTid())
        android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND)
        val result = try {
            decode(ctx, uri, durationMs)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        } finally {
            android.os.Process.setThreadPriority(prio)
        }
        if (result != null && cacheable) {
            synchronized(mem) { mem[key] = result }
            try {
                val dir = File(ctx.cacheDir, "waves")
                dir.mkdirs()
                File(dir, "$key.bin").writeBytes(result)
            } catch (e: Exception) { /* الكاش مش أساسي */ }
        }
        result
    }

    private suspend fun decode(ctx: Context, uri: Uri, durationMs: Long): ByteArray? {
        val ex = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            ex.setDataSource(ctx, uri, null)
            var idx = -1
            var fmt: MediaFormat? = null
            for (i in 0 until ex.trackCount) {
                val f = ex.getTrackFormat(i)
                if (f.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true) { idx = i; fmt = f; break }
            }
            val format = fmt ?: return null
            ex.selectTrack(idx)
            val c = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME) ?: return null)
            codec = c
            c.configure(format, null, null, 0)
            c.start()

            var channels = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) format.getInteger(MediaFormat.KEY_CHANNEL_COUNT) else 2
            var rate = if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) format.getInteger(MediaFormat.KEY_SAMPLE_RATE) else 44100
            var float = false
            val acc = PeakAccumulator(WAVE_BARS, durationMs * 1000L)
            val info = MediaCodec.BufferInfo()
            var inDone = false
            var outDone = false
            while (!outDone) {
                currentCoroutineContext().ensureActive()
                if (!inDone) {
                    val ii = c.dequeueInputBuffer(5_000)
                    if (ii >= 0) {
                        val n = ex.readSampleData(c.getInputBuffer(ii)!!, 0)
                        if (n < 0) {
                            c.queueInputBuffer(ii, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inDone = true
                        } else {
                            c.queueInputBuffer(ii, 0, n, ex.sampleTime, 0)
                            ex.advance()
                        }
                    }
                }
                val oi = c.dequeueOutputBuffer(info, 5_000)
                when {
                    oi >= 0 -> {
                        val out = c.getOutputBuffer(oi)
                        if (out != null && info.size > 0) {
                            out.position(info.offset)
                            out.limit(info.offset + info.size)
                            acc.addPcm(out.order(ByteOrder.nativeOrder()), float, channels, info.presentationTimeUs, rate)
                        }
                        c.releaseOutputBuffer(oi, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outDone = true
                    }
                    oi == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val of = c.outputFormat
                        if (of.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) channels = of.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        if (of.containsKey(MediaFormat.KEY_SAMPLE_RATE)) rate = of.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        float = of.containsKey(MediaFormat.KEY_PCM_ENCODING) && of.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
                    }
                }
            }
            return acc.result()
        } finally {
            try { codec?.stop() } catch (e: Exception) { /* مش مهم */ }
            try { codec?.release() } catch (e: Exception) { /* مش مهم */ }
            ex.release()
        }
    }
}
