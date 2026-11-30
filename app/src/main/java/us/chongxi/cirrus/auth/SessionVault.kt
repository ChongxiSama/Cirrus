package us.chongxi.cirrus.auth

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Only completed sessions are persisted. Never contains a password or verification code. */
internal interface SessionStore {
    fun load(): String?
    fun save(json: String)
    fun clear()
}

internal class VaultException(message: String) : Exception(message)

internal class SessionVault(context: Context) : SessionStore {
    private val file = AtomicFile(File(context.noBackupFilesDir, "icloud-session.enc"))
    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        return (store.getKey(ALIAS, null) as? SecretKey) ?: KeyGenerator.getInstance("AES", "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setKeySize(256).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
            generateKey()
        }
    }
    // Two concurrent transfers can both persist after refreshing a folder listing, and AtomicFile
    // does not allow overlapping writes.
    @Synchronized
    override fun load(): String? {
        if (!file.baseFile.exists()) return null
        val bytes = file.readFully()
        if (bytes.size <= 28) throw VaultException("The saved session file is incomplete")
        return Cipher.getInstance("AES/GCM/NoPadding").run {
            init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes.copyOfRange(0, 12)))
            String(doFinal(bytes.copyOfRange(12, bytes.size)), Charsets.UTF_8)
        }
    }
    @Synchronized
    override fun save(json: String) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key()) }
        val output = file.startWrite()
        try {
            output.write(cipher.iv + cipher.doFinal(json.toByteArray(Charsets.UTF_8)))
            file.finishWrite(output)
        } catch (e: Exception) {
            file.failWrite(output)
            throw e
        }
    }
    @Synchronized
    override fun clear() = file.delete()
    private companion object { const val ALIAS = "cirrus.icloud.session.v1" }
}
