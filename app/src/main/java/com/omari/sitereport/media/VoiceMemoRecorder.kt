package com.omari.sitereport.media

import android.content.Context
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

data class VoiceMemoState(
    val isRecording: Boolean = false,
    val isPlaying: Boolean = false,
    val elapsedMs: Long = 0L,
    val durationMs: Long = 0L,
    val playbackPositionMs: Long = 0L,
    val amplitude: Float = 0f,
    val recordedFilePath: String? = null,
    val errorMessage: String? = null
)

/**
 * Records compressed AAC (.m4a) field voice memos into app-private storage,
 * polls microphone amplitude for live waveform rendering, and provides playback.
 */
class VoiceMemoRecorder(
    private val context: Context,
    private val scope: CoroutineScope
) {
    private var recorder: MediaRecorder? = null
    private var player: MediaPlayer? = null
    private var pollJob: Job? = null
    private var playbackJob: Job? = null
    private var recordingStartMs: Long = 0L
    private var currentFile: File? = null

    private val _state = MutableStateFlow(VoiceMemoState())
    val state: StateFlow<VoiceMemoState> = _state.asStateFlow()

    fun startRecording() {
        stopPlayback()
        stopRecorderInternal(deleteFile = false)

        val audioDir = File(context.filesDir, "site_audio").apply { mkdirs() }
        val outputFile = File(audioDir, "memo_${UUID.randomUUID()}.m4a")
        currentFile = outputFile

        try {
            val mr = createMediaRecorder()
            mr.setAudioSource(MediaRecorder.AudioSource.MIC)
            mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            mr.setAudioSamplingRate(16_000)
            mr.setAudioEncodingBitRate(48_000)
            mr.setMaxDuration(180_000) // 3 minutes max to keep inline AI audio well under 20MB
            mr.setOutputFile(outputFile.absolutePath)
            mr.setOnInfoListener { _, what, _ ->
                if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED) {
                    stopRecording()
                }
            }
            mr.prepare()
            mr.start()

            recorder = mr
            recordingStartMs = System.currentTimeMillis()
            _state.value = VoiceMemoState(
                isRecording = true,
                elapsedMs = 0L,
                amplitude = 0.08f,
                recordedFilePath = null,
                errorMessage = null
            )

            pollJob?.cancel()
            pollJob = scope.launch(Dispatchers.Main) {
                while (isActive && _state.value.isRecording) {
                    val rawAmp = runCatching { recorder?.maxAmplitude ?: 0 }.getOrDefault(0)
                    val normalized = (rawAmp / 16_000f).coerceIn(0.05f, 1f)
                    val elapsed = (System.currentTimeMillis() - recordingStartMs).coerceAtLeast(0L)
                    _state.value = _state.value.copy(
                        elapsedMs = elapsed,
                        amplitude = normalized
                    )
                    delay(85L)
                }
            }
        } catch (e: Exception) {
            runCatching { outputFile.delete() }
            currentFile = null
            stopRecorderInternal(deleteFile = true)
            _state.value = _state.value.copy(
                isRecording = false,
                amplitude = 0f,
                errorMessage = e.localizedMessage
                    ?: "Unable to start microphone recording. Check audio permissions and try again."
            )
        }
    }

    fun stopRecording() {
        if (!_state.value.isRecording) return
        pollJob?.cancel()
        pollJob = null

        val elapsed = (System.currentTimeMillis() - recordingStartMs).coerceAtLeast(0L)
        val savedPath = currentFile?.absolutePath
        var stoppedCleanly = false
        try {
            recorder?.stop()
            stoppedCleanly = true
        } catch (_: Exception) {
            // Very short (< 300ms) tap may fail stop(); clean up safely.
            stoppedCleanly = false
        } finally {
            runCatching { recorder?.release() }
            recorder = null
        }

        val validFile = stoppedCleanly &&
            savedPath != null &&
            File(savedPath).let { it.exists() && it.length() > 512L }

        if (validFile) {
            _state.value = VoiceMemoState(
                isRecording = false,
                isPlaying = false,
                elapsedMs = elapsed,
                durationMs = elapsed,
                playbackPositionMs = 0L,
                amplitude = 0f,
                recordedFilePath = savedPath,
                errorMessage = null
            )
        } else {
            currentFile?.let { runCatching { it.delete() } }
            currentFile = null
            _state.value = VoiceMemoState(
                isRecording = false,
                errorMessage = "Recording was too short. Hold or tap to speak for at least one second."
            )
        }
    }

    fun togglePlayback() {
        val path = _state.value.recordedFilePath ?: return
        if (_state.value.isPlaying) {
            stopPlayback()
            return
        }
        val file = File(path)
        if (!file.exists()) {
            _state.value = _state.value.copy(
                recordedFilePath = null,
                errorMessage = "Audio memo file is no longer available."
            )
            return
        }

        try {
            stopPlayback()
            val mp = MediaPlayer().apply {
                setDataSource(path)
                prepare()
                setOnCompletionListener {
                    stopPlayback()
                }
                start()
            }
            player = mp
            val actualDuration = mp.duration.toLong().coerceAtLeast(_state.value.durationMs)
            _state.value = _state.value.copy(
                isPlaying = true,
                durationMs = actualDuration,
                playbackPositionMs = 0L,
                errorMessage = null
            )

            playbackJob?.cancel()
            playbackJob = scope.launch(Dispatchers.Main) {
                while (isActive && _state.value.isPlaying) {
                    val pos = runCatching { player?.currentPosition?.toLong() ?: 0L }.getOrDefault(0L)
                    _state.value = _state.value.copy(playbackPositionMs = pos)
                    delay(100L)
                }
            }
        } catch (e: Exception) {
            stopPlayback()
            _state.value = _state.value.copy(
                errorMessage = e.localizedMessage ?: "Unable to play voice memo."
            )
        }
    }

    fun stopPlayback() {
        playbackJob?.cancel()
        playbackJob = null
        runCatching {
            player?.stop()
            player?.release()
        }
        player = null
        _state.value = _state.value.copy(isPlaying = false, playbackPositionMs = 0L)
    }

    fun discardRecording() {
        stopPlayback()
        stopRecorderInternal(deleteFile = true)
        _state.value.recordedFilePath?.let { path ->
            runCatching { File(path).delete() }
        }
        currentFile = null
        _state.value = VoiceMemoState()
    }

    fun clearError() {
        _state.value = _state.value.copy(errorMessage = null)
    }

    fun release() {
        stopPlayback()
        stopRecorderInternal(deleteFile = false)
    }

    private fun stopRecorderInternal(deleteFile: Boolean) {
        pollJob?.cancel()
        pollJob = null
        runCatching {
            recorder?.stop()
        }
        runCatching {
            recorder?.release()
        }
        recorder = null
        if (deleteFile) {
            currentFile?.let { runCatching { it.delete() } }
            currentFile = null
        }
    }

    @Suppress("DEPRECATION")
    private fun createMediaRecorder(): MediaRecorder {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context.applicationContext)
        } else {
            MediaRecorder()
        }
    }
}
