package com.intentlauncher.app.execution

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.telephony.PhoneNumberUtils
import android.telephony.TelephonyManager
import com.intentlauncher.app.intent.Recipient
import com.intentlauncher.app.intent.RecipientMatches
import java.util.Locale

/** Reads phone rows for the requested name or a single picker grant. No contact cache. */
class MessageContacts(private val context: Context) {
    fun permitted() = context.checkSelfPermission(Manifest.permission.READ_CONTACTS) ==
        PackageManager.PERMISSION_GRANTED

    fun picker() = Intent(Intent.ACTION_PICK).setType(Phone.CONTENT_TYPE)

    fun find(name: String): List<Recipient> {
        if (!permitted()) return emptyList()
        // Filter after grouping so a longer label survives even when only its short alias matches.
        return RecipientMatches.matching(name, read(Phone.CONTENT_URI, Int.MAX_VALUE))
    }

    fun picked(uri: Uri): Recipient? {
        if (uri.scheme != "content" || uri.authority != ContactsContract.AUTHORITY) return null
        return read(uri, 2).singleOrNull()
    }

    private fun read(uri: Uri, limit: Int): List<Recipient> {
        val region = context.getSystemService(TelephonyManager::class.java)?.simCountryIso
            ?.uppercase(Locale.ROOT)?.takeIf { it.length == 2 }
        val columns = arrayOf(Phone.DISPLAY_NAME, Phone.NUMBER, Phone.NORMALIZED_NUMBER)
        return buildList {
            context.contentResolver.query(uri, columns, null, null, null)?.use { rows ->
                var remaining = limit
                while (remaining-- > 0 && rows.moveToNext()) {
                    val raw = rows.getString(1).orEmpty()
                    val number = RecipientMatches.international(rows.getString(2).orEmpty())
                        ?: RecipientMatches.international(raw)
                        ?: region?.let { PhoneNumberUtils.formatNumberToE164(raw, it) }
                        ?: continue
                    val recipient = Recipient(rows.getString(0) ?: number, number)
                    if (recipient.valid) add(recipient)
                }
            }
        }
    }
}
