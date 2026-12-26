package com.sonicsphere.music

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.sonicsphere.core.music.PcmDspStage
import java.nio.ByteBuffer

/**
 * Media3 ExoPlayer audio processor that runs EVERY decoded PCM buffer through [PcmDspStage]
 * (resampling to 48 kHz, SMART analysis of the decoded signal, EngineCore DSP graph, bypass/A-B).
 *
 * Declared inside DefaultAudioSink's custom chain: ToInt16 → channel mapping → trimming →
 * this processor → silence skipping → sonic. It is the only audio path for local music:
 * what reaches the audio device is the processed 48 kHz stereo PCM16 written here.
 */
@UnstableApi
class DspAudioProcessor(private val stage: PcmDspStage) : BaseAudioProcessor() {

    /** Number of buffers processed since configuration (diagnostics / tests). */
    @Volatile var buffersProcessed: Long = 0L
        private set

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        val enc = inputAudioFormat.encoding
        val isFloat = enc == C.ENCODING_PCM_FLOAT
        if (!isFloat && enc != C.ENCODING_PCM_16BIT) throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        if (inputAudioFormat.channelCount !in 1..2) throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        stage.configure(inputAudioFormat.sampleRate, inputAudioFormat.channelCount, isFloat)
        return AudioProcessor.AudioFormat(PcmDspStage.OUTPUT_RATE, 2, C.ENCODING_PCM_16BIT)
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val capacity = stage.outputCapacityFor(inputBuffer.remaining())
        val out = replaceOutputBuffer(capacity)
        val written = stage.process(inputBuffer, out)
        // The processor consumes the whole input buffer even when it ends with a partial frame.
        inputBuffer.position(inputBuffer.limit())
        out.position(written)
        out.flip()
        buffersProcessed++
    }

    override fun onQueueEndOfStream() {
        val out = replaceOutputBuffer(PcmDspStage.MAX_OUT_PER_CALL * 4)
        val written = stage.flush(out)
        out.position(written)
        out.flip()
    }

    override fun onFlush(streamMetadata: AudioProcessor.StreamMetadata) {
        stage.reset()
    }

    override fun onReset() {
        stage.reset()
    }
}
