package com.projectzest.player

import android.content.Context
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import java.nio.ByteBuffer

/**
 * AudioProcessor بتاع Zest: Balance L/R + Mono (من [StereoState])، رفع ReplayGain الموجب ([GainState])، وبيسحب عيّنات للـ visualizer ([AudioTap]).
 *  - بيشتغل على الاستريو 16-bit أو float بس؛ أي صيغة تانية (موبايل/5.1/24-bit) بتعدّي زي ما هي (inactive).
 *  - بيفضل active على الاستريو حتى لو الـ balance في النص، عشان التغيير يتطبّق فورًا من غير ما التشغيل يتعاد.
 *    في الحالة المحايدة ([isNeutralMix]) بينسخ الـ buffer زي ما هو (من غير حساب).
 *  - [feedTap] = true للـ player الأساسي بس، عشان الذيل بتاع الـ crossfade ميلخبطش الـ visualizer.
 */
@androidx.annotation.OptIn(UnstableApi::class)
class ZestAudioProcessor(private val feedTap: Boolean) : BaseAudioProcessor() {
    private var encoding = C.ENCODING_INVALID

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        val ok = inputAudioFormat.channelCount == 2 &&
            (inputAudioFormat.encoding == C.ENCODING_PCM_16BIT || inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT)
        if (!ok) { encoding = C.ENCODING_INVALID; return AudioFormat.NOT_SET }
        encoding = inputAudioFormat.encoding
        if (feedTap) AudioTap.sampleRate = inputAudioFormat.sampleRate
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val size = inputBuffer.remaining()
        if (size == 0) return
        val out = replaceOutputBuffer(size)
        val balance = StereoState.balance
        val mono = StereoState.mono
        val tap = feedTap && AudioTap.enabled
        // الـ visualizer بيسمع القناتين قبل التعديل (متوسطهم)
        if (tap) tapSamples(inputBuffer.duplicate().order(inputBuffer.order()))
        val start = out.position()
        if (isNeutralMix(balance, mono)) {
            out.put(inputBuffer)
        } else if (encoding == C.ENCODING_PCM_FLOAT) {
            StereoMix.processFloat(inputBuffer, out, balance, mono)
        } else {
            StereoMix.processS16(inputBuffer, out, balance, mono)
        }
        // ReplayGain الموجب (رفع الأغاني الواطية): بنطبّقه هنا لأن ExoPlayer.volume ما بيعدّيش 1.0. الـ limiter بيحمي من الـ clipping.
        val boost = GainState.boost
        if (boost > 1f) {
            if (encoding == C.ENCODING_PCM_FLOAT) GainMix.applyFloat(out, start, out.position(), boost)
            else GainMix.applyS16(out, start, out.position(), boost)
        }
        out.flip()
    }

    private fun tapSamples(b: ByteBuffer) {
        if (encoding == C.ENCODING_PCM_FLOAT) {
            while (b.remaining() >= 8) AudioTap.write((b.getFloat() + b.getFloat()) * 0.5f)
        } else {
            while (b.remaining() >= 4) AudioTap.write((b.getShort() + b.getShort()) * (0.5f / 32768f))
        }
    }

    override fun onReset() {
        encoding = C.ENCODING_INVALID
    }
}

/**
 * RenderersFactory بيركّب [ZestAudioProcessor] في الـ AudioSink. بنستخدم الـ DefaultAudioSink.Builder مباشرة
 * (نفس إعدادات DefaultRenderersFactory الافتراضية + الـ processor بتاعنا).
 */
@androidx.annotation.OptIn(UnstableApi::class)
class ZestRenderersFactory(context: Context, private val feedTap: Boolean) : DefaultRenderersFactory(context) {
    override fun buildAudioSink(context: Context, enableFloatOutput: Boolean, enableAudioTrackPlaybackParams: Boolean): AudioSink =
        DefaultAudioSink.Builder(context)
            .setEnableFloatOutput(enableFloatOutput)
            .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
            .setAudioProcessors(arrayOf<AudioProcessor>(ZestAudioProcessor(feedTap)))
            .build()
}
