package com.yubico.quickstart.helpers

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.yubico.quickstart.logging.YOLOLogger as Log
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class SecureStorage(
    val keyAlias: String = "secure_alias",
) {
    private val androidKeyStore = "AndroidKeyStore"
    private val transformation = "AES/GCM/NoPadding"

    data class Blob(
        val name: String,
        val serial: String,
        val token: ByteArray,
    )


    /**
     * Encrypts the byte array and saves to disk.
     */
    fun store(
        context: Context,
        serial: String,
        name: String,
        token: ByteArray
    ) {
        val file = File(context.filesDir, serial)

        val cipher = Cipher.getInstance(transformation)
        cipher.init(Cipher.ENCRYPT_MODE, getSecretKey())

        val iv = cipher.iv
        val encryptedToken = cipher.doFinal(token)

        FileOutputStream(file).use { outputStream ->
            val nameBytes = name.toByteArray()
            outputStream.write(nameBytes.size)
            outputStream.write(nameBytes)
            outputStream.write(iv.size)
            outputStream.write(iv)
            outputStream.write(encryptedToken)
            outputStream.flush()
        }
    }

    /**
     * Reads the IV and the cipher text from disk, then decrypts and returns the raw bytes.
     *
     * @return null if not present, null if not correct bytearray of stored secured data.
     */
    fun retrieve(
        context: Context,
        serial: String,
    ): Blob? {
        val file = File(context.filesDir, serial)

        if (!file.exists()) return null

        return try {
            FileInputStream(file).use { inputStream ->
                val nameLength = inputStream.read()
                if (nameLength <= 0) return null

                val name = ByteArray(nameLength)
                inputStream.read(name)

                val ivSize = inputStream.read()
                if (ivSize <= 0) return null

                val iv = ByteArray(ivSize)
                inputStream.read(iv)

                val encryptedData = inputStream.readBytes()

                val cipher = Cipher.getInstance(transformation)
                val spec = GCMParameterSpec(128, iv)
                cipher.init(Cipher.DECRYPT_MODE, getSecretKey(), spec)

                val token = cipher.doFinal(encryptedData)

                Blob(
                    name = String(name),
                    serial = serial,
                    token = token
                )
            }
        } catch (th: Throwable) {
            Log.e(tagForLog, "Could not read '${file.name}' potentially not a secured file.", th)
            null
        }
    }

    /**
     * Reads all tokens.
     *
     * @return a list of all tokens stored.
     */
    fun retrieveAll(
        context: Context,
    ): List<Blob> =
        context.filesDir.list()?.mapNotNull { fileName ->
            retrieve(context, fileName)
        } ?: emptyList()

    /**
     * Delete the given secure file.
     *
     * @param context Android Context to access files
     * @param fileName the name of the secure file to delete. Does nothing if file doesn't exist
     */
    fun delete(
        context: Context,
        fileName: String,
    ) {
        val file = File(context.filesDir, fileName)

        if (file.exists()) {
            file.delete()
        } else {
            Log.e(tagForLog, "Could not find '${file.name}'.")
        }
    }

    private fun getSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(androidKeyStore).apply { load(null) }
        keyStore.getKey(keyAlias, null)?.let {
            return it as SecretKey
        }

        // Key doesn't exist, generate it
        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, androidKeyStore)
        val spec = KeyGenParameterSpec.Builder(
            keyAlias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .build()

        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }
}
