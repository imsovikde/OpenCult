package org.opencult.scale.core.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Low-latency `AudioTrack` (`MODE_STATIC`) clinical sound engine.
 * Honors ringer mode (`RINGER_MODE_NORMAL`) and the user's `soundFeedbackEnabled` toggle.
 */
@Singleton
class OpenCultSoundEngine @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val audioDispatcher = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "OpenCultAudioThread").apply { isDaemon = true }
    }.asCoroutineDispatcher()

    private val scope = CoroutineScope(SupervisorJob() + audioDispatcher)
    private val cache = ConcurrentHashMap<OpenCultSoundCue, ShortArray>()

    @Volatile
    private var currentTrack: AudioTrack? = null

    @Volatile
    var isEnabled: Boolean = true

    fun play(cue: OpenCultSoundCue) {
        if (!isEnabled) return
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        if (audioManager != null && audioManager.ringerMode != AudioManager.RINGER_MODE_NORMAL) {
            return
        }
        scope.launch {
            runCatching {
                val pcm = cache.getOrPut(cue) { PcmSoundSynthesizer.synthesize(cue) }
                if (pcm.isEmpty()) return@runCatching
                releaseCurrentTrack()

                val pcmBytes = pcm.size * 2
                val minBufBytes = AudioTrack.getMinBufferSize(
                    PcmSoundSynthesizer.SAMPLE_RATE_HZ,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                )
                val safeMinBytes = if (minBufBytes > 0) minBufBytes else pcmBytes
                val usePaddedStatic = safeMinBytes > pcmBytes
                val samplesToWrite = if (usePaddedStatic) {
                    val paddedCount = ((safeMinBytes + 1) / 2).coerceAtLeast(pcm.size)
                    ShortArray(paddedCount).also { pcm.copyInto(it) }
                } else {
                    pcm
                }
                val bufferSizeBytes = maxOf(samplesToWrite.size * 2, safeMinBytes)
                val format = AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(PcmSoundSynthesizer.SAMPLE_RATE_HZ)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()

                val track = runCatching {
                    AudioTrack.Builder()
                        .setAudioAttributes(attrs)
                        .setAudioFormat(format)
                        .setTransferMode(AudioTrack.MODE_STATIC)
                        .setBufferSizeInBytes(bufferSizeBytes)
                        .build()
                }.getOrElse {
                    AudioTrack.Builder()
                        .setAudioAttributes(attrs)
                        .setAudioFormat(format)
                        .setTransferMode(AudioTrack.MODE_STREAM)
                        .setBufferSizeInBytes(bufferSizeBytes)
                        .build()
                }

                if (track.state != AudioTrack.STATE_INITIALIZED) {
                    track.release()
                    return@runCatching
                }

                val written = track.write(samplesToWrite, 0, samplesToWrite.size)
                if (written > 0) {
                    currentTrack = track
                    track.play()
                } else {
                    track.release()
                }
            }
        }
    }

    fun release() {
        scope.launch { releaseCurrentTrack() }
    }

    private fun releaseCurrentTrack() {
        val prev = currentTrack
        currentTrack = null
        if (prev != null) {
            runCatching {
                if (prev.playState == AudioTrack.PLAYSTATE_PLAYING) {
                    prev.stop()
                }
                prev.release()
            }
        }
    }
}
