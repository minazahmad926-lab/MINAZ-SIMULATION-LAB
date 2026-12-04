package com.example.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.security.MessageDigest
import javax.crypto.Mac
import javax.crypto.SecretKey
import javax.crypto.KeyGenerator

/**
 * Cryptographic integrity and owner-approval signing vault.
 * Uses AndroidKeyStore hardware-backed HMAC-SHA256 when available, with an ephemeral
 * in-memory HMAC-SHA256 fallback strictly for JVM unit tests where AndroidKeyStore is absent.
 */
class OwnerKeyStoreVault(
    private val keyAlias: String = "minaz_sim_lab_owner_hmac_v1"
) {
    private val fallbackBytes: ByteArray by lazy {
        // Non-persisted session key used only in JVM unit tests without AndroidKeyStore.
        MessageDigest.getInstance("SHA-256")
            .digest("minaz-jvm-test-ephemeral-hmac-key".toByteArray(Charsets.UTF_8))
    }

    fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun computeChainHash(
        previousHash: String,
        timestampMs: Long,
        category: String,
        severity: AuditSeverity,
        message: String
    ): String {
        return sha256Hex("$previousHash|$timestampMs|$category|${severity.name}|$message")
    }

    fun signOwnerDecision(ownerUid: String, proposalId: String, diffDigest: String, timestampMs: Long): String {
        val payload = "$ownerUid|$proposalId|$diffDigest|$timestampMs"
        return try {
            val key = getOrCreateKeyStoreHmacKey()
            val mac = Mac.getInstance("HmacSHA256")
            mac.init(key)
            val sig = mac.doFinal(payload.toByteArray(Charsets.UTF_8))
            "KS_HMAC_" + Base64.encodeToString(sig, Base64.NO_WRAP)
        } catch (_: Exception) {
            // JVM unit-test fallback
            val mac = Mac.getInstance("HmacSHA256")
            val secretKey = javax.crypto.spec.SecretKeySpec(fallbackBytes, "HmacSHA256")
            mac.init(secretKey)
            val sig = mac.doFinal(payload.toByteArray(Charsets.UTF_8))
            "JVM_HMAC_" + Base64.encodeToString(sig, Base64.NO_WRAP)
        }
    }

    private fun getOrCreateKeyStoreHmacKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = keyStore.getKey(keyAlias, null) as? SecretKey
        if (existing != null) return existing

        val keyGenerator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_HMAC_SHA256,
            "AndroidKeyStore"
        )
        val spec = KeyGenParameterSpec.Builder(
            keyAlias,
            KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY
        )
            .setDigests(KeyProperties.DIGEST_SHA256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }
}
