package com.vezir.android.auth

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tests for the pure (Intent-free) NIP-55 result parsers.  The
 * Intent-extraction wrappers (parseLogin/parseSign) just read extras and
 * delegate here, so this covers the real logic without Robolectric.
 */
class Nip55SignerTest {

    private val pubkey = "3bf0c63fcb93463407af97a5e5ee64fa883d107ef9e558472c4eb9aaaefa459d"
    private val unsigned = Nip98Event.buildLogin(
        pubkeyHex = pubkey,
        loginUrl = "https://vezir.example.com/api/auth/nostr/login",
        createdAt = 1700000000L,
    )
    private val sig128 = "a".repeat(128)

    // ── login ────────────────────────────────────────────────────────────

    @Test
    fun login_hexPubkey_success() {
        val r = Nip55Signer.parseLoginExtras(pubkey, "com.greenart7c3.nostrsigner", false)
        assertTrue(r is Nip55Signer.LoginResult.Success)
        r as Nip55Signer.LoginResult.Success
        assertEquals(pubkey, r.pubkeyHex)
        assertEquals("com.greenart7c3.nostrsigner", r.signerPackage)
    }

    @Test
    fun login_rejected() {
        assertTrue(Nip55Signer.parseLoginExtras(null, null, true) is Nip55Signer.LoginResult.Rejected)
    }

    @Test
    fun login_emptyResult_failed() {
        assertTrue(Nip55Signer.parseLoginExtras("", null, false) is Nip55Signer.LoginResult.Failed)
        assertTrue(Nip55Signer.parseLoginExtras(null, null, false) is Nip55Signer.LoginResult.Failed)
    }

    @Test
    fun login_badHex_failed() {
        assertTrue(Nip55Signer.parseLoginExtras("not-hex", null, false) is Nip55Signer.LoginResult.Failed)
        // wrong length
        assertTrue(Nip55Signer.parseLoginExtras("abcd", null, false) is Nip55Signer.LoginResult.Failed)
    }

    // ── sign ─────────────────────────────────────────────────────────────

    @Test
    fun signUri_containsRawJsonNotPercentEncoded() {
        val uri = Nip55Signer.signUriString(unsigned)
        assertTrue(uri.startsWith("nostrsigner:{"))
        assertFalse("native NIP-55 intent payload must not be percent-encoded", uri.startsWith("nostrsigner:%7B"))

        val payload = uri.removePrefix("nostrsigner:")
        val obj = JSONObject(payload)
        assertEquals(unsigned.id, obj.getString("id"))
        assertEquals(pubkey, obj.getString("pubkey"))
        assertEquals(1700000000L, obj.getLong("created_at"))
        assertEquals(Nip98Event.KIND, obj.getInt("kind"))
        assertEquals("", obj.getString("content"))
        val tags = obj.getJSONArray("tags")
        assertEquals(2, tags.length())
        assertEquals("u", tags.getJSONArray(0).getString(0))
        assertEquals("https://vezir.example.com/api/auth/nostr/login", tags.getJSONArray(0).getString(1))
        assertEquals("method", tags.getJSONArray(1).getString(0))
        assertEquals("POST", tags.getJSONArray(1).getString(1))
    }

    @Test
    fun sign_fullEvent_success() {
        val signedJson = unsigned.toJson(sig = sig128)
        val r = Nip55Signer.parseSignExtras(event = signedJson, result = null, rejected = false, unsigned = unsigned)
        assertTrue(r is Nip55Signer.SignResult.Success)
        r as Nip55Signer.SignResult.Success
        assertTrue(r.signedEventJson.contains(sig128))
    }

    @Test
    fun sign_signatureOnly_stitched() {
        val r = Nip55Signer.parseSignExtras(event = null, result = sig128, rejected = false, unsigned = unsigned)
        assertTrue(r is Nip55Signer.SignResult.Success)
        r as Nip55Signer.SignResult.Success
        // The stitched event must carry our id + the returned sig.
        assertTrue(r.signedEventJson.contains(unsigned.id))
        assertTrue(r.signedEventJson.contains(sig128))
    }

    @Test
    fun sign_rejected() {
        val r = Nip55Signer.parseSignExtras(event = null, result = null, rejected = true, unsigned = unsigned)
        assertTrue(r is Nip55Signer.SignResult.Rejected)
    }

    @Test
    fun sign_eventMissingSig_failed() {
        val noSig = unsigned.toJson() // no sig
        val r = Nip55Signer.parseSignExtras(event = noSig, result = null, rejected = false, unsigned = unsigned)
        assertTrue(r is Nip55Signer.SignResult.Failed)
    }

    @Test
    fun sign_shortSignature_failed() {
        val r = Nip55Signer.parseSignExtras(event = null, result = "abcd", rejected = false, unsigned = unsigned)
        assertTrue(r is Nip55Signer.SignResult.Failed)
    }

    @Test
    fun sign_nothing_failed() {
        val r = Nip55Signer.parseSignExtras(event = null, result = null, rejected = false, unsigned = unsigned)
        assertTrue(r is Nip55Signer.SignResult.Failed)
    }
}
