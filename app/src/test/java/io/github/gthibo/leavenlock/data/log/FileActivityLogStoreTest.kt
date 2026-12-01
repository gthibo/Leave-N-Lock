package io.github.gthibo.leavenlock.data.log

import io.github.gthibo.leavenlock.domain.LogEntry
import io.github.gthibo.leavenlock.domain.LogLevel
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class FileActivityLogStoreTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun file() = File(tmp.root, "activity_log.json")
    private fun store() = FileActivityLogStore(file())

    @Test
    fun missingFileLoadsEmpty() = runTest {
        assertTrue(store().load().isEmpty())
    }

    @Test
    fun roundTripKeepsEveryField() = runTest {
        val entry = LogEntry(
            timestamp = 123L, level = LogLevel.WARN, message = "m", runId = 7L, outcome = true,
            prelude = true, headline = "h", detail = "d", manual = true,
        )
        val s = store()
        s.save(listOf(entry))
        assertEquals(listOf(entry), s.load())
    }

    @Test
    fun readsEntriesWithoutHeadlineFields() = runTest {
        file().writeText(
            """[{"timestamp":5,"level":"INFO","message":"old","runId":3,"outcome":true,"prelude":false}]""",
        )
        val e = store().load().single()
        assertEquals(5L, e.timestamp)
        assertEquals(3L, e.runId)
        assertNull(e.headline)
        assertNull(e.detail)
        assertFalse(e.manual)
    }

    @Test
    fun ignoresUnknownKeys() = runTest {
        file().writeText("""[{"timestamp":5,"level":"INFO","message":"x","future":1}]""")
        assertEquals("x", store().load().single().message)
    }

    @Test
    fun corruptFileLoadsEmpty() = runTest {
        file().writeText("""[{"timestamp":""")
        assertTrue(store().load().isEmpty())
    }

    @Test
    fun saveReplacesFileAtomically() = runTest {
        val s = store()
        s.save(listOf(LogEntry(1L, LogLevel.INFO, "a")))
        s.save(listOf(LogEntry(2L, LogLevel.INFO, "b")))
        assertFalse(File(tmp.root, "activity_log.json.tmp").exists())
        assertEquals("b", s.load().single().message)
    }

    @Test
    fun clearDeletesTheFile() = runTest {
        val s = store()
        s.save(listOf(LogEntry(1L, LogLevel.INFO, "a")))
        s.clear()
        assertFalse(file().exists())
        assertTrue(s.load().isEmpty())
    }
}
