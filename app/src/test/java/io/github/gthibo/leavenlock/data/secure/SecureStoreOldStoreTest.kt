package io.github.gthibo.leavenlock.data.secure

import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import javax.crypto.KeyGenerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The pre-0.3.0 store is deleted on open, never read, and never touches the current values. */
class SecureStoreOldStoreTest {
    private val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
    private val fake = InMemorySharedPreferences()
    private val warnings = mutableListOf<String>()

    private class FakeOldStore(var present: Boolean, var failDelete: Boolean = false) : OldSecureStore {
        @Volatile var deletes = 0
            private set

        override fun exists(): Boolean = present

        override fun delete() {
            if (failDelete) throw SecurityException("nope")
            deletes++
            present = false
        }
    }

    private fun store(old: OldSecureStore) =
        SecureStore({ fake }, AesGcmSecretCipher { key }, old, { synchronized(warnings) { warnings += it } })

    @Test
    fun nothingToDeleteLeavesNoTrace() {
        val old = FakeOldStore(present = false)
        store(old).warmUp()
        assertEquals(0, old.deletes)
        assertEquals(emptyList<String>(), warnings)
        assertTrue(fake.all.isEmpty())
    }

    @Test
    fun oldStoreIsDeletedAndNotCopied() {
        val old = FakeOldStore(present = true)
        val s = store(old)
        assertNull(s.loadPin())
        assertNull(s.loadUsUsername())
        assertNull(s.loadUsPassword())
        assertEquals(1, old.deletes)
        assertTrue(fake.all.isEmpty())
        assertEquals(listOf("Old secure store deleted"), warnings)
    }

    @Test
    fun currentValuesAreKept() {
        store(NoOldSecureStore).saveUsCredentials("me@x.com", "hunter2")
        store(NoOldSecureStore).savePin("9999")
        val old = FakeOldStore(present = true)
        val s = store(old)
        assertEquals("9999", s.loadPin())
        assertEquals("me@x.com", s.loadUsUsername())
        assertEquals("hunter2", s.loadUsPassword())
        assertEquals(1, old.deletes)
    }

    @Test
    fun failedDeleteIsWarnedAndRetriedNextOpen() {
        val old = FakeOldStore(present = true, failDelete = true)
        store(NoOldSecureStore).savePin("1234")
        assertEquals("1234", store(old).loadPin())
        assertEquals(listOf("Old secure store not deleted: SecurityException"), warnings)

        old.failDelete = false
        assertEquals("1234", store(old).loadPin())
        assertEquals(1, old.deletes)
    }

    @Test
    fun concurrentFirstOpenDeletesOnce() {
        val old = FakeOldStore(present = true)
        val s = store(old)
        val start = CountDownLatch(1)
        val pool = Executors.newFixedThreadPool(8)
        val results = (1..8).map {
            pool.submit<String?> {
                start.await()
                s.loadPin()
            }
        }
        start.countDown()
        results.forEach { assertNull(it.get(10, TimeUnit.SECONDS)) }
        pool.shutdown()
        assertEquals(1, old.deletes)
    }
}
