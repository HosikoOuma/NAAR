package cum.nkds.naar.data.editor

import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import java.io.File
import java.nio.ByteBuffer
import kotlin.math.sin

/** Short private clips with asymmetric colored frames and generated audio; no media-library access. */
internal fun createEditorVideo(context: Context, withAudio: Boolean = true, directory: File = context.cacheDir, rotation: Int = 0): File {
    val width = 320
    val height = 240
    val videoFormat = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
        setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
        setInteger(MediaFormat.KEY_BIT_RATE, 300_000)
        setInteger(MediaFormat.KEY_FRAME_RATE, 10)
        setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
    }
    val frame = ByteArray(width * height * 3 / 2) { index ->
        when {
            index < width * height -> if (index % width < width / 2) 90.toByte() else 160.toByte()
            index < width * height * 5 / 4 -> 80.toByte()
            else -> 180.toByte()
        }
    }
    val video = encodeEditorTrack(videoFormat, 20, { it * 100_000L }) { frame }
    val audio = if (withAudio) {
        val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, 44_100, 1).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, 64_000)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 2048)
        }
        encodeEditorTrack(format, 87, { it * 1024L * 1_000_000L / 44_100L }) { frameIndex ->
            val pcm = ByteBuffer.allocate(2048).order(java.nio.ByteOrder.LITTLE_ENDIAN)
            repeat(1024) { sample ->
                pcm.putShort((sin(2.0 * Math.PI * 440.0 * (frameIndex * 1024 + sample) / 44_100) * 4000).toInt().toShort())
            }
            pcm.array()
        }
    } else null
    val file = File.createTempFile("video-editor-test-", ".mp4", directory)
    val muxer = MediaMuxer(file.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
    var started = false
    try {
        muxer.setOrientationHint(rotation)
        val tracks = listOfNotNull(video, audio).map { track -> muxer.addTrack(track.format) to track }
        muxer.start()
        started = true
        for ((index, track) in tracks) for (sample in track.samples) {
            muxer.writeSampleData(index, ByteBuffer.wrap(sample.bytes), MediaCodec.BufferInfo().apply {
                set(0, sample.bytes.size, sample.timeUs, sample.flags)
            })
        }
    } catch (error: Throwable) {
        file.delete()
        throw error
    } finally {
        if (started) muxer.stop()
        muxer.release()
    }
    return file
}

private data class EditorSample(val bytes: ByteArray, val timeUs: Long, val flags: Int)
private data class EditorTrack(val format: MediaFormat, val samples: List<EditorSample>)

private fun encodeEditorTrack(format: MediaFormat, count: Int, time: (Int) -> Long, bytes: (Int) -> ByteArray): EditorTrack {
    val codec = MediaCodec.createEncoderByType(requireNotNull(format.getString(MediaFormat.KEY_MIME)))
    val info = MediaCodec.BufferInfo()
    val samples = mutableListOf<EditorSample>()
    var outputFormat: MediaFormat? = null
    try {
        codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        codec.start()
        for (index in 0..count) {
            val input = codec.dequeueInputBuffer(5_000_000L)
            check(input >= 0)
            val end = index == count
            val data = if (end) byteArrayOf() else bytes(index)
            requireNotNull(codec.getInputBuffer(input)).apply { clear(); put(data) }
            codec.queueInputBuffer(input, 0, data.size, time(index), if (end) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0)
            while (true) {
                val output = codec.dequeueOutputBuffer(info, if (end) 5_000_000L else 10_000L)
                when {
                    output == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> outputFormat = codec.outputFormat
                    output >= 0 -> {
                        if (info.size > 0 && info.presentationTimeUs >= 0L && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                            val buffer = requireNotNull(codec.getOutputBuffer(output))
                            buffer.position(info.offset)
                            buffer.limit(info.offset + info.size)
                            val sample = ByteArray(info.size)
                            buffer.get(sample)
                            samples += EditorSample(sample, info.presentationTimeUs, info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM.inv())
                        }
                        val finished = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                        codec.releaseOutputBuffer(output, false)
                        if (finished) break
                    }
                    output == MediaCodec.INFO_TRY_AGAIN_LATER -> { check(!end); break }
                }
            }
        }
        return EditorTrack(requireNotNull(outputFormat), samples)
    } finally { codec.release() }
}
