package io.github.gthibo.leavenlock.data.secure

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dagger.hilt.android.EntryPointAccessors
import io.github.gthibo.leavenlock.AutoLockApp
import java.io.File
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.KeyGenerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Runs SecureStore against the real Android Keystore and a stand-in for the pre-0.3.0 store. */
@RunWith(AndroidJUnit4::class)
class SecureStoreDeviceTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val old = OldSecureStoreFile(context)
    private val legacyFile get() = File(context.filesDir.parent, "shared_prefs/autolock_secure.xml")

    @Before
    fun wipe() {
        // Let the app's own start-up warm-up finish first so it can't race with the test.
        EntryPointAccessors.fromApplication(context, AutoLockApp.AppEntryPoint::class.java)
            .secureStore().warmUp()
        context.getSharedPreferences("secure_v2", Context.MODE_PRIVATE).edit().clear().commit()
        old.delete()
    }

    @Test
    fun keystoreRoundTripSurvivesReopen() {
        SecureStore(context).savePin("2468")

        assertEquals("2468", SecureStore(context).loadPin())
    }

    @Test
    fun deletesOldFileAndMasterKeyWithoutReadingThem() {
        // The old file's contents don't matter: it is deleted, never read.
        assertTrue(
            context.getSharedPreferences("autolock_secure", Context.MODE_PRIVATE).edit()
                .putString("__androidx_security_crypto_encrypted_prefs_key_keyset__", "x")
                .commit(),
        )
        KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(
                KeyGenParameterSpec.Builder(
                    "_androidx_security_master_key_",
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                ).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build(),
            )
        }.generateKey()
        assertTrue(legacyFile.exists())
        SecureStore(context).savePin("1357")

        val store = SecureStore(context)
        store.warmUp()

        assertEquals("1357", store.loadPin())
        assertFalse(legacyFile.exists())
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        assertFalse(keyStore.containsAlias("_androidx_security_master_key_"))
    }
}
