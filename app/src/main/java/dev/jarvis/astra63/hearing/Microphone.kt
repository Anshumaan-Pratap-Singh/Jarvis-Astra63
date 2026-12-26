package dev.jarvis.astra63.hearing

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.AudioEffect
import android.media.audiofx.NoiseSuppressor
import android.os.SystemClock
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.hearing.MicrophoneWatch
import dev.jarvis.astra63.core.hearing.SAMPLE_RATE
import kotlinx.coroutines.delay

/** An open microphone. Audio only ever lives in memory. */
internal class Microphone private constructor(private val record: AudioRecord) : Sound, AutoCloseable {
    private val effects = mutableListOf<AudioEffect>()
    private val watch = MicrophoneWatch(SystemClock.elapsedRealtime())
    private var nextBlockedCheckMs = 0L
    private var closed = false

    /** Fills [samples], waiting without blocking a thread so that cancelling takes effect at once. */
    override suspend fun read(samples: ShortArray) {
        var filled = 0
        while (filled < samples.size) {
            val count = record.read(samples, filled, samples.size - filled, AudioRecord.READ_NON_BLOCKING)
            val now = SystemClock.elapsedRealtime()
            watch.onRead(count, (filled until filled + count).any { samples[it].toInt() != 0 }, now)
            if (now >= nextBlockedCheckMs) {
                nextBlockedCheckMs = now + 500
                watch.onBlocked(record.activeRecordingConfiguration?.isClientSilenced == true, now)
            }
            filled += count.coerceAtLeast(0)
            // Seldom for a long piece, because each look wakes the processor.
            if (filled < samples.size) delay(maxOf(10L, (samples.size - filled) * 1000L / SAMPLE_RATE - 20))
        }
    }

    override suspend fun end() = close()

    override fun close() {
        if (closed) return
        closed = true
        effects.forEach { it.release() }
        try {
            record.stop()
        } catch (_: IllegalStateException) {
            // It never started. Releasing it is still needed.
        } finally {
            record.release()
        }
    }

    private fun start(effects: Boolean) {
        if (effects) improve()
        record.startRecording()
        if (record.recordingState != AudioRecord.RECORDSTATE_RECORDING) throw PartFailure(MicrophoneWatch.BUSY)
    }

    private fun improve() {
        val session = record.audioSessionId
        if (AcousticEchoCanceler.isAvailable()) AcousticEchoCanceler.create(session)?.let(effects::add)
        if (NoiseSuppressor.isAvailable()) NoiseSuppressor.create(session)?.let(effects::add)
        effects.forEach { it.enabled = true }
    }

    companion object {
        /** Long enough to lose nothing while the recogniser catches up. */
        private const val BUFFER_BYTES = 4 * SAMPLE_RATE * Short.SIZE_BYTES

        /**
         * VOICE_RECOGNITION rather than VOICE_COMMUNICATION: Android asks phones to leave it free of gain control
         * and telephone filtering, which recognisers are not trained on.
         *
         * @param effects Whether the phone may remove echo and noise.
         * @param duringSpeech Jarvis is speaking. Then taking his voice out of the sound matters more than anything else,
         * and phones do that best for a call.
         */
        @SuppressLint("MissingPermission")
        fun open(context: Context, effects: Boolean = true, duringSpeech: Boolean = false): Microphone {
            if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                throw PartFailure(MicrophoneWatch.NO_PERMISSION)
            }
            var microphone: Microphone? = null
            try {
                val record = AudioRecord.Builder()
                    .setAudioSource(if (duringSpeech) MediaRecorder.AudioSource.VOICE_COMMUNICATION else MediaRecorder.AudioSource.VOICE_RECOGNITION)
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(SAMPLE_RATE)
                            .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
                            .build(),
                    )
                    .setBufferSizeInBytes(BUFFER_BYTES)
                    .build()
                microphone = Microphone(record)
                microphone.start(effects)
                return microphone
            } catch (error: Exception) {
                microphone?.close()
                throw error as? PartFailure ?: PartFailure(MicrophoneWatch.BUSY, error)
            }
        }
    }
}
