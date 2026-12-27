package com.abhinavxt.voicer.browser

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** A file that only this app on this phone can read, and that cannot be altered unnoticed. */
class SealedFile(private val file: File, private val key: () -> SecretKey) {

    /** Null if there is none, or if it cannot be opened: its key never leaves the phone, and goes with the app. */
    fun read(): ByteArray? {
        if (!file.exists()) return null
        return runCatching {
            val bytes = file.readBytes()
            val cipher = Cipher.getInstance(AES_GCM)
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(TAG_BITS, bytes, 0, IV_BYTES))
            cipher.doFinal(bytes, IV_BYTES, bytes.size - IV_BYTES)
        }.getOrNull()
    }

    /** Replaces the file in one step, so that being killed midway leaves the old one. */
    fun write(content: ByteArray) {
        val cipher = Cipher.getInstance(AES_GCM)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        check(cipher.iv.size == IV_BYTES)
        val next = File(file.path + ".new")
        next.writeBytes(cipher.iv + cipher.doFinal(content))
        check(next.renameTo(file))
    }

    fun delete() {
        file.delete()
        File(file.path + ".new").delete()
    }

    companion object {
        private const val AES_GCM = "AES/GCM/NoPadding"
        private const val IV_BYTES = 12
        private const val TAG_BITS = 128
        const val SITES = "remembered-sites"
        const val WORDS = "pronunciation"

        /** Made on first use. Android's keystore does the work with it and never hands it out, even to this app. */
        fun phoneKey(alias: String): SecretKey {
            val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            (store.getKey(alias, null) as? SecretKey)?.let { return it }
            return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
                init(
                    KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                        .setKeySize(256)
                        .build()
                )
                generateKey()
            }
        }

        /** Without its key, no copy of the file that may be left somewhere can ever be read. */
        fun destroyPhoneKey(alias: String) {
            runCatching { KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry(alias) }
        }
    }
}
