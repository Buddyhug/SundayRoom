package com.sundayroom.app.data

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

class AndroidBackupKeyProvider(
    private val alias: String = DEFAULT_ALIAS
) : BackupKeyProvider {
    init {
        require(alias.isNotBlank() && alias.length <= 80) { "backup key alias is invalid" }
        require(!alias.contains("://") && alias.none(Char::isISOControl)) {
            "backup key alias must not contain a URL or control characters"
        }
    }

    override fun <T> withKey(block: (SecretKey) -> T): T? = runCatching {
        block(loadOrCreateKey())
    }.getOrNull()

    fun delete() {
        runCatching {
            keyStore().deleteEntry(alias)
        }
    }

    private fun loadOrCreateKey(): SecretKey {
        val store = keyStore()
        val existing = store.getKey(alias, null)
        if (existing is SecretKey) return existing
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE).apply {
            init(
                KeyGenParameterSpec.Builder(
                    alias,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .build()
            )
        }.generateKey()
    }

    private fun keyStore(): KeyStore = KeyStore.getInstance(KEYSTORE).apply { load(null) }

    private companion object {
        const val KEYSTORE = "AndroidKeyStore"
        const val DEFAULT_ALIAS = "sunday_room_household_backup"
    }
}
