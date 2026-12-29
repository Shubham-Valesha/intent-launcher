package com.intentlauncher.app.execution

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.AtomicFile
import com.intentlauncher.app.intent.Recipient
import org.json.JSONObject
import java.io.File

/** Explicit shortcuts only. Store one selected number per alias outside Android backup. */
class CallShortcuts(private val directory: File) {
    constructor(context: Context) : this(context.noBackupFilesDir)
    private val file = AtomicFile(File(directory, "contact-calls.json"))

    private fun read(): JSONObject = try {
        JSONObject(file.readFully().toString(Charsets.UTF_8))
    } catch (_: java.io.FileNotFoundException) { JSONObject() }

    fun find(alias: String): Recipient? = synchronized(lock) {
        val row = read().optJSONObject(alias) ?: return@synchronized null
        Recipient(row.getString("name"), row.getString("number")).also { require(it.valid) }
    }

    fun save(alias: String, person: Recipient) = synchronized(lock) {
        require(person.valid)
        val data = read().put(alias, JSONObject().put("name", person.name).put("number", person.number))
        val stream = file.startWrite()
        try {
            stream.write(data.toString().toByteArray())
            file.finishWrite(stream)
        } catch (e: Exception) {
            file.failWrite(stream)
            throw e
        }
        check(find(alias) == person)
    }

    fun clear() = synchronized(lock) {
        file.delete()
        check(!file.baseFile.exists())
    }

    companion object {
        private val lock = Any()
        fun intent(person: Recipient): Intent {
            require(person.valid)
            return Intent(Intent.ACTION_CALL, Uri.fromParts("tel", person.number, null))
        }
    }
}
