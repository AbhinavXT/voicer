package com.abhinavxt.voicer.backup

import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Content that whoever has its password can open on any phone, and that cannot be altered unnoticed. Unlike a
 * SealedFile it may lie anywhere, so guessing its password is made slow.
 *
 * It is [MAGIC], the number of rounds, the salt, the nonce, and then the content in AES-GCM, which vouches for all
 * that goes before it too.
 */
object PasswordFile {
    class NotOne : Exception()
    class WrongPassword : Exception()

    private val MAGIC = "VOICER1\n".toByteArray()
    private const val ROUNDS = 600_000
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128
    private val HEADER = MAGIC.size + Int.SIZE_BYTES + SALT_BYTES + IV_BYTES

    fun seal(content: ByteArray, password: String): ByteArray {
        val random = SecureRandom()
        val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
        val iv = ByteArray(IV_BYTES).also(random::nextBytes)
        val header = ByteBuffer.allocate(HEADER).put(MAGIC).putInt(ROUNDS).put(salt).put(iv).array()
        return header + cipher(Cipher.ENCRYPT_MODE, password, header).doFinal(content)
    }

    fun open(file: ByteArray, password: String): ByteArray {
        if (!isOne(file)) throw NotOne()
        val header = file.copyOf(HEADER)
        return try {
            cipher(Cipher.DECRYPT_MODE, password, header).doFinal(file, HEADER, file.size - HEADER)
        } catch (_: GeneralSecurityException) {
            throw WrongPassword()
        }
    }

    fun isOne(file: ByteArray) =
        file.size >= HEADER + TAG_BITS / 8 && file.copyOf(MAGIC.size).contentEquals(MAGIC) &&
            // A forged number could keep the phone busy for hours, or make the password easy to guess.
            ByteBuffer.wrap(file).getInt(MAGIC.size) in ROUNDS..ROUNDS * 10

    private fun cipher(mode: Int, password: String, header: ByteArray): Cipher {
        val parts = ByteBuffer.wrap(header, MAGIC.size, HEADER - MAGIC.size)
        val rounds = parts.getInt()
        val salt = ByteArray(SALT_BYTES).also(parts::get)
        val iv = ByteArray(IV_BYTES).also(parts::get)
        val spec = PBEKeySpec(password.toCharArray(), salt, rounds, 256)
        val key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        spec.clearPassword()
        return Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, iv))
            updateAAD(header)
        }
    }
}
