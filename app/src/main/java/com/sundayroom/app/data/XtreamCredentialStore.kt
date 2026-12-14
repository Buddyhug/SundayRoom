package com.sundayroom.app.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class XtreamCredentials(
    val server: String,
    val username: String,
    val password: String
)

object XtreamCredentialStore {
    private const val KEYSTORE = "AndroidKeyStore"
    private const val KEY_ALIAS = "sunday_room_xtream_credentials"
    private const val PREFS = "xtream_credentials"
    private const val KEY_BLOB = "encrypted_blob"
    private const val GCM_TAG_BITS = 128

    fun save(context: Context, credentials: XtreamCredentials) {
        val payload = JSONObject()
            .put("server", credentials.server)
            .put("username", credentials.username)
            .put("password", credentials.password)
            .toString()
            .toByteArray(StandardCharsets.UTF_8)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val ciphertext = cipher.doFinal(payload)
        val encrypted = ByteArray(cipher.iv.size + ciphertext.size)
        cipher.iv.copyInto(encrypted)
        ciphertext.copyInto(encrypted, cipher.iv.size)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_BLOB, Base64.encodeToString(encrypted, Base64.NO_WRAP))
            .apply()
    }

    fun load(context: Context): XtreamCredentials? = runCatching {
        val encoded = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_BLOB, null)
            ?: return null
        val encrypted = Base64.decode(encoded, Base64.NO_WRAP)
        val ivSize = 12
        if (encrypted.size <= ivSize) return null
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(
            Cipher.DECRYPT_MODE,
            getOrCreateKey(),
            GCMParameterSpec(GCM_TAG_BITS, encrypted.copyOfRange(0, ivSize))
        )
        val payload = cipher.doFinal(encrypted.copyOfRange(ivSize, encrypted.size))
        val json = JSONObject(String(payload, StandardCharsets.UTF_8))
        XtreamCredentials(
            server = json.getString("server"),
            username = json.getString("username"),
            password = json.getString("password")
        ).takeIf { it.server.isNotBlank() && it.username.isNotBlank() && it.password.isNotBlank() }
    }.getOrNull()

    fun clear(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null)
        if (existing is SecretKey) return existing
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE).apply {
            init(
                KeyGenParameterSpec.Builder(
                    KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .build()
            )
        }.generateKey()
    }
}
