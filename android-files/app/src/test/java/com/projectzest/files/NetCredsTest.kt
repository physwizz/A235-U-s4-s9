package com.projectzest.files

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

class NetCredsTest {
    private fun newKey(): SecretKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()

    @Test fun round_trip() {
        val k = newKey()
        val blob = Seal.encrypt(k, "p@ss wörd".toByteArray(), "acc1".toByteArray())
        assertEquals("p@ss wörd", Seal.decrypt(k, blob, "acc1".toByteArray())!!.toString(Charsets.UTF_8))
    }

    @Test fun the_password_is_not_in_the_blob_and_every_seal_differs() {
        val k = newKey()
        val a = Seal.encrypt(k, "hunter2".toByteArray())
        val b = Seal.encrypt(k, "hunter2".toByteArray())
        assertNotEquals(a.toList(), b.toList())
        assertEquals(false, String(a, Charsets.ISO_8859_1).contains("hunter2"))
    }

    @Test fun wrong_key_changed_blob_or_other_account_gives_null() {
        val k = newKey()
        val blob = Seal.encrypt(k, "secret".toByteArray(), "acc1".toByteArray())
        assertNull(Seal.decrypt(newKey(), blob, "acc1".toByteArray()))
        assertNull(Seal.decrypt(k, blob, "acc2".toByteArray()))
        val bad = blob.copyOf().also { it[it.size - 1] = (it[it.size - 1] + 1).toByte() }
        assertNull(Seal.decrypt(k, bad, "acc1".toByteArray()))
        assertNull(Seal.decrypt(k, ByteArray(5), "acc1".toByteArray()))
        assertArrayEquals("secret".toByteArray(), Seal.decrypt(k, blob, "acc1".toByteArray()))
    }
}
