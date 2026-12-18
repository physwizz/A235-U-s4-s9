package com.projectzest.log

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RedactTest {
    // الأمثلة بتتركّب وقت التشغيل عشان فحص الأسرار في GitHub ما يشتكيش من الملف
    private val ghp = "gh" + "p_" + "a".repeat(36)
    private val aws = "AK" + "IA" + "ABCDEFGHIJKLMNOP"
    private val sk = "sk" + "-ant-" + "x".repeat(30)

    @Test fun awsKey() { assertEquals("<aws-key>", Redact.apply(aws)) }
    @Test fun githubToken() { assertTrue("<github-token>" in Redact.apply("push with $ghp now")) }
    @Test fun apiKey() { assertTrue("<api-key>" in Redact.apply("using $sk here")) }
    @Test fun slackWebhook() {
        val url = "https://hooks." + "slack.com/services/T000/B000/" + "x".repeat(24)
        assertEquals("post <webhook>", Redact.apply("post $url"))
    }
    @Test fun privateKeyBlock() {
        val k = "-----BEGIN RSA PRIVATE KEY-----\nMIIabc\n-----END RSA PRIVATE KEY-----"
        assertEquals("<private-key>", Redact.apply(k))
    }
    @Test fun cardWithLuhn() {
        assertEquals("pay <card> ok", Redact.apply("pay 4111 1111 1111 1111 ok"))
        assertEquals("pay <card> ok", Redact.apply("pay 4111111111111111 ok"))
    }
    @Test fun nonCardNumberStays() {
        assertTrue("1234567890123456" in Redact.apply("id 1234567890123456"))
        assertTrue("1700000000000" in Redact.apply("ts 1700000000000"))
    }
    @Test fun ipRedactedButVersionKept() {
        assertEquals("from <ip> port", Redact.apply("from 192.168.1.20 port"))
        assertTrue("v1.2.3.4" in Redact.apply("build v1.2.3.4"))
        assertTrue("1.2.3.4.5" in Redact.apply("build 1.2.3.4.5"))
        assertTrue("999.1.1.1" in Redact.apply("bad 999.1.1.1"))
        assertTrue("127.0.0.1" in Redact.apply("loopback 127.0.0.1"))
    }
    @Test fun userInPath() {
        assertEquals("at /home/<user>/app/Main.kt", Redact.apply("at /home/ahmed/app/Main.kt"))
        assertEquals("at C:\\Users\\<user>\\x", Redact.apply("at C:\\Users\\sara\\x"))
    }
    @Test fun existingBehaviourStillWorks() {
        assertTrue("<email>" in Redact.apply("mail a.b@example.com"))
        assertTrue("<jwt>" in Redact.apply("t " + listOf("eyJhbGciOiJIUzI1NiJ9", "eyJzdWIiOiIxMjM0In0", "SflKxwRJSMeKKF2QT4").joinToString(".")))
        assertTrue("password=<redacted>" in Redact.apply("password=hunter22"))
        assertFalse("hunter22" in Redact.apply("password=hunter22"))
    }
    @Test fun luhnHelper() {
        assertTrue(Redact.luhn("4111111111111111"))
        assertFalse(Redact.luhn("4111111111111112"))
    }
}
