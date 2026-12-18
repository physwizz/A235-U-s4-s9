package com.projectzest.launcher

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import androidx.core.content.ContextCompat

data class ContactHit(val name: String, val uri: Uri)

fun hasContactsAccess(ctx: Context): Boolean =
    ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

/** بحث أسماء جهات الاتصال (لحد [max])؛ بيرجّع فاضي من غير إذن. الاسم بس، من غير أرقام. بيتنادى من thread خلفي. */
fun searchContacts(ctx: Context, query: String, max: Int = 3): List<ContactHit> {
    val q = query.trim()
    if (q.length < 2 || !hasContactsAccess(ctx)) return emptyList()
    val uri = Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_FILTER_URI, Uri.encode(q))
    val cols = arrayOf(ContactsContract.Contacts._ID, ContactsContract.Contacts.LOOKUP_KEY, ContactsContract.Contacts.DISPLAY_NAME_PRIMARY)
    return runCatching {
        ctx.contentResolver.query(uri, cols, null, null, "${ContactsContract.Contacts.DISPLAY_NAME_PRIMARY} COLLATE LOCALIZED ASC")?.use { c ->
            buildList {
                while (size < max && c.moveToNext()) {
                    val name = c.getString(2).orEmpty()
                    if (name.isNotBlank()) add(ContactHit(name, ContactsContract.Contacts.getLookupUri(c.getLong(0), c.getString(1))))
                }
            }
        }.orEmpty()
    }.getOrDefault(emptyList())
}
