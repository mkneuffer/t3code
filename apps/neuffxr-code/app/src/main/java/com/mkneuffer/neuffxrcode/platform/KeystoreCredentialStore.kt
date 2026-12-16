package com.mkneuffer.neuffxrcode.platform

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.mkneuffer.neuffxrcode.data.live.CredentialStore
import com.mkneuffer.neuffxrcode.data.live.LiveCredentials
import java.security.KeyStore
import java.time.Instant
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Keeps the paired server's address and access token between launches. The token is encrypted
 * with a key that never leaves the device's keystore, and the app is excluded from backups.
 */
class KeystoreCredentialStore(context: Context) : CredentialStore {
    private val prefs = context.getSharedPreferences("server", Context.MODE_PRIVATE)

    override fun load(): LiveCredentials? = runCatching {
        val baseUrl = prefs.getString(BASE_URL, null) ?: return null
        val sealed = Base64.decode(prefs.getString(TOKEN, null) ?: return null, Base64.NO_WRAP)
        val iv = Base64.decode(prefs.getString(IV, null) ?: return null, Base64.NO_WRAP)
        val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv)) }
        LiveCredentials(baseUrl, String(cipher.doFinal(sealed), Charsets.UTF_8), Instant.ofEpochSecond(prefs.getLong(EXPIRES, 0)))
    }.getOrElse {
        // An unreadable entry is as good as none; the user pairs again.
        clear()
        null
    }

    override fun save(credentials: LiveCredentials) {
        val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, key()) }
        val sealed = cipher.doFinal(credentials.accessToken.toByteArray(Charsets.UTF_8))
        prefs.edit()
            .putString(BASE_URL, credentials.baseUrl)
            .putString(TOKEN, Base64.encodeToString(sealed, Base64.NO_WRAP))
            .putString(IV, Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .putLong(EXPIRES, credentials.expiresAt.epochSecond)
            .apply()
    }

    override fun clear() {
        prefs.edit().clear().apply()
    }

    private fun key(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        (keyStore.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val spec = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE).apply { init(spec) }.generateKey()
    }

    private companion object {
        const val KEYSTORE = "AndroidKeyStore"
        const val ALIAS = "neuffxrcode.server"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val BASE_URL = "baseUrl"
        const val TOKEN = "token"
        const val IV = "iv"
        const val EXPIRES = "expires"
    }
}
