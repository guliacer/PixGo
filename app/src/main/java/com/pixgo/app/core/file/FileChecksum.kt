package com.pixgo.app.core.file

import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.security.DigestInputStream
import java.security.MessageDigest

object FileChecksum {

    private const val DEFAULT_ALGORITHM = "SHA-256"
    private const val BUFFER_SIZE = 8192

    fun computeFileHash(file: File, algorithm: String = DEFAULT_ALGORITHM): String {
        val digest = MessageDigest.getInstance(algorithm)
        FileInputStream(file).use { input ->
            val buffer = ByteArray(BUFFER_SIZE)
            var bytesRead: Int
            while (input.read(buffer).also { bytesRead = it } != -1) {
                digest.update(buffer, 0, bytesRead)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun computeStreamHash(inputStream: InputStream, algorithm: String = DEFAULT_ALGORITHM): String {
        val digest = MessageDigest.getInstance(algorithm)
        DigestInputStream(inputStream, digest).use { digestStream ->
            val buffer = ByteArray(BUFFER_SIZE)
            while (digestStream.read(buffer) != -1) {
                // DigestInputStream 内部更新 digest，无需额外处理
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun verifyFileHash(file: File, expectedHash: String, algorithm: String = DEFAULT_ALGORITHM): Boolean {
        if (!file.exists() || !file.isFile) return false
        val actualHash = computeFileHash(file, algorithm)
        return actualHash.equals(expectedHash, ignoreCase = true)
    }

    fun createDigest(algorithm: String = DEFAULT_ALGORITHM): MessageDigest {
        return MessageDigest.getInstance(algorithm)
    }

    fun digestToString(digest: MessageDigest): String {
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
