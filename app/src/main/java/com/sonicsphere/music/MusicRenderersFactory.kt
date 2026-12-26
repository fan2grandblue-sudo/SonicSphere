package com.sonicsphere.music

import android.content.Context
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink

/**
 * ExoPlayer renderers for local music: the default audio sink is replaced by one whose custom
 * processor chain contains [DspAudioProcessor]. Every decoded sample therefore goes through
 * PcmDspStage (resampling to 48 kHz, SMART analysis, EngineCore DSP graph, bypass/A-B) before
 * reaching the audio device. Float output and AudioTrack playback parameters are disabled so
 * the PCM16 processor chain is always the active path.
 */
@UnstableApi
class MusicRenderersFactory(
    context: Context,
    private val processor: DspAudioProcessor,
) : DefaultRenderersFactory(context) {

    init {
        setExtensionRendererMode(EXTENSION_RENDERER_MODE_OFF)
        setEnableAudioFloatOutput(false)
    }

    override fun buildAudioSink(
        context: Context,
        enableFloatOutput: Boolean,
        enableAudioTrackPlaybackParams: Boolean,
    ): AudioSink {
        return DefaultAudioSink.Builder(context)
            .setAudioProcessors(arrayOf<AudioProcessor>(processor))
            .setEnableFloatOutput(false)
            .setEnableAudioOutputPlaybackParameters(false)
            .build()
    }
}
