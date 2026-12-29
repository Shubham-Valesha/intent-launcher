package com.intentlauncher.app.voice

import android.Manifest
import android.app.KeyguardManager
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.PowerManager
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import java.io.File
import java.net.URL
import java.security.MessageDigest
import java.util.zip.ZipInputStream

object WakeWord {
    // Include competing phrases and wait for the endpoint so "hey internet" cannot win on a partial.
    const val GRAMMAR = """["hey intent","hey internet","hey assistant","hey intentional","hey intention","[unk]"]"""
    private const val MODEL = "vosk-model-small-en-us-0.15"
    private const val SHA256 = "30f26242c4eb449f948e42cb302dd7a686cb29a3423a8367f99ff41780942498"
    private const val RATE = 16000

    fun installed(context: Context) = File(context.noBackupFilesDir, MODEL).isDirectory
    fun permitted(context: Context) =
        context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    fun unlocked(context: Context) =
        context.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == false &&
            context.getSystemService(PowerManager::class.java)?.isInteractive == true

    @Synchronized
    fun install(context: Context, active: () -> Boolean) {
        if (installed(context)) return
        val archive = File(context.cacheDir, "$MODEL.zip")
        val stage = File(context.noBackupFilesDir, "wake-stage")
        try {
            val digest = MessageDigest.getInstance("SHA-256")
            val connection = URL("https://alphacephei.com/vosk/models/$MODEL.zip").openConnection()
            connection.connectTimeout = 15000
            connection.readTimeout = 30000
            connection.getInputStream().use { input ->
                archive.outputStream().use { out ->
                    val buffer = ByteArray(65536)
                    var size = 0
                    while (true) {
                        check(active())
                        val n = input.read(buffer)
                        if (n < 0) break
                        size += n
                        check(size <= 50000000)
                        digest.update(buffer, 0, n)
                        out.write(buffer, 0, n)
                    }
                }
            }
            check(digest.digest().joinToString("") { "%02x".format(it) } == SHA256)
            stage.deleteRecursively()
            ZipInputStream(archive.inputStream().buffered()).use { zip ->
                while (true) {
                    check(active())
                    val entry = zip.nextEntry ?: break
                    if (entry.isDirectory) continue
                    val file = File(stage, entry.name)
                    check(file.canonicalPath.startsWith(stage.canonicalPath + File.separator))
                    file.parentFile?.mkdirs()
                    file.outputStream().use { zip.copyTo(it) }
                }
            }
            check(File(stage, MODEL).renameTo(File(context.noBackupFilesDir, MODEL)))
        } finally {
            archive.delete()
            stage.deleteRecursively()
        }
    }

    fun awaitPhrase(context: Context, active: () -> Boolean, ready: () -> Unit): Boolean =
        listen(context, true, active, ready) != null

    fun command(context: Context, active: () -> Boolean, ready: () -> Unit): String? =
        listen(context, false, active, ready)

    /** Only the wake grammar runs indefinitely. Free speech stops after one utterance or 10 seconds. */
    @Synchronized
    private fun listen(context: Context, wake: Boolean, active: () -> Boolean, ready: () -> Unit): String? {
        if (!active() || !unlocked(context)) return null
        Model(File(context.noBackupFilesDir, MODEL).path).use { model ->
            val decoder = if (wake) Recognizer(model, RATE.toFloat(), WakeWord.GRAMMAR)
                else Recognizer(model, RATE.toFloat())
            decoder.use { recognizer ->
                if (!active() || !unlocked(context)) return null
                check(context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
                val mono = AudioFormat.CHANNEL_IN_MONO
                val pcm = AudioFormat.ENCODING_PCM_16BIT
                val buffer = ShortArray(1600)
                val mic = AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, RATE, mono, pcm,
                    maxOf(12800, AudioRecord.getMinBufferSize(RATE, mono, pcm)))
                try {
                    mic.startRecording()
                    check(mic.recordingState == AudioRecord.RECORDSTATE_RECORDING)
                    ready()
                    val samples = if (wake) null else ShortArray(10 * RATE)
                    var used = 0
                    while (active() && unlocked(context)) {
                        val count = mic.read(buffer, 0, buffer.size)
                        check(count > 0)
                        val end = recognizer.acceptWaveForm(buffer, count)
                        val words = if (end) JSONObject(recognizer.result).optString("text")
                            else JSONObject(recognizer.partialResult).optString("partial")
                        if (!active() || !unlocked(context)) return null
                        if (wake) {
                            if (end && words.trim() == "hey intent") return words
                        } else {
                            val audio = checkNotNull(samples)
                            if (count > audio.size - used) return null
                            buffer.copyInto(audio, used, 0, count)
                            used += count
                            if (end && words.isNotBlank()) {
                                mic.stop()
                                return CommandSpeech.refine(model, audio, used, words.trim())
                            }
                            if (used >= audio.size) return null
                        }
                    }
                } finally {
                    mic.release()
                }
            }
        }
        return null
    }
}
