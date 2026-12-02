package io.github.gthibo.leavenlock.data.secure

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.crypto.AEADBadTagException
import javax.inject.Singleton

/**
 * Storage for the BlueLink PIN and US sign-in. Each value is an AES-GCM blob (key in the Android
 * Keystore) in a plain prefs file, with the pref key as AAD. Never logs values.
 */
@Singleton
class SecureStore internal constructor(
    prefs: () -> SharedPreferences,
    private val cipher: SecretCipher,
    private val oldStore: OldSecureStore,
    private val warn: (String) -> Unit,
    private val primeKey: () -> Unit = {},
) {
    @Inject
    constructor(@ApplicationContext context: Context) : this(
        prefs = { context.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE) },
        cipher = AesGcmSecretCipher { KeystoreKey.getOrCreate() },
        oldStore = OldSecureStoreFile(context),
        warn = { Log.w("SecureStore", it) },
        primeKey = { KeystoreKey.getOrCreate() },
    )

    private val source = prefs
    private val lock = Any()
    private var opened: SharedPreferences? = null

    /** Decrypted values, guarded by [lock]. In memory only, never logged. */
    private val cache = HashMap<String, String>()

    /**
     * Runs [block] under [lock] with the opened prefs, opening them first if needed. `justOpened`
     * is true when this call did the open (which already tried every value once).
     */
    private fun <T> withPrefs(block: (prefs: SharedPreferences, justOpened: Boolean) -> T): T =
        synchronized(lock) {
            opened?.let { return@synchronized block(it, false) }
            val p = open(source)
            opened = p
            block(p, true)
        }

    private fun open(source: () -> SharedPreferences): SharedPreferences {
        val opened = source()
        try {
            primeKey()
        } catch (e: Exception) {
            warn("Keystore key unavailable: ${e.javaClass.simpleName}")
        }
        deleteOldStore()
        SECRET_KEYS.forEach { decryptLocked(opened, it) }
        return opened
    }

    /**
     * Deletes what's left of the pre-0.3.0 store (design §5b). Its values are not read: an install
     * updating straight from 0.2.0 signs in again. A failed delete is retried on the next open.
     */
    private fun deleteOldStore() {
        try {
            if (!oldStore.exists()) return
            oldStore.delete()
            warn("Old secure store deleted")
        } catch (e: Exception) {
            warn("Old secure store not deleted: ${e.javaClass.simpleName}")
        }
    }

    /**
     * Opens the store, primes the Keystore key and decrypts every value into memory now, so callers
     * can do it off the main thread.
     */
    fun warmUp() {
        withPrefs { _, _ -> }
    }

    /** BlueLink service PIN, sent with every remote lock/unlock command. */
    fun savePin(pin: String) = save(KEY_PIN to pin)
    fun loadPin(): String? = load(KEY_PIN)

    /**
     * US BlueLink email + password. Hyundai US tokens last ~30 min and refreshing them requires the
     * password, so background auto-lock can't stay signed in without it. Cleared on US sign-out or a
     * failed US sign-in. Never logged, never backed up.
     */
    fun saveUsCredentials(username: String, password: String) =
        save(KEY_US_USERNAME to username, KEY_US_PASSWORD to password)
    fun loadUsUsername(): String? = load(KEY_US_USERNAME)
    fun loadUsPassword(): String? = load(KEY_US_PASSWORD)
    fun clearUsCredentials() = remove(KEY_US_USERNAME, KEY_US_PASSWORD)

    /** Removes the secrets. */
    fun clear() = remove(*SECRET_KEYS)

    private fun remove(vararg keys: String) = withPrefs { prefs, _ ->
        val editor = prefs.edit()
        keys.forEach { editor.remove(it) }
        editor.commit()
        keys.forEach { cache.remove(it) }
    }

    private fun save(vararg entries: Pair<String, String>) = withPrefs { prefs, _ ->
        try {
            val encrypted = entries.map { (key, value) -> key to cipher.encrypt(value, key) }
            val editor = prefs.edit()
            encrypted.forEach { (key, blob) -> editor.putString(key, blob) }
            if (editor.commit()) {
                cache.putAll(entries)
            } else {
                warn("Secure value not saved: commit failed")
            }
        } catch (e: Exception) {
            warn("Secure value not saved: ${e.javaClass.simpleName}")
        }
    }

    /** Served from memory; a value the open could not decrypt is tried again on the next call. */
    private fun load(key: String): String? = withPrefs { prefs, justOpened ->
        cache[key] ?: if (justOpened) null else decryptLocked(prefs, key)
    }

    /** Decrypts [key] into [cache]. Call only while holding [lock]. */
    private fun decryptLocked(prefs: SharedPreferences, key: String): String? {
        val blob = prefs.getString(key, null) ?: return null
        return try {
            cipher.decrypt(blob, key).also { cache[key] = it }
        } catch (e: Exception) {
            warn("Secure value unreadable: ${e.javaClass.simpleName}")
            // Only drop the value when the blob itself is provably bad; a transient Keystore
            // error must not destroy a secret that may still decrypt later. Remove it only if it
            // is still the blob we read, so a newer value is never deleted.
            if ((e is AEADBadTagException || e is IllegalArgumentException ||
                    e is KeyPermanentlyInvalidatedException) &&
                prefs.getString(key, null) == blob
            ) {
                prefs.edit().remove(key).commit()
            }
            null
        }
    }

    private companion object {
        const val PREFS_FILE = "secure_v2"
        const val KEY_PIN = "service_pin"
        const val KEY_US_USERNAME = "us_username"
        const val KEY_US_PASSWORD = "us_password"
        val SECRET_KEYS = arrayOf(KEY_PIN, KEY_US_USERNAME, KEY_US_PASSWORD)
    }
}
