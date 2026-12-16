package com.slpixe.glide

import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Slot order may change. Use the receiver fingerprint as the stable key, never the slot letter. */
internal object WifiStore {
    private const val ALIAS = "glide-receivers-v1"
    private const val KEYSTORE = "AndroidKeyStore"

    @Synchronized
    private fun key(create: Boolean): SecretKey {
        val store = KeyStore.getInstance(KEYSTORE)
        store.load(null)
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        check(create)
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            ).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return generator.generateKey()
    }

    fun seal(value: Credential): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key(true))
        cipher.updateAAD(value.id.toByteArray())
        check(cipher.iv.size == 12)
        return Base64.encodeToString(
            cipher.iv + cipher.doFinal(value.pin + value.token), Base64.NO_WRAP
        )
    }

    fun open(prefs: SharedPreferences, id: String): Credential {
        val data = Base64.decode(prefs.getString("secret:$id", ""), Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(false), GCMParameterSpec(128, data, 0, 12))
        cipher.updateAAD(id.toByteArray())
        val bytes = cipher.doFinal(data, 12, data.size - 12)
        val value = Credential(bytes.copyOfRange(0, 32), bytes.copyOfRange(32, bytes.size))
        check(id == value.id)
        return value
    }

    fun forget(edit: SharedPreferences.Editor, id: String) {
        if (id.startsWith("wifi:")) edit.remove("secret:$id").remove("name:$id").remove("ip:$id")
    }
}
