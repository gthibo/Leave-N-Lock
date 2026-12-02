package io.github.gthibo.leavenlock.data.secure

import android.content.Context
import java.io.File
import java.security.KeyStore

/**
 * The store used up to 0.2.0 (EncryptedSharedPreferences file "autolock_secure" and its master
 * key). Versions 0.3.0 to 0.8.0 moved its values into [SecureStore]; this version only deletes
 * what's left of it, so an install updating straight from 0.2.0 signs in again.
 */
interface OldSecureStore {
    fun exists(): Boolean
    fun delete()
}

/** Used when there is nothing to clean up. */
object NoOldSecureStore : OldSecureStore {
    override fun exists(): Boolean = false
    override fun delete() = Unit
}

/** Deletes the old file and its Keystore master key without reading them (no security-crypto). */
class OldSecureStoreFile(private val context: Context) : OldSecureStore {

    override fun exists(): Boolean =
        File(context.filesDir.parent, "shared_prefs/$PREFS_FILE.xml").exists() || hasMasterKey()

    override fun delete() {
        context.deleteSharedPreferences(PREFS_FILE)
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        if (keyStore.containsAlias(MASTER_KEY_ALIAS)) keyStore.deleteEntry(MASTER_KEY_ALIAS)
    }

    private fun hasMasterKey(): Boolean =
        KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.containsAlias(MASTER_KEY_ALIAS)

    internal companion object {
        const val PREFS_FILE = "autolock_secure"
        const val MASTER_KEY_ALIAS = "_androidx_security_master_key_"
    }
}
