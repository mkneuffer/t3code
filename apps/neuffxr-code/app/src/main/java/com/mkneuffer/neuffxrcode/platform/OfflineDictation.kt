package com.mkneuffer.neuffxrcode.platform

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import com.mkneuffer.neuffxrcode.domain.usecase.Dictation
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import java.io.File

/**
 * Speech to text on the device, from the model packaged in the APK. No network and no account:
 * the headset may have no system speech recognizer at all, and audio never leaves the device.
 */
class OfflineDictation(private val context: Context) : Dictation {
    private class Session {
        @Volatile var listening = true
        val said = CompletableDeferred<String>()
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var model: Model? = null
    private var session: Session? = null

    @SuppressLint("MissingPermission") // The UI asks for the microphone before it offers to listen.
    override suspend fun start(onPartial: (String) -> Unit) {
        cancel()
        val model = withContext(Dispatchers.IO) { loadModel() }
        val bufferBytes = maxOf(
            AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT),
            SAMPLE_RATE / 2,
        )
        val recorder = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            bufferBytes,
        )
        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            error("The microphone is not available")
        }
        val recognizer = Recognizer(model, SAMPLE_RATE.toFloat())
        val session = Session().also { this.session = it }
        recorder.startRecording()
        scope.launch {
            val finished = StringBuilder()
            var lastPartial = ""
            try {
                val buffer = ShortArray(bufferBytes / 2)
                while (session.listening) {
                    val read = recorder.read(buffer, 0, buffer.size)
                    if (read <= 0) break
                    if (recognizer.acceptWaveForm(buffer, read)) finished.appendPhrase(recognizer.result.field("text"))
                    val partial = StringBuilder(finished).appendPhrase(recognizer.partialResult.field("partial")).toString()
                    if (partial != lastPartial) {
                        lastPartial = partial
                        onPartial(partial)
                    }
                }
                finished.appendPhrase(recognizer.finalResult.field("text"))
            } finally {
                runCatching { recorder.stop() }
                recorder.release()
                recognizer.close()
                session.said.complete(finished.toString())
            }
        }
    }

    override suspend fun stop(): String {
        val session = session ?: return ""
        this.session = null
        session.listening = false
        return session.said.await()
    }

    override fun cancel() {
        session?.listening = false
        session = null
    }

    private fun loadModel(): Model = model ?: Model(unpackedModel().absolutePath).also { model = it }

    // The recognizer reads the model from real files, so the asset folder is copied out once.
    private fun unpackedModel(): File {
        val target = File(context.filesDir, MODEL_ASSETS)
        val marker = File(target, ".unpacked")
        if (!marker.exists()) {
            target.deleteRecursively()
            copyAssets(MODEL_ASSETS, target)
            marker.createNewFile()
        }
        return target
    }

    private fun copyAssets(path: String, target: File) {
        val children = context.assets.list(path).orEmpty()
        if (children.isEmpty()) {
            target.parentFile?.mkdirs()
            context.assets.open(path).use { input -> target.outputStream().use(input::copyTo) }
        } else {
            target.mkdirs()
            children.forEach { copyAssets("$path/$it", File(target, it)) }
        }
    }

    private fun String.field(name: String): String = runCatching { JSONObject(this).optString(name) }.getOrDefault("")

    private fun StringBuilder.appendPhrase(phrase: String): StringBuilder {
        if (phrase.isBlank()) return this
        if (isNotEmpty()) append(' ')
        return append(phrase.trim())
    }

    companion object {
        private const val SAMPLE_RATE = 16_000
        const val MODEL_ASSETS = "speech-model"
    }
}
